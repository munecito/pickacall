"""Turns the drawings in graphics.html into Android drawings, res/drawable/pic_*.xml.

graphics.html stays the only place where a graphic is changed. Run: py design\\make-graphics.py
Edge is only used in the background, to read the finished page.
"""
import re
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = HERE.parent / "res" / "drawable"
EDGE = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"


def num(x):
    return f"{float(x):.3f}".rstrip("0").rstrip(".")


def ellipse(x, y, a, b):
    return f"M{num(x - a)},{num(y)}a{num(a)},{num(b)} 0 1,0 {num(2 * a)},0a{num(a)},{num(b)} 0 1,0 {num(-2 * a)},0z"


def rect(x, y, w, h, r):
    if not r:
        return f"M{num(x)},{num(y)}h{num(w)}v{num(h)}h{num(-w)}z"
    c = f"a{num(r)},{num(r)} 0 0 1 "
    return (f"M{num(x + r)},{num(y)}h{num(w - 2 * r)}{c}{num(r)},{num(r)}v{num(h - 2 * r)}{c}{num(-r)},{num(r)}"
            f"h{num(2 * r - w)}{c}{num(-r)},{num(-r)}v{num(2 * r - h)}{c}{num(r)},{num(-r)}z")


def shape(e):
    g = lambda k, d=None: float(e.get(k)) if e.get(k) is not None else d
    if e.tag == "circle":
        return ellipse(g("cx"), g("cy"), g("r"), g("r"))
    if e.tag == "ellipse":
        return ellipse(g("cx"), g("cy"), g("rx"), g("ry"))
    if e.tag == "rect":
        return rect(g("x", 0), g("y", 0), g("width"), g("height"), g("rx", 0))
    if e.tag == "path":
        return e.get("d")
    raise SystemExit(f"Unknown shape: {e.tag}")


def convert(e, pad):
    t = e.get("transform")
    if t:
        turn = re.fullmatch(r"rotate\(([-\d.]+) ([-\d.]+) ([-\d.]+)\)", t)
        if turn:
            attrs = 'android:rotation="{}" android:pivotX="{}" android:pivotY="{}"'.format(*map(num, turn.groups()))
        elif t == "translate(100 0) scale(-1 1)":
            attrs = 'android:scaleX="-1" android:pivotX="50"'
        else:
            raise SystemExit(f"Unknown transform: {t}")
        del e.attrib["transform"]
        return [f"{pad}<group {attrs}>"] + convert(e, pad + "    ") + [f"{pad}</group>"]
    if e.tag == "g":
        return [line for child in e for line in convert(child, pad)]
    paint = []
    if e.get("fill", "none") != "none":
        paint.append(f'android:fillColor="{e.get("fill")}"')
    if e.get("stroke"):
        paint.append(f'android:strokeColor="{e.get("stroke")}" android:strokeWidth="{num(e.get("stroke-width"))}" '
                     'android:strokeLineCap="round" android:strokeLineJoin="round"')
    return [f'{pad}<path android:pathData="{shape(e)}" {" ".join(paint)} />']


with tempfile.TemporaryDirectory() as profile:
    page = subprocess.run([EDGE, "--headless", "--disable-gpu", f"--user-data-dir={profile}", "--dump-dom",
                           (HERE / "graphics.html").as_uri() + "?page=1"], capture_output=True, encoding="utf-8", timeout=60).stdout
found = re.findall(r"<div>(<svg.*?</svg>)([A-Z][a-z]+)</div>", page, re.S)
if not found:
    raise SystemExit("No drawings found in the page.")
for old in OUT.glob("pic_*.xml"):
    old.unlink()
for svg, name in found:
    root = ET.fromstring(svg)
    lines = ['<!-- Made by design/make-graphics.py. Change design/graphics.html instead. -->',
             '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
             '    android:width="100dp" android:height="100dp" android:viewportWidth="100" android:viewportHeight="100">']
    for child in root:
        lines += convert(child, "    ")
    (OUT / f"pic_{name.lower()}.xml").write_text("\n".join(lines + ["</vector>", ""]), encoding="utf-8", newline="\n")
print(len(found), "drawings:", ", ".join(n for _, n in found))
