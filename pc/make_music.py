"""Composes the radio's records on a computer with ACE-Step 1.5 purely from ./recipes/*.json
(no cover mode, no reference audio files required).

Uses the full 3-model hybrid: the 5Hz 1.7B language model plans how the band plays (thinking=True),
then the SFT model renders it at 48 kHz stereo .m4a (AAC 112k) named <station>-<title>.m4a.

The work folder holds checkpoints/ (acestep-v15-sft, acestep-5Hz-lm-1.7B, vae, Qwen3-Embedding-0.6B). Needs ffmpeg.

    python make_music.py <ace-step source> <work folder> [--only station]

Records already in <work folder>/out are skipped, so it can be stopped and started again.
companion.py uses the same composer to make fresh ones for a paired phone.
"""
import argparse
import json
import os
from pathlib import Path
import random
import re
import subprocess
import sys
import warnings

warnings.filterwarnings(
    "ignore",
    message=r"Support for Transformers < 5\.6 is deprecated in PEFT.*",
    category=FutureWarning,
)

RECIPES_DIR = Path(__file__).resolve().parent / "recipes"

# Pure metadata-driven variation rolling (no reference audio)
DEFAULT_VARIATION_RANGES = {
    "duration_sec": (180, 240),
    "bpm_jitter": (-4, 4),
    "guidance_scale": (5.0, 6.5),
    "lm_temperature": 0.25,
}


def _apply_windows_rocm_shim() -> None:
    """Stub missing torch.distributed symbols on Windows ROCm before ACE-Step loads."""
    try:
        import torch.distributed as dist

        class _DummyReduceOp:
            SUM = 0
            PRODUCT = 1
            MIN = 2
            MAX = 3
            BAND = 4
            BOR = 5
            BXOR = 6
            AVG = 7
            PREMUL_SUM = 8

        class _DummyProcessGroup:
            pass

        class _DummyGroup:
            WORLD = None

        if not hasattr(dist, "group"):
            dist.group = _DummyGroup()
        if not hasattr(dist, "ReduceOp"):
            dist.ReduceOp = _DummyReduceOp
        if not hasattr(dist, "ProcessGroup"):
            dist.ProcessGroup = _DummyProcessGroup
        if not hasattr(dist, "is_available"):
            dist.is_available = lambda: False
        if not hasattr(dist, "is_initialized"):
            dist.is_initialized = lambda: False
        if not hasattr(dist, "get_world_size"):
            dist.get_world_size = lambda *args, **kwargs: 1
        if not hasattr(dist, "get_rank"):
            dist.get_rank = lambda *args, **kwargs: 0
        if not hasattr(dist, "all_reduce"):
            dist.all_reduce = lambda *args, **kwargs: None
        if not hasattr(dist, "all_gather"):
            dist.all_gather = lambda *args, **kwargs: None
        if not hasattr(dist, "barrier"):
            dist.barrier = lambda *args, **kwargs: None
        if not hasattr(dist, "broadcast"):
            dist.broadcast = lambda *args, **kwargs: None
    except Exception:
        pass


# what the stations' songs were filed under up to 1.0.3; the ones made then keep those names
OLD_NAMES = {"rain": "rainy_ballad", "bossa": "midnight_bossa", "keys": "cafe_jazz", "trio": "warm_latte", "sax": "after_hours"}


def station_of(file):
    """The station a song belongs to: "warm_latte" for "warm_latte-back-table.m4a"."""
    first = file.split("-")[0]
    return OLD_NAMES.get(first, first)


def load_recipes(recipes_dir: Path) -> dict:
    """One recipe for each station. The file is named after the station on the tuning dial: "Warm Latte" is warm_latte.json."""
    recipes = {}
    for recipe_file in sorted(recipes_dir.glob("*.json")):
        with open(recipe_file, "r", encoding="utf-8") as f:
            recipes[recipe_file.stem] = json.load(f)
    if not recipes:
        print(f"[!] No recipes found in {recipes_dir}", flush=True)
    return recipes


STATIONS = load_recipes(RECIPES_DIR)


