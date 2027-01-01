"""구운 빛을 앱이 읽는 모양으로 묶는다.

쓰는 법:  python tools/room/pack.py <home 폴더> <den 폴더> [세로 화소]

빛마다 sqrt(값 × 세기)로 접어 WebP로, 깊이는 가로로 이웃한 차이만 적은 반정밀도 실수로 담는다.
세기와 카메라는 room.json에 적는다. 셰이더가 그 값을 되돌려 선형으로 더한다.
"""
import json
import pathlib
import sys

import numpy as np
from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[2] / "android/app/src/main/assets/room"
# 이름: (세로 비율, WebP 품질). 숨은 폰의 빛은 번지기만 하므로 작게 담는다.
HOME = {"night": (1, 96), "lamp": (1, 98), "hand": (1, 98), "fill": (1, 93), "hide_cushion": (.5, 94), "hide_sofa": (.5, 94), "hide_tote": (.5, 94), "hide_blanket": (.5, 94)}
DEN = {"night": (.75, 95), "door": (.75, 95), "hand": (.75, 95), "self": (.75, 95), "fill": (.75, 93)}


# 이보다 밝은 곳은 앱이 쓰는 세기에서 어차피 하얗게 넘친다. 거기까지 담느라 어두운 곳의 결을 잃지 않는다.
WHITE = {"lamp": 1.3, "hand": 7.0, "self": 0.9, "door": 1.3, "hide_sofa": 2.2, "hide_tote": 1.1}


def shrink(a, h):
    w = round(a.shape[1] * h / a.shape[0])
    return np.stack([np.asarray(Image.fromarray(a[..., c]).resize((w, h), Image.LANCZOS)) for c in range(a.shape[2])], -1).clip(0)


def main():
    tall = int(sys.argv[3]) if len(sys.argv) > 3 else 2160
    OUT.mkdir(parents=True, exist_ok=True)
    meta = {}
    for name, src, passes in (("home", sys.argv[1], HOME), ("den", sys.argv[2], DEN)):
        src = pathlib.Path(src)
        cam = json.loads((src / "cam.json").read_text())
        gains = {}
        for p, (scale, q) in passes.items():
            a = np.load(src / f"{p}.npy").astype(np.float32)
            h = min(round(tall * scale), a.shape[0])
            a = shrink(a, h) if h != a.shape[0] else a
            top = float(np.percentile(a.max(-1), 99.93))
            top = min(top, WHITE.get(p, top))
            gains[p] = round(1 / max(top, 1e-4), 5)
            enc = np.sqrt((a * gains[p]).clip(0, 1))
            rng = np.random.default_rng(7)
            px = (enc * 255 + rng.random(enc.shape[:2])[..., None]).clip(0, 255).astype(np.uint8)
            f = OUT / f"{name}_{p}.webp"
            Image.fromarray(px).save(f, quality=q, method=6)
            print(f"{f.name:26s} {px.shape[1]}x{px.shape[0]} 세기 {gains[p]:8.3f} {f.stat().st_size >> 10} KB")
        pos = np.load(src / "depth.npy")
        h = min(tall // 2, pos.shape[0])
        step = pos.shape[0] / h
        iy = ((np.arange(h) + .5) * step).astype(int)
        w = round(pos.shape[1] / step)
        ix = ((np.arange(w) + .5) * step).astype(int)
        far = np.linalg.norm(pos - np.array(cam["eye"], np.float32), axis=-1)
        far[np.abs(pos).sum(-1) < 1e-6] = 12  # 아무것도 맞지 않은 곳
        bits = far[iy][:, ix].astype(np.float16).view(np.uint16).astype(np.int32)
        d = np.diff(bits, axis=1, prepend=0).astype(np.int16).astype("<i2")
        # 낮은 바이트와 높은 바이트를 따로 모으면 APK 압축이 훨씬 잘 먹는다.
        b = d.tobytes()
        (OUT / f"{name}_depth.bin").write_bytes(b[0::2] + b[1::2])
        meta[name] = {**cam, "gain": gains, "depth": [w, h], "aspect": round(pos.shape[1] / pos.shape[0], 5)}
        import zlib
        print(f"{name}_depth.bin {w}x{h} 압축 뒤 {len(zlib.compress(b[0::2] + b[1::2], 9)) >> 10} KB, 거리 {far.min():.2f}..{far.max():.2f} m")
    (OUT / "room.json").write_text(json.dumps(meta, separators=(",", ":")), encoding="utf8")
    print("모두", sum(f.stat().st_size for f in OUT.iterdir()) >> 10, "KB")


main()
