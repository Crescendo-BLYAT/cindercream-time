"""The dial's age and its glass, laid over the rendered faces: used by pack.py.

    python glass.py    makes the glass, and tones the faces already in the app (once: a second run would tone them twice)
"""
import os
import random
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

RES = os.path.join(os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))), "app", "src", "main", "res", "drawable-nodpi")
FINE = 3  # drawn this many times larger, then reduced


def pane(size):
    """The glass within the bezel's box, 590 by 403 in its 635 by 448: left, top, width, height."""
    w, h = size[0] * 590 / 635, size[1] * 403 / 448
    return (size[0] - w) / 2, (size[1] - h) / 2, w, h


def inside(size):
    x, y, w, h = (v * FINE for v in pane(size))
    mask = Image.new("L", (size[0] * FINE, size[1] * FINE), 0)
    ImageDraw.Draw(mask).rounded_rectangle((x, y, x + w, y + h), h * 0.47, fill=255)
    return mask


def tone(face):
    """The vintage orange of an old dial card, deeper towards the rim, with the freckles of age."""
    size = face.size
    x, y, w, h = pane(size)
    mask = np.asarray(inside(size).resize(size, Image.LANCZOS), float)[..., None] / 255
    rgba = np.asarray(face.convert("RGBA"), float)
    across, down = np.meshgrid(np.arange(size[0]) + 0.5, np.arange(size[1]) + 0.5)
    far = np.hypot(across - size[0] / 2, down - size[1] / 2) / (w * 0.54)
    stops = [0, 0.55, 0.82, 1]
    colours = [(255, 234, 223), (255, 226, 203), (251, 208, 156), (220, 156, 96)]
    tint = np.stack([np.interp(far, stops, [c[i] for c in colours]) for i in range(3)], -1) / 255
    rgb = rgba[..., :3] * tint
    dice = random.Random(7)
    spots = Image.new("L", (size[0] * FINE, size[1] * FINE), 0)
    for _ in range(150):
        cx, cy = (x + dice.random() * w) * FINE, (y + dice.random() * h) * FINE
        r = w * (0.002 + dice.random() * dice.random() * 0.012) * FINE
        ImageDraw.Draw(spots).ellipse((cx - r, cy - r, cx + r, cy + r), fill=int(255 * (0.08 + dice.random() * 0.15)))
    spots = np.asarray(spots.resize(size, Image.LANCZOS), float)[..., None] / 255
    rgb = rgb * (1 - spots) + np.array([138, 74, 16.0]) * spots
    rgba[..., :3] = rgba[..., :3] * (1 - mask) + rgb * mask
    return Image.fromarray(rgba.clip(0, 255).round().astype("uint8"), "RGBA")


def glass(size):
    """The domed glass: a shaded edge, a fine bright lip, and the two places the room shows in it."""
    big = (size[0] * FINE, size[1] * FINE)
    x, y, w, h = (v * FINE for v in pane(size))
    out = Image.new("RGBA", big, (0, 0, 0, 0))

    def lay(shape, colour, blur):
        alpha = shape.filter(ImageFilter.GaussianBlur(blur * h)).point(lambda a: a * colour[3] // 255)
        coat = Image.new("RGBA", big, colour[:3] + (0,))
        coat.putalpha(alpha)
        out.alpha_composite(coat)

    def ring(inset_x, inset_y, corner, wide):
        shape = Image.new("L", big, 0)
        d = ImageDraw.Draw(shape)
        box = (x + inset_x * w, y + inset_y * h, x + w - inset_x * w, y + h - inset_y * h)
        half = wide * h / 2
        d.rounded_rectangle((box[0] - half, box[1] - half, box[2] + half, box[3] + half), corner * h + half, fill=255)
        d.rounded_rectangle((box[0] + half, box[1] + half, box[2] - half, box[3] - half), corner * h - half, fill=0)
        return shape

    def sweep(a, c, b, wide):
        shape = Image.new("L", big, 0)
        d = ImageDraw.Draw(shape)
        r = wide * h / 2
        for i in range(401):
            t = i / 400
            u, v = ((1 - t) ** 2 * a[k] + 2 * t * (1 - t) * c[k] + t * t * b[k] for k in (0, 1))
            cx, cy = x + u * w, y + v * h
            d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=255)
        return shape

    lay(ring(0, 0, 0.47, 0.075), (58, 24, 0, 140), 0.028)
    lay(ring(0.022, 0.032, 0.44, 0.012), (255, 233, 196, 66), 0.006)
    lay(sweep((0.085, 0.265), (0.12, 0.11), (0.248, 0.082), 0.088), (255, 244, 224, 82), 0.006)
    lay(sweep((0.135, 0.155), (0.175, 0.09), (0.243, 0.082), 0.064), (255, 251, 242, 216), 0.003)
    lay(sweep((0.918, 0.718), (0.94, 0.678), (0.948, 0.615), 0.064), (255, 244, 224, 156), 0.004)
    alpha = Image.fromarray((np.asarray(out.getchannel("A"), float) * np.asarray(inside(size), float) / 255).round().astype("uint8"))
    out.putalpha(alpha)
    # reduced with its colour weighed by its cover, so no dark fringe appears
    return out.convert("RGBa").resize(size, Image.LANCZOS).convert("RGBA")