def roll_variation(station: str, seed: int | None = None, duration_override: int | None = None) -> dict:
    """Picks one of the recipe's variations and rolls the tempo, length and guidance a little.

    What a variation leaves out is taken from the top of the recipe, so one line there can serve them all.
    """
    rng = random.Random(seed) if seed is not None else random
    recipe = STATIONS[station]
    variation = rng.choice(recipe.get("variations") or [{}])

    def told(*names, default=None):
        return next((place[n] for place in (variation, recipe) for n in names if place.get(n)), default)

    ranges = DEFAULT_VARIATION_RANGES
    return {
        "name": told("name", default="recipe"),
        "prompt": told("caption", "prompt", default=f"{station.replace('_', ' ')}, warm vintage cafe lofi jazz, instrumental"),
        "bpm": max(40, round(float(told("bpm", "avg_bpm", default=85)) + rng.uniform(*ranges["bpm_jitter"]))),
        "keyscale": told("key_scale", "keyscale", "scale", default="C major"),
        "duration_sec": duration_override if duration_override is not None else rng.randint(*ranges["duration_sec"]),
        "guidance_scale": round(rng.uniform(*ranges["guidance_scale"]), 2),
        "lm_temperature": told("lm_temperature", default=ranges["lm_temperature"]),
        "lm_top_p": told("lm_top_p", default=0.9),
    }


def extend(x, rate, least=180):
    """Makes a take [least] seconds or longer by playing its middle again, joined where the music matches best."""
    import numpy as np
    if len(x) >= least * rate:
        return x
    hop, window = rate // 100, 400
    mono = x.mean(1)
    frames = np.stack([mono[i:i + 2048] for i in range(0, len(mono) - 2048, hop)]) * np.hanning(2048)
    spec = np.log1p(np.abs(np.fft.rfft(frames, axis=1))[:, 2:400])
    spec /= np.linalg.norm(spec, axis=1, keepdims=True) + 1e-9
    end = len(mono) // rate * 100
    _, a, b = max((float((spec[a:a + window] * spec[b:b + window]).sum()), a, b)
                  for a in range(1000, 2200, 2) for b in range(end - 1400, end - 600 - window, 2))
    a, b = a * hop, b * hop
    t = np.linspace(0, np.pi / 2, rate)[:, None]
    y = x
    while len(y) < least * rate:
        at = len(y) - len(x) + b
        y = np.concatenate([y[:at], y[at:at + rate] * np.cos(t) + x[a:a + rate] * np.sin(t), x[a + rate:]])
    return y.astype(np.float32)


