"""구운 빛들을 섞어 한 장에 늘어놓는다(눈으로 보고 빛의 세기를 정하는 용도).

쓰는 법: python tools/room/mix.py <구운 폴더> <나올.png> "night:1,hand:1*ffb070" "lamp:1" ...
  빛이름:세기[*색]   색은 그 빛에 입힐 sRGB. 앞에 phone= 을 붙이면 세로 화면(0.4615)으로 자른다.
"""
import os
import sys

import numpy as np
from PIL import Image

CACHE = {}


def load(folder, name):
    if name not in CACHE:
        CACHE[name] = np.load(os.path.join(folder, name + ".npy")).astype(np.float32)
    return CACHE[name]


def linear(hexa):
    c = np.array([int(hexa[i:i + 2], 16) for i in (0, 2, 4)], np.float32) / 255
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


def tone(x):
    """앱 셰이더의 끝 단계와 같은 곡선(Hable 계열 대신 단순한 ACES 근사)."""
    x = np.maximum(x, 0)
    x = x * (2.51 * x + 0.03) / (x * (2.43 * x + 0.59) + 0.14)
    return np.clip(x, 0, 1) ** (1 / 2.2)


def mix(folder, spec):
    out = 0
    for part in spec.split(","):
        name, rest = part.split(":")
        k, _, col = rest.partition("*")
        out = out + load(folder, name) * float(k) * (linear(col) if col else 1)
    return out


def main():
    folder, out = sys.argv[1:3]
    tiles = []
    for spec in sys.argv[3:]:
        phone = spec.startswith("phone=")
        im = tone(mix(folder, spec.removeprefix("phone=")))
        if phone:
            h, w = im.shape[:2]
            cw = int(h * 0.4615)
            im = im[:, (w - cw) // 2:(w - cw) // 2 + cw]
        tiles.append(im)
    h = max(t.shape[0] for t in tiles)
    gap = np.zeros((h, 6, 3), np.float32) + 0.5
    row = []
    for t in tiles:
        row += [t, gap]
    Image.fromarray((np.hstack(row[:-1]) * 255 + 0.5).astype(np.uint8)).save(out)


if __name__ == "__main__":
    main()
