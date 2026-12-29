import numpy as np
from PIL import Image, ImageFilter

def _noise(shape, cells, seed, octaves=5):
    rng = np.random.default_rng(seed); total = np.zeros(shape); amp = 1.0; s = 0.0
    for o in range(octaves):
        n = cells * 2 ** o
        g = Image.fromarray((rng.random((n + 3, int(n * 1.46) + 3)) * 255).astype("uint8")).resize((shape[1], shape[0]), Image.BICUBIC)
        total += np.asarray(g, float) / 255 * amp; s += amp; amp *= 0.55
    return total / s

def parchment(face):
    face = face.convert("RGBA"); W, H = face.size
    w, h = W * 590 / 635, H * 403 / 448
    px, py = np.meshgrid(np.arange(W) + 0.5 - W / 2, np.arange(H) + 0.5 - H / 2)
    r = 0.47 * h
    qx, qy = np.abs(px) - (w / 2 - r), np.abs(py) - (h / 2 - r)
    deep = -(np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) + np.minimum(np.maximum(qx, qy), 0) - r) / h
    step = lambda a, b, v: (lambda t: t * t * (3 - 2 * t))(np.clip((v - a) / (b - a), 0, 1))
    x, y = px / w + 0.5, py / h + 0.5
    rgba = np.asarray(face, float); rgb = rgba[..., :3]
    far = np.hypot((x - 0.5) * 1.05, (y - 0.56) * 0.95)
    want = np.stack([np.interp(far, [0, 0.30, 0.50, 0.62], c) for c in ((244, 236, 214, 176), (203, 188, 148, 98), (133, 112, 72, 38))], -1)
    now = np.stack([np.interp(far, [0, 0.30, 0.50, 0.62], c) for c in ((214, 210, 200, 178), (147, 138, 122, 96), (68, 56, 42, 28))], -1)
    paper = step(0.42, 0.80, (rgb[..., 1] + 1) / (now[..., 1] + 1))[..., None]
    lit = rgb * (want / now) ** (0.35 + 0.65 * paper)
    coarse, fine, grain = _noise((H, W), 4, 3), _noise((H, W), 14, 8), _noise((H, W), 90, 21, 3)
    blot = lambda cx, cy, rx, ry: np.exp(-(((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2))
    where = 0.95 * blot(0.88, 0.22, 0.13, 0.20) + 0.75 * blot(0.93, 0.74, 0.12, 0.22) + 0.55 * blot(0.12, 0.86, 0.14, 0.16) + 0.40 * blot(0.55, 1.0, 0.30, 0.09) + 0.50 * (1 - step(0.02, 0.16, deep))
    stain = np.clip(where, 0, 1) * step(0.36, 0.66, 0.55 * coarse + 0.45 * fine)
    tide = where * np.exp(-((0.6 * coarse + 0.4 * fine - 0.47) / 0.030) ** 2)
    def mix(f, c): return lit * (1 - f[..., None]) + lit * (np.array(c) / 255.0) * f[..., None]
    lit = lit * (0.965 + 0.07 * grain + 0.05 * (coarse - 0.5))[..., None]
    lit = mix(np.clip(stain * 0.62, 0, 1), (205, 150, 92))
    lit = mix(np.clip(tide * 0.20, 0, 1), (176, 112, 62))
    dice = np.random.default_rng(17); k = 3
    from PIL import ImageDraw
    dots = Image.new("L", (W * k, H * k), 0); d = ImageDraw.Draw(dots)
    for _ in range(1500):
        u, v = dice.random(2); iy, ix = min(int(v * H), H - 1), min(int(u * W), W - 1)
        if dice.random() > 0.05 + 0.75 * min(where[iy, ix], 1) * (fine[iy, ix] > 0.47): continue
        q = w * k * (0.0008 + 0.0042 * dice.random() ** 4)
        d.ellipse((u * W * k - q, v * H * k - q, u * W * k + q, v * H * k + q), fill=int(60 + 130 * dice.random()))
    f = np.asarray(dots.filter(ImageFilter.GaussianBlur(k * 0.5)).resize((W, H), Image.LANCZOS), float) / 255
    lit = mix(f, (150, 78, 36))
    inside = np.clip(deep * h + 0.5, 0, 1)[..., None]
    rgba = rgba.copy(); rgba[..., :3] = rgb * (1 - inside) + np.clip(lit, 0, 255) * inside
    return Image.fromarray(rgba.round().astype("uint8"), "RGBA")
