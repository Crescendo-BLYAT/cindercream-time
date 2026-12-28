# Packs the Blender renders into the app's drawables.
import os, sys
from PIL import Image
src, res = sys.argv[1], sys.argv[2]
dst = os.path.join(res, "drawable-nodpi")
def save(name, im, q=92):
    im.save(os.path.join(dst, name + ".webp"), "WEBP", quality=q, method=6)
def load(n): return Image.open(os.path.join(src, n + ".png")).convert("RGBA")
def trim(im, pad=2):
    l, t, r, b = im.getchannel("A").point(lambda a: 255 if a > 8 else 0).getbbox()
    return im.crop((max(l - pad, 0), max(t - pad, 0), min(r + pad, im.width), min(b + pad, im.height)))

# ---------- age: scratches and grime on the lacquer, a striped inlay, and the yellowed card behind the dial ----------
import random
import numpy as np
from PIL import ImageDraw, ImageFilter

def clouds(w, h, cell, seed):
    r = np.random.default_rng(seed)
    small = Image.fromarray((r.random((max(h // cell, 2), max(w // cell, 2))) * 255).astype(np.uint8))
    return np.asarray(small.resize((w, h), Image.BICUBIC), np.float32) / 255

def worn(im):
    w, h = im.size
    a = np.asarray(im.convert("RGB"), np.float32)
    a *= (0.80 + 0.36 * clouds(w, h, 230, 1) * 0.7 + 0.14 * clouds(w, h, 40, 2))[..., None]
    out = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).convert("RGBA")
    marks = Image.new("RGBA", out.size)
    d = ImageDraw.Draw(marks)
    r = random.Random(3)
    for _ in range(520):
        x, y, n, t = r.uniform(0, w), r.uniform(0, h), r.expovariate(1 / 45) + 6, r.gauss(1.57 if r.random() < 0.5 else 0.3, 0.5)
        d.line((x, y, x + n * np.cos(t), y + n * np.sin(t)), fill=(255, 214, 170, r.randint(18, 60)) if r.random() < 0.7 else (20, 6, 0, r.randint(50, 110)), width=1)
    for _ in range(1400):
        x, y, q = r.uniform(0, w), r.uniform(0, h), r.uniform(0.5, 2.2)
        d.ellipse((x - q, y - q, x + q, y + q), fill=(18, 7, 2, r.randint(40, 130)))
    out.alpha_composite(marks.filter(ImageFilter.GaussianBlur(0.5)))
    return out.convert("RGB")

save("wood", worn(load("wood")), 90)

def card(w=1000, h=720):
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    edge = np.clip((((x - w / 2) / (w * 0.56)) ** 4 + ((y - h / 2) / (h * 0.58)) ** 4), 0, 1)
    a = np.empty((h, w, 3), np.float32)
    a[:] = (240, 218, 168)
    a -= edge[..., None] * np.array((70, 92, 100), np.float32)
    a *= (0.88 + 0.16 * clouds(w, h, 120, 5) + 0.07 * clouds(w, h, 22, 6) + 0.05 * clouds(w, h, 3, 7) - 0.07)[..., None]
    out = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).convert("RGBA")
    spots = Image.new("RGBA", out.size)
    d = ImageDraw.Draw(spots)
    r = random.Random(8)
    for _ in range(260):
        px, py, q = r.uniform(0, w), r.uniform(0, h), r.expovariate(1 / 3.0) + 0.6
        d.ellipse((px - q, py - q, px + q, py + q), fill=(132, 78, 30, r.randint(20, 80)))
    out.alpha_composite(spots.filter(ImageFilter.GaussianBlur(1.2)))
    return out.convert("RGB")

save("card", card(), 90)

def inlay(w=64, h=512):
    r = random.Random(11)
    im = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(im)
    y = 0
    while y < h:
        t = r.randint(3, 11)
        tone = r.choice([(176, 128, 62), (150, 102, 46), (196, 152, 82), (92, 54, 22), (124, 80, 34)])
        d.rectangle((0, y, w, y + t), fill=tone)
        y += t
    a = np.asarray(im, np.float32) * (0.8 + 0.3 * clouds(w, h, 6, 12))[..., None]
    return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))

save("inlay", inlay(), 90)
save("cloth", load("cloth").convert("RGB").resize((768, 768), Image.LANCZOS), 88)
save("frame", trim(load("frame"), 1))
for n in ("sprig", "crest", "wings", "badge", "dialframe", "grille", "plate", "lever", "key", "key_down", "script", "time"):
    save(n, trim(load(n)))
# the corner mounts are not trimmed: the corner of the picture is the corner of the cabinet
for n in ("corner_tl", "corner_tr", "corner_bl", "corner_br"):
    save(n, load(n).resize((384, 384), Image.LANCZOS))
for n in ("valve_cold", "valve_hot"):
    save(n, load(n).convert("RGB"), 90)
for n in ("sprig", "crest", "wings", "badge", "dialframe", "grille", "frame", "plate", "lever", "key", "script", "time"):
    print(n, Image.open(os.path.join(dst, n + ".webp")).size)

# ---------- the home screen widget's pieces, put together from the same renders ----------
from PIL import ImageDraw, ImageFilter

def rounded(im, r):
    mask = Image.new("L", (im.width * 4, im.height * 4), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, mask.width - 1, mask.height - 1), r * 4, fill=255)
    out = im.convert("RGBA")
    out.putalpha(mask.resize(im.size, Image.LANCZOS))
    return out

