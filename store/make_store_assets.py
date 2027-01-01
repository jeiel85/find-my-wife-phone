"""스토어 그림과 소개 페이지의 화면 그림을 만든다.

    python tools/room/stills.py --hires        # 장면을 큰 그림으로(StageStillsTest가 낸 값)
    cd android && ./gradlew :app:testGithubDebugUnitTest --tests '*ScreensTest*' -Pshots=<아래 SHOTS>
    python store/make_store_assets.py          # android/app/build/shots 의 화면으로 만든다
    python store/make_store_assets.py --list   # -Pshots에 넘길 이름
    python store/make_store_assets.py --page   # 소개 페이지의 거실 그림만(화면을 뜨지 않음)

화면은 앱의 코드가 PC에서 그린 것이고(ScreensTest), 폰이나 에뮬레이터가 필요 없다. 이름과 위치는 DemoActivity의 견본이다.

나오는 것
  store/ko-KR/feature-graphic.png          1024x500
  store/ko-KR/phone-screenshots/NN-*.png   1080x1920 (Play는 긴 변이 짧은 변의 두 배를 넘으면 받지 않는다)
  docs/assets/screens/*.webp               540x1170
  docs/assets/og.png                       1200x630
"""
import shutil
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont, ImageOps

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "store/ko-KR"
WEB = ROOT / "docs/assets"
RAW = ROOT / "android/app/build/shots"
WIDE = ROOT / "android/app/build/room/hires/wide.png"
CLOTH = ROOT / "design/icon/back.png"
SANS = ROOT / "android/app/src/main/res/font/ponerdi_sans.ttf"
CREAM, SOFT = (255, 242, 222), (255, 226, 196)

# (화면, 천, 제목, 설명). 찾는 폰은 산호색 쿠션, 찾아지는 폰은 남색 소파 천 위에 놓는다.
SHOTS = [
    ("idle", "coral", "벨을 누르면 울립니다", "무음이나 진동이어도 알람 소리로 울립니다"),
    ("nearby", "coral", "가까워지면 알려 줍니다", "울리는 동안 블루투스로 거리를 어림합니다"),
    ("alert-countdown", "indigo", "10초 안에 거절할 수 있습니다", "받는 사람이 먼저 알고 고릅니다"),
    ("alert-ringing", "indigo", "찾으면 누르는 것은 하나입니다", "볼륨과 방해 금지 설정은 원래대로 돌아갑니다"),
    ("found", "coral", "찾으면 불이 켜집니다", "상대가 누른 ‘찾았어요’가 바로 보입니다"),
    ("located", "coral", "위치는 한 번만, 지도로 받습니다", "받는 사람이 정한 대로만 보냅니다"),
    ("history", "indigo", "누가 언제 찾았는지 남습니다", "받은 요청 기록은 지울 수 없습니다"),
]
# 소개 페이지에 쓰는 이름
PAGE = {"idle": "home", "nearby": "ringing", "found": "found", "located": "map", "alert-countdown": "countdown", "alert-ringing": "found-me", "history": "history"}


def font(size: int, weight: int) -> ImageFont.FreeTypeFont:
    f = ImageFont.truetype(str(SANS), size)
    f.set_variation_by_axes([weight])
    return f


def cloth(kind: str, w: int, h: int) -> Image.Image:
    """아이콘의 천에서 벨 그림자가 없는 위쪽만 잘라 세워 쓴다."""
    im = Image.open(CLOTH).convert("RGB")
    im = im.crop((0, 0, im.width, int(im.height * .58))).rotate(90, expand=True)
    im = ImageOps.fit(im, (w, h), Image.LANCZOS)
    if kind == "indigo":
        im = ImageOps.colorize(ImageOps.autocontrast(im.convert("L"), cutoff=1), (18, 24, 66), (52, 66, 150))
    shade = Image.linear_gradient("L").resize((w, h)).point(lambda v: 255 - int(v * .34))  # 아래로 갈수록 어둡게
    return ImageChops.multiply(im, Image.merge("RGB", [shade] * 3))


def centered(d: ImageDraw.ImageDraw, y: int, text: str, f, fill, w: int) -> None:
    if d.textlength(text, font=f) > w - 80:
        sys.exit(f"글이 그림보다 넓음: {text}")
    d.text((w / 2, y), text, font=f, fill=fill, anchor="ma")


def phone_shot(raw: Path, kind: str, title: str, sub: str, dest: Path) -> None:
    W, H, top = 1080, 1920, 322
    canvas = cloth(kind, W, H).convert("RGBA")
    d = ImageDraw.Draw(canvas)
    centered(d, 96, title, font(70, 800), CREAM, W)
    centered(d, 200, sub, font(38, 500), SOFT, W)
    shot = Image.open(raw).convert("RGB")
    sw = 820
    shot = shot.resize((sw, round(shot.height * sw / shot.width)), Image.LANCZOS)
    x, r, bottom = (W - sw) // 2, 58, top + shot.height
    for blur, alpha, dy in ((46, 170, 34), (10, 120, 6)):  # 천 위에 놓인 폰의 그림자
        sh = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        ImageDraw.Draw(sh).rounded_rectangle([x - 12, top - 12 + dy, x + sw + 12, bottom + 12 + dy], r + 12, fill=(8, 2, 0, alpha))
        canvas = Image.alpha_composite(canvas, sh.filter(ImageFilter.GaussianBlur(blur)))
    body = ImageDraw.Draw(canvas)
    body.rounded_rectangle([x - 12, top - 12, x + sw + 12, bottom + 12], r + 12, fill=(16, 14, 16, 255))
    mask = Image.new("L", shot.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, shot.width - 1, shot.height - 1], r, fill=255)
    canvas.paste(shot, (x, top), mask)
    canvas.convert("RGB").save(dest, optimize=True)