def glass(size, k=3):
    """Clear old glass: one soft window pane showing in its upper left shoulder, its bar just seen, and hardly a rim."""
    import math
    W, H = size[0] * k, size[1] * k
    w, h = W * 590 / 635, H * 403 / 448
    px, py = np.meshgrid(np.arange(W) + 0.5 - W / 2, np.arange(H) + 0.5 - H / 2)
    r = 0.47 * h
    qx, qy = np.abs(px) - (w / 2 - r), np.abs(py) - (h / 2 - r)
    deep = -(np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) + np.minimum(np.maximum(qx, qy), 0) - r) / h
    step = lambda a, b, v: (lambda t: t * t * (3 - 2 * t))(np.clip((v - a) / (b - a), 0, 1))
    turn = np.degrees(np.arctan2(-py, px)) % 360
    out = np.zeros((H, W, 4))
    def lay(alpha, colour):
        a = np.clip(alpha, 0, 1)[..., None]
        under = out[..., 3:] * (1 - a); total = a + under
        out[..., :3] = np.where(total > 0, (np.array(colour, float) * a + out[..., :3] * under) / np.maximum(total, 1e-6), 0)
        out[..., 3:] = total
    side = 0.5 + 0.5 * np.cos(np.radians(turn - 125))
    lay((1 - step(0.0, 0.085, deep)) * (0.34 + 0.24 * side), (46, 20, 2))
    lay((1 - step(0.0, 0.018, deep)) * 0.35, (24, 10, 2))
    lay(step(0.010, 0.016, deep) * (1 - step(0.018, 0.026, deep)) * step(0.55, 1.0, 1 - side) * 0.20, (255, 236, 208))
    along = (turn - 126) / (173 - 126)
    t = np.clip(along, 0, 1)
    thick = 0.082 + 0.056 * np.sin(math.pi * np.clip(t * 0.92 + 0.04, 0, 1))
    band = step(0.012, 0.020, deep) * (1 - step(thick - 0.007, thick + 0.007, deep))
    ends = step(-0.012, 0.012, along) * (1 - step(0.985, 1.015, along))
    light = 0.60 - 0.20 * t + 0.10 * (1 - np.clip(deep / thick, 0, 1))
    bar = 1 - 0.42 * np.exp(-((along - 0.46 - (deep - 0.08) * 0.9) / 0.016) ** 2)
    lay(band * ends * light * bar, (246, 238, 230))
    along2 = (turn - 318) / 36
    lay(step(0.05, 0.056, deep) * (1 - step(0.10, 0.17, deep)) * step(0.0, 0.25, along2) * (1 - step(0.75, 1.0, along2)) * 0.10, (255, 240, 220))
    out[..., 3:] *= np.clip(deep * h / k + 0.5, 0, 1)[..., None]
    out[..., 3] *= 255
    return Image.fromarray(out.clip(0, 255).round().astype("uint8"), "RGBA").convert("RGBa").resize(size, Image.LANCZOS).convert("RGBA")


if __name__ == "__main__":
    for pre in "dp":
        for i in range(5):
            path = os.path.join(RES, "%s_face%d.webp" % (pre, i))
            face = tone(Image.open(path))
            face.save(path, "WEBP", quality=92, method=6)
        glass(face.size).save(os.path.join(RES, pre + "_glass.webp"), "WEBP", quality=95, method=6)
