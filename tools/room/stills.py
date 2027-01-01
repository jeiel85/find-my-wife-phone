"""셰이더가 그린 방을 그대로 떠서 앱의 정지 그림(res/drawable-nodpi)으로 둔다.

쓰는 법:  python tools/room/stills.py [벽 빛을 구운 폴더]
          python tools/room/stills.py --hires     스토어와 소개 페이지에 쓸 큰 그림(build/room/hires, 저장소에 넣지 않음)

장면의 값은 앱의 연출이 직접 낸 것이다: 먼저 StageStillsTest를 돌려 android/app/build/room/stills.json을 만든다.
  room_*, den_*  장면이 준비되기 전이나 그릴 수 없는 기기에서 대신 보이는 그림
  past_*         기록 줄에 거는 작은 방
  widget_bell    홈 화면 위젯의 바탕
  wall_*         나머지 화면의 벽(인자로 render.py가 cam_wall로 구운 night, lamp, fill .npy 폴더를 줄 때만)
"""
import json
import pathlib
import sys
import tempfile

import numpy as np
from PIL import Image

import mix
import preview

OUT = preview.ROOT / "android/app/src/main/res/drawable-nodpi"
STILLS = preview.ROOT / "android/app/build/room/stills.json"
SIZE, PAST = (630, 1365), 216
HIRES = preview.ROOT / "android/app/build/room/hires/drawable-nodpi"
BIG = (1080, 2340)


def sheet(shots, size, folder):
    """한 줄로 그려서 칸마다 잘라 돌려준다."""
    png = pathlib.Path(folder) / "s.png"
    if not preview.draw(png, shots, size, cols=len(shots)):
        sys.exit("그리지 못함")
    im = Image.open(png).convert("RGB")
    return [im.crop((i * size[0], 0, (i + 1) * size[0], size[1])) for i in range(len(shots))]


def hires():
    """-Pshots로 화면을 뜰 때만 정지 그림 자리를 대신하는 큰 그림. 울리는 장면은 가까이 찾기가 켜진 것이다."""
    HIRES.mkdir(parents=True, exist_ok=True)
    all_ = json.loads(STILLS.read_text(encoding="utf8"))
    names = {k: k for k in ("room_idle", "room_sent", "room_confirm", "room_found", "den_call", "den_ringing")} | {"room_ringing": "store_near"}
    with tempfile.TemporaryDirectory() as t:
        for name, shot in names.items():
            sheet([all_[shot]], BIG, t)[0].save(HIRES / f"{name}.webp", quality=94, method=4)
        sheet([all_["store_wide"]], (2048, 1000), t)[0].save(HIRES.parent / "wide.png")
    print("큰 그림", len(names) + 1)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    made = {}
    if STILLS.exists():
        all_ = json.loads(STILLS.read_text(encoding="utf8"))
        with tempfile.TemporaryDirectory() as t:
            big = [k for k in all_ if k.startswith(("room_", "den_"))]
            for i in range(0, len(big), 4):
                made.update(zip(big[i:i + 4], sheet([all_[k] for k in big[i:i + 4]], SIZE, t)))
            made["widget_bell"] = sheet([all_["widget_bell"]], (480, 480), t)[0]
            small = [k for k in all_ if k.startswith("past_")]
            # 두 배로 그려 줄이면 작은 그림에서도 벨과 폰이 또렷하다.
            made.update((k, im.resize((PAST, PAST), Image.LANCZOS)) for k, im in zip(small, sheet([all_[k] for k in small], (PAST * 2, PAST * 2), t)))
    if len(sys.argv) > 1:
        for name, spec in {"wall_night": "night:.15*c4ccf4,lamp:.03", "wall_day": "fill:1.02*fff0da,night:3.6*ffcf96,lamp:.10"}.items():
            a = mix.tone(mix.mix(sys.argv[1], spec))
            a = a[:int(a.shape[0] * .92)]  # 아래쪽 소파 등받이는 글 뒤에 오지 않게 자른다
            a = a + np.random.default_rng(4).uniform(-.5, .5, a.shape) / 255
            made[name] = Image.fromarray((np.clip(a, 0, 1) * 255 + .5).astype(np.uint8))
    for k, im in made.items():
        f = OUT / f"{k}.webp"
        im.save(f, quality=90 if k.startswith("wall") else 84, method=6)
        print(f"{f.name} {im.size} {f.stat().st_size >> 10}KB")


if __name__ == "__main__":
    hires() if "--hires" in sys.argv else main()