def nine(src, slice_, corner, w, h):
    out = Image.new("RGBA", (w, h))
    sx, sy = [0, slice_, src.width - slice_, src.width], [0, slice_, src.height - slice_, src.height]
    dx, dy = [0, corner, w - corner, w], [0, corner, h - corner, h]
    for i in range(3):
        for j in range(3):
            tile = src.crop((sx[i], sy[j], sx[i + 1], sy[j + 1])).resize((dx[i + 1] - dx[i], dy[j + 1] - dy[j]), Image.LANCZOS)
            out.alpha_composite(tile, (dx[i], dy[j]))
    return out

brass = trim(load("frame"), 1)
wood = load("wood")
panel = rounded(wood.crop((200, 300, 1480, 940)).resize((720, 360), Image.LANCZOS), 56)
shade = Image.new("RGBA", panel.size)
ImageDraw.Draw(shade).rounded_rectangle((3, 3, 716, 356), 54, outline=(0, 0, 0, 170), width=7)
ImageDraw.Draw(shade).rounded_rectangle((9, 9, 710, 350), 48, outline=(255, 217, 176, 70), width=2)
panel.alpha_composite(shade)
save("widget_wood", panel)

# the same yellowed card as the frequency window, lit from behind
strip = card().crop((0, 250, 1000, 468)).resize((440, 96), Image.LANCZOS)
y, x = np.mgrid[0:96, 0:440].astype(np.float32)
d = np.clip(((x - 220) / 250) ** 2 + ((y - 54) / 72) ** 2, 0, 1)[..., None]
lit = np.asarray(strip, np.float32) * (1.08 - d * np.array((0.34, 0.52, 0.72), np.float32))
glass = rounded(Image.fromarray(np.clip(lit, 0, 255).astype(np.uint8)), 30)
glass.alpha_composite(nine(brass, 130, 40, 440, 96))
save("widget_glass", glass)

for name in ("key", "key_down"):
    k = trim(load(name))
    save("widget_" + name + "_art", nine(k, 70, 30, 132, 108))

for name, pic in (("widget_valve_off", "valve_cold"), ("widget_valve_on", "valve_hot")):
    tube = load(pic).crop((0, 0, 480, 800)).resize((180, 300), Image.LANCZOS)
    window = rounded(tube, 44)
    window.alpha_composite(nine(brass, 130, 56, 180, 300))
    save(name, window)
