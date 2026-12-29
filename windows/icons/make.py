"""Redraws the desktop icon, in the hand of the other "Time" apps: a white sticker edge, navy keyline, cyan,
cup-red and amber. The thing drawn is the coffee flask of the title. Needs Pillow and Microsoft Edge.

    python windows/icons/make.py
"""
import pathlib
import subprocess
import tempfile

from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
NAVY, CYAN, ICE, RED, AMBER, WOOD = "#0B2A3C", "#1BCBF2", "#DDF8FF", "#FF2F48", "#FF9A1F", "#C8742C"
EDGE = r"C:\Program Files (x86)\Microsoft\EdgeCore\159.0.4402.78\msedge.exe"  # any Chromium browser


def flask(small):
    glass = "M19 21H45L36.500 37L48 52Q51 60 42 60H22Q13 60 16 52L27.500 37Z"
    coffee = "M18.600 49.500H45.400L48 52.900Q50 58 42 58H22Q14 58 16 52.900Z"
    if small:
        steam = ["M27 16C23 12 31 9 27 4", "M38 16C34 12 42 9 38 4"]
        steam_wide, key, white = 5.0, 3.6, 8.5
    else:
        steam = ["M24 16C20 13 28 10 24 6", "M32 16C28 12 36 8 32 2.500", "M40 16C36 13 44 10 40 6"]
        steam_wide, key, white = 3.4, 2.8, 8.0
    out = ['<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64" stroke-linecap="round" stroke-linejoin="round" fill="none">']
    # the white sticker edge under everything
    out.append(f'<path d="{glass}" fill="#fff" stroke="#fff" stroke-width="{white}"/>')
    out += [f'<path d="{d}" stroke="#fff" stroke-width="{steam_wide + 4.6}"/>' for d in steam]
    out += [f'<path d="{d}" stroke="{NAVY}" stroke-width="{steam_wide + 2}"/>' for d in steam]
    out += [f'<path d="{d}" stroke="{AMBER}" stroke-width="{steam_wide}"/>' for d in steam]
    out.append(f'<path d="{glass}" fill="{CYAN}" stroke="{NAVY}" stroke-width="{key}"/>')
    out.append(f'<path d="{coffee}" fill="{RED}"/>')
    if not small:
        out.append(f'<path d="M23.500 24.500L29.500 35.500M21 52L25 46.500" stroke="{ICE}" stroke-width="2.600"/>')
        out.append(f'<path d="M19 21H45" stroke="{ICE}" stroke-width="1.600"/>')
    # the wooden collar and its tie
    out.append(f'<rect x="23.500" y="32.500" width="17" height="10" rx="3" fill="{WOOD}" stroke="{NAVY}" stroke-width="{key * 0.8}"/>')
    if not small:
        out.append(f'<path d="M26 34.500V40.500M30 34.500V40.500M34 34.500V40.500M38 34.500V40.500" stroke="{AMBER}" stroke-width="1.200"/>')
        out.append(f'<path d="M32 42.500l-3.500 6M32 42.500l3.500 6" stroke="{NAVY}" stroke-width="3"/>')
        out.append(f'<path d="M32 42.500l-3.500 6M32 42.500l3.500 6" stroke="{AMBER}" stroke-width="1.400"/>')
        out.append(f'<circle cx="32" cy="42" r="2.200" fill="{AMBER}" stroke="{NAVY}" stroke-width="1.200"/>')
    return "".join(out) + "</svg>"


def render(svg, size, folder):
    page = pathlib.Path(folder, "i.html")
    page.write_text(f"<style>html,body{{margin:0}}svg{{display:block;width:512px;height:512px}}</style>{svg}", encoding="utf-8")
    shot = pathlib.Path(folder, "i.png")
    subprocess.run([EDGE, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=1",
                    "--default-background-color=00000000", "--window-size=512,512", f"--user-data-dir={folder}\\p",
                    f"--screenshot={shot}", page.as_uri()], check=True, capture_output=True, timeout=60)
    image = Image.open(shot).convert("RGBA").resize((size, size), Image.LANCZOS)
    shot.unlink()
    return image


def main():
    (HERE / "icon.svg").write_text(flask(False) + "\n", encoding="utf-8")
    sizes = [16, 20, 24, 32, 40, 48, 64, 128, 256]
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as folder:
        images = {n: render(flask(n < 32), n, folder) for n in sizes}
    images[256].save(HERE.parent / "icon.ico", sizes=[(n, n) for n in sizes], append_images=[images[n] for n in sizes[:-1]])
    images[256].save(HERE.parent / "src" / "main" / "resources" / "icon.png")
    for n in (48, 64, 128, 256):  # for the Linux desktop, when there is one
        images[n].save(HERE / f"cindercream-time-{n}.png")


main()
