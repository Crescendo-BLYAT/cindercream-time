"""Tarnishes the two Windows signs to match the aged brass. Run ONCE, on the 1.0.2 originals (git's copies)."""
import os
import numpy as np
from PIL import Image

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "windows", "src", "main", "resources")
for n in ("plaque_idle", "plaque_brewing"):
    path = os.path.join(RES, n + ".webp")
    a = np.array(Image.open(path).convert("RGBA")).astype(float)
    a[..., :3] = np.clip(a[..., :3] * np.array((0.74, 0.75, 0.78)), 0, 255)
    Image.fromarray(a.astype(np.uint8), "RGBA").save(path, "WEBP", quality=95, method=6)