def wide(size: tuple[int, int], lines: list[tuple[int, int, str, tuple]], dest: Path) -> None:
    """울리는 소파에 이름을 얹는다. 글은 왼쪽 어둠에, 쿠션은 오른쪽에 온다."""
    W, H = size
    src = Image.open(WIDE).convert("RGB")
    w = round(W * .74)
    h = round(src.width * H / w)
    top = round(src.height * .335) - h // 2
    pic = src.crop((0, top, src.width, top + h)).resize((w, H), Image.LANCZOS).point(lambda v: min(255, int(255 * (v / 255) ** .86)))
    fade = Image.linear_gradient("L").rotate(90, expand=True).resize((w, H)).point(lambda v: min(255, int(v * 3.2)))
    im = Image.new("RGB", size, (9, 11, 21))
    im.paste(pic, (W - w + round(W * .17), 0), fade)  # 오른쪽 끝은 잘려 나간다
    d = ImageDraw.Draw(im)
    y = H * .5 - sum(s * 1.32 for s, _, _, _ in lines) / 2
    for s, weight, text, fill in lines:
        d.text((W * .07, y), text, font=font(s, weight), fill=fill)
        y += s * 1.32
    im.save(dest, optimize=True)


def page_art() -> None:
    """소개 페이지의 거실은 앱의 정지 그림 그대로다."""
    res = ROOT / "android/app/src/main/res/drawable-nodpi"
    (WEB / "room").mkdir(parents=True, exist_ok=True)
    for name in ("idle", "sent", "confirm", "ringing", "found"):
        shutil.copyfile(res / f"room_{name}.webp", WEB / "room" / f"{name}.webp")
    for name in ("den_call", "den_ringing"):
        shutil.copyfile(res / f"{name}.webp", WEB / "room" / f"{name}.webp")
    shutil.copyfile(res / "widget_bell.webp", WEB / "bell.webp")
    # 앱의 벽은 폰 너비에 맞춘 작은 그림이라, 넓은 화면에서 압축 무늬가 보이지 않게 다시 고르고 잔 알갱이를 얹는다.
    wall = Image.open(res / "wall_day.webp").convert("RGB")
    wall = wall.resize((1600, round(wall.height * 1600 / wall.width)), Image.LANCZOS).filter(ImageFilter.GaussianBlur(9))
    grain = Image.effect_noise(wall.size, 7).convert("L")
    Image.blend(wall, ImageChops.overlay(wall, Image.merge("RGB", [grain] * 3)), .5).save(WEB / "wall_day.webp", quality=86, method=6)
    cloth("indigo", 1600, 900).save(WEB / "cloth_indigo.webp", quality=82, method=6)


def main() -> None:
    if "--list" in sys.argv:
        return print(",".join(f"{s}@{k}" + ("@light" if s == "history" else "") for k in ("store", "hi") for s, *_ in SHOTS))
    page_art()
    if "--page" in sys.argv:
        return None
    shots = OUT / "phone-screenshots"
    shots.mkdir(parents=True, exist_ok=True)
    (WEB / "screens").mkdir(parents=True, exist_ok=True)
    raws = {(s, k): next(iter(RAW.glob(f"{s}@{k}*.png")), None) for s, *_ in SHOTS for k in ("store", "hi")}
    if missing := [f"{s}@{k}" for (s, k), p in raws.items() if p is None]:
        sys.exit(f"뜬 화면이 없음: {missing} (--list의 이름으로 ScreensTest를 먼저 돌린다)")
    for old in shots.glob("*.png"):
        old.unlink()
    for i, (state, kind, title, sub) in enumerate(SHOTS, 1):
        phone_shot(raws[state, "store"], kind, title, sub, shots / f"{i:02d}-{state}.png")
        Image.open(raws[state, "hi"]).convert("RGB").resize((540, 1170), Image.LANCZOS).save(WEB / "screens" / f"{PAGE[state]}.webp", quality=86, method=6)
    wide((1024, 500), [(104, 800, "포너디", CREAM), (34, 600, "벨을 누르면 가족 폰이 울립니다", SOFT)], OUT / "feature-graphic.png")
    wide((1200, 630), [(128, 800, "포너디", CREAM), (42, 600, "벨을 누르면 가족 폰이 울립니다", SOFT)], WEB / "og.png")
    print("done:", OUT, WEB)


if __name__ == "__main__":
    main()