class Composer:
    """Loads the 3-model hybrid once (acestep-v15-sft + acestep-5Hz-lm-1.7B), then makes one record at a time."""

    def __init__(self, source, work, config_path="acestep-v15-sft"):
        work = os.path.abspath(work)
        os.environ["ACESTEP_PROJECT_ROOT"] = work
        os.environ["ACESTEP_CHECKPOINTS_DIR"] = os.path.join(work, "checkpoints")
        os.environ["HF_HUB_OFFLINE"] = "1"
        os.environ.setdefault("ACESTEP_GENERATION_TIMEOUT", "7200")
        os.environ.setdefault("ACESTEP_ROCM_DTYPE", "bfloat16")
        os.environ.setdefault("ACESTEP_SKIP_VRAM_PREFLIGHT", "1")
        sys.path.insert(0, os.path.abspath(source))

        _apply_windows_rocm_shim()

        import torch
        from acestep.handler import AceStepHandler
        from acestep.llm_inference import LLMHandler

        torch.set_num_threads(max(1, (os.cpu_count() or 4) // 2))
        self.dit = AceStepHandler()
        self.dit._ensure_models_present = lambda **_: None
        device = "cuda" if torch.cuda.is_available() else "cpu"
        print(
            f"composing on the {'graphics chip' if device == 'cuda' else 'processor'} "
            f"({config_path} + acestep-5Hz-lm-1.7B, dtype={os.environ.get('ACESTEP_ROCM_DTYPE')})",
            flush=True,
        )
        status, ok = self.dit.initialize_service(project_root=work, config_path=config_path, device=device)
        if not ok:
            raise RuntimeError(status)
        self.llm = LLMHandler()
        status, ok = self.llm.initialize(
            checkpoint_dir=os.path.join(work, "checkpoints"),
            lm_model_path="acestep-5Hz-lm-1.7B",
            backend="pt",
            device=device,
        )
        if not ok:
            raise RuntimeError(status)

    def make(self, station, seed, final, seconds=None, steps=40):
        """Writes one record of [station] to [final] as 48 kHz stereo .m4a (AAC 112k)."""
        import soundfile
        from acestep.inference import GenerationConfig, GenerationParams, generate_music

        variation = roll_variation(station, seed=seed, duration_override=seconds)

        print(
            f"[*] {station} | {variation['name']} | bpm={variation['bpm']} | key={variation['keyscale']} | "
            f"dur={variation['duration_sec']}s | guidance={variation['guidance_scale']} | "
            f"lm_temp={variation['lm_temperature']} | lm_top_p={variation['lm_top_p']}",
            flush=True,
        )

        params = GenerationParams(
            task_type="text2music",
            caption=variation["prompt"],
            lyrics="[Instrumental]",
            instrumental=True,
            bpm=variation["bpm"],
            duration=variation["duration_sec"],
            keyscale=variation["keyscale"],
            timesignature="4",
            inference_steps=steps,
            guidance_scale=variation["guidance_scale"],
            lm_temperature=variation["lm_temperature"],
            lm_top_p=variation["lm_top_p"],
            shift=3.0,
            thinking=True,
            use_cot_metas=False,
            use_cot_caption=False,
            use_cot_language=False,
            seed=seed,
        )
        config = GenerationConfig(batch_size=1, use_random_seed=False, seeds=[seed])
        result = generate_music(self.dit, self.llm, params, config, save_dir=None)
        if not result.success:
            raise RuntimeError(result.error)

        audio = result.audios[0]
        wav = final + ".wav"
        music = extend(audio["tensor"].detach().cpu().float().numpy().T, audio["sample_rate"])
        actual_seconds = len(music) / audio["sample_rate"]
        soundfile.write(wav, music, audio["sample_rate"], subtype="FLOAT")

        room = "aecho=0.85:0.9:19|31|47:0.16|0.11|0.07"
        fades = f"afade=t=in:d=1.5,afade=t=out:st={actual_seconds - 5:.2f}:d=5"
        if station == "midnight_bossa":
            info = subprocess.run(["ffmpeg", "-hide_banner", "-i", wav, "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr
            mean = float(re.search(r"mean_volume: (\S+)", info).group(1))
            filters = f"highpass=f=30,equalizer=f=65:t=q:w=1.1:g=3,equalizer=f=450:t=q:w=0.8:g=2,lowpass=f=10000,volume={-20 - mean:.1f}dB,alimiter=limit=0.89:attack=15:release=200:level=false,{room},{fades}"
        elif station == "after_hours":
            filters = ("highpass=f=35,equalizer=f=2800:t=q:w=1.0:g=-9,equalizer=f=1400:t=q:w=1.2:g=-4,treble=g=-5:f=4500,lowpass=f=7500,"
                       "acompressor=threshold=-24dB:ratio=2.5:attack=8:release=450,"
                       f"{room},loudnorm=I=-21:TP=-4:LRA=8,{fades}")
        elif station == "cafe_jazz":
            filters = f"highpass=f=30,lowpass=f=6500,{room},loudnorm=I=-19:TP=-3:LRA=9,{fades}"
        else:
            filters = f"highpass=f=35,treble=g=-2:f=5000,{room},loudnorm=I=-18:TP=-2:LRA=9,{fades}"

        subprocess.run(
            ["ffmpeg", "-v", "error", "-y", "-i", wav, "-af", filters, "-ar", "48000", "-ac", "2", "-c:a", "aac", "-b:a", "112k",
             "-f", "mp4", final + ".part"],
            check=True,
        )
        os.replace(final + ".part", final)
        os.remove(wav)


def main():
    if not STATIONS:
        sys.exit(1)
    ap = argparse.ArgumentParser()
    ap.add_argument("source")
    ap.add_argument("work")
    ap.add_argument("--only", action="append", choices=list(STATIONS))
    ap.add_argument("--out", help="where the records go (default: <work folder>/out)")
    ap.add_argument("--steps", type=int, default=40, help="Inference steps (default: 40)")
    ap.add_argument("--duration", type=int, default=None, help="Override track duration in seconds")
    args = ap.parse_args()

    out = os.path.abspath(args.out or os.path.join(args.work, "out"))
    os.makedirs(out, exist_ok=True)
    composer = Composer(args.source, args.work)
    jobs = [(station, title, 1000 * (n + 1) + i) for n, (station, recipe) in enumerate(STATIONS.items())
            for i, title in enumerate(recipe.get("titles") or [f"take {i}" for i in range(1, 6)]) if not args.only or station in args.only]
    for station, title, seed in sorted(jobs, key=lambda j: j[2] % 1000):
        final = os.path.join(out, f"{station}-{title.replace(' ', '-')}.m4a")
        if not os.path.exists(final):
            composer.make(station, seed, final, seconds=args.duration, steps=args.steps)
            print(final, flush=True)
    print("done")


if __name__ == "__main__":
    main()
