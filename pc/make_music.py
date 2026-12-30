"""Composes the radio's records on a computer with ACE-Step 1.5 purely from ./recipes/*.json
(no cover mode, no reference audio files required).

Reads both the nested "variations" schema (caption, bpm, key_scale, lm_temperature) and
flat top-level recipe JSONs, while completely ignoring any local source_file paths.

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


def load_recipes(recipes_dir: Path) -> tuple[dict, dict, dict]:
    """Load station metadata exclusively from recipes/*.json (supports nested 'variations' schema)."""
    stations = {}
    scales = {}
    raw_recipes = {}
    if not recipes_dir.exists():
        print(f"[!] Recipes folder not found: {recipes_dir}", flush=True)
        return stations, scales, raw_recipes

    for recipe_file in sorted(recipes_dir.glob("*.json")):
        with open(recipe_file, "r", encoding="utf-8") as f:
            data = json.load(f)

        name = data.get("station", recipe_file.stem)
        clean_name = name.replace("_", " ")
        variations = data.get("variations") if isinstance(data.get("variations"), list) else []

        if variations:
            first_v = variations[0]
            prompt = first_v.get("caption") or first_v.get("prompt") or f"{clean_name}, warm vintage cafe lofi jazz, instrumental"
            bpm = int(round(float(first_v.get("bpm") or data.get("avg_bpm") or data.get("bpm") or 85)))
            keyscale = first_v.get("key_scale") or first_v.get("keyscale") or data.get("keyscale") or "C major"
            titles = [v.get("name") or f"take {i}" for i, v in enumerate(variations, 1)]
        else:
            prompt = data.get("prompt") or data.get("caption") or f"{clean_name}, warm vintage cafe lofi jazz, instrumental"
            bpm = int(round(float(data.get("avg_bpm") or data.get("bpm") or 85)))
            keyscale = data.get("key_scale") or data.get("keyscale") or data.get("scale") or "C major"
            titles = data.get("titles") if isinstance(data.get("titles"), list) and data.get("titles") else [f"take {i}" for i in range(1, 6)]

        stations[name] = (prompt, bpm, titles)
        scales[name] = keyscale
        raw_recipes[name] = data

    return stations, scales, raw_recipes


STATIONS, SCALES, RECIPES = load_recipes(RECIPES_DIR)


def roll_variation(station_name: str, recipe: dict, seed: int | None = None, duration_override: int | None = None, title: str | None = None) -> dict:
    """Pick a variation from recipe['variations'] (if present; the one named [title] if given) and roll subtle BPM/guidance jitter.
    Completely ignores any local source_file paths.
    """
    rng = random.Random(seed) if seed is not None else random
    variations = recipe.get("variations") if isinstance(recipe.get("variations"), list) else []
    clean_name = station_name.replace("_", " ")
    default_prompt = f"{clean_name}, warm vintage cafe lofi jazz, instrumental"

    if variations:
        chosen = next((v for v in variations if title and v.get("name") == title), None) or rng.choice(variations)
        prompt = chosen.get("caption") or chosen.get("prompt") or recipe.get("prompt") or default_prompt
        base_bpm = chosen.get("bpm") or recipe.get("avg_bpm") or recipe.get("bpm") or 85.0
        keyscale = chosen.get("key_scale") or chosen.get("keyscale") or recipe.get("keyscale") or "C major"
        lm_temp = float(chosen.get("lm_temperature") or DEFAULT_VARIATION_RANGES["lm_temperature"])
        default_dur = chosen.get("default_duration_sec")
    else:
        prompt = recipe.get("prompt") or recipe.get("caption") or default_prompt
        base_bpm = recipe.get("avg_bpm") or recipe.get("bpm") or 85.0
        keyscale = recipe.get("key_scale") or recipe.get("keyscale") or recipe.get("scale") or "C major"
        lm_temp = float(recipe.get("lm_temperature") or DEFAULT_VARIATION_RANGES["lm_temperature"])
        default_dur = recipe.get("default_duration_sec")

    jitter = rng.uniform(*DEFAULT_VARIATION_RANGES["bpm_jitter"])
    if duration_override is not None:
        duration_sec = duration_override
    elif default_dur:
        duration_sec = min(300, max(60, int(default_dur)))  # a song is 3 to 5 minutes; extend() sees to the short ones
    else:
        duration_sec = rng.randint(*DEFAULT_VARIATION_RANGES["duration_sec"])

    return {
        "bpm": max(40, int(round(float(base_bpm) + jitter))),
        "duration_sec": duration_sec,
        "keyscale": keyscale,
        "guidance_scale": round(rng.uniform(*DEFAULT_VARIATION_RANGES["guidance_scale"]), 2),
        "lm_temperature": lm_temp,
        "prompt": prompt,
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

    def make(self, station, seed, final, seconds=None, steps=40, title=None):
        """Writes one record of [station] to [final] as 48 kHz stereo .m4a (AAC 112k)."""
        import soundfile
        from acestep.inference import GenerationConfig, GenerationParams, generate_music

        recipe = RECIPES[station]
        variation = roll_variation(station, recipe, seed=seed, duration_override=seconds, title=title)

        print(
            f"[*] {station} | mode=text2music | bpm={variation['bpm']} | key={variation['keyscale']} | "
            f"dur={variation['duration_sec']}s | guidance={variation['guidance_scale']} | "
            f"lm_temp={variation['lm_temperature']}",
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
        st = station.lower()
        if "bossa" in st:
            info = subprocess.run(["ffmpeg", "-hide_banner", "-i", wav, "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr
            mean = float(re.search(r"mean_volume: (\S+)", info).group(1))
            filters = f"highpass=f=30,equalizer=f=65:t=q:w=1.1:g=3,equalizer=f=450:t=q:w=0.8:g=2,lowpass=f=10000,volume={-20 - mean:.1f}dB,alimiter=limit=0.89:attack=15:release=200:level=false,{room},{fades}"
        elif "sax" in st:
            filters = ("highpass=f=35,equalizer=f=2800:t=q:w=1.0:g=-9,equalizer=f=1400:t=q:w=1.2:g=-4,treble=g=-5:f=4500,lowpass=f=7500,"
                       "acompressor=threshold=-24dB:ratio=2.5:attack=8:release=450,"
                       f"{room},loudnorm=I=-21:TP=-4:LRA=8,{fades}")
        elif "keys" in st:
            filters = f"highpass=f=30,lowpass=f=6500,{room},loudnorm=I=-19:TP=-3:LRA=9,{fades}"
        elif "after" in st:
            # dark vintage felt-piano warmth with rolled-off treble
            filters = f"highpass=f=30,equalizer=f=180:t=q:w=0.9:g=2,treble=g=-4:f=4000,lowpass=f=6000,{room},loudnorm=I=-20:TP=-3:LRA=9,{fades}"
        elif "cafe" in st or "trio" in st:
            # warm vintage cafe jazz mid-range, soft brushed top
            filters = f"highpass=f=35,equalizer=f=320:t=q:w=0.9:g=1.5,treble=g=-2.5:f=5000,lowpass=f=8500,{room},loudnorm=I=-18.5:TP=-2.5:LRA=9,{fades}"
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
        print(f"[!] No recipe JSON files found in {RECIPES_DIR}. Add *.json recipes and try again.", flush=True)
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
    jobs = [(station, title, 1000 * (n + 1) + i) for n, (station, (_, _, titles)) in enumerate(STATIONS.items())
            for i, title in enumerate(titles) if not args.only or station in args.only]
    prev_station = None
    for station, title, seed in jobs:
        final = os.path.join(out, f"{station}-{title.replace(' ', '-')}.m4a")
        if not os.path.exists(final):
            if prev_station is not None and station != prev_station:
                try:
                    import gc, torch
                    gc.collect()
                    if torch.cuda.is_available():
                        torch.cuda.empty_cache()
                except Exception:
                    pass
            prev_station = station
            composer.make(station, seed, final, seconds=args.duration, steps=args.steps, title=title)
            print(final, flush=True)
    print("done")


if __name__ == "__main__":
    main()
