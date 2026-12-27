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
save("wood", load("wood").convert("RGB"), 88)
save("cloth", load("cloth").convert("RGB").resize((768, 768), Image.LANCZOS), 88)
save("frame", trim(load("frame"), 1))
for n in ("plate", "lever", "key", "key_down", "bean", "script", "time"):
    save(n, trim(load(n)))
for n in ("valve_cold", "valve_hot"):
    save(n, load(n).convert("RGB"), 90)
for n in ("frame", "plate", "lever", "key", "script", "time"):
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

glass = Image.new("RGBA", (440, 96))
px = glass.load()
for x in range(glass.width):
    for y in range(glass.height):
        d = min(((x - 220) / 250) ** 2 + ((y - 56) / 70) ** 2, 1.0)
        px[x, y] = (int(255 - 110 * d), int(222 - 130 * d), int(150 - 120 * d), 255)
glass = rounded(glass, 30)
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
