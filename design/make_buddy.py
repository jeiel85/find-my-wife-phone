"""소개 페이지에 쓰는 폰 캐릭터의 표정(docs/assets/buddy/*.svg)을 만든다.

    python design/make_buddy.py

앱은 같은 좌표로 코드에서 직접 그린다(android .../ui/Buddy.kt). 한쪽의 모양을 고치면 다른 쪽도 고친다.
"""
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "docs/assets/buddy"
NIGHT, MILK = "#23264A", "#FFF3E4"


def line(d: str, w: float, color: str = MILK) -> str:
    return f'<path d="{d}" stroke="{color}" stroke-width="{w}" fill="none" stroke-linecap="round"/>'


def eyes(r: float, x: float, y: float, droop: bool = False) -> str:
    o = ""
    for cx in (66, 138):
        o += f'<circle cx="{cx}" cy="112" r="{r}" fill="{MILK}"/><circle cx="{cx + x}" cy="{112 + y}" r="{r * .55:g}" fill="{NIGHT}"/><circle cx="{cx + x + 6}" cy="{105 + y}" r="{r * .17:g}" fill="#fff"/>'
        if droop:
            s = -1 if cx < 102 else 1
            o += f'<path d="M{cx - s * (r + 2)},{110 - r}H{cx + s * (r + 2)}V{145 - r}L{cx - s * (r + 2)},{115 - r}z" fill="{NIGHT}"/>'
    return o


FACES = {
    "peek": eyes(34, 11, 13) + line("M90 166q12 10 24 0", 7),
    "wait": eyes(34, 13, -6) + line("M92 170h20", 7),
    "call": eyes(36, 0, -14) + f'<ellipse cx="102" cy="176" rx="11" ry="13" fill="{MILK}"/>',
    "ring": eyes(36, 0, 0) + f'<path d="M74 164h56q7 0 6 7c-3 20-16 32-34 32s-31-12-34-32q-1-7 6-7z" fill="{MILK}"/><path d="M82 192c10-14 30-14 40 0-10 14-30 14-40 0z" fill="#FF6B5B"/>',
    "found": line("M42 122q22-32 46 0M116 122q22-32 46 0M76 158q26 26 52 0", 10) + '<g fill="#FF8C7E"><circle cx="44" cy="152" r="13"/><circle cx="160" cy="152" r="13"/></g>',
    "sleep": line("M44 116q22 20 44 0M116 116q22 20 44 0", 9) + f'<ellipse cx="102" cy="164" rx="7" ry="6" fill="{MILK}"/>',
    "sorry": eyes(33, 0, 10, droop=True) + line("M88 176q14-12 28 0", 7),
}


def buddy(mood: str) -> str:
    waves = line("M-26 92q-20 42 0 84M230 92q20 42 0 84", 13, "#FFB52E") + line("M-58 68q-34 66 0 132M262 68q34 66 0 132", 13, "#FFC75E") if mood == "ring" else ""
    return f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="-96 -6 396 324"><defs><linearGradient id="b" x1="0" y1="0" x2=".3" y2="1"><stop offset="0" stop-color="#FFF1E0"/><stop offset="1" stop-color="#F6CFB6"/></linearGradient></defs>{waves}<rect width="204" height="312" rx="52" fill="url(#b)"/>{line("M26 44q8-18 30-22", 9, "#fff")}<rect x="78" y="20" width="40" height="10" rx="5" fill="{NIGHT}"/><circle cx="130" cy="25" r="5.5" fill="{NIGHT}"/><rect x="18" y="46" width="168" height="234" rx="30" fill="{NIGHT}"/>{FACES[mood]}</svg>
'''


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name in FACES:
        (OUT / f"{name}.svg").write_text(buddy(name), encoding="utf-8", newline="\n")
    print("buddy written:", ", ".join(FACES))
