#!/bin/sh
# Renders both layouts and packs them into the apps. BLENDER and PY (with Pillow) may be overridden.
cd "$(dirname "$0")" || exit 1
B="${BLENDER:-../../../tools/blender/blender.exe}"; PY="${PY:-../../../music-gen/venv-rocm/Scripts/python.exe}"
"$PY" -B dial.py &&
"$B" -b --factory-startup --python-exit-code 1 --python scene.py -- 100 72 out/desk > out/desk.log 2>&1 &&
PHONE=1 "$B" -b --factory-startup --python-exit-code 1 --python scene.py -- 100 72 out/phone > out/phone.log 2>&1 &&
"$PY" -B pack.py
