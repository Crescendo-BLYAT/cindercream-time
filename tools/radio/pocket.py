"""The radio's small likenesses and the wood it stands on, cut from the phone's finished picture (run pack.py first).

usage: python pocket.py <blank brass plate.png>
Writes pocket_widget (the home screen widget without its moving parts), pocket_cover (the same for the car) and walnut.
Where the cuts lie is repeated in Pocket.kt and layout/widget.xml."""
import os, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "../../app/src/main/res/drawable-nodpi/")
plate = Image.open(RES + "p_plate.webp").convert("RGBA")
save = lambda name, im, q=93: im.save(RES + name + ".webp", "WEBP", quality=q, method=6)


def stack(*cuts):
    """Bands of the phone's picture set one under another, each fading into the next."""
    soft = 14
    out = Image.new("RGBA", (1080, sum(b - a for a, b in cuts)))
    y = 0
    for i, (a, b) in enumerate(cuts):
        up = soft if i else 0
        band = plate.crop((0, a - up, 1080, b))
        mask = Image.new("L", band.size, 255)
        for j in range(up):
            ImageDraw.Draw(mask).line((0, j, 1080, j), fill=255 * j // up)
        out.paste(band, (0, y - up), mask)
        y += b - a
    return out


def rounded(im, r):
    mask = Image.new("L", (im.width * 4, im.height * 4), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, mask.width - 1, mask.height - 1), r * 4, fill=255)
    im = im.convert("RGBA")
    im.putalpha(mask.resize(im.size, Image.LANCZOS))
    return im


def nameplate(source, w, h):
    """The blank brass plate, 498 by 132 with a screw at each end, made longer without stretching the screws."""
    src = Image.open(source).convert("RGB")
    end = src.crop((0, 0, 68, 132))
    middle = src.crop((64, 0, 68, 132)).resize((370, 132), Image.BILINEAR)
    src.paste(middle, (64, 0))
    src.paste(end.transpose(Image.FLIP_LEFT_RIGHT), (430, 0))
    ear = 58 * h // 132
    out = Image.new("RGB", (w, h))
    out.paste(src.crop((0, 0, 58, 132)).resize((ear, h), Image.LANCZOS), (0, 0))
    out.paste(src.crop((440, 0, 498, 132)).resize((ear, h), Image.LANCZOS), (w - ear, 0))
    out.paste(src.crop((58, 0, 440, 132)).resize((w - 2 * ear, h), Image.LANCZOS), (ear, 0))
    return rounded(out, 15)


widget = stack((72, 1022), (1572, 1742), (2270, 2358))
brass, at = nameplate(sys.argv[1], 600, 104), (240, 843)
shade = Image.new("RGBA", widget.size)
shade.paste((10, 4, 0, 190), (at[0] + 4, at[1] + 7), brass.getchannel("A"))
widget.alpha_composite(shade.filter(ImageFilter.GaussianBlur(6)))
widget.alpha_composite(brass, at)
save("pocket_widget", rounded(widget, 27))
save("pocket_cover", stack((72, 1022), (2270, 2358)).crop((21, 0, 1059, 1038)).convert("RGB"))

grain = np.asarray(Image.open(os.path.join(HERE, "tex/smoked_walnut_veneer_diff_2k.jpg")).convert("RGB")).astype(np.float32).mean(2)
grain = np.clip((grain - grain.mean()) / grain.std(), -2.6, 2.6)[..., None]
wood = np.array([84, 51, 34], np.float32) * (1 + 0.20 * grain)
save("walnut", Image.fromarray(wood.clip(0, 255).astype(np.uint8)), 88)
