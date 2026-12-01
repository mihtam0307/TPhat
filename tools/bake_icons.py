#!/usr/bin/env python3
"""
Vẽ icon vector (lưới 24x24, nét 2, đầu nét bo tròn) rồi nướng thành ảnh -> assets/tphat/icons/icons_a.png (ô 32px)
và icons_b.png (ô 64px). Thứ tự ô = thứ tự khai báo trong enum Icons.java. Icon màu trắng, mod tô màu lúc vẽ.

Chạy:  python3 tools/bake_icons.py   (cần Pillow)
"""
import math
import os
import re

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT = os.path.join(ROOT, "src/main/resources/assets/tphat/icons")
ENUM = os.path.join(ROOT, "src/main/java/com/tphat/ui/Icons.java")

S = 512
U = S / 24.0
COLS = 8
LEVELS = 24


def P(p):
    return (p[0] * U, p[1] * U)


def quad(p0, p1, p2, n=18):
    return [((1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t * t * p2[0],
             (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t * t * p2[1]) for t in [i / n for i in range(n + 1)]]


def rounded(pts, r, closed=False):
    """Đường gấp khúc với góc bo tròn bán kính r."""
    n = len(pts)
    out = []
    for i in range(n):
        p = pts[i]
        if not closed and (i == 0 or i == n - 1):
            out.append(p)
            continue
        a, b = pts[i - 1], pts[(i + 1) % n]
        da, db = math.dist(p, a), math.dist(p, b)
        rr = min(r, da / 2, db / 2)
        pa = (p[0] + (a[0] - p[0]) / da * rr, p[1] + (a[1] - p[1]) / da * rr)
        pb = (p[0] + (b[0] - p[0]) / db * rr, p[1] + (b[1] - p[1]) / db * rr)
        out += quad(pa, p, pb)
    if closed:
        out.append(out[0])
    return out


class Ic:
    def __init__(self):
        self.im = Image.new("L", (S, S), 0)
        self.d = ImageDraw.Draw(self.im)

    def dot(self, p, r):
        x, y = P(p)
        self.d.ellipse([x - r * U, y - r * U, x + r * U, y + r * U], fill=255)

    def line(self, pts, w=2.0):
        for a, b in zip(pts, pts[1:]):
            self.d.line([P(a), P(b)], fill=255, width=max(1, int(w * U)))
        for p in pts:
            self.dot(p, w / 2)

    def circle(self, c, r, w=2.0, fill=False):
        if fill:
            self.dot(c, r)
        else:
            x, y = P(c)
            self.d.ellipse([x - r * U, y - r * U, x + r * U, y + r * U], outline=255, width=max(1, int(w * U)))

    def arc(self, c, r, a0, a1, w=2.0):
        steps = max(8, int(abs(a1 - a0) / 4))
        pts = [(c[0] + r * math.cos(math.radians(a0 + (a1 - a0) * i / steps)),
                c[1] + r * math.sin(math.radians(a0 + (a1 - a0) * i / steps))) for i in range(steps + 1)]
        self.line(pts, w)
        return pts

    def poly(self, pts, fill=True, w=2.0, r=0.0):
        if r > 0:
            pts = rounded(pts, r, closed=True)
        if fill:
            self.d.polygon([P(p) for p in pts], fill=255)
        if not fill or w > 0:
            self.line(pts + ([pts[0]] if pts[0] != pts[-1] else []), w)

    def rrect(self, x, y, w, h, r, fill=False, sw=2.0):
        pts = [(x, y), (x + w, y), (x + w, y + h), (x, y + h)]
        self.poly(pts, fill=fill, w=0 if fill else sw, r=r)
        if fill:
            self.poly(pts, fill=True, w=0, r=r)

    def path(self, pts, r=0.0, w=2.0, closed=False):
        if r > 0:
            pts = rounded(pts, r, closed)
        elif closed:
            pts = pts + [pts[0]]
        self.line(pts, w)

    def arrow(self, tip, direction, size=3.2, w=2.0):
        a = math.atan2(direction[1], direction[0])
        for s in (-1, 1):
            b = a + math.pi + s * math.radians(40)
            self.line([tip, (tip[0] + size * math.cos(b), tip[1] + size * math.sin(b))], w)


def star(cx, cy, ro, ri, n=5, rot=-90):
    pts = []
    for i in range(n * 2):
        r = ro if i % 2 == 0 else ri
        a = math.radians(rot + i * 180 / n)
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return pts


def ICONS():
    d = {}

    def icon(name):
        def deco(f):
            d[name] = f
            return f
        return deco

    @icon("SEARCH")
    def _(g):
        g.circle((10.5, 10.5), 6.8)
        g.line([(15.6, 15.6), (20.5, 20.5)], 2.4)

    @icon("HOME")
    def _(g):
        g.path([(3, 11), (12, 3.2), (21, 11)], 1.2)
        g.path([(5.5, 9.5), (5.5, 20.5), (18.5, 20.5), (18.5, 9.5)], 1.6)
        g.path([(10, 20.5), (10, 14.5), (14, 14.5), (14, 20.5)], 0.8)

    @icon("CHART")
    def _(g):
        g.line([(5.5, 20), (5.5, 13)], 3)
        g.line([(12, 20), (12, 4.5)], 3)
        g.line([(18.5, 20), (18.5, 9)], 3)

    @icon("NOTE")
    def _(g):
        g.circle((7, 18), 3, fill=True)
        g.circle((17, 16), 3, fill=True)
        g.line([(10, 18), (10, 6)], 2)
        g.line([(20, 16), (20, 4)], 2)
        g.poly([(10, 6.2), (20, 3.8), (20, 7.4), (10, 9.8)], fill=True, w=0)

    @icon("LIST")
    def _(g):
        for y in (6, 12, 18):
            g.line([(9, y), (21, y)], 2)
            g.circle((4.5, y), 1.4, fill=True)

    @icon("HEART")
    def _(g):
        pts = []
        for i in range(120):
            t = math.pi * 2 * i / 120
            x = 16 * math.sin(t) ** 3
            y = 13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)
            pts.append((12 + x * 0.6, 11.4 - y * 0.6))
        g.poly(pts, fill=True, w=1.2)

    @icon("PLUS")
    def _(g):
        g.line([(12, 5), (12, 19)], 2.4)
        g.line([(5, 12), (19, 12)], 2.4)

    @icon("GEAR")
    def _(g):
        for i in range(8):
            a = math.radians(i * 45)
            g.line([(12 + 6.6 * math.cos(a), 12 + 6.6 * math.sin(a)), (12 + 9.6 * math.cos(a), 12 + 9.6 * math.sin(a))], 3.2)
        g.circle((12, 12), 6.6, 2.4)
        g.circle((12, 12), 2.8, 2.0)

    @icon("LOCK")
    def _(g):
        g.rrect(5, 11, 14, 10, 2.4)
        g.path([(8, 11), (8, 7.5)], 0, 2)
        g.arc((12, 7.5), 4, 180, 360)
        g.line([(16, 7.5), (16, 11)], 2)
        g.circle((12, 16), 1.3, fill=True)

    @icon("SLIDERS")
    def _(g):
        for y, x in ((6, 8), (12, 16), (18, 10)):
            g.line([(3.5, y), (20.5, y)], 2)
        for y, x in ((6, 8), (12, 16), (18, 10)):
            g.circle((x, y), 3, fill=True)

    @icon("DOWNLOAD")
    def _(g):
        g.line([(12, 4), (12, 15)], 2.2)
        g.path([(7, 10.5), (12, 15.5), (17, 10.5)], 0.6, 2.2)
        g.line([(5, 20), (19, 20)], 2.2)

    @icon("CLOSE")
    def _(g):
        g.line([(6, 6), (18, 18)], 2.4)
        g.line([(18, 6), (6, 18)], 2.4)

    @icon("PALETTE")
    def _(g):
        g.circle((12, 12), 9)
        for p in ((8, 10), (12, 7), (16, 10), (8.2, 15)):
            g.circle(p, 1.4, fill=True)

    @icon("ISLAND")
    def _(g):
        g.rrect(3, 8, 18, 8, 4)
        g.circle((8, 12), 1.5, fill=True)
        g.line([(13, 12), (17.5, 12)], 1.6)

    @icon("LYRIC")
    def _(g):
        g.line([(4.5, 6), (19.5, 6)], 2)
        g.line([(4.5, 11), (14.5, 11)], 2)
        g.line([(4.5, 16), (18, 16)], 2)
        g.circle((19, 20), 1.4, fill=True)

    @icon("PAW")
    def _(g):
        for p in ((6, 11), (10, 6.5), (14, 6.5), (18, 11)):
            g.circle(p, 2.2, fill=True)
        g.poly([(12, 11.5), (17, 16.5), (15.5, 20.5), (12, 19.2), (8.5, 20.5), (7, 16.5)], fill=True, w=2, r=2)

    @icon("CHAT")
    def _(g):
        g.rrect(3, 4, 18, 13, 3.4)
        g.path([(8, 17), (8, 21), (12.5, 17)], 0.3, 2)

    @icon("WAVE")
    def _(g):
        for x, a, b in ((4, 10, 14), (8, 6, 18), (12, 3, 21), (16, 7, 17), (20, 10, 14)):
            g.line([(x, a), (x, b)], 2.2)

    @icon("USER")
    def _(g):
        g.circle((12, 8), 4.2)
        g.arc((12, 21), 8, 180, 360)

    @icon("SHIELD")
    def _(g):
        g.poly([(12, 2.8), (20, 5.8), (20, 12), (17.5, 16.5), (12, 21.2), (6.5, 16.5), (4, 12), (4, 5.8)], fill=False, w=2, r=2.2)

    @icon("INFO")
    def _(g):
        g.circle((12, 12), 9)
        g.line([(12, 11), (12, 17)], 2.2)
        g.circle((12, 7.6), 1.3, fill=True)

    @icon("PLAY")
    def _(g):
        g.poly([(7.5, 4.8), (19, 12), (7.5, 19.2)], fill=True, w=2, r=1.6)

    @icon("PAUSE")
    def _(g):
        g.rrect(6, 4.5, 4, 15, 1.4, fill=True)
        g.rrect(14, 4.5, 4, 15, 1.4, fill=True)

    @icon("PREV")
    def _(g):
        g.poly([(19, 5.5), (9, 12), (19, 18.5)], fill=True, w=2, r=1.4)
        g.rrect(5, 5, 3, 14, 1.2, fill=True)

    @icon("NEXT")
    def _(g):
        g.poly([(5, 5.5), (15, 12), (5, 18.5)], fill=True, w=2, r=1.4)
        g.rrect(16, 5, 3, 14, 1.2, fill=True)

    @icon("REPEAT")
    def _(g):
        g.path([(3, 12), (3, 5.5), (20, 5.5)], 3.5)
        g.path([(21, 12), (21, 18.5), (4, 18.5)], 3.5)
        g.path([(17, 1.8), (20.8, 5.5), (17, 9.2)], 0.4)
        g.path([(7, 22.2), (3.2, 18.5), (7, 14.8)], 0.4)

    @icon("SHUFFLE")
    def _(g):
        g.path([(16, 3.5), (20.5, 3.5), (20.5, 8)], 0.3)
        g.line([(4, 20), (20.5, 3.5)], 2)
        g.path([(20.5, 16), (20.5, 20.5), (16, 20.5)], 0.3)
        g.line([(14.5, 14.5), (20.5, 20.5)], 2)
        g.line([(4, 4), (9, 9)], 2)

    @icon("VOL")
    def _(g):
        g.poly([(3.5, 9.5), (8, 9.5), (13, 5), (13, 19), (8, 14.5), (3.5, 14.5)], fill=True, w=1.6, r=1)
        g.arc((13, 12), 5, -45, 45)
        g.arc((13, 12), 8.6, -48, 48)

    @icon("FOLDER")
    def _(g):
        g.poly([(3, 19), (3, 5.5), (9, 5.5), (11.5, 8.5), (21, 8.5), (21, 19)], fill=False, w=2, r=1.8)

    @icon("LINK")
    def _(g):
        for cx, cy in ((8.6, 15.4), (15.4, 8.6)):
            L, W = 6.2, 2.9
            pts = []
            for a in range(0, 360, 6):
                ar = math.radians(a)
                x, y = math.cos(ar), math.sin(ar)
                pts.append((x * (L * 0.5 + W * 0.5 * (1 if x >= 0 else -1) * 0 + W * 0) , y * W))
            # viên nhộng: hai nửa tròn + hai cạnh
            cap = []
            for a in range(-90, 91, 10):
                cap.append((L / 2 + W * math.cos(math.radians(a)), W * math.sin(math.radians(a))))
            for a in range(90, 271, 10):
                cap.append((-L / 2 + W * math.cos(math.radians(a)), W * math.sin(math.radians(a))))
            cap.append(cap[0])
            rot = math.radians(-45)
            pr = [(cx + x * math.cos(rot) - y * math.sin(rot), cy + x * math.sin(rot) + y * math.cos(rot)) for x, y in cap]
            g.line(pr, 2)

    @icon("SPARK")
    def _(g):
        g.poly([(12, 2), (14.3, 9.7), (22, 12), (14.3, 14.3), (12, 22), (9.7, 14.3), (2, 12), (9.7, 9.7)], fill=True, w=1.2, r=1)

    @icon("GRID")
    def _(g):
        for x, y in ((4, 4), (13.5, 4), (4, 13.5), (13.5, 13.5)):
            g.rrect(x, y, 6.5, 6.5, 1.8)

    @icon("MOVE")
    def _(g):
        g.line([(12, 3.5), (12, 20.5)], 2)
        g.line([(3.5, 12), (20.5, 12)], 2)
        g.arrow((12, 3), (0, -1))
        g.arrow((12, 21), (0, 1))
        g.arrow((3, 12), (-1, 0))
        g.arrow((21, 12), (1, 0))

    @icon("CLOUD")
    def _(g):
        circles = [((8.2, 14.6), 5.3), ((13.4, 10.6), 6.0), ((18.6, 15.4), 4.4)]
        base = 20.0
        for ci, (c, r) in enumerate(circles):
            pts = []
            for a in range(0, 360, 2):
                x, y = c[0] + r * math.cos(math.radians(a)), c[1] + r * math.sin(math.radians(a))
                if y > base or (ci == 1 and y > 14.0):
                    continue
                if any(math.dist((x, y), c2) < r2 - 0.25 for j, (c2, r2) in enumerate(circles) if j != ci):
                    continue
                pts.append((x, y))
            for p in pts:
                g.dot(p, 1.0)
        g.line([(8.2, base - 0.0), (18.6, base - 0.0)], 2)

    @icon("DISC")
    def _(g):
        g.circle((12, 12), 9)
        g.circle((12, 12), 2.6, fill=True)
        g.arc((12, 12), 5.6, 200, 280, 1.4)

    @icon("BELL")
    def _(g):
        g.arc((12, 9), 6, 180, 360)
        g.line([(6, 9), (5.2, 14), (3.6, 17)], 2)
        g.line([(18, 9), (18.8, 14), (20.4, 17)], 2)
        g.line([(3.6, 17), (20.4, 17)], 2)
        g.arc((12, 19.6), 2, 0, 180)

    @icon("TEXT")
    def _(g):
        g.line([(5, 6), (19, 6)], 2.4)
        g.line([(12, 6), (12, 19)], 2.4)
        g.line([(9, 19), (15, 19)], 2)

    @icon("EYE")
    def _(g):
        up = quad((2.5, 12), (12, 3), (21.5, 12))
        dn = quad((2.5, 12), (12, 21), (21.5, 12))
        g.line(up, 2)
        g.line(dn, 2)
        g.circle((12, 12), 3.2)

    @icon("BRIGHT")
    def _(g):
        g.circle((12, 12), 4.2)
        for i in range(8):
            a = math.radians(i * 45)
            g.line([(12 + 7.4 * math.cos(a), 12 + 7.4 * math.sin(a)), (12 + 9.8 * math.cos(a), 12 + 9.8 * math.sin(a))], 2)

    @icon("LAYERS")
    def _(g):
        g.poly([(12, 3.2), (21, 8), (12, 12.8), (3, 8)], fill=False, w=2, r=0.8)
        g.path([(3, 12.2), (12, 17), (21, 12.2)], 0.8)
        g.path([(3, 16.2), (12, 21), (21, 16.2)], 0.8)

    @icon("FRAME")
    def _(g):
        for pts in ([(3, 8.5), (3, 3), (8.5, 3)], [(15.5, 3), (21, 3), (21, 8.5)],
                    [(21, 15.5), (21, 21), (15.5, 21)], [(8.5, 21), (3, 21), (3, 15.5)]):
            g.path(pts, 1.0)

    @icon("SYNC")
    def _(g):
        a = g.arc((12, 12), 8, 200, 330)
        g.arrow(a[-1], (a[-1][0] - a[-2][0], a[-1][1] - a[-2][1]))
        b = g.arc((12, 12), 8, 20, 150)
        g.arrow(b[-1], (b[-1][0] - b[-2][0], b[-1][1] - b[-2][1]))

    @icon("PC")
    def _(g):
        g.rrect(3, 4, 18, 12, 2.2)
        g.line([(12, 16.5), (12, 20)], 2)
        g.line([(7.5, 20.2), (16.5, 20.2)], 2)

    @icon("DRAG")
    def _(g):
        for y in (7, 12, 17):
            g.line([(5, y), (19, y)], 2.2)

    @icon("TRASH")
    def _(g):
        g.line([(3.5, 6.2), (20.5, 6.2)], 2)
        g.path([(9, 6.2), (9, 3.6), (15, 3.6), (15, 6.2)], 0.6)
        g.path([(5.8, 6.5), (6.8, 20.2), (17.2, 20.2), (18.2, 6.5)], 1.2)
        g.line([(10, 10.5), (10, 16)], 1.8)
        g.line([(14, 10.5), (14, 16)], 1.8)

    @icon("EDIT")
    def _(g):
        g.poly([(4, 20), (5.2, 14.8), (16, 4), (20, 8), (9.2, 18.8)], fill=False, w=2, r=0.8)
        g.line([(14, 6), (18, 10)], 2)

    @icon("STAR")
    def _(g):
        g.poly(star(12, 12.6, 9.6, 4.2), fill=True, w=1.6, r=0.9)

    return d


def names():
    src = open(ENUM, encoding="utf-8").read()
    body = src[src.index("{") + 1:]
    return re.findall(r"^\s{4}([A-Z0-9_]+)\(", body, re.M)


def quantize(im):
    step = 255.0 / (LEVELS - 1)
    idx = im.point(lambda a: int(round(a / step)))
    pal = Image.new("P", im.size)
    pal.putdata(list(idx.tobytes()))
    pal.putpalette([255, 255, 255] * 256)
    trans = bytes(min(255, int(round(i * step))) for i in range(LEVELS)) + bytes([255] * (256 - LEVELS))
    return pal, trans


def main():
    os.makedirs(OUT, exist_ok=True)
    order = names()
    defs = ICONS()
    missing = [n for n in order if n not in defs]
    if missing:
        raise SystemExit("Chưa vẽ icon: " + ", ".join(missing))
    rows = math.ceil(len(order) / COLS)
    for key, cell in (("a", 32), ("b", 64)):
        atlas = Image.new("L", (COLS * cell, rows * cell), 0)
        for i, n in enumerate(order):
            g = Ic()
            defs[n](g)
            im = g.im.resize((cell, cell), Image.LANCZOS)
            atlas.paste(im, ((i % COLS) * cell, (i // COLS) * cell))
        pal, trans = quantize(atlas)
        pal.save(os.path.join(OUT, f"icons_{key}.png"), optimize=True, transparency=trans)
        print(f"icons_{key}.png {atlas.size}  {len(order)} icon, {os.path.getsize(os.path.join(OUT, f'icons_{key}.png')) // 1024} KB")
    with open(os.path.join(OUT, "icons.txt"), "w") as f:
        f.write(f"{COLS}\n" + "\n".join(order))


if __name__ == "__main__":
    main()
