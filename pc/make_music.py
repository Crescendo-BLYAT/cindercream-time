"""Composes the radio's records on a computer with ACE-Step 1.5 (DiT only, no language model).

The work folder holds checkpoints/ (acestep-v15-turbo, vae, Qwen3-Embedding-0.6B). Needs ffmpeg.

    python make_music.py <ace-step source> <work folder> [--only station]

writes the set of records that is packed into the app to <work folder>/out as 48 kHz stereo .m4a
named <station>-<title>.m4a. Records already there are skipped, so it can be stopped and started again.
companion.py uses the same composer to make fresh ones for a paired phone.
"""
import argparse
import os
import subprocess
import sys

LOFI = "lofi jazz, instrumental, cozy late night cafe, warm analog tape, vinyl, mellow, soft, intimate, no vocals"
STATIONS = {
    "rain": ("slow jazz ballad, rainy night, brushed drums, soft felt piano, warm upright bass, muted trumpet", 68,
             ["window seat", "last tram", "wet cobblestones", "blue umbrella", "closing hour"]),
    "bossa": ("authentic Brazilian bossa nova, syncopated nylon guitar batida, soft breathy tenor saxophone melody, upright bass, brushed percussion, elegant restaurant evening", 96,
              ["midnight pour", "veranda lamp", "slow ferry", "cinnamon steps", "moon on the saucer", "linen table", "harbour lights", "last espresso"]),
    "keys": ("warm Rhodes electric piano jazz, lofi hip hop beat, lazy swing, round bass, vibraphone accents", 76,
             ["amber valve", "second cup", "paper notes", "velvet chair", "ember glow"]),
    "trio": ("swinging coffee shop jazz piano trio, warm grand piano melody, walking double bass, brushed drums and ride cymbal, relaxed medium swing", 96,
             ["back table", "cellar stairs", "smoke ring", "after the rain", "one more tune", "corner booth", "slow pour", "house lights"]),
}


class Composer:
    """Loads the model once, then makes one record at a time."""

    def __init__(self, source, work):
        work = os.path.abspath(work)
        os.environ["ACESTEP_PROJECT_ROOT"] = work
        os.environ["ACESTEP_CHECKPOINTS_DIR"] = os.path.join(work, "checkpoints")
        os.environ["HF_HUB_OFFLINE"] = "1"  # everything is on disk; nothing may be fetched from here on
        sys.path.insert(0, os.path.abspath(source))
        # On AMD's ROCm the composer would default to full precision, which fills the shared memory and crawls:
        # half precision made a 150 s record in about a minute on a Radeon 880M, against five on its processor.
        os.environ.setdefault("ACESTEP_ROCM_DTYPE", "bfloat16")
        # its guess at free graphics memory is far too low for a chip that shares the computer's
        os.environ.setdefault("ACESTEP_SKIP_VRAM_PREFLIGHT", "1")
        import torch
        from acestep.handler import AceStepHandler
        from acestep.llm_inference import LLMHandler

        torch.set_num_threads(max(1, (os.cpu_count() or 4) // 2))
        self.dit = AceStepHandler()
        self.dit._ensure_models_present = lambda **_: None  # it would fetch the 3.7 GB language model, which is not used
        # the graphics chip where this PyTorch can use one (NVIDIA CUDA, or AMD ROCm which answers to the same name)
        device = "cuda" if torch.cuda.is_available() else "cpu"
        print(f"composing on the {'graphics chip' if device == 'cuda' else 'processor'}", flush=True)
        status, ok = self.dit.initialize_service(project_root=work, config_path="acestep-v15-turbo", device=device)
        if not ok:
            raise RuntimeError(status)
        self.llm = LLMHandler()  # never initialised

    def make(self, station, seed, final, seconds=150):
        """Writes one record of [station] to [final]."""
        import soundfile
        from acestep.inference import GenerationConfig, GenerationParams, generate_music

        style, bpm, _ = STATIONS[station]
        params = GenerationParams(
            caption=f"{style}, {LOFI}", lyrics="[Instrumental]", instrumental=True, bpm=bpm, duration=seconds,
            inference_steps=8, shift=3.0, thinking=False, use_cot_metas=False, use_cot_caption=False,
            use_cot_language=False, seed=seed,
        )
        result = generate_music(self.dit, self.llm, params, GenerationConfig(batch_size=1, use_random_seed=False, seeds=[seed]), save_dir=None)
        if not result.success:
            raise RuntimeError(result.error)
        audio = result.audios[0]
        wav = final + ".wav"
        soundfile.write(wav, audio["tensor"].detach().cpu().float().numpy().T, audio["sample_rate"], subtype="FLOAT")
        # even out the loudness, give back some top, ease in and out
        filters = f"highpass=f=35,treble=g=6:f=4500,loudnorm=I=-18:TP=-2:LRA=9,afade=t=in:d=1.5,afade=t=out:st={seconds - 5}:d=5"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", wav, "-af", filters, "-ar", "48000", "-ac", "2", "-c:a", "aac", "-b:a", "112k",
                        "-f", "mp4", final + ".part"], check=True)
        os.replace(final + ".part", final)
        os.remove(wav)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("source")
    ap.add_argument("work")
    ap.add_argument("--only", action="append", choices=list(STATIONS))
    args = ap.parse_args()
    out = os.path.join(os.path.abspath(args.work), "out")
    os.makedirs(out, exist_ok=True)
    composer = Composer(args.source, args.work)
    jobs = [(station, title, 1000 * (n + 1) + i) for n, (station, (_, _, titles)) in enumerate(STATIONS.items())
            for i, title in enumerate(titles) if station in (args.only or ["bossa", "trio"])]
    # one record from each station in turn, so an early stop still leaves both with some
    for station, title, seed in sorted(jobs, key=lambda j: j[2] % 1000):
        final = os.path.join(out, f"{station}-{title.replace(' ', '-')}.m4a")
        if not os.path.exists(final):
            composer.make(station, seed, final)
            print(final, flush=True)
    print("done")


if __name__ == "__main__":
    main()
