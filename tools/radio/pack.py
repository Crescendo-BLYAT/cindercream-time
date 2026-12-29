"""Turns the rendered layers in out/desk and out/phone into the apps' pictures and RadioPlates.kt."""
import json, os
from PIL import Image, ImageChops, ImageDraw, ImageFilter

from glass import glass, tone
from parchment import parchment

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
RES = os.path.join(REPO, "app", "src", "main", "res", "drawable-nodpi")
KT = os.path.join(REPO, "app", "src", "main", "java", "com", "crescendo", "cindertime", "RadioPlates.kt")

def feather(im, by=6):
    """Soft edges, so a swapped-in patch leaves no seam."""
    mask = Image.new("L", im.size, 0)
    ImageDraw.Draw(mask).rectangle((by, by, im.width - 1 - by, im.height - 1 - by), fill=255)
    im = im.convert("RGBA"); im.putalpha(mask.filter(ImageFilter.GaussianBlur(by / 2.2)))
    return im

def save(im, name, q=92):
    im.save(os.path.join(RES, name + ".webp"), "WEBP", quality=q, method=6)

def pt(p): return "Offset(%sf, %sf)" % (p[0], p[1])
def rect(b): return "Rect(%sf, %sf, %sf, %sf)" % tuple(b)

lines = []
for folder, pre, kind in (("desk", "d", "Desk"), ("phone", "p", "Phone")):
    src = os.path.join(HERE, "out", folder)
    lay = json.load(open(os.path.join(src, "layout.json")))
    P, B = lay["points"], lay["boxes"]
    load = lambda n: Image.open(os.path.join(src, n + ".png"))
    save(load("plate").convert("RGB"), pre + "_plate", 93)
    keys = [n for n in B if n.startswith(("key", "tab"))]
    for n in keys: save(feather(load("down_" + n)), "%s_down_%s" % (pre, n))
    for i in range(5): save(parchment(tone(feather(load("face_%d" % i)))), "%s_face%d" % (pre, i))   # once only
    save(glass(load("face_0").size), pre + "_glass", 95)
    save(feather(load("cold"), 10), pre + "_cold")
    if folder == "phone": save(feather(load("room"), 4), pre + "_room")
    sprites = {}
    for n in ["needle", "hub"] + ["cap_%d" % i for i in range(8 if folder == "phone" else 7)]:
        im = load(n).convert("RGBA")
        at = im.getchannel("A").point(lambda a: 255 if a > 8 else 0).getbbox()
        save(im.crop(at), "%s_%s" % (pre, n.replace("_", "")), 95)
        sprites[n] = [at[0], at[1]]
    levers = 4 if folder == "phone" else 7
    W, H = lay["size"]
    out = ["    val %s = Plate(" % kind,
           "        name = \"%s\", size = Size(%sf, %sf)," % (pre, W, H),
           "        dial = %s, tube = %s," % (rect(B["dial"]), rect(B["tube"])),
           "        keys = listOf(%s)," % ", ".join(rect(B["key%d" % i]) for i in range(3)),
           "        keyUp = listOf(%s)," % ", ".join(pt(P["key%d_up" % i]) for i in range(3)),
           "        keyDown = listOf(%s)," % ", ".join(pt(P["key%d_down" % i]) for i in range(3)),
           "        hub = %s," % pt(P["hub"]),
           "        dots = listOf(%s)," % ", ".join(pt(P["dot%d" % i]) for i in range(5)),
           "        names = listOf(%s)," % ", ".join(pt(P["name%d" % i]) for i in range(5)),
           "        needleAt = %s, hubAt = %s," % (pt(sprites["needle"]), pt(sprites["hub"])),
           "        capAt = listOf(%s)," % ", ".join(pt(sprites["cap_%d" % i]) for i in range(8 if folder == "phone" else 7)),
           "        capHome = listOf(%s)," % ", ".join(pt(P["cap%d" % i]) for i in range(8 if folder == "phone" else 7)),
           "        full = listOf(%s)," % ", ".join(pt(P["full%d" % i]) for i in range(levers)),
           "        none = listOf(%s)," % ", ".join(pt(P["none%d" % i]) for i in range(levers)),
           "        slotTop = listOf(%s)," % ", ".join(pt(P["slot%d_t" % i]) for i in range(levers)),
           "        slotBottom = listOf(%s)," % ", ".join(pt(P["slot%d_b" % i]) for i in range(levers)),
           "        title = %s, titleSize = %sf, titleWidth = %sf," % (pt(P["title"]), round(2 * (P["title"][1] - P["title_top"][1]), 1), round(P["title_right"][0] - P["title_left"][0], 1)),
           "        flask = %s," % pt(P["flask"])]
    if folder == "phone":
        out += ["        tabs = listOf(%s)," % ", ".join(rect(B["tab%d" % i]) for i in range(2)),
                "        tabUp = listOf(%s)," % ", ".join(pt(P["tab%d_up" % i]) for i in range(2)),
                "        tabDown = listOf(%s)," % ", ".join(pt(P["tab%d_down" % i]) for i in range(2)),
                "        panel = %s," % rect(B["panel"]),
                "        visible = Rect(0f, 66f, 1080f, 2360f),"]
    else:
        out += ["        visible = Rect(0f, 0f, 2000f, 1440f),"]
    lines.append("\n".join(out) + "\n    )")

open(KT, "w", encoding="utf-8", newline="\n").write('''package com.crescendo.cindertime

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

// Written by tools/radio/pack.py from the render: where each part of the radio sits on its picture, in its pixels.

class Plate(
    val name: String, val size: Size, val dial: Rect, val tube: Rect,
    val keys: List<Rect>, val keyUp: List<Offset>, val keyDown: List<Offset>,
    val hub: Offset, val dots: List<Offset>, val names: List<Offset>,
    val needleAt: Offset, val hubAt: Offset, val capAt: List<Offset>, val capHome: List<Offset>,
    val full: List<Offset>, val none: List<Offset>, val slotTop: List<Offset>, val slotBottom: List<Offset>,
    val title: Offset, val titleSize: Float, val titleWidth: Float, val flask: Offset, val visible: Rect,
    val tabs: List<Rect> = emptyList(), val tabUp: List<Offset> = emptyList(), val tabDown: List<Offset> = emptyList(), val panel: Rect? = null,
)

object Plates {
''' + "\n\n".join(lines) + "\n}\n")
print("packed into", RES)
