"""Fetches the music models at the end of the Windows install (or again from the Start menu).

About 6 GB from huggingface.co: ACE-Step 1.5 turbo (MIT), its text encoder (Apache-2.0) and the
band's midi model (Apache-2.0). What is already there is not fetched again.
"""
import os
import runpy
import sys

from huggingface_hub import snapshot_download

data = os.path.join(os.environ["LOCALAPPDATA"], "CinderCreamTime")
try:
    print("Fetching the band's model...", flush=True)
    sys.argv = ["fetch_models", os.path.join(data, "model")]
    runpy.run_path(os.path.join(os.path.dirname(os.path.abspath(__file__)), "fetch_models.py"), run_name="__main__")
    print("Fetching the composing model (about 6 GB)...", flush=True)
    snapshot_download(
        "ACE-Step/Ace-Step1.5", local_dir=os.path.join(data, "checkpoints"),
        allow_patterns=["acestep-v15-turbo/*", "vae/*", "Qwen3-Embedding-0.6B/*"],
    )
    print("All there. You can close this window.")
except Exception as e:
    print(f"\nThe download did not finish: {e}\nRun \"Get the music models\" from the Start menu to carry on.")
input("Press Enter to close.")
