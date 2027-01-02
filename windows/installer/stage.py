"""Gathers everything the Windows installer carries into windows/build/stage.

    gradlew -p windows createDistributable
    py -3.12 music-gen/prepare.py
    python windows/installer/stage.py [<python venv with the composer's packages> <ace-step source> <ffmpeg bin folder>]

Without the three folders it takes the ones in music-gen, and the ffmpeg on the path.
The Python is copied from the installation the venv was made from, so nothing is fetched.
"""
import glob
import os
import shutil
import stat
import sys

repo = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
found = shutil.which("ffmpeg")
folders = sys.argv[1:4] or [os.path.join(repo, "music-gen", "venv"), os.path.join(repo, "music-gen", "src"), found and os.path.dirname(os.path.realpath(found))]
if len(folders) != 3 or not all(folders):
    sys.exit("name all three folders, or none and have ffmpeg on the path")
venv, source, ffmpeg = (os.path.abspath(p) for p in folders)
stage = os.path.join(repo, "windows", "build", "stage")


def unlock(remove, path, _):  # the packaged .exe is read-only, which Windows will not delete
    os.chmod(path, stat.S_IWRITE)
    remove(path)


if os.path.exists(stage):
    shutil.rmtree(stage, onerror=unlock)


def copy(a, b, *leave):
    shutil.copytree(a, b, ignore=shutil.ignore_patterns("__pycache__", "*.pyc", *leave), dirs_exist_ok=True)


def put(a, b):
    os.makedirs(os.path.dirname(b), exist_ok=True)
    shutil.copy2(a, b)


copy(os.path.join(repo, "windows", "build", "compose", "binaries", "main", "app", "CinderCreamTime"), stage)
base = next(line.split("=", 1)[1].strip() for line in open(os.path.join(venv, "pyvenv.cfg")) if line.startswith("home"))
python = os.path.join(stage, "python")
for name in os.listdir(base):
    path = os.path.join(base, name)
    if os.path.isfile(path):
        put(path, os.path.join(python, name))
copy(os.path.join(base, "DLLs"), os.path.join(python, "DLLs"))
copy(os.path.join(base, "Lib"), os.path.join(python, "Lib"), "site-packages", "test", "idlelib", "tkinter")
# headers and import libraries are only for building against torch
copy(os.path.join(venv, "Lib", "site-packages"), os.path.join(python, "Lib", "site-packages"), "*.lib", "include", "pip", "pip-*")
copy(source, os.path.join(stage, "ace-step"), ".git", ".github", "checkpoints", "tests", "docs", "assets")
for path in glob.glob(os.path.join(ffmpeg, "*.dll")) + [os.path.join(ffmpeg, "ffmpeg.exe")]:
    put(path, os.path.join(stage, "ffmpeg", os.path.basename(path)))
for name in ("companion.py", "make_music.py"):
    put(os.path.join(repo, "pc", name), os.path.join(stage, "pc", name))
for path in glob.glob(os.path.join(repo, "pc", "recipes", "*.json")):
    put(path, os.path.join(stage, "pc", "recipes", os.path.basename(path)))
put(os.path.join(repo, "windows", "installer", "download_models.py"), os.path.join(stage, "setup", "download_models.py"))
assets = os.path.join(repo, "app", "src", "main", "assets")
records = glob.glob(os.path.join(assets, "records", "*.m4a"))
for path in records:
    put(path, os.path.join(stage, "records", os.path.basename(path)))
copy(os.path.join(assets, "licenses"), os.path.join(stage, "licenses"))
put(os.path.join(repo, "LICENSE"), os.path.join(stage, "licenses", "GPL-3.0.txt"))
size = sum(os.path.getsize(os.path.join(d, f)) for d, _, files in os.walk(stage) for f in files)
print(f"staged {size / 2**30:.1f} GB with {len(records)} records")
