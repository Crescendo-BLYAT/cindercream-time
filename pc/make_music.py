"""Composes the radio's records on a computer with ACE-Step 1.5: the language model plans how the band plays, then the SFT model plays it slowly.

The work folder holds checkpoints/ (acestep-v15-sft, acestep-5Hz-lm-1.7B, vae, Qwen3-Embedding-0.6B). Needs ffmpeg.

    python make_music.py <ace-step source> <work folder> [--only station]

writes the set of records that is packed into the app to <work folder>/out as 48 kHz stereo .m4a
named <station>-<title>.m4a. Records already there are skipped, so it can be stopped and started again.
companion.py uses the same composer to make fresh ones for a paired phone.
"""
import argparse
import os
import re
import subprocess
import sys

LOFI = ("lofi jazz, instrumental, cozy late night cafe, warm analog tape, vinyl, mellow, soft, intimate, long sustained notes that ring into one another, lush room reverb on every instrument, no vocals, seasoned professional musicians, expressive swing, nothing bright or shrill, "
        "melody written like a classic jazz standard: one clear singable theme, thirty-two bar AABA form, phrases that answer each other and resolve, consonant harmony, no strange or wandering notes")
# the bossa goes without the tape-and-vinyl words, which made its piano sound like a keyboard
ACOUSTIC = ("instrumental, cozy late night cafe, warm natural acoustic recording, small room, no vocals, seasoned professional musicians, expressive swing, "
            "melody written like a classic standard: one clear singable theme, phrases that answer each other and resolve, consonant harmony, no strange or wandering notes")
STATIONS = {
    "rain": ("slow jazz ballad, rainy night, a clear steady swinging pulse, brushed drums keeping a lazy backbeat on two and four, deep soft kick, warm upright bass walking on every beat, soft felt piano comping in time, muted trumpet singing over the groove", 72,
             ["window seat", "last tram", "wet cobblestones", "blue umbrella", "closing hour"]),
    "bossa": ("classic 1960s Brazilian bossa nova at a smooth medium 120 bpm groove, warm dark mellow tone, a real acoustic concert grand piano playing the main melody, played by hand with felt hammers on strings, natural wooden resonance and pedal, microphone recording of a live band, completely acoustic, no electric piano, no synthesizer, the guitar accompanying quietly, the signature bossa nova drum pattern driving clearly, fast syncopated cross-stick rim clicks on the snare, "
              "quick steady shaker sixteenths, deep round heartbeat kick drum with a full warm thump, syncopated nylon guitar, warm upright bass, one simple memorable singable melody, consonant warm harmony, no wandering notes", 120,
             ["midnight pour", "veranda lamp", "slow ferry", "cinnamon steps", "moon on the saucer", "linen table", "harbour lights", "last espresso"]),
    "keys": ("relaxed cafe jazz combo played live on a small stage, the instruments trading one singable theme, round walking upright bass, soft brushed drums, smooth medium swing at 132 bpm, warm dark mellow tone, natural small room sound", 132,
             ["amber valve", "second cup", "paper notes", "velvet chair", "ember glow"]),
    "trio": ("swinging coffee shop jazz piano trio, warm grand piano playing a simple stepwise diatonic melody that keeps returning, one home key from start to finish, plain warm major harmony, walking double bass, soft brushed drums, gentle ride cymbal, relaxed unhurried medium swing", 96,
             ["back table", "cellar stairs", "smoke ring", "after the rain", "one more tune", "corner booth", "slow pour", "house lights"]),
    "sax": ("very gentle late night ballad, soft mellow tenor saxophone played quietly in its low register, long sustained legato notes that ring and overlap, "
            "velvety dark tone, slow swells, felt piano with the sustain pedal held, warm upright bass, barely brushed drums, roomy soft reverb, nothing bright or shrill", 58,
            ["blue hour", "last call", "empty chairs", "lamp post", "cold saucer", "night shift", "slow smoke", "after closing"]),
}


# a home key for each station, as a printed score would have, so the tunes stay where the ear expects them
SCALES = {"rain": "F major", "bossa": "A minor", "keys": "C major", "trio": "Bb major", "sax": "Bb major"}


