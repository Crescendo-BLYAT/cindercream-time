"""Gets this folder ready to compose. "Start companion.cmd" runs it every time; what is already here is not fetched again.

    py -3.12 music-gen/prepare.py

    venv/         the Python packages, with the PyTorch build for this computer's graphics card (up to about 5 GB)
    checkpoints/  the music models from huggingface.co (about 11 GB)

src/ is ACE-Step 1.5 (MIT), https://github.com/ace-step/ACE-Step-1.5 at 2e59c9d, without its web page, server,
newer training tools and tests.
"""
import os
import shutil
import subprocess
import sys
import venv

here = os.path.dirname(os.path.abspath(__file__))
packages = os.path.join(here, "venv")
python = os.path.join(packages, "Scripts", "python.exe")
wanted = os.path.join(here, "requirements.txt")
ready = os.path.join(packages, "ready.txt")  # written last, so a setup that was stopped is carried on
AMD = "https://stable.repo.amd.com/rocm/whl-next/"
PYTORCH = "https://download.pytorch.org/whl/"
TORCH = "2.15.0"
MODELS = ("acestep-v15-sft/model.safetensors", "acestep-5Hz-lm-1.7B/model.safetensors",
          "vae/diffusion_pytorch_model.safetensors", "Qwen3-Embedding-0.6B/model.safetensors")


def pip(*what):
    subprocess.run([python, "-m", "pip", "install", "--disable-pip-version-check", *what], check=True)


def works():
    """Whether PyTorch can really use the graphics card."""
    test = "import torch; x = torch.ones(8, device='cuda'); assert float((x + x).sum()) == 16"
    return subprocess.run([python, "-c", test], stderr=subprocess.DEVNULL).returncode == 0


def torch_for_this_computer():
    if shutil.which("nvidia-smi"):
        print("NVIDIA graphics found", flush=True)
        pip(f"torch=={TORCH}", "--index-url", PYTORCH + "cu132")
        pip("torchaudio==2.11.0", "--no-deps")
        if works():
            return
    else:
        # AMD's own little tool names the chip, and its PyTorch comes in one build for each
        pip("rocm-bootstrap==0.3.0", "--index-url", AMD)
        found = subprocess.run([os.path.join(packages, "Scripts", "rocm-bootstrap-detect.exe")], capture_output=True, text=True).stdout.split()
        chips = [c for c in found if c.startswith("gfx")]
        if chips:
            print(f"AMD graphics found ({chips[0]})", flush=True)
            try:
                pip(f"torch[device-{chips[0]}]=={TORCH}+rocm10.2.0", "torchaudio==2.11.1+rocm10.2.0", "--index-url", AMD)
                if works():
                    return
            except subprocess.CalledProcessError:
                pass  # no build for this chip
    print("Composing on the processor: no graphics card here that PyTorch can use. Songs will take much longer.", flush=True)
    pip(f"torch=={TORCH}+cpu", "--force-reinstall", "--index-url", PYTORCH + "cpu")
    pip("torchaudio==2.11.0", "--no-deps", "--force-reinstall")


def main():
    if sys.version_info[:2] != (3, 12):
        sys.exit("This needs Python 3.12:  winget install Python.Python.3.12")
    if not shutil.which("ffmpeg"):
        sys.exit("This needs FFmpeg:  winget install Gyan.FFmpeg   Then open a new window and start again.")
    with open(wanted, encoding="utf-8") as f:
        now = f"torch {TORCH}\n{f.read()}"
    if not os.path.exists(ready) or open(ready, encoding="utf-8").read() != now:
        print("Setting up the composer. This happens once and downloads up to about 5 GB.", flush=True)
        if not os.path.exists(python):
            venv.create(packages, with_pip=True)
        torch_for_this_computer()
        pip("--no-deps", "-r", wanted)
        with open(ready, "w", encoding="utf-8") as f:
            f.write(now)
    if not all(os.path.exists(os.path.join(here, "checkpoints", m)) for m in MODELS):
        print("Fetching the music models, about 11 GB. If it stops, start it again and it carries on.", flush=True)
        script = os.path.join(os.path.dirname(here), "windows", "installer", "download_models.py")
        shown = -1
        with subprocess.Popen([python, "-u", "-X", "utf8", script, here], stdout=subprocess.PIPE, text=True, encoding="utf-8") as run:
            for line in run.stdout:
                part = line.split()
                if len(part) == 3 and part[0] == "PROGRESS":
                    percent = int(part[1]) * 100 // int(part[2])
                    if percent != shown:
                        shown = percent
                        print(f"\r  {percent}% of {int(part[2]) / 1e9:.1f} GB ", end="", flush=True)
                else:
                    print(line, end="", flush=True)
        print()
        if run.returncode:
            sys.exit("The models did not all arrive. Start it again to carry on.")
    print("The composer is ready.", flush=True)


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError:
        sys.exit("The setup stopped. Check the internet connection and the free space, then start it again.")
