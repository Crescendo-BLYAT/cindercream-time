"""Fetches the music models the first time the Windows app opens. The app shows the progress.

    python download_models.py <the app's data folder>

About 11 GB from huggingface.co: ACE-Step 1.5 SFT and its 1.7B planner (MIT) and the text encoder (Apache-2.0). Prints "PROGRESS <bytes so far> <bytes in all>" as it goes. What is already there is not fetched
again, and a download that was stopped carries on.
"""
import fnmatch
import os
import sys
import threading
import time

# plain downloads grow where they can be measured
os.environ["HF_HUB_DISABLE_XET"] = "1"
os.environ["HF_HUB_DISABLE_PROGRESS_BARS"] = "1"
from huggingface_hub import HfApi, snapshot_download

REPO = "ACE-Step/Ace-Step1.5"
WANTED = ["acestep-5Hz-lm-1.7B/*", "vae/*", "Qwen3-Embedding-0.6B/*"]
SFT = "ACE-Step/acestep-v15-sft"  # its own repository; goes into checkpoints/acestep-v15-sft
FOLDERS = ("acestep-v15-sft", "acestep-5Hz-lm-1.7B", "vae", "Qwen3-Embedding-0.6B")  # an older copy may hold others

data = os.path.abspath(sys.argv[1])
checkpoints = os.path.join(data, "checkpoints")


def patiently(do):
    """A dropped connection is common enough on the way down; try again before giving up."""
    for wait in (2, 5, 10, 20):
        try:
            return do()
        except Exception as e:
            print("trying again:", e, flush=True)
            time.sleep(wait)
    return do()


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


files = patiently(lambda: HfApi().model_info(REPO, files_metadata=True)).siblings
composer = sum(f.size for f in files if any(fnmatch.fnmatch(f.rfilename, p) for p in WANTED))
composer += sum(f.size for f in patiently(lambda: HfApi().model_info(SFT, files_metadata=True)).siblings)
total = composer
done = threading.Event()


def report():
    print(f"PROGRESS {min(sum(on_disk(os.path.join(checkpoints, n)) for n in FOLDERS), total)} {total}", flush=True)


def watch():
    while not done.wait(0.5):
        report()


threading.Thread(target=watch, daemon=True).start()
patiently(lambda: snapshot_download(REPO, local_dir=checkpoints, allow_patterns=WANTED))
patiently(lambda: snapshot_download(SFT, local_dir=os.path.join(checkpoints, "acestep-v15-sft")))
done.set()
report()
