"""Fetches the radio's AI model and instrument sounds into app/src/main/assets/model.

    pip install onnx onnxruntime
    python tools/fetch_models.py

Model: skytnt/midi-model-tv2o-medium (Apache-2.0), shrunk to 8-bit weights.
Sounds: GeneralUser GS by S. Christian Collins (GeneralUser GS License v2.0).
"""
import os
import sys
import tempfile
import urllib.request

from onnxruntime.quantization import QuantType, quantize_dynamic

# another folder may be named (the Windows installer does); it brings its own instrument sounds
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "app", "src", "main", "assets", "model")
MODEL = "https://huggingface.co/skytnt/midi-model-tv2o-medium/resolve/main/onnx/"
SOUNDS = "https://github.com/mrbumpy409/GeneralUser-GS/raw/main/GeneralUser-GS.sf2"

os.makedirs(OUT, exist_ok=True)
with tempfile.TemporaryDirectory() as tmp:
    for name, out in (("model_base.onnx", "midi_base.onnx"), ("model_token.onnx", "midi_token.onnx")):
        target = os.path.join(OUT, out)
        if os.path.exists(target):
            continue
        source = os.path.join(tmp, name)
        print("downloading", name)
        urllib.request.urlretrieve(MODEL + name, source)
        quantize_dynamic(source, target + ".part", weight_type=QuantType.QInt8, per_channel=True, op_types_to_quantize=["MatMul", "Gather"])
        os.replace(target + ".part", target)
if len(sys.argv) == 1 and not os.path.exists(os.path.join(OUT, "sounds.sf2")):
    print("downloading sounds")
    urllib.request.urlretrieve(SOUNDS, os.path.join(OUT, "sounds.sf2"))
print("ready:", {f: os.path.getsize(os.path.join(OUT, f)) // 2**20 for f in os.listdir(OUT)}, "MB")
