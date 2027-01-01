"""앱에 넣을 글꼴을 만든다: Pretendard(SIL OFL 1.1) 가변 글꼴에서 쓸 글자만 남긴다.

쓰는 법:  python tools/font/make.py <PretendardVariable.ttf>

KS X 1001 한글 2,350자와 로마자·숫자·문장부호를 담는다. 이름에 든 드문 글자는 안드로이드가
시스템 글꼴로 대신 그린다. OFL의 예약 이름 규칙에 따라 고친 글꼴의 이름은 바꾼다.
"""
import pathlib
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables._g_l_y_f import Glyph

OUT = pathlib.Path(__file__).resolve().parents[2] / "android/app/src/main/res/font/ponerdi_sans.ttf"
WEB = pathlib.Path(__file__).resolve().parents[2] / "docs/assets/ponerdi_sans.woff2"
NAME = "Ponerdi Sans"


def main():
    han = [bytes((a, b)).decode("euc-kr") for a in range(0xB0, 0xC9) for b in range(0xA1, 0xFF)]
    keep = set(map(ord, han)) | set(range(0x20, 0x7F)) | set(range(0xA0, 0x100)) | set(range(0x3131, 0x3164))
    keep |= set(map(ord, "‘’“”–—…·•→←↑↓−×÷≈≤≥°′″₩€※「」『』《》〈〉、。"))
    o = subset.Options()
    o.layout_features = ["kern", "liga", "calt", "ccmp", "locl", "mark", "mkmk", "tnum"]
    o.name_IDs = ["*"]
    o.notdef_outline = True
    o.hinting = False
    f = TTFont(sys.argv[1])
    s = subset.Subsetter(o)
    s.populate(unicodes=keep)
    s.subset(f)
    for n in f["name"].names:
        t = n.toUnicode()
        if n.nameID in (1, 3, 4, 6, 16, 18, 21, 25) and "pretendard" in t.lower():
            n.string = NAME.replace(" ", "") if n.nameID in (3, 6, 25) else NAME
    # 낱말을 묶는 보이지 않는 문자(U+2060, ui/Components.kt의 Words). 글꼴에 없으면 글자마다 다른 글꼴로 넘어갔다 온다.
    f.setGlyphOrder(f.getGlyphOrder() + ["joiner"])
    f["glyf"]["joiner"], f["hmtx"]["joiner"], f["gvar"].variations["joiner"] = Glyph(), (0, 0), []
    for t in f["cmap"].tables:
        if t.isUnicode():
            t.cmap[0x2060] = "joiner"
    OUT.parent.mkdir(parents=True, exist_ok=True)
    f.save(OUT)
    f.flavor = "woff2"  # 소개 페이지용
    f.save(WEB)
    print(OUT.name, OUT.stat().st_size >> 10, "KB", len(f.getBestCmap()), "글자")


main()
