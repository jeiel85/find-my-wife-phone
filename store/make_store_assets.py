"""스토어 그림과 소개 페이지의 화면 그림을 만든다.

    cd android && ./gradlew :app:testGithubDebugUnitTest --tests '*ScreensTest*' -Papp.version=<버전> -Pshots=<아래 SHOTS>
    python store/make_store_assets.py          # android/app/build/shots 의 화면으로 만든다
    python store/make_store_assets.py --list   # -Pshots에 넘길 이름

화면은 앱의 코드가 PC에서 그린 것이고(ScreensTest), 폰이나 에뮬레이터가 필요 없다. 이름과 위치는 DemoActivity의 견본이다.

나오는 것
  store/ko-KR/feature-graphic.png          1024x500
  store/ko-KR/phone-screenshots/NN-*.png   1080x1920 (Play는 긴 변이 짧은 변의 두 배를 넘으면 받지 않는다)
  docs/assets/screens/*.webp               540x1170
  docs/assets/og.png                       1200x630
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "store/ko-KR"
WEB = ROOT / "docs/assets"
RAW = ROOT / "android/app/build/shots"
ICON = ROOT / "design/icon/front.png"  # 소파 틈에서 내다보는 폰(바탕 없음)
SANS = ROOT / "android/app/src/main/res/font/ponerdi_sans.ttf"
# 바탕: 위 색, 아래 색, 제목, 설명
BACK = {
    "lilac": ((205, 213, 255), (236, 239, 255), (31, 34, 53), (72, 78, 110)),
    "coral": ((255, 128, 112), (232, 80, 62), (255, 255, 255), (255, 255, 255)),
    "navy": ((62, 72, 158), (30, 34, 80), (255, 255, 255), (214, 219, 255)),
}

# (화면, 바탕, 제목, 설명). 찾는 폰은 연보라, 찾아지는 폰은 그 화면과 다른 짙은 색 위에 놓는다.
SHOTS = [
    ("idle", "coral", "한 번 누르면 울립니다", "무음이나 진동이어도 알람 소리로 울립니다"),
    ("nearby", "lilac", "가까워지면 알려 줍니다", "울리는 동안 블루투스로 거리를 어림합니다"),
    ("alert-countdown", "lilac", "10초 안에 거절할 수 있습니다", "받는 사람이 먼저 알고 고릅니다"),
    ("alert-ringing", "navy", "찾으면 한 번만 누르세요", "볼륨과 방해 금지 설정은 원래대로 돌아갑니다"),
    ("found", "lilac", "찾으면 바로 알려 줍니다", "상대가 누른 ‘찾았어요’가 내 화면에 보입니다"),
    ("located", "navy", "위치는 한 번만, 지도로 받습니다", "받는 사람이 정한 대로만 보냅니다"),
    ("history", "lilac", "누가 언제 찾았는지 남습니다", "받은 요청 기록은 지울 수 없습니다"),
]
# 소개 페이지에 쓰는 이름
PAGE = {"idle": "home", "nearby": "ringing", "found": "found", "located": "map", "alert-countdown": "countdown", "alert-ringing": "found-me", "history": "history"}


def font(size: int, weight: int) -> ImageFont.FreeTypeFont:
    f = ImageFont.truetype(str(SANS), size)
    f.set_variation_by_axes([weight])
    return f


def back(kind: str, w: int, h: int) -> Image.Image:
    top, bottom, _, _ = BACK[kind]
    return Image.composite(Image.new("RGB", (w, h), bottom), Image.new("RGB", (w, h), top), Image.linear_gradient("L").resize((w, h)))


def centered(d: ImageDraw.ImageDraw, y: int, text: str, f, fill, w: int) -> None:
    if d.textlength(text, font=f) > w - 80:
        sys.exit(f"글이 그림보다 넓음: {text}")
    d.text((w / 2, y), text, font=f, fill=fill, anchor="ma")


def phone_shot(raw: Path, kind: str, title: str, sub: str, dest: Path) -> None:
    W, H, top = 1080, 1920, 322
    canvas = back(kind, W, H).convert("RGBA")
    d = ImageDraw.Draw(canvas)
    centered(d, 96, title, font(70, 800), BACK[kind][2], W)
    centered(d, 200, sub, font(38, 500), BACK[kind][3], W)
    shot = Image.open(raw).convert("RGB")
    sw = 820
    shot = shot.resize((sw, round(shot.height * sw / shot.width)), Image.LANCZOS)
    x, r, bottom = (W - sw) // 2, 58, top + shot.height
    for blur, alpha, dy in ((46, 90, 34), (10, 50, 6)):
        sh = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        ImageDraw.Draw(sh).rounded_rectangle([x - 12, top - 12 + dy, x + sw + 12, bottom + 12 + dy], r + 12, fill=(20, 22, 60, alpha))
        canvas = Image.alpha_composite(canvas, sh.filter(ImageFilter.GaussianBlur(blur)))
    body = ImageDraw.Draw(canvas)
    body.rounded_rectangle([x - 12, top - 12, x + sw + 12, bottom + 12], r + 12, fill=(35, 38, 74, 255))
    mask = Image.new("L", shot.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, shot.width - 1, shot.height - 1], r, fill=255)
    canvas.paste(shot, (x, top), mask)
    canvas.convert("RGB").save(dest, optimize=True)


def wide(size: tuple[int, int], lines: list[tuple[int, int, str]], dest: Path) -> None:
    """왼쪽에 이름, 오른쪽에 소파 틈의 폰."""
    W, H = size
    im = back("coral", W, H)
    art = Image.open(ICON).convert("RGBA")
    art = art.crop(art.getbbox())
    h = round(H * .78)
    art = art.resize((round(art.width * h / art.height), h), Image.LANCZOS)
    im.paste(art, (W - art.width - round(W * .07), (H - h) // 2), art)
    d = ImageDraw.Draw(im)
    y = H * .5 - sum(s * 1.32 for s, _, _ in lines) / 2
    for s, weight, text in lines:
        d.text((W * .07, y), text, font=font(s, weight), fill=(255, 255, 255))
        y += s * 1.32
    im.save(dest, optimize=True)


def main() -> None:
    if "--list" in sys.argv:
        return print(",".join(f"{s}@{k}" for k in ("store", "hi") for s, *_ in SHOTS))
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
    wide((1024, 500), [(104, 800, "포너디"), (33, 600, "한 번 누르면 가족 폰이 울립니다")], OUT / "feature-graphic.png")
    wide((1200, 630), [(128, 800, "포너디"), (35, 600, "한 번 누르면 가족 폰이 울립니다")], WEB / "og.png")
    print("done:", OUT, WEB)


if __name__ == "__main__":
    main()
