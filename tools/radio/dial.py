# Draws the approved dial face in the coordinates of tuning-swap.jpg, at 2x.
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import math, random, numpy as np
import os, sys
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
S = 2
X0, Y0, W, H = 205, 330, 1027, 720          # the dial's frame in the reference picture
FONT = os.path.join(HERE, "fonts", "yellowtail.ttf")
BOLD = os.path.join(HERE, "fonts", "LiberationSerif-Bold.ttf")
def P(x, y): return ((x - X0) * S, (y - Y0) * S)

yy, xx = np.mgrid[0:H * S, 0:W * S].astype(np.float32)
d = np.sqrt(((xx - W * S / 2) / (W * S / 2)) ** 2 + ((yy - H * S * 0.55) / (H * S / 2)) ** 2)
t = np.clip(d, 0, 1.2)[..., None]
base = np.array([240, 188, 112], np.float32) * (1 - t * 0.5) + np.array([176, 112, 55], np.float32) * (t * 0.5)
rng = np.random.default_rng(5)
small = Image.fromarray((rng.random((9, 13)) * 255).astype(np.uint8)).resize((W * S, H * S), Image.BICUBIC)
base *= (0.95 + 0.10 * np.asarray(small, np.float32) / 255)[..., None]
im = Image.fromarray(np.clip(base, 0, 255).astype(np.uint8)).convert("RGBA")
spots = Image.new("RGBA", im.size)
sd = ImageDraw.Draw(spots)
r = random.Random(9)
for _ in range(70):
    x, y, q = r.uniform(0, W * S), r.uniform(0, H * S), r.uniform(2, 11)
    sd.ellipse((x - q, y - q, x + q, y + q), fill=(120, 66, 20, r.randint(18, 55)))
im.alpha_composite(spots.filter(ImageFilter.GaussianBlur(2.5)))
g = ImageDraw.Draw(im)
INK, RED = (44, 22, 8, 255), (142, 30, 14, 255)

RED = (122, 30, 14, 255)
# the scale: two arcs and ticks about the needle's hub
cx, cy, R = 720, 842, 350
def pol(a, rr): return P(cx + rr * math.cos(math.radians(a)), cy - rr * math.sin(math.radians(a)))
for rr, w in ((R, 3), (R - 32, 2)):
    g.line([pol(15 + 150 * i / 200, rr) for i in range(201)], fill=INK, width=int(w * S))
for i in range(61):
    a = 165 - 2.5 * i
    major = i % 8 == 0
    g.line([pol(a, R), pol(a, R - (46 if major else 32))], fill=INK, width=int((5 if major else 2) * S))
for x, y in ((392, 699), (468, 596), (658, 501), (908, 549), (1061, 747)):
    px, py = P(x, y); g.ellipse((px - 7 * S, py - 7 * S, px + 7 * S, py + 7 * S), fill=RED)

def text(s, x, y, size, color=INK, font=BOLD, spacing=0):
    f = ImageFont.truetype(font, int(size * S))
    if spacing:
        widths = [f.getlength(c) + spacing * S for c in s]
        px = P(x, y)[0] - (sum(widths) - spacing * S) / 2
        for c, wd in zip(s, widths):
            g.text((px, P(x, y)[1]), c, font=f, fill=color, anchor="lm"); px += wd
    else:
        g.text(P(x, y), s, font=f, fill=color, anchor="mm")

for s, x, y in (("540Hz", 312, 741), ("600Hz", 327, 669), ("700Hz", 387, 589), ("800Hz", 462, 517),
                ("1kHz", 648, 444), ("1.2kHz", 850, 456), ("1.4kHz", 1022, 560), ("1.6kHz", 1128, 731)):
    text(s, x, y, 27)
NAMES = ((("RAINY", "BALLAD", "1.6kHz"), 978, 748), (("MIDNIGHT", "BOSSA", "750Hz"), 595, 608), (("CAFÉ", "JAZZ", "1.3kHz"), 862, 599),
         (("WARM", "LATTE", "600Hz"), 506, 750), (("AFTER", "HOURS", "1kHz"), 740, 620))     # rain bossa keys trio sax
g.arc([*P(720 - 118, 842 - 108), *P(720 + 118, 842 + 108)], 200, 340, fill=INK, width=2 * S)
text("Cinder&Cream", 724, 921, 60, INK, FONT)
text("LOFI · CAFÉ · JAZZ", 724, 971, 22, INK, BOLD, 4)
os.makedirs(os.path.join(HERE, "out"), exist_ok=True)
plain = im.copy()
for chosen, name in [(None, "none")] + [(i, str(i)) for i in range(5)]:
    im = plain.copy(); g = ImageDraw.Draw(im)
    for n, (lines, x, y) in enumerate(NAMES):
        for i, s in enumerate(lines):
            text(s, x, y + i * 29, 24, RED if n == chosen else INK)
    im.convert("RGB").save(os.path.join(HERE, "out", "face_%s.png" % name))
