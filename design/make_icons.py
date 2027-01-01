"""Builds every icon size from the two baked layers in design/icon (back.png, front.png).

    python design/make_icons.py                 # rebuild from the layers in the repo
    python design/make_icons.py <folder>        # first copy newly baked layers (tools/room/icon.py) in

Both layers are 108x108dp adaptive-icon layers as they come from Blender: the coral cloth with the
shadows, and the bell with the lit phone behind it, already inside the 66dp safe circle. The themed
(monochrome) icon is a vector, res/drawable/ic_mono.xml.
"""
import shutil
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ICON = ROOT / "design/icon"
RES = ROOT / "android/app/src/main/res"
WEB = ROOT / "docs/assets"
DENSITIES = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}


def full(size: int) -> Image.Image:
    """Both layers as a launcher shows them: the middle 72 of 108dp, no mask."""
    im = Image.open(ICON / "back.png").convert("RGBA")
    im.alpha_composite(Image.open(ICON / "front.png").convert("RGBA"))
    n = im.width
    return im.crop((n // 6, n // 6, n - n // 6, n - n // 6)).convert("RGB").resize((size, size), Image.LANCZOS)


def main() -> None:
    if len(sys.argv) > 1:
        for name in ("back.png", "front.png"):
            shutil.copyfile(Path(sys.argv[1]) / name, ICON / name)
    for density, px in DENSITIES.items():
        d = RES / f"mipmap-{density}"
        d.mkdir(parents=True, exist_ok=True)
        Image.open(ICON / "back.png").convert("RGB").resize((px, px), Image.LANCZOS).save(d / "ic_launcher_back.webp", quality=90, method=6)
        Image.open(ICON / "front.png").convert("RGBA").resize((px, px), Image.LANCZOS).save(d / "ic_launcher_front.webp", quality=92, method=6)
    WEB.mkdir(parents=True, exist_ok=True)
    full(512).save(ICON / "icon-full.png", optimize=True)
    for px in (192, 512):
        full(px).save(WEB / f"icon-{px}.png", optimize=True)
    full(180).save(WEB / "apple-touch-icon.png", optimize=True)
    print("icons written")


if __name__ == "__main__":
    main()
