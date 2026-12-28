"""Fetches the music models the first time the Windows app opens. The app shows the progress.

    python download_models.py <the app's data folder>

About 7 GB: ACE-Step 1.5 turbo (MIT), its text encoder (Apache-2.0) from huggingface.co, and the band's midi model
(Apache-2.0). Prints "PROGRESS <bytes so far> <bytes in all>" as it goes. What is already there is not fetched
again, and a download that was stopped carries on.
"""
import fnmatch
import os
import runpy
import sys
import threading
import time
import urllib.request

# plain downloads grow where they can be measured
os.environ["HF_HUB_DISABLE_XET"] = "1"
os.environ["HF_HUB_DISABLE_PROGRESS_BARS"] = "1"
from huggingface_hub import HfApi, snapshot_download

REPO = "ACE-Step/Ace-Step1.5"
WANTED = ["acestep-v15-turbo/*", "vae/*", "Qwen3-Embedding-0.6B/*"]
MIDI = "https://huggingface.co/skytnt/midi-model-tv2o-medium/resolve/main/onnx/"

data = os.path.abspath(sys.argv[1])
model, checkpoints = os.path.join(data, "model"), os.path.join(data, "checkpoints")
midi_now = [0]


def size(url):
    with urllib.request.urlopen(urllib.request.Request(url, method="HEAD")) as answer:
        return int(answer.headers["Content-Length"])


def on_disk(folder):
    total = 0
    for place, _, files in os.walk(folder):
        for name in files:
            if name.endswith((".lock", ".metadata", ".gitignore")) or name == "CACHEDIR.TAG":
                continue
            try:
                total += os.path.getsize(os.path.join(place, name))
            except OSError:
                pass  # renamed while we looked
    return total


files = HfApi().model_info(REPO, files_metadata=True).siblings
composer = sum(f.size for f in files if any(fnmatch.fnmatch(f.rfilename, p) for p in WANTED))
# what the band's model weighs on the way down (it is made smaller once here)
midi = {n: size(MIDI + n) for n, out in (("model_base.onnx", "midi_base.onnx"), ("model_token.onnx", "midi_token.onnx"))
        if not os.path.exists(os.path.join(model, out))}
total = composer + sum(midi.values())
done = threading.Event()


def report():
    print(f"PROGRESS {min(midi_now[0] + on_disk(checkpoints), total)} {total}", flush=True)


def watch():
    while not done.wait(0.5):
        report()


fetch = urllib.request.urlretrieve


def counted(url, target):
    before = midi_now[0]

    def hook(blocks, block, _):
        midi_now[0] = before + min(blocks * block, midi.get(url.rsplit("/", 1)[1], 0))

    return fetch(url, target, hook)


threading.Thread(target=watch, daemon=True).start()
urllib.request.urlretrieve = counted
sys.argv = ["fetch_models", model]
runpy.run_path(os.path.join(os.path.dirname(os.path.abspath(__file__)), "fetch_models.py"), run_name="__main__")
for attempt in range(3):
    try:
        snapshot_download(REPO, local_dir=checkpoints, allow_patterns=WANTED)
        break
    except Exception:
        if attempt == 2:
            raise
        time.sleep(5)
done.set()
report()
