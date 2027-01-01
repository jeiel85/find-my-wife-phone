"""앱이 쓰는 거실 셰이더를 PC 그래픽카드로 그려 한 장에 늘어놓는다.

쓰는 법:  python tools/room/preview.py <나올.png> <장면.json> [칸너비x칸높이] [한 줄에 몇 칸]

장면.json은 preview.js가 읽는 값의 목록이다. 앱의 연출(scene/Stage.kt)이 낸 값을 그대로 받으려면
StageStillsTest가 쓰는 build/room/stills.json을 넘긴다.
LIMIT초를 넘기거나 여유 램이 LEAST MB 아래로 내려가면 여기서 띄운 크롬만 끄고 멈춘다.
"""
import base64
import ctypes
import json
import math
import pathlib
import subprocess
import sys
import tempfile
import time

ROOT = pathlib.Path(__file__).resolve().parents[2]
ROOM = ROOT / "android/app/src/main/assets/room"
FONT = ROOT / "android/app/src/main/res/font"
CHROME = r"C:\Program Files\Google\Chrome\Application\chrome.exe"
LIMIT, LEAST = 55, 1500


def free_mb():
    class M(ctypes.Structure):
        _fields_ = [("n", ctypes.c_ulong), ("load", ctypes.c_ulong)] + [(k, ctypes.c_ulonglong) for k in ("total", "avail", "tp", "ap", "tv", "av", "ex")]
    m = M()
    m.n = ctypes.sizeof(M)
    ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(m))
    return m.avail >> 20


def draw(out, shots, size=(540, 1170), cols=4, css=""):
    out = pathlib.Path(out).resolve()
    if free_mb() < LEAST + 500:
        sys.exit(f"여유 램이 {free_mb()}MB뿐이라 그리지 않음")
    cols = min(len(shots), cols)
    rows = math.ceil(len(shots) / cols)
    sizes = [s.get("size", size) for s in shots]
    w, h = max(s[0] for s in sizes), max(s[1] for s in sizes)
    used = {s["room"] for s in shots}
    files = [f for f in ROOM.iterdir() if f.stem.split("_")[0] in used]
    pics = "".join(f'<img id="{f.name}" src="{f.as_uri()}" style="display:none">' for f in files if f.suffix == ".webp")
    bins = {f.name: base64.b64encode(f.read_bytes()).decode() for f in files if f.suffix == ".bin"}
    faces = "".join(f"@font-face{{font-family:{f.stem};src:url('{f.as_uri()}');font-weight:100 900}}" for f in FONT.glob("*.?tf")) if FONT.exists() else ""
    html = (f"<meta charset=utf8><style>*{{margin:0;box-sizing:border-box}}body{{background:#000;width:{cols * w}px;font-size:0}}"
            f".shot{{position:relative;display:inline-block;overflow:hidden;vertical-align:top}}.ui{{position:absolute;inset:0}}"
            f"pre{{color:#f66;font:14px monospace;white-space:pre-wrap}}{faces}{css}</style><body>{pics}<script>"
            f"const BIN={json.dumps(bins)},ROOM={(ROOM / 'room.json').read_text(encoding='utf8')},SHOTS={json.dumps(shots)},SIZE={json.dumps(size)},"
            f"FRAG={json.dumps((ROOM / 'room.frag').read_text(encoding='utf8'))};{pathlib.Path(__file__).with_name('preview.js').read_text(encoding='utf8')}</script>")
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as t:
        p = pathlib.Path(t) / "p.html"
        p.write_text(html, encoding="utf8")
        out.unlink(missing_ok=True)
        start, low, why = time.time(), free_mb(), ""
        r = subprocess.Popen([CHROME, "--headless=new", "--use-angle=d3d11", "--ignore-gpu-blocklist", "--force-high-performance-gpu", "--hide-scrollbars", "--no-first-run", "--disable-extensions",
                              "--allow-file-access-from-files", f"--user-data-dir={t}/u", f"--window-size={cols * w},{rows * h}", "--virtual-time-budget=20000", "--timeout=45000", f"--screenshot={out}", p.as_uri()],
                             stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        while r.poll() is None and not why:
            time.sleep(.3)
            now = free_mb()
            low = min(low, now)
            if time.time() - start > LIMIT:
                why = "시간을 넘김"
            elif now < LEAST:
                why = f"여유 램 {now}MB"
        if why:
            subprocess.run(["taskkill", "/F", "/T", "/PID", str(r.pid)], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        print(f"{time.time() - start:.0f}초, 가장 적었던 여유 램 {low}MB", why)
        return not why and out.exists()


if __name__ == "__main__":
    look = pathlib.Path(sys.argv[2]).with_suffix(".css")
    size = tuple(map(int, sys.argv[3].split("x"))) if len(sys.argv) > 3 else (540, 1170)
    ok = draw(sys.argv[1], json.loads(pathlib.Path(sys.argv[2]).read_text(encoding="utf8")), size, int(sys.argv[4]) if len(sys.argv) > 4 else 4,
              look.read_text(encoding="utf8") if look.exists() else "")
    sys.exit(0 if ok else 1)