def extend(x, rate, least=180):
    """Makes a take [least] seconds or longer by playing its middle again, joined where the music matches best."""
    import numpy as np
    if len(x) >= least * rate:
        return x
    hop, window = rate // 100, 400  # 10 ms steps; four seconds are compared
    mono = x.mean(1)
    frames = np.stack([mono[i:i + 2048] for i in range(0, len(mono) - 2048, hop)]) * np.hanning(2048)
    spec = np.log1p(np.abs(np.fft.rfft(frames, axis=1))[:, 2:400])
    spec /= np.linalg.norm(spec, axis=1, keepdims=True) + 1e-9
    end = len(mono) // rate * 100
    # leave from near the end, come back in near the start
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
    """Loads the model once, then makes one record at a time."""

    def __init__(self, source, work):
        work = os.path.abspath(work)
        os.environ["ACESTEP_PROJECT_ROOT"] = work
        os.environ["ACESTEP_CHECKPOINTS_DIR"] = os.path.join(work, "checkpoints")
        os.environ["HF_HUB_OFFLINE"] = "1"  # everything is on disk; nothing may be fetched from here on
        os.environ.setdefault("ACESTEP_GENERATION_TIMEOUT", "7200")  # a full-length record on a small chip passes the ten-minute default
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
        self.dit._ensure_models_present = lambda **_: None  # the app fetches the models itself; nothing is fetched here
        # the graphics chip where this PyTorch can use one (NVIDIA CUDA, or AMD ROCm which answers to the same name)
        device = "cuda" if torch.cuda.is_available() else "cpu"
        print(f"composing on the {'graphics chip' if device == 'cuda' else 'processor'}", flush=True)
        status, ok = self.dit.initialize_service(project_root=work, config_path="acestep-v15-sft", device=device)
        if not ok:
            raise RuntimeError(status)
        self.llm = LLMHandler()
        status, ok = self.llm.initialize(checkpoint_dir=os.path.join(work, "checkpoints"), lm_model_path="acestep-5Hz-lm-1.7B", backend="pt", device=device)
        if not ok:
            raise RuntimeError(status)

    def make(self, station, seed, final, seconds=90):
        """Writes one record of [station] to [final]."""
        import soundfile
        from acestep.inference import GenerationConfig, GenerationParams, generate_music

        style, bpm, _ = STATIONS[station]
        params = GenerationParams(
            caption=f"{style}, {ACOUSTIC if station == 'bossa' else LOFI}", lyrics="[Instrumental]", instrumental=True, bpm=bpm, duration=seconds, keyscale=SCALES[station], timesignature="4",
            inference_steps=40, guidance_scale=6.0, shift=3.0, thinking=True, use_cot_metas=False, use_cot_caption=False,
            use_cot_language=False, seed=seed,
        )
        result = generate_music(self.dit, self.llm, params, GenerationConfig(batch_size=1, use_random_seed=False, seeds=[seed]), save_dir=None)
        if not result.success:
            raise RuntimeError(result.error)
        audio = result.audios[0]
        wav = final + ".wav"
        music = extend(audio["tensor"].detach().cpu().float().numpy().T, audio["sample_rate"])
        seconds = len(music) / audio["sample_rate"]
        soundfile.write(wav, music, audio["sample_rate"], subtype="FLOAT")
        room = "aecho=0.85:0.9:19|31|47:0.16|0.11|0.07"  # a small cafe room: early, short reflections
        fades = f"afade=t=in:d=1.5,afade=t=out:st={seconds - 5:.2f}:d=5"
        if station == "bossa":
            # weight under the kick drum, then one steady gain for the whole record, so nothing swells and ducks between the notes
            info = subprocess.run(["ffmpeg", "-hide_banner", "-i", wav, "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True).stderr
            mean = float(re.search(r"mean_volume: (\S+)", info).group(1))
            filters = f"highpass=f=30,equalizer=f=65:t=q:w=1.1:g=3,equalizer=f=450:t=q:w=0.8:g=2,lowpass=f=10000,volume={-20 - mean:.1f}dB,alimiter=limit=0.89:attack=15:release=200:level=false,{room},{fades}"
        elif station == "sax":
            # round off the edge: less presence, softer top, a longer tail
            filters = ("highpass=f=35,equalizer=f=2800:t=q:w=1.0:g=-9,equalizer=f=1400:t=q:w=1.2:g=-4,treble=g=-5:f=4500,lowpass=f=7500,"
                       "acompressor=threshold=-24dB:ratio=2.5:attack=8:release=450,"
                       f"{room},loudnorm=I=-21:TP=-4:LRA=8,{fades}")
        elif station == "keys":  # warm and dark, as the record it was matched to
            filters = f"highpass=f=30,lowpass=f=6500,{room},loudnorm=I=-19:TP=-3:LRA=9,{fades}"
        else:
            # even out the loudness, give back some top, ease in and out
            filters = f"highpass=f=35,treble=g=-2:f=5000,{room},loudnorm=I=-18:TP=-2:LRA=9,{fades}"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", wav, "-af", filters, "-ar", "48000", "-ac", "2", "-c:a", "aac", "-b:a", "112k",
                        "-f", "mp4", final + ".part"], check=True)
        os.replace(final + ".part", final)
        os.remove(wav)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("source")
    ap.add_argument("work")
    ap.add_argument("--only", action="append", choices=list(STATIONS))
    ap.add_argument("--out", help="where the records go (default: <work folder>/out)")
    args = ap.parse_args()
    out = os.path.abspath(args.out or os.path.join(args.work, "out"))
    os.makedirs(out, exist_ok=True)
    composer = Composer(args.source, args.work)
    jobs = [(station, title, 1000 * (n + 1) + i) for n, (station, (_, _, titles)) in enumerate(STATIONS.items())
            for i, title in enumerate(titles) if not args.only or station in args.only]
    # one record from each station in turn, so an early stop still leaves both with some
    for station, title, seed in sorted(jobs, key=lambda j: j[2] % 1000):
        final = os.path.join(out, f"{station}-{title.replace(' ', '-')}.m4a")
        if not os.path.exists(final):
            composer.make(station, seed, final)
            print(final, flush=True)
    print("done")


if __name__ == "__main__":
    main()
