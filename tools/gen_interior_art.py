#!/usr/bin/env python3
"""
Learn Magic — Hearthglen interiors art generator.

Produces (into assets/art/interior/):
  * 5 theme tilesheets (8 tiles each: 4 floor variants + wall + wall variant + wainscot + top cap)
  * common pieces: windows, moon shaft, front door, doormat, sconce, hanging lamp, rugs, rune ring
  * furniture / decor for the shop, forge, library, school and training hall
  * two new NPC sprites (librarian, trainer)
and a preview sheet tools/preview_interior.png.

Run:  python tools/gen_interior_art.py
"""
import os
import random
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "assets", "art", "interior")
os.makedirs(OUT, exist_ok=True)


def hx(s, a=255):
    if isinstance(s, tuple):
        return s if len(s) == 4 else (s[0], s[1], s[2], a)
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


OUTL = "#181420"


def new(w, h):
    return Image.new("RGBA", (w, h), (0, 0, 0, 0))


def save(img, name):
    img.save(os.path.join(OUT, name))


def rect(d, x0, y0, x1, y1, fill, outline=None):
    if outline:
        d.rectangle([x0, y0, x1, y1], fill=hx(outline))
        d.rectangle([x0 + 1, y0 + 1, x1 - 1, y1 - 1], fill=hx(fill))
    else:
        d.rectangle([x0, y0, x1, y1], fill=fill if isinstance(fill, tuple) else hx(fill))


def speckle(d, x0, y0, x1, y1, light, dark, n, seed, p=0.5):
    rnd = random.Random(seed)
    for _ in range(n):
        x = rnd.randint(x0, x1)
        y = rnd.randint(y0, y1)
        d.point((x, y), fill=hx(light) if rnd.random() < p else hx(dark))


# ===========================================================================
# TILESHEETS
# ===========================================================================
def t_planks(base, light, dark, seam, hi, seed, v, vertical=False):
    """Horizontal wooden boards: two 8 px boards per tile, soft grain, sparse end joints."""
    im = new(16, 16)
    d = ImageDraw.Draw(im)
    rnd = random.Random(seed)
    d.rectangle([0, 0, 15, 15], fill=hx(base))
    for bi, (y0, y1) in enumerate(((0, 7), (8, 15))):
        # gentle per-board tint variation
        if (v + bi) % 2 == 1:
            for yy in range(y0 + 1, y1):
                for xx in range(16):
                    if rnd.random() < 0.22:
                        d.point((xx, yy), fill=hx(light) if rnd.random() < 0.45 else hx(dark))
        d.line([(0, y0), (15, y0)], fill=hx(hi))
        d.line([(0, y1), (15, y1)], fill=hx(seam))
        # grain streaks
        for _ in range(3):
            gy = y0 + rnd.randint(2, 5)
            gx = rnd.randint(0, 10)
            gl = rnd.randint(2, 4)
            d.line([(gx, gy), (min(15, gx + gl), gy)], fill=hx(dark) if rnd.random() < 0.6 else hx(light))
        # end joint: only on one board per tile, position varies per variant
        if (v + bi) % 2 == 0:
            jx = (v * 5 + bi * 7 + 3) % 16
            d.line([(jx, y0 + 1), (jx, y1 - 1)], fill=hx(seam))
            d.line([((jx + 1) % 16, y0 + 1), ((jx + 1) % 16, y1 - 1)], fill=hx(light) if gx_ok(v) else hx(dark))
    if v == 2:
        d.ellipse([5, 3, 8, 6], outline=hx(seam))
        d.point((6, 4), fill=hx(seam))
    return im


def gx_ok(v):
    return v in (0, 3)


def t_flag(base, light, dark, grout, seed, v, accent=None):
    """Stone slabs 16x16 with grout on the tile borders."""
    im = new(16, 16)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], fill=hx(grout))
    rnd = random.Random(seed)
    if v == 0:
        rect(d, 0, 0, 6, 7, base)
        rect(d, 8, 0, 15, 7, base)
        rect(d, 0, 9, 15, 15, base)
    elif v == 1:
        rect(d, 0, 0, 15, 5, base)
        rect(d, 0, 7, 6, 15, base)
        rect(d, 8, 7, 15, 15, base)
    elif v == 2:
        rect(d, 0, 0, 15, 7, base)
        rect(d, 0, 9, 7, 15, base)
        rect(d, 9, 9, 15, 15, base)
    else:
        rect(d, 0, 0, 15, 15, accent or base)
        rect(d, 2, 2, 13, 13, base)
        d.rectangle([2, 2, 13, 13], outline=hx(light))
    for _ in range(10):
        x = rnd.randint(1, 14)
        y = rnd.randint(1, 14)
        if im.getpixel((x, y)) != hx(grout) and im.getpixel((x, y))[3] > 0:
            d.point((x, y), fill=hx(light) if rnd.random() < 0.5 else hx(dark))
    # top-left bevel highlight
    for (x, y) in ((1, 1), (9, 1), (1, 10), (9, 8)):
        d.point((x, y), fill=hx(light))
    return im


def t_brick(base, light, dark, mortar, seed, v, wainscot=False):
    im = new(16, 16)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], fill=hx(mortar))
    rnd = random.Random(seed)
    for row in range(4):
        y0 = row * 4
        off = 0 if (row + v) % 2 == 0 else 8
        for bx in (-off, -off + 8):
            d.rectangle([bx + 1, y0 + 1, bx + 6, y0 + 3], fill=hx(base))
            d.point((bx + 1, y0 + 1), fill=hx(light))
            if rnd.random() < 0.4:
                d.point((bx + rnd.randint(2, 5), y0 + 2), fill=hx(dark))
    if wainscot:
        d.rectangle([0, 0, 15, 2], fill=hx(light))
        d.line([(0, 3), (15, 3)], fill=hx(OUTL))
        for x in range(0, 16, 4):
            d.line([(x, 6), (x, 15)], fill=hx(dark))
        d.rectangle([0, 0, 15, 15], outline=hx(dark))
    return im


def t_plaster(base, light, dark, seed, v, timber=None, wainscot=None):
    """Calm plaster wall: subtle stipple, optional faint wall-paper stripe, optional wooden wainscot."""
    im = new(16, 16)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], fill=hx(base))
    rnd = random.Random(seed)
    for _ in range(7):
        x = rnd.randrange(16)
        y = rnd.randrange(16)
        d.point((x, y), fill=hx(light) if rnd.random() < 0.5 else hx(dark))
    if v == 1:
        # subtle vertical stripe / panel seam, no harsh grid
        d.line([(0, 0), (0, 15)], fill=hx(dark))
        d.line([(1, 0), (1, 15)], fill=hx(light))
        d.line([(8, 3), (8, 12)], fill=hx(dark))
    else:
        # soft horizontal dado line at the very bottom of the tile
        d.line([(0, 14), (15, 14)], fill=hx(dark))
        d.line([(0, 15), (15, 15)], fill=hx(light))
    if wainscot:
        wb, wl, wd = wainscot
        d.rectangle([0, 6, 15, 15], fill=hx(OUTL))
        d.rectangle([0, 6, 15, 7], fill=hx(wl))
        d.rectangle([0, 8, 15, 15], fill=hx(wb))
        for x in (3, 11):
            d.line([(x, 9), (x, 14)], fill=hx(wd))
        d.point((4, 10), fill=hx(wl))
        d.line([(1, 14), (14, 14)], fill=hx(wd))
    return im


def t_cap(base, light, dark):
    im = new(16, 16)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 15, 15], fill=hx(base))
    d.line([(0, 2), (15, 2)], fill=hx(light))
    d.line([(0, 3), (15, 3)], fill=hx(light))
    d.line([(0, 12), (15, 12)], fill=hx(dark))
    d.rectangle([0, 13, 15, 15], fill=hx(dark))
    for x in (4, 12):
        d.line([(x, 4), (x, 11)], fill=hx(dark))
    return im


def build_tiles(theme):
    T = 16
    sheet = Image.new("RGBA", (T *8, T), (0, 0, 0, 0))
    tiles = []
    if theme == "shop":
        tiles = [t_planks("#8f6040", "#ad7a52", "#6e4830", "#472c1c", "#c49264", 11, v) for v in range(4)]
        tiles.append(t_plaster("#d9c7a5", "#eadcc0", "#bfa983", 21, 0))
        tiles.append(t_plaster("#d6c29e", "#e8d8b8", "#bba47f", 22, 1))
        tiles.append(t_plaster("#d3bf9a", "#e6d6b6", "#b39b74", 23, 0,
                               wainscot=("#7d5538", "#a2784c", "#563925")))
        tiles.append(t_cap("#5a3a26", "#8a5f3c", "#3c2619"))
    elif theme == "forge":
        tiles = [t_flag("#5a5464", "#736c80", "#3f3a4a", "#28222f", 31, v) for v in range(4)]
        tiles.append(t_brick("#57505e", "#71697c", "#3d3746", "#221d29", 41, 0))
        tiles.append(t_brick("#524b59", "#6c6478", "#393343", "#221d29", 42, 1))
        tiles.append(t_brick("#463f4e", "#61596f", "#2f2938", "#1a1622", 43, 0, wainscot=True))
        tiles.append(t_cap("#2c2832", "#4a4452", "#1a1620"))
    elif theme == "library":
        tiles = [t_planks("#5b3f2d", "#77553e", "#402b1f", "#281910", "#8f6a4c", 51, v) for v in range(4)]
        tiles.append(t_plaster("#453d66", "#574d82", "#30294c", 61, 0))
        tiles.append(t_plaster("#423a62", "#544a7e", "#2d2646", 62, 1))
        tiles.append(t_plaster("#3a3357", "#4d4374", "#272140", 63, 0,
                               wainscot=("#4a3426", "#6e5038", "#2f2016")))
        tiles.append(t_cap("#231c36", "#3a3158", "#141020"))
    elif theme == "school":
        tiles = [t_flag("#66657d", "#82809c", "#4b4a62", "#32304a", 71, v) for v in range(4)]
        tiles.append(t_plaster("#7a7894", "#918fae", "#605e7c", 81, 0))
        tiles.append(t_plaster("#767490", "#8d8baa", "#5c5a78", 82, 1))
        tiles.append(t_plaster("#6a6885", "#8280a0", "#514f6b", 83, 0,
                               wainscot=("#514f6a", "#74728f", "#35334c")))
        tiles.append(t_cap("#34324a", "#55536e", "#1f1d30"))
    elif theme == "training":
        tiles = [t_planks("#9a6d45", "#b98a5c", "#77512f", "#4c311e", "#d0a270", 91, v) for v in range(4)]
        tiles.append(t_plaster("#cdb590", "#e2cca8", "#ab916c", 101, 0))
        tiles.append(t_plaster("#c9b089", "#dec7a2", "#a78d68", 102, 1))
        tiles.append(t_plaster("#bfa57e", "#d4bc96", "#9c8260", 103, 0,
                               wainscot=("#7a5536", "#9c7248", "#523622")))
        tiles.append(t_cap("#53381f", "#7d5734", "#32200f"))
    for i, t in enumerate(tiles):
        sheet.paste(t, (i * T, 0))
    save(sheet, theme + "_tiles.png")


# ===========================================================================
# SHARED PIECES
# ===========================================================================
def build_window_arch():
    w, h = 32, 50
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # stone frame with arch
    d.rectangle([2, 8, 29, 49], fill=hx(OUTL))
    d.pieslice([2, 2, 29, 30], 180, 360, fill=hx(OUTL))
    d.rectangle([3, 9, 28, 48], fill=hx("#6f6c80"))
    d.pieslice([3, 3, 28, 29], 180, 360, fill=hx("#6f6c80"))
    d.arc([3, 3, 28, 29], 185, 265, fill=hx("#9895ab"), width=2)
    d.line([(4, 12), (4, 47)], fill=hx("#9895ab"))
    # night glass
    d.rectangle([7, 13, 24, 44], fill=hx(OUTL))
    d.pieslice([7, 7, 24, 26], 180, 360, fill=hx(OUTL))
    d.rectangle([8, 14, 23, 43], fill=hx("#141a38"))
    d.pieslice([8, 8, 23, 25], 180, 360, fill=hx("#141a38"))
    # gradient sky (lower part of the glass is a bit lighter)
    for y in range(26, 44):
        for x in range(8, 24):
            if (x + y) % 4 != 0:
                d.point((x, y), fill=hx("#1c2750"))
            else:
                d.point((x, y), fill=hx("#232f5e"))
    d.ellipse([15, 14, 21, 20], fill=hx("#f2e9c9"))
    d.ellipse([17, 13, 23, 19], fill=hx("#141a38"))
    for (sx, sy) in ((10, 17), (12, 30), (20, 28), (11, 38), (19, 36), (21, 22)):
        d.point((sx, sy), fill=hx("#cfe0ff"))
    # frame bars
    d.line([(16, 9), (16, 43)], fill=hx(OUTL))
    d.line([(17, 9), (17, 43)], fill=hx("#8a6a48"))
    d.line([(8, 28), (23, 28)], fill=hx(OUTL))
    d.line([(8, 29), (23, 29)], fill=hx("#8a6a48"))
    # sill
    d.rectangle([0, 45, 31, 49], fill=hx(OUTL))
    d.rectangle([1, 46, 30, 47], fill=hx("#9a97ad"))
    d.line([(2, 48), (29, 48)], fill=hx("#4c4a5c"))
    save(im, "window_arch.png")


def build_window_wide():
    w, h = 44, 40
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([2, 2, 41, 36], fill=hx(OUTL))
    d.rectangle([3, 3, 40, 35], fill=hx("#7a5536"))
    d.line([(4, 4), (39, 4)], fill=hx("#a87b52"))
    d.rectangle([7, 7, 36, 32], fill=hx(OUTL))
    d.rectangle([8, 8, 35, 31], fill=hx("#131a36"))
    for y in range(18, 31):
        for x in range(8, 36):
            if (x + y) % 3 == 0:
                d.point((x, y), fill=hx("#1e2a55"))
    d.ellipse([24, 11, 31, 18], fill=hx("#f2e9c9"))
    d.ellipse([27, 10, 34, 17], fill=hx("#131a36"))
    for (sx, sy) in ((11, 12), (13, 24), (18, 27), (33, 26), (16, 15), (22, 22)):
        d.point((sx, sy), fill=hx("#cfe0ff"))
    d.line([(21, 8), (21, 31)], fill=hx(OUTL))
    d.line([(22, 8), (22, 31)], fill=hx("#8a6a48"))
    d.line([(8, 19), (35, 19)], fill=hx(OUTL))
    d.line([(8, 20), (35, 20)], fill=hx("#8a6a48"))
    # sill + tiny plant pot
    d.rectangle([0, 35, 43, 39], fill=hx(OUTL))
    d.rectangle([1, 36, 42, 37], fill=hx("#a87b52"))
    d.rectangle([4, 30, 9, 35], fill=hx(OUTL))
    d.rectangle([5, 31, 8, 34], fill=hx("#a1503a"))
    d.point((6, 29), fill=hx("#5f9a70"))
    d.point((7, 28), fill=hx("#5f9a70"))
    d.point((5, 29), fill=hx("#7ab88a"))
    save(im, "window_wide.png")


def build_window_small():
    w, h = 24, 32
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([2, 2, 21, 28], fill=hx(OUTL))
    d.rectangle([3, 3, 20, 27], fill=hx("#5b596a"))
    d.line([(4, 4), (19, 4)], fill=hx("#908ea2"))
    d.rectangle([6, 6, 17, 24], fill=hx(OUTL))
    d.rectangle([7, 7, 16, 23], fill=hx("#131a36"))
    for y in range(16, 23):
        for x in range(7, 17):
            if (x * 2 + y) % 5 == 0:
                d.point((x, y), fill=hx("#1e2a55"))
    d.point((10, 10), fill=hx("#cfe0ff"))
    d.point((13, 14), fill=hx("#cfe0ff"))
    d.point((9, 18), fill=hx("#cfe0ff"))
    d.line([(12, 7), (12, 23)], fill=hx(OUTL))
    d.line([(7, 15), (16, 15)], fill=hx(OUTL))
    d.rectangle([1, 25, 22, 29], fill=hx(OUTL))
    d.rectangle([2, 26, 21, 27], fill=hx("#7d7b8e"))
    save(im, "window_small.png")


def build_moon_shaft():
    # translucent blue parallelogram: top right under a window, leaning left to the floor
    w, h = 64, 132
    im = new(w, h)
    px = im.load()
    for y in range(h):
        t = y / (h - 1.0)
        # band bounds at this row (top = small, bottom = wide)
        top_x0, top_x1 = 30, 50
        bot_x0, bot_x1 = 4, 44
        x0 = top_x0 + (bot_x0 - top_x0) * t
        x1 = top_x1 + (bot_x1 - top_x1) * t
        a = int(70 * (0.35 + 0.65 * t))
        for x in range(max(0, int(x0)), min(w, int(x1) + 1)):
            edge = min(x - x0, x1 - x)
            aa = a if edge > 2 else int(a * 0.6)
            # subtle vertical light rays
            if ((x * 3 + y) % 17) < 2:
                aa = int(aa * 0.7)
            px[x, y] = hx("#8fb4ff", aa)
    save(im, "moon_shaft.png")


def build_rugs():
    # red ornate carpet 96x44
    w, h = 96, 44
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, w - 1, h - 1], fill=hx("#3a1c22"))
    d.rectangle([2, 2, w - 3, h - 3], fill=hx("#6e2b32"))
    d.rectangle([4, 4, w - 5, h - 5], outline=hx("#c9963f"), width=1)
    d.rectangle([8, 8, w - 9, h - 9], fill=hx("#8c3a3c"))
    for cx in range(22, w - 12, 18):
        d.polygon([(cx, 12), (cx + 6, 22), (cx, 32), (cx - 6, 22)], outline=hx("#e2b45a"))
        d.polygon([(cx, 17), (cx + 3, 22), (cx, 27), (cx - 3, 22)], fill=hx("#4a2430"))
    for x in range(6, w - 6, 6):
        d.point((x, 6), fill=hx("#e2b45a"))
        d.point((x, h - 6), fill=hx("#e2b45a"))
    # fringe
    for x in range(2, w - 2, 3):
        d.point((x, 0), fill=hx("#d9c7a5"))
        d.point((x, h - 1), fill=hx("#d9c7a5"))
    save(im, "rug_red.png")

    # teal/cream rug 72x40
    w, h = 72, 40
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, w - 1, h - 1], fill=hx("#1f3438"))
    d.rectangle([2, 2, w - 3, h - 3], fill=hx("#3f6a66"))
    d.rectangle([5, 5, w - 6, h - 6], fill=hx("#d9c7a5"))
    d.rectangle([8, 8, w - 9, h - 9], fill=hx("#4f7d78"))
    for cx in range(20, w - 10, 16):
        d.rectangle([cx - 3, 13, cx + 3, 26], fill=hx("#e7d2a8"))
        d.rectangle([cx - 1, 15, cx + 1, 24], fill=hx("#8c3a3c"))
    for x in range(4, w - 4, 4):
        d.point((x, 3), fill=hx("#e7d2a8"))
        d.point((x, h - 4), fill=hx("#e7d2a8"))
    save(im, "rug_teal.png")


def build_runering():
    # flat glowing rune circle for the school floor (104x64)
    w, h = 104, 64
    im = new(w, h)
    d = ImageDraw.Draw(im)
    cx, cy = w // 2, h // 2
    d.ellipse([cx - 46, cy - 27, cx + 46, cy + 27], fill=hx("#2f3550", 120))
    d.ellipse([cx - 46, cy - 27, cx + 46, cy + 27], outline=hx("#8f8cff", 190))
    d.ellipse([cx - 40, cy - 23, cx + 40, cy + 23], outline=hx("#c9b46a", 200))
    d.ellipse([cx - 24, cy - 14, cx + 24, cy + 14], outline=hx("#8f8cff", 190))
    # triangle + diamonds (rune geometry)
    pts = [(cx, cy - 20), (cx + 21, cy + 12), (cx - 21, cy + 12)]
    d.line(pts + [pts[0]], fill=hx("#b9a4ff", 220), width=2)
    pts2 = [(cx, cy + 20), (cx + 21, cy - 12), (cx - 21, cy - 12)]
    d.line(pts2 + [pts2[0]], fill=hx("#b9a4ff", 180))
    d.ellipse([cx - 3, cy - 2, cx + 3, cy + 4], fill=hx("#f3ecff", 230))
    # rune ticks around the ring
    for k in range(12):
        ang = k * 3.14159 / 6
        import math
        x0 = cx + math.cos(ang) * 43
        y0 = cy + math.sin(ang) * 25
        x1 = cx + math.cos(ang) * 38
        y1 = cy + math.sin(ang) * 22
        d.line([(x0, y0), (x1, y1)], fill=hx("#e2d39a", 200))
    save(im, "runering.png")


def build_door_front():
    # inside view of the entrance: dark doorway in the front wall with an open wooden door
    w, h = 40, 30
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([2, 0, 37, 29], fill=hx(OUTL))
    d.rectangle([4, 2, 35, 29], fill=hx("#6f4c32"))
    d.line([(5, 3), (34, 3)], fill=hx("#a2784c"))
    d.rectangle([2, 0, 6, 29], fill=hx(OUTL))
    d.rectangle([33, 0, 37, 29], fill=hx(OUTL))
    d.rectangle([3, 2, 5, 29], fill=hx("#5b3c26"))
    d.rectangle([34, 2, 36, 29], fill=hx("#5b3c26"))
    # opening: night street glimpse
    d.rectangle([8, 3, 31, 29], fill=hx(OUTL))
    d.rectangle([9, 4, 30, 29], fill=hx("#1a2144"))
    d.rectangle([9, 21, 30, 29], fill=hx("#3a3d5c"))
    for x in range(10, 30, 5):
        d.line([(x, 22), (x, 29)], fill=hx("#2a2d48"))
    d.line([(10, 25), (29, 25)], fill=hx("#2a2d48"))
    d.ellipse([22, 7, 27, 12], fill=hx("#f2e9c9"))
    d.point((13, 9), fill=hx("#cfe0ff"))
    d.point((17, 14), fill=hx("#cfe0ff"))
    # open door leaf folded to the left
    d.polygon([(9, 4), (15, 7), (15, 29), (9, 29)], fill=hx(OUTL))
    d.polygon([(10, 6), (14, 8), (14, 28), (10, 28)], fill=hx("#8a6544"))
    d.line([(12, 8), (12, 28)], fill=hx("#5c3f28"))
    d.point((13, 18), fill=hx("#e2b45a"))
    # floor light spill
    d.rectangle([8, 0, 31, 2], fill=hx(OUTL))
    save(im, "door_front.png")


def build_mat():
    w, h = 44, 16
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([1, 1, 42, 14], fill=hx(OUTL))
    d.rectangle([3, 3, 40, 12], fill=hx("#7a5a3a"))
    for x in range(5, 40, 4):
        d.line([(x, 3), (x, 12)], fill=hx("#5c3f28"))
        d.point((x + 1, 6), fill=hx("#9a7250"))
    d.rectangle([1, 13, 42, 15], fill=hx("#c9963f"))
    save(im, "mat.png")


def build_sconce():
    w, h = 10, 18
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([4, 8, 5, 16], fill=hx(OUTL))
    d.point((4, 9), fill=hx("#6a6472"))
    d.rectangle([2, 14, 7, 16], fill=hx(OUTL))
    d.rectangle([3, 15, 6, 15], fill=hx("#8a7a52"))
    # candle
    d.rectangle([3, 4, 6, 9], fill=hx(OUTL))
    d.rectangle([4, 5, 5, 8], fill=hx("#e7d2a8"))
    # flame
    d.rectangle([4, 1, 5, 3], fill=hx("#ff9a3d"))
    d.point((4, 1), fill=hx("#ffe08a"))
    d.point((5, 2), fill=hx("#fff3c9"))
    save(im, "sconce.png")


def build_hanging_lamp():
    w, h = 22, 78
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # chain from ceiling to shade
    for y in range(0, 48, 4):
        d.point((11, y), fill=hx(OUTL))
        d.point((10, y + 1), fill=hx("#8a8698"))
        d.point((12, y + 2), fill=hx("#5a5666"))
    # shade
    d.polygon([(4, 52), (18, 52), (15, 46), (7, 46)], fill=hx(OUTL))
    d.polygon([(5, 51), (17, 51), (15, 47), (7, 47)], fill=hx("#3a3540"))
    d.line([(7, 47), (15, 47)], fill=hx("#6a6472"))
    # lantern
    d.rectangle([6, 52, 16, 70], fill=hx(OUTL))
    d.rectangle([7, 53, 15, 69], fill=hx("#ffd27a"))
    d.rectangle([9, 55, 13, 66], fill=hx("#fff0b4"))
    d.rectangle([10, 57, 12, 63], fill=hx("#fffbe6"))
    d.line([(11, 53), (11, 69)], fill=hx("#a5662f"))
    d.rectangle([5, 70, 17, 73], fill=hx(OUTL))
    d.rectangle([6, 70, 16, 71], fill=hx("#4a4452"))
    d.rectangle([9, 73, 13, 76], fill=hx(OUTL))
    d.point((11, 74), fill=hx("#8a8698"))
    save(im, "hanging_lamp.png")


# ===========================================================================
# SHOP
# ===========================================================================
def build_shop():
    # counter 104x38
    w, h = 104, 38
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # goods on top (sitting on the counter board at y=10..13)
    # scales at left
    d.rectangle([10, 4, 22, 10], fill=hx(OUTL))
    d.rectangle([11, 5, 21, 9], fill=hx("#c9a25c"))
    d.rectangle([15, 2, 17, 5], fill=hx(OUTL))
    d.line([(10, 2), (22, 2)], fill=hx(OUTL))
    d.line([(11, 3), (21, 3)], fill=hx("#e2c078"))
    d.point((12, 1), fill=hx("#e2b45a"))
    d.point((20, 1), fill=hx("#e2b45a"))
    # apple basket at center-left
    d.rectangle([28, 4, 44, 10], fill=hx(OUTL))
    d.rectangle([29, 5, 43, 9], fill=hx("#8a5c38"))
    for cx, cy, cc in ((32, 4, "#c8453a"), (36, 3, "#d95a45"), (40, 4, "#c8453a"), (38, 5, "#e0704f")):
        d.rectangle([cx - 1, cy - 1, cx + 1, cy + 1], fill=hx(OUTL))
        d.point((cx, cy), fill=hx(cc))
    # bread + cloth at right
    d.ellipse([50, 4, 62, 10], fill=hx(OUTL))
    d.ellipse([51, 5, 61, 9], fill=hx("#d9a052"))
    d.point((54, 6), fill=hx("#f3d27a"))
    d.point((58, 6), fill=hx("#f3d27a"))
    d.rectangle([68, 5, 86, 10], fill=hx(OUTL))
    d.rectangle([69, 6, 85, 9], fill=hx("#3f7d7a"))
    d.line([(72, 6), (72, 9)], fill=hx("#e7d2a8"))
    d.line([(78, 6), (78, 9)], fill=hx("#e7d2a8"))
    d.line([(83, 6), (83, 9)], fill=hx("#e7d2a8"))
    # counter top board
    d.rectangle([0, 10, 103, 16], fill=hx(OUTL))
    d.rectangle([1, 11, 102, 15], fill=hx("#9a6d49"))
    d.line([(2, 11), (101, 11)], fill=hx("#c29362"))
    d.line([(2, 15), (101, 15)], fill=hx("#6a4630"))
    # counter front body
    d.rectangle([2, 16, 101, 37], fill=hx(OUTL))
    d.rectangle([4, 17, 99, 36], fill=hx("#7d5538"))
    d.line([(4, 18), (99, 18)], fill=hx("#5a3a24"))
    for x in range(10, 96, 15):
        d.rectangle([x, 20, x + 11, 33], fill=hx("#6a4630"))
        d.rectangle([x, 20, x + 11, 20], fill=hx("#9a6d49"))
        d.rectangle([x, 33, x + 11, 33], fill=hx("#4c3122"))
        d.point((x + 5, 26), fill=hx("#e2b45a"))
    d.rectangle([4, 34, 99, 36], fill=hx("#5a3a24"))
    save(im, "shop_counter.png")

    # big shelves 124x64
    w, h = 124, 64
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 123, 63], fill=hx(OUTL))
    d.rectangle([2, 2, 121, 63], fill=hx("#5c3d27"))
    d.rectangle([3, 3, 120, 8], fill=hx("#7d5538"))
    d.line([(4, 3), (119, 3)], fill=hx("#a2784c"))
    rnd = random.Random(7)
    goods = [["#c8453a", "#d95a45", "#e2b45a", "#7a5aa6", "#4f8fa6", "#eadfc2"],
             ["#d9a052", "#f3d27a", "#c29362", "#8a6544", "#eadfc2", "#e0704f"],
             ["#3f7d7a", "#7ab88a", "#4f8fa6", "#e7d2a8", "#c8453a", "#e2b45a"],
             ["#7a5aa6", "#9d8cff", "#4f8fa6", "#e2b45a", "#c8453a", "#eadfc2"]]
    for row in range(4):
        sy = 12 + row * 13
        # shelf board
        d.rectangle([4, sy + 7, 119, sy + 9], fill=hx(OUTL))
        d.rectangle([5, sy + 7, 118, sy + 7], fill=hx("#a2784c"))
        x = 8
        while x < 112:
            kind = rnd.randrange(4)
            wdt = rnd.choice([4, 5, 6, 7])
            cc = goods[row][rnd.randrange(len(goods[row]))]
            if kind == 0:  # jar / bottle
                d.rectangle([x, sy - 1, x + wdt - 1, sy + 6], fill=hx(OUTL))
                d.rectangle([x + 1, sy, x + wdt - 2, sy + 5], fill=hx(cc))
                d.rectangle([x + 1, sy - 2, x + wdt - 2, sy - 1], fill=hx(OUTL))
                d.point((x + 1, sy + 1), fill=hx("#fff3c9"))
            elif kind == 1:  # box / package
                d.rectangle([x, sy - 2, x + wdt - 1, sy + 6], fill=hx(OUTL))
                d.rectangle([x + 1, sy - 1, x + wdt - 2, sy + 5], fill=hx(cc))
                d.line([(x + 1, sy + 1), (x + wdt - 2, sy + 1)], fill=hx("#fff3c9", 120))
            elif kind == 2:  # bread loaf
                d.ellipse([x, sy + 1, x + wdt + 1, sy + 6], fill=hx(OUTL))
                d.ellipse([x + 1, sy + 2, x + wdt, sy + 5], fill=hx(cc))
                d.point((x + 2, sy + 3), fill=hx("#fff0b4"))
            else:  # round fruit pile
                for k in range(3):
                    d.rectangle([x + k, sy + 2 + (k % 2), x + k + 2, sy + 5 + (k % 2)], fill=hx(OUTL))
                    d.point((x + k + 1, sy + 3 + (k % 2)), fill=hx(cc))
            x += wdt + rnd.choice([2, 3, 4])
    save(im, "shop_shelves.png")

    # small hearth 52x62 (plaster + wood mantel + pot)
    w, h = 52, 62
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([2, 4, 49, 61], fill=hx(OUTL))
    d.rectangle([3, 5, 48, 61], fill=hx("#a8957a"))
    for yy in range(8, 60, 5):
        d.line([(4, yy), (47, yy)], fill=hx("#8f7c64"))
        for xx in range(6 + (yy // 5 % 2) * 5, 46, 10):
            d.line([(xx, yy - 4), (xx, yy)], fill=hx("#8f7c64"))
    # mantel
    d.rectangle([0, 4, 51, 10], fill=hx(OUTL))
    d.rectangle([1, 5, 50, 8], fill=hx("#7d5538"))
    d.line([(2, 5), (49, 5)], fill=hx("#a2784c"))
    # arch opening
    d.rectangle([12, 24, 39, 61], fill=hx(OUTL))
    d.pieslice([12, 14, 39, 40], 180, 360, fill=hx(OUTL))
    d.rectangle([15, 26, 36, 61], fill=hx("#1c1318"))
    d.pieslice([15, 17, 36, 40], 180, 360, fill=hx("#1c1318"))
    # fire
    d.rectangle([20, 46, 31, 60], fill=hx("#e8622b"))
    d.rectangle([22, 40, 29, 52], fill=hx("#ff9a3d"))
    d.rectangle([24, 36, 27, 46], fill=hx("#ffd27a"))
    d.rectangle([25, 42, 26, 48], fill=hx("#fff3c9"))
    d.rectangle([16, 58, 35, 61], fill=hx("#3a2418"))
    for lx in (18, 33):
        d.rectangle([lx, 44, lx + 1, 60], fill=hx("#2a1a14"))
    # pot on hook
    d.rectangle([18, 26, 33, 36], fill=hx(OUTL))
    d.rectangle([19, 27, 32, 35], fill=hx("#3d3a44"))
    d.line([(20, 28), (31, 28)], fill=hx("#6a6472"))
    d.rectangle([17, 30, 18, 31], fill=hx(OUTL))
    d.rectangle([33, 30, 34, 31], fill=hx(OUTL))
    save(im, "shop_hearth.png")

    # barrel with apples 20x24
    w, h = 20, 24
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([3, 8, 16, 23], fill=hx(OUTL))
    d.rectangle([2, 11, 17, 20], fill=hx(OUTL))
    d.polygon([(3, 9), (16, 9), (17, 11), (17, 20), (16, 22), (3, 22), (2, 20), (2, 11)], fill=hx("#7a5638"))
    d.line([(3, 10), (3, 21)], fill=hx("#9a7250"))
    d.line([(8, 10), (8, 21)], fill=hx("#5c3f28"))
    d.line([(12, 10), (12, 21)], fill=hx("#5c3f28"))
    for y in (12, 19):
        d.line([(2, y), (17, y)], fill=hx("#3a3540"))
        d.line([(2, y + 1), (17, y + 1)], fill=hx("#9a96a8"))
    d.ellipse([2, 6, 17, 11], fill=hx(OUTL))
    d.ellipse([3, 7, 16, 10], fill=hx("#5c3f28"))
    for cx, cc in ((6, "#c8453a"), (10, "#d95a45"), (13, "#c8453a"), (8, "#e0704f")):
        d.rectangle([cx - 1, 6, cx + 1, 9], fill=hx(OUTL))
        d.point((cx, 7), fill=hx(cc))
        d.point((cx - 1, 7), fill=hx(cc))
    save(im, "shop_barrel.png")

    # crates + sack 46x34
    w, h = 46, 34
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # crate left (dark outline so it separates from the plank floor)
    d.rectangle([1, 13, 25, 33], fill=hx(OUTL))
    d.rectangle([3, 15, 23, 31], fill=hx("#a1744c"))
    d.rectangle([3, 15, 23, 17], fill=hx("#c79a6a"))
    d.line([(3, 20), (23, 20)], fill=hx("#5c3f28"))
    d.line([(5, 22), (21, 30)], fill=hx("#5c3f28"))
    d.line([(21, 22), (5, 30)], fill=hx("#5c3f28"))
    d.point((4, 16), fill=hx("#d4b488"))
    # crate right (lower, in front)
    d.rectangle([20, 22, 44, 33], fill=hx(OUTL))
    d.rectangle([22, 24, 42, 31], fill=hx("#ad7f54"))
    d.rectangle([22, 24, 42, 25], fill=hx("#d0a574"))
    d.line([(28, 26), (28, 31)], fill=hx("#5c3f28"))
    d.line([(36, 26), (36, 31)], fill=hx("#5c3f28"))
    # sack on top
    d.ellipse([3, 1, 27, 18], fill=hx(OUTL))
    d.ellipse([4, 2, 26, 17], fill=hx("#cdbb98"))
    d.arc([6, 5, 24, 18], 25, 110, fill=hx("#a8946f"))
    d.rectangle([13, 1, 17, 5], fill=hx(OUTL))
    d.rectangle([14, 2, 16, 3], fill=hx("#6a5a44"))
    d.point((9, 9), fill=hx("#e6d7b8"))
    d.point((20, 12), fill=hx("#b7a17e"))
    save(im, "shop_crates.png")

    # hanging cloth rack 40x58
    w, h = 40, 58
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([1, 4, 38, 7], fill=hx(OUTL))
    d.rectangle([2, 5, 37, 6], fill=hx("#8a6544"))
    d.rectangle([2, 8, 4, 57], fill=hx(OUTL))
    d.rectangle([35, 8, 37, 57], fill=hx(OUTL))
    d.rectangle([3, 9, 3, 56], fill=hx("#6a4a32"))
    d.rectangle([36, 9, 36, 56], fill=hx("#6a4a32"))
    cols = ["#3f7d7a", "#b8503a", "#e7d2a8", "#7a5aa6", "#4f8fa6"]
    for i, cc in enumerate(cols):
        x0 = 6 + i * 6
        d.rectangle([x0, 8, x0 + 4, 46 + (i % 2) * 4], fill=hx(OUTL))
        d.rectangle([x0 + 1, 9, x0 + 3, 45 + (i % 2) * 4], fill=hx(cc))
        d.line([(x0 + 2, 10), (x0 + 2, 40)], fill=hx("#ffffff", 45))
        d.line([(x0 + 1, 34), (x0 + 3, 34)], fill=hx("#000000", 60))
    save(im, "shop_cloth.png")

    # sleeping cat 20x12
    w, h = 20, 12
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.ellipse([1, 3, 17, 11], fill=hx(OUTL))
    d.ellipse([2, 4, 16, 10], fill=hx("#d9a052"))
    d.ellipse([10, 2, 18, 9], fill=hx(OUTL))
    d.ellipse([11, 3, 17, 8], fill=hx("#e2b45a"))
    d.polygon([(11, 3), (12, 0), (14, 2)], fill=hx(OUTL))
    d.polygon([(15, 2), (17, 0), (17, 4)], fill=hx(OUTL))
    d.line([(12, 5), (13, 5)], fill=hx("#3a2a20"))
    d.line([(15, 5), (16, 5)], fill=hx("#3a2a20"))
    d.line([(3, 6), (7, 5)], fill=hx("#b9812f"))
    d.line([(15, 9), (18, 10)], fill=hx("#c9963f"))
    save(im, "shop_cat.png")

    # produce basket 22x16
    w, h = 22, 16
    im = new(w, h)
    d = ImageDraw.Draw(im)
    for cx, cy, cc in ((5, 5, "#c8453a"), (9, 3, "#d95a45"), (13, 4, "#e0704f"), (17, 6, "#c8453a"), (11, 6, "#e2b45a")):
        d.ellipse([cx - 2, cy - 2, cx + 2, cy + 2], fill=hx(OUTL))
        d.ellipse([cx - 1, cy - 1, cx + 1, cy + 1], fill=hx(cc))
    d.polygon([(1, 8), (20, 8), (18, 15), (3, 15)], fill=hx(OUTL))
    d.polygon([(2, 9), (19, 9), (17, 14), (4, 14)], fill=hx("#a2764c"))
    for x in (5, 9, 13, 16):
        d.line([(x, 9), (x - 1 + (x > 10) * 2, 14)], fill=hx("#6f4c2e"))
    save(im, "shop_basket.png")


# ===========================================================================
# FORGE
# ===========================================================================
def build_forge():
    # big stone hearth 92x66
    w, h = 92, 66
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # hood / chimney top
    d.polygon([(10, 2), (81, 2), (87, 22), (4, 22)], fill=hx(OUTL))
    d.polygon([(12, 4), (79, 4), (84, 20), (7, 20)], fill=hx("#3a3542"))
    d.line([(14, 5), (77, 5)], fill=hx("#57505f"))
    d.line([(10, 12), (81, 12)], fill=hx("#2a2530"))
    # stone body
    d.rectangle([2, 22, 89, 65], fill=hx(OUTL))
    d.rectangle([4, 24, 87, 65], fill=hx("#57515f"))
    rnd = random.Random(5)
    for row in range(5):
        yy = 26 + row * 8
        d.line([(5, yy + 7), (86, yy + 7)], fill=hx("#3a3542"))
        for xx in range(8 + (row % 2) * 7, 84, 14):
            d.line([(xx, yy), (xx, yy + 6)], fill=hx("#3a3542"))
            if rnd.random() < 0.5:
                d.point((xx + 3, yy + 2), fill=hx("#6e6878"))
    # arch opening
    d.rectangle([20, 40, 71, 65], fill=hx(OUTL))
    d.pieslice([20, 26, 71, 56], 180, 360, fill=hx(OUTL))
    d.rectangle([23, 42, 68, 65], fill=hx("#1a1216"))
    d.pieslice([23, 29, 68, 56], 180, 360, fill=hx("#1a1216"))
    # glowing coals & flames
    d.rectangle([27, 54, 64, 65], fill=hx("#5a1e14"))
    for cx, cy, cc in ((32, 56, "#e8622b"), (40, 52, "#ff9a3d"), (48, 54, "#ffd27a"), (56, 53, "#ff9a3d"), (61, 57, "#e8622b"), (44, 58, "#ffd27a"), (36, 59, "#ff9a3d"), (52, 59, "#e8622b")):
        d.rectangle([cx - 2, cy - 2, cx + 2, cy + 2], fill=hx(cc))
    d.rectangle([38, 48, 42, 58], fill=hx("#ffcf6b"))
    d.rectangle([46, 46, 49, 58], fill=hx("#ffe08a"))
    d.rectangle([39, 44, 41, 50], fill=hx("#fff3c9"))
    d.rectangle([53, 49, 55, 56], fill=hx("#ffcf6b"))
    # iron grate bars
    for gx in range(28, 66, 7):
        d.line([(gx, 51), (gx, 65)], fill=hx("#18131a"))
    d.line([(24, 57), (67, 57)], fill=hx("#18131a"))
    save(im, "forge_hearth.png")

    # anvil on stump 36x24
    w, h = 36, 24
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # stump
    d.rectangle([10, 12, 26, 23], fill=hx(OUTL))
    d.rectangle([11, 13, 25, 22], fill=hx("#5a4028"))
    d.line([(13, 14), (13, 21)], fill=hx("#7a5a3a"))
    d.line([(18, 14), (18, 21)], fill=hx("#3f2c1c"))
    d.line([(22, 14), (22, 21)], fill=hx("#3f2c1c"))
    # anvil
    d.polygon([(3, 5), (30, 5), (33, 7), (28, 9), (27, 11), (24, 12), (12, 12), (10, 10), (7, 9), (2, 7)], fill=hx(OUTL))
    d.polygon([(5, 6), (29, 6), (31, 7), (27, 8), (26, 10), (23, 11), (13, 11), (11, 9), (5, 8)], fill=hx("#5c5a68"))
    d.line([(6, 6), (28, 6)], fill=hx("#8c8a9c"))
    d.line([(13, 9), (23, 9)], fill=hx("#7a7888"))
    d.point((8, 7), fill=hx("#b0aec0"))
    save(im, "forge_anvil.png")

    # rune plate pedestal 50x26
    w, h = 50, 26
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # base
    d.rectangle([8, 14, 41, 25], fill=hx(OUTL))
    d.rectangle([10, 15, 39, 24], fill=hx("#4c4654"))
    d.line([(11, 16), (38, 16)], fill=hx("#6e6878"))
    # round slab (ellipse) with rune rings
    d.ellipse([1, 1, 48, 22], fill=hx(OUTL))
    d.ellipse([3, 3, 46, 20], fill=hx("#5d5868"))
    d.ellipse([6, 5, 43, 18], fill=hx("#7a7286"))
    d.ellipse([9, 7, 40, 16], outline=hx("#e2a95a"))
    d.ellipse([15, 9, 34, 14], outline=hx("#e2c078"))
    d.line([(25, 6), (25, 17)], fill=hx("#e2a95a"))
    d.line([(18, 11), (32, 11)], fill=hx("#e2a95a"))
    d.point((25, 11), fill=hx("#fff3c9"))
    d.point((25, 12), fill=hx("#fff3c9"))
    for (px, py) in ((12, 11), (38, 11), (25, 5), (25, 17)):
        d.point((px, py), fill=hx("#ffcf6b"))
    save(im, "forge_runeplate.png")

    # bellows 38x30: two wooden boards opening to the right, leather pleats, iron nozzle
    w, h = 38, 30
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # lower board + legs
    d.polygon([(4, 14), (27, 18), (25, 22), (3, 18)], fill=hx(OUTL))
    d.polygon([(5, 15), (26, 19), (25, 20), (4, 17)], fill=hx("#6e4a2e"))
    d.line([(7, 13), (9, 25)], fill=hx(OUTL), width=3)
    d.line([(7, 14), (9, 24)], fill=hx("#7a5636"))
    d.line([(21, 18), (23, 29)], fill=hx(OUTL), width=3)
    d.line([(21, 19), (23, 28)], fill=hx("#7a5636"))
    d.line([(6, 27), (12, 25)], fill=hx(OUTL))
    d.line([(20, 29), (26, 29)], fill=hx(OUTL))
    # leather pleats between the boards (left side)
    for i, px in enumerate((4, 8, 12)):
        d.line([(px, 8 + i), (px + 2, 17 - i)], fill=hx(OUTL), width=2)
        d.line([(px + 1, 9 + i), (px + 2, 16 - i)], fill=hx("#8a5c3a"))
    # upper board (raised, with handle)
    d.polygon([(3, 6), (25, 12), (24, 16), (2, 10)], fill=hx(OUTL))
    d.polygon([(4, 7), (24, 13), (23, 14), (3, 9)], fill=hx("#9a6d45"))
    d.line([(6, 7), (22, 12)], fill=hx("#c29362"))
    d.line([(11, 6), (16, 2)], fill=hx(OUTL), width=3)
    d.line([(12, 6), (16, 3)], fill=hx("#8a6544"))
    d.line([(14, 2), (19, 2)], fill=hx(OUTL), width=2)
    # iron nozzle pointing right
    d.polygon([(24, 13), (36, 15), (36, 18), (24, 18)], fill=hx(OUTL))
    d.polygon([(25, 14), (35, 16), (35, 17), (25, 17)], fill=hx("#8c8a9c"))
    d.line([(26, 15), (34, 16)], fill=hx("#c9c4d2"))
    save(im, "forge_bellows.png")

    # wall tool rack 64x42 (wall decor)
    w, h = 64, 42
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([1, 4, 62, 9], fill=hx(OUTL))
    d.rectangle([2, 5, 61, 7], fill=hx("#6a4a32"))
    d.line([(3, 5), (60, 5)], fill=hx("#946c48"))
    # hammer
    d.line([(12, 10), (12, 34)], fill=hx(OUTL))
    d.line([(13, 10), (13, 34)], fill=hx("#8a6544"))
    d.rectangle([6, 8, 18, 14], fill=hx(OUTL))
    d.rectangle([7, 9, 17, 13], fill=hx("#6e6c7c"))
    d.line([(8, 10), (16, 10)], fill=hx("#a09eb0"))
    # tongs
    d.line([(27, 10), (24, 36)], fill=hx(OUTL))
    d.line([(31, 10), (34, 36)], fill=hx(OUTL))
    d.line([(28, 10), (25, 35)], fill=hx("#7a7888"))
    d.line([(30, 10), (33, 35)], fill=hx("#7a7888"))
    d.rectangle([26, 8, 32, 12], fill=hx(OUTL))
    d.rectangle([27, 9, 31, 11], fill=hx("#5c5a68"))
    # horseshoe
    d.arc([42, 12, 56, 34], 110, 250, fill=hx(OUTL), width=5)
    d.arc([43, 13, 55, 33], 115, 245, fill=hx("#8a8698"), width=3)
    d.point((45, 28), fill=hx(OUTL))
    d.point((53, 28), fill=hx(OUTL))
    # small knife / chisel
    d.line([(20, 12), (20, 26)], fill=hx("#8a6544"))
    d.polygon([(18, 26), (22, 26), (21, 36), (19, 36)], fill=hx("#9a96a8"))
    save(im, "forge_tools.png")

    # quench barrel 26x32
    w, h = 26, 32
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([4, 10, 21, 31], fill=hx(OUTL))
    d.rectangle([3, 14, 22, 26], fill=hx(OUTL))
    d.polygon([(4, 11), (21, 11), (22, 14), (22, 26), (21, 29), (4, 29), (3, 26), (3, 14)], fill=hx("#6a4c34"))
    d.line([(5, 12), (5, 28)], fill=hx("#8f6a48"))
    d.line([(10, 12), (10, 28)], fill=hx("#4c3424"))
    d.line([(16, 12), (16, 28)], fill=hx("#4c3424"))
    for y in (15, 24):
        d.line([(3, y), (22, y)], fill=hx("#2c2630"))
        d.line([(3, y + 1), (22, y + 1)], fill=hx("#8a8698"))
    # water surface
    d.ellipse([3, 7, 22, 13], fill=hx(OUTL))
    d.ellipse([4, 8, 21, 12], fill=hx("#2a4a5c"))
    d.line([(7, 9), (13, 9)], fill=hx("#6fa3c2"))
    d.point((16, 10), fill=hx("#9fd0e6"))
    save(im, "forge_quench.png")

    # coal pile 36x22 (non solid)
    w, h = 36, 22
    im = new(w, h)
    d = ImageDraw.Draw(im)
    rnd = random.Random(12)
    for i in range(26):
        x = rnd.randint(3, 28)
        y = rnd.randint(6, 17)
        ww = rnd.randint(3, 5)
        d.rectangle([x, y, x + ww, y + 3], fill=hx(OUTL))
        cc = rnd.choice(["#2c2832", "#3a3542", "#25212b"])
        d.rectangle([x + 1, y + 1, x + ww - 1, y + 2], fill=hx(cc))
        if rnd.random() < 0.3:
            d.point((x + 2, y + 1), fill=hx("#e8622b"))
    d.point((12, 12), fill=hx("#ff9a3d"))
    d.point((22, 9), fill=hx("#ff9a3d"))
    save(im, "forge_coal.png")

    # ingot / weapon rack 54x56
    w, h = 54, 56
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([2, 2, 51, 55], fill=hx(OUTL))
    d.rectangle([4, 4, 49, 55], fill=hx("#2c2630"))
    for row in range(3):
        sy = 18 + row * 13
        d.rectangle([4, sy, 49, sy + 3], fill=hx(OUTL))
        d.line([(5, sy), (48, sy)], fill=hx("#6a6472"))
    # top shelf: swords leaning
    for i, (sx, sh) in enumerate(((12, 22), (24, 26), (38, 20))):
        d.line([(sx, 6), (sx, 30)], fill=hx("#9a96a8"))
        d.line([(sx + 1, 6), (sx + 1, 30)], fill=hx("#c9c4d2"))
        d.line([(sx - 3, 28), (sx + 4, 28)], fill=hx("#e2b45a"))
        d.line([(sx, 29), (sx, 34)], fill=hx("#6a4a32"))
    # middle shelf: ingots
    for i in range(3):
        bx = 9 + i * 12
        d.polygon([(bx, 40), (bx + 9, 40), (bx + 11, 45), (bx + 2, 45)], fill=hx(OUTL))
        d.polygon([(bx + 1, 41), (bx + 9, 41), (bx + 10, 44), (bx + 2, 44)], fill=hx("#c9963f"))
        d.line([(bx + 2, 41), (bx + 8, 41)], fill=hx("#f3d27a"))
    # bottom shelf: ore chunks
    for i in range(3):
        bx = 8 + i * 13
        d.rectangle([bx, 48, bx + 8, 53], fill=hx(OUTL))
        d.rectangle([bx + 1, 49, bx + 7, 52], fill=hx("#4c4654"))
        d.point((bx + 3, 50), fill=hx("#8fb4ff"))
        d.point((bx + 7, 51), fill=hx("#8fb4ff"))
    save(im, "forge_rack.png")


# ===========================================================================
# LIBRARY
# ===========================================================================

def build_crucible():
    """Orb crucible for the forge: a squat iron cauldron on a stone base. The melt glows
    pale gold on the left (light, orbs of power) and corrupted violet on the right
    (dark orbs), hinting at both recipes of the Orb Crucible screen."""
    w, h = 40, 36
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # stone pedestal base
    d.rectangle([8, 27, 31, 35], fill=hx(OUTL))
    d.rectangle([10, 28, 29, 34], fill=hx("#4c4654"))
    d.line([(11, 29), (28, 29)], fill=hx("#6e6878"))
    d.line([(12, 31), (15, 31)], fill=hx("#3a3542"))
    d.line([(22, 32), (27, 32)], fill=hx("#3a3542"))
    # embers glowing under the pot between the stones
    d.rectangle([16, 30, 23, 33], fill=hx("#1a1216"))
    d.point((18, 32), fill=hx("#e8622b"))
    d.point((21, 31), fill=hx("#ff9a3d"))
    d.point((20, 32), fill=hx("#ffd27a"))
    # iron legs
    d.rectangle([9, 24, 12, 29], fill=hx(OUTL))
    d.rectangle([10, 25, 11, 28], fill=hx("#3c3848"))
    d.rectangle([27, 24, 30, 29], fill=hx(OUTL))
    d.rectangle([28, 25, 29, 28], fill=hx("#3c3848"))
    # side handles
    d.rectangle([2, 13, 5, 17], fill=hx(OUTL))
    d.point((3, 15), fill=hx("#6e6878"))
    d.point((4, 14), fill=hx("#6e6878"))
    d.rectangle([34, 13, 37, 17], fill=hx(OUTL))
    d.point((36, 15), fill=hx("#6e6878"))
    d.point((35, 14), fill=hx("#6e6878"))
    # cauldron bowl (ellipse), dark iron with a lighter belly band
    d.ellipse([4, 9, 35, 31], fill=hx(OUTL))
    d.ellipse([6, 11, 33, 29], fill=hx("#282432"))
    d.arc([7, 12, 32, 28], 20, 160, fill=hx("#4a4558"))
    d.arc([9, 15, 30, 27], 30, 150, fill=hx("#3a3546"))
    # rivets
    for rx in (10, 15, 20, 25, 30):
        d.point((rx, 22), fill=hx("#5a5468"))
    # rim
    d.rectangle([3, 8, 36, 12], fill=hx(OUTL))
    d.rectangle([4, 9, 35, 11], fill=hx("#5a5468"))
    d.line([(5, 9), (34, 9)], fill=hx("#8c86a0"))
    # molten surface: pale gold (light) on the left, corrupted violet on the right
    d.ellipse([7, 8, 32, 14], fill=hx("#1a1216"))
    d.ellipse([8, 9, 31, 13], fill=hx("#2a1e34"))
    # left half: light melt
    d.rectangle([10, 10, 17, 12], fill=hx("#ffd27a"))
    d.rectangle([11, 9, 15, 10], fill=hx("#ffe9a8"))
    d.rectangle([12, 11, 13, 11], fill=hx("#fff7de"))
    # right half: corrupted melt
    d.rectangle([22, 10, 29, 12], fill=hx("#5a2680"))
    d.rectangle([23, 9, 27, 10], fill=hx("#a03cd0"))
    d.rectangle([25, 11, 26, 11], fill=hx("#ff5a8a"))
    # blend line in the middle (violet-gold)
    d.rectangle([18, 10, 21, 12], fill=hx("#b07a8c"))
    d.point((19, 9), fill=hx("#e8b890"))
    # bubbles / sparks over the melt
    for (bx, by, bc) in ((13, 7, "#fff3c9"), (16, 5, "#ffd27a"), (24, 6, "#c06ae0"), (28, 5, "#ff5a8a"), (20, 4, "#e8c8f8")):
        d.point((bx, by), fill=hx(bc))
    # drips on the rim
    d.point((8, 13), fill=hx("#ffd27a"))
    d.point((31, 13), fill=hx("#a03cd0"))
    save(im, "forge_crucible.png")


def book_shelf(name, seed, wall_cols):
    w, h = 46, 62
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 45, 61], fill=hx(OUTL))
    d.rectangle([2, 2, 43, 61], fill=hx("#4a3021"))
    d.rectangle([3, 3, 42, 8], fill=hx("#6a4630"))
    d.line([(4, 3), (41, 3)], fill=hx("#946a48"))
    d.rectangle([4, 4, 6, 60], fill=hx("#5e3f2a"))
    d.rectangle([39, 4, 41, 60], fill=hx("#3a2518"))
    rnd = random.Random(seed)
    cols = ["#8c3a3c", "#3f6a58", "#3c4f7a", "#7a5aa6", "#c9963f", "#b08968", "#4f8fa6", "#8f3a52", "#5b7a4a", "#a3562e"]
    for row in range(4):
        sy = 12 + row * 11
        # books
        x = 8
        while x < 37:
            ww = rnd.choice([2, 3, 3, 4])
            hh = rnd.choice([6, 7, 8])
            cc = wall_cols[rnd.randrange(len(wall_cols))] if rnd.random() < 0.4 else cols[rnd.randrange(len(cols))]
            d.rectangle([x, sy + 8 - hh, x + ww - 1, sy + 8], fill=hx(OUTL))
            d.rectangle([x, sy + 8 - hh + 1, x + ww - 2, sy + 7], fill=hx(cc))
            if ww >= 3:
                d.point((x + 1, sy + 8 - hh + 2), fill=hx("#fff0b4", 160))
            x += ww
        d.rectangle([4, sy + 8, 41, sy + 10], fill=hx(OUTL))
        d.line([(5, sy + 8), (40, sy + 8)], fill=hx("#8a6544"))
    save(im, name)


def build_library():
    book_shelf("lib_shelf_a.png", 31, ["#8c3a3c", "#c9963f", "#3c4f7a"])
    book_shelf("lib_shelf_b.png", 47, ["#3f6a58", "#7a5aa6", "#b08968"])

    # ladder 22x66
    w, h = 22, 66
    im = new(w, h)
    d = ImageDraw.Draw(im)
    for x0 in (3, 16):
        d.line([(x0, 2), (x0 + 1, 65)], fill=hx(OUTL), width=3)
        d.line([(x0, 3), (x0 + 1, 64)], fill=hx("#8a6544"))
    for y in range(8, 64, 8):
        off = (y // 8) % 2
        d.line([(4, y), (18 - off, y)], fill=hx(OUTL), width=3)
        d.line([(4, y), (18 - off, y)], fill=hx("#a2784c"))
    save(im, "lib_ladder.png")

    # reading table 72x38 with open books & candles
    w, h = 72, 38
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # books & candle on top
    for bx, cc in ((8, "#8c3a3c"), (26, "#3f6a58")):
        d.rectangle([bx, 4, bx + 17, 11], fill=hx(OUTL))
        d.rectangle([bx + 1, 5, bx + 8, 10], fill=hx("#eadfc2"))
        d.rectangle([bx + 9, 5, bx + 16, 10], fill=hx("#d9c7a5"))
        d.line([(bx + 8, 5), (bx + 8, 10)], fill=hx("#8a6a48"))
        d.rectangle([bx, 10, bx + 17, 12], fill=hx(cc))
        d.point((bx + 4, 7), fill=hx("#8a6a48"))
        d.point((bx + 12, 8), fill=hx("#8a6a48"))
    # candle
    d.rectangle([52, 4, 57, 11], fill=hx(OUTL))
    d.rectangle([53, 5, 56, 10], fill=hx("#e7d2a8"))
    d.rectangle([54, 0, 55, 3], fill=hx("#ff9a3d"))
    d.point((54, 0), fill=hx("#fff3c9"))
    # scroll
    d.rectangle([60, 8, 69, 11], fill=hx(OUTL))
    d.rectangle([61, 9, 68, 10], fill=hx("#e7d2a8"))
    # top
    d.rectangle([0, 11, 71, 17], fill=hx(OUTL))
    d.rectangle([1, 12, 70, 16], fill=hx("#6a4630"))
    d.line([(2, 12), (69, 12)], fill=hx("#a2784c"))
    # legs & body
    d.rectangle([4, 17, 12, 37], fill=hx(OUTL))
    d.rectangle([5, 18, 11, 36], fill=hx("#5e3f2a"))
    d.rectangle([59, 17, 67, 37], fill=hx(OUTL))
    d.rectangle([60, 18, 66, 36], fill=hx("#5e3f2a"))
    d.rectangle([12, 20, 59, 31], fill=hx(OUTL))
    d.rectangle([13, 21, 58, 30], fill=hx("#6a4630"))
    d.line([(14, 23), (57, 23)], fill=hx("#8a6544"))
    save(im, "lib_table.png")

    # globe 24x36
    w, h = 24, 36
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.ellipse([2, 2, 21, 20], fill=hx(OUTL))
    d.ellipse([3, 3, 20, 19], fill=hx("#3f6a8a"))
    d.ellipse([6, 6, 12, 11], fill=hx("#5d9a7a"))
    d.ellipse([12, 11, 18, 17], fill=hx("#7ab88a"))
    d.point((9, 14), fill=hx("#5d9a7a"))
    d.point((14, 6), fill=hx("#5d9a7a"))
    d.arc([1, 1, 22, 21], 120, 240, fill=hx("#c9963f"), width=2)
    d.rectangle([11, 20, 12, 28], fill=hx(OUTL))
    d.rectangle([4, 28, 19, 31], fill=hx(OUTL))
    d.rectangle([5, 29, 18, 30], fill=hx("#8a6544"))
    d.rectangle([2, 31, 21, 35], fill=hx(OUTL))
    d.rectangle([4, 32, 19, 34], fill=hx("#6a4630"))
    save(im, "lib_globe.png")

    # scroll rack 34x54
    w, h = 34, 54
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 33, 53], fill=hx(OUTL))
    d.rectangle([2, 2, 31, 53], fill=hx("#4a3021"))
    for row in range(4):
        sy = 8 + row * 11
        for i in range(4):
            x = 4 + i * 7
            cc = ["#eadfc2", "#e7d2a8", "#d9c7a5", "#c9963f"][(i + row) % 4]
            d.rectangle([x, sy, x + 4, sy + 9], fill=hx(OUTL))
            d.rectangle([x + 1, sy + 1, x + 3, sy + 8], fill=hx(cc))
            d.line([(x + 1, sy + 2), (x + 3, sy + 2)], fill=hx("#8c3a3c"))
            d.line([(x + 1, sy + 6), (x + 3, sy + 6)], fill=hx("#3f6a58"))
        d.rectangle([3, sy + 9, 30, sy + 10], fill=hx("#8a6544"))
    save(im, "lib_scrollrack.png")

    # pedestal with glowing open book 28x40
    w, h = 28, 40
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # pillar
    d.rectangle([5, 20, 22, 39], fill=hx(OUTL))
    d.rectangle([7, 21, 20, 38], fill=hx("#5c5870"))
    d.line([(8, 22), (8, 37)], fill=hx("#7c7894"))
    d.line([(19, 22), (19, 37)], fill=hx("#403c54"))
    d.rectangle([3, 34, 24, 39], fill=hx(OUTL))
    d.rectangle([4, 35, 23, 37], fill=hx("#6c6884"))
    # top slab
    d.rectangle([2, 17, 25, 21], fill=hx(OUTL))
    d.rectangle([3, 18, 24, 19], fill=hx("#8a869e"))
    # open book
    d.polygon([(2, 8), (13, 10), (25, 8), (25, 17), (13, 19), (2, 17)], fill=hx(OUTL))
    d.polygon([(4, 9), (12, 11), (12, 16), (4, 15)], fill=hx("#f6efd8"))
    d.polygon([(14, 11), (23, 9), (23, 15), (14, 16)], fill=hx("#e6dcc0"))
    d.line([(13, 10), (13, 17)], fill=hx("#8a6a48"))
    # glowing glyph on pages
    d.line([(7, 12), (9, 12)], fill=hx("#8f8cff"))
    d.line([(16, 12), (19, 11)], fill=hx("#8f8cff"))
    d.point((13, 12), fill=hx("#c9b4ff"))
    d.point((13, 13), fill=hx("#c9b4ff"))
    # book ribbon
    d.line([(13, 17), (12, 21)], fill=hx("#c8453a"))
    save(im, "lib_pedestal.png")

    # book pile 24x16
    w, h = 24, 16
    im = new(w, h)
    d = ImageDraw.Draw(im)
    specs = [(2, 10, 19, "#8c3a3c"), (5, 6, 21, "#3f6a58"), (3, 2, 16, "#3c4f7a"), (11, 0, 21, "#c9963f")]
    for (x0, y0, x1, cc) in specs:
        d.rectangle([x0, y0, x1, y0 + 4], fill=hx(OUTL))
        d.rectangle([x0 + 1, y0 + 1, x1 - 1, y0 + 3], fill=hx(cc))
        d.line([(x0 + 2, y0 + 1), (x0 + 2, y0 + 3)], fill=hx("#fff0b4", 140))
        d.rectangle([x0 + 1, y0 + 3, x1 - 1, y0 + 3], fill=hx("#eadfc2"))
    save(im, "lib_bookpile.png")


# ===========================================================================
# SCHOOL
# ===========================================================================
def build_school():
    # director desk 70x38
    w, h = 70, 38
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # items: papers, books, inkwell, candle
    d.rectangle([6, 4, 26, 11], fill=hx(OUTL))
    d.rectangle([7, 5, 25, 10], fill=hx("#e9dcc0"))
    d.line([(9, 7), (22, 7)], fill=hx("#8a7a62"))
    d.line([(9, 9), (18, 9)], fill=hx("#8a7a62"))
    d.rectangle([28, 5, 30, 10], fill=hx(OUTL))
    d.rectangle([29, 6, 29, 9], fill=hx("#3a3540"))
    d.point((29, 4), fill=hx("#8f8cff"))
    d.rectangle([36, 6, 50, 11], fill=hx(OUTL))
    d.rectangle([37, 7, 43, 10], fill=hx("#7a5aa6"))
    d.rectangle([44, 7, 49, 10], fill=hx("#e2b45a"))
    d.rectangle([58, 4, 63, 11], fill=hx(OUTL))
    d.rectangle([59, 5, 62, 10], fill=hx("#e7d2a8"))
    d.rectangle([60, 0, 61, 3], fill=hx("#ff9a3d"))
    d.point((60, 0), fill=hx("#fff3c9"))
    # top board
    d.rectangle([0, 11, 69, 17], fill=hx(OUTL))
    d.rectangle([1, 12, 68, 16], fill=hx("#5e4a66"))
    d.line([(2, 12), (67, 12)], fill=hx("#8a7694"))
    # front with emblem
    d.rectangle([3, 17, 66, 37], fill=hx(OUTL))
    d.rectangle([5, 18, 64, 36], fill=hx("#4c3c58"))
    d.line([(5, 19), (64, 19)], fill=hx("#2f2540"))
    for x in (8, 56):
        d.rectangle([x, 21, x + 5, 33], outline=hx("#6a5878"))
    d.polygon([(35, 23), (41, 29), (35, 35), (29, 29)], outline=hx("#e2b45a"))
    d.point((35, 29), fill=hx("#f3d27a"))
    d.line([(35, 25), (35, 33)], fill=hx("#f3d27a"))
    save(im, "school_desk.png")

    # student pupit 40x30 (desk + bench + book)
    w, h = 40, 30
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([12, 2, 27, 10], fill=hx(OUTL))
    d.rectangle([13, 3, 17, 9], fill=hx("#eadfc2"))
    d.rectangle([18, 3, 26, 9], fill=hx("#d9c7a5"))
    d.line([(18, 3), (18, 9)], fill=hx("#8a6a48"))
    d.rectangle([6, 9, 33, 15], fill=hx(OUTL))
    d.rectangle([7, 10, 32, 14], fill=hx("#8a6544"))
    d.line([(8, 10), (31, 10)], fill=hx("#b78c5c"))
    d.rectangle([9, 15, 13, 29], fill=hx(OUTL))
    d.rectangle([10, 16, 12, 28], fill=hx("#5e3f2a"))
    d.rectangle([26, 15, 30, 29], fill=hx(OUTL))
    d.rectangle([27, 16, 29, 28], fill=hx("#5e3f2a"))
    d.rectangle([12, 17, 27, 22], fill=hx(OUTL))
    d.rectangle([13, 18, 26, 21], fill=hx("#6a4630"))
    # bench at the bottom
    d.rectangle([2, 22, 37, 27], fill=hx(OUTL))
    d.rectangle([3, 23, 36, 25], fill=hx("#7a5536"))
    d.line([(4, 23), (35, 23)], fill=hx("#a2784c"))
    d.rectangle([5, 27, 8, 29], fill=hx(OUTL))
    d.rectangle([31, 27, 34, 29], fill=hx(OUTL))
    save(im, "school_pupit.png")

    # blackboard 76x42 (wall decor)
    w, h = 76, 42
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 75, 41], fill=hx(OUTL))
    d.rectangle([2, 2, 73, 35], fill=hx("#7d5536"))
    d.rectangle([4, 4, 71, 33], fill=hx("#22352f"))
    speckle(d, 5, 5, 70, 32, "#2c423a", "#1a2a25", 40, 5)
    # chalk sketches: circle rune + triangle + notes
    chalk = hx("#d6e2d2")
    d.ellipse([10, 9, 24, 23], outline=chalk)
    d.line([(17, 11), (17, 21)], fill=chalk)
    d.line([(13, 16), (21, 16)], fill=chalk)
    d.point((17, 16), fill=hx("#c9b4ff"))
    pts = [(36, 24), (44, 9), (52, 24), (36, 24)]
    d.line(pts, fill=chalk)
    d.line([(44, 13), (44, 20)], fill=chalk)
    d.line([(40, 20), (48, 20)], fill=chalk)
    for i, yy in enumerate((10, 14, 18, 22, 26)):
        d.line([(58, yy), (70 - (i % 2) * 4, yy)], fill=hx("#a9bcae"))
    # chalk tray
    d.rectangle([2, 35, 73, 39], fill=hx(OUTL))
    d.rectangle([3, 36, 72, 37], fill=hx("#946c48"))
    d.rectangle([12, 34, 16, 36], fill=hx("#e9e4d4"))
    d.rectangle([30, 35, 34, 36], fill=hx("#e9e4d4"))
    save(im, "school_board.png")

    # banner 22x46 (purple with gold emblem)
    def banner(name, cloth, cloth_d, cloth_l, trim):
        w, h = 22, 46
        im = new(w, h)
        d = ImageDraw.Draw(im)
        # rod
        d.rectangle([0, 0, 21, 3], fill=hx(OUTL))
        d.rectangle([1, 1, 20, 1], fill=hx("#8a6544"))
        d.point((1, 2), fill=hx("#e2b45a"))
        d.point((20, 2), fill=hx("#e2b45a"))
        # cloth with swallowtail bottom
        d.polygon([(2, 3), (19, 3), (19, 45), (10, 37), (2, 45)], fill=hx(OUTL))
        d.polygon([(4, 4), (18, 4), (18, 40), (11, 34), (4, 41)], fill=hx(cloth))
        d.line([(5, 5), (5, 38)], fill=hx(cloth_l))
        d.line([(17, 5), (17, 39)], fill=hx(cloth_d))
        d.line([(7, 7), (16, 7)], fill=hx(trim))
        d.line([(7, 9), (16, 9)], fill=hx(trim))
        # emblem: open book / star
        d.polygon([(11, 17), (15, 21), (11, 27), (7, 21)], outline=hx(trim))
        d.point((11, 21), fill=hx(trim))
        d.line([(9, 22), (13, 22)], fill=hx(trim))
        save(im, name)

    banner("school_banner.png", "#4c3f7a", "#3a2f60", "#6a5aa0", "#e2b45a")
    banner("train_banner.png", "#8c3a3c", "#6e2b32", "#b0504a", "#e7d2a8")

    # display cabinet with orbs 46x66
    w, h = 46, 66
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 45, 65], fill=hx(OUTL))
    d.rectangle([2, 2, 43, 65], fill=hx("#4c4658"))
    d.rectangle([3, 3, 42, 8], fill=hx("#6a6478"))
    d.line([(4, 3), (41, 3)], fill=hx("#9892a8"))
    rnd = random.Random(21)
    orb_cols = ["#ff9a3d", "#4fa3e0", "#e2b45a", "#9fd6c2", "#a98cff"]
    for row in range(3):
        sy = 10 + row * 16
        d.rectangle([5, sy, 40, sy + 14], fill=hx("#141a30"))
        d.rectangle([5, sy, 40, sy + 1], fill=hx("#2a3352"))
        for i in range(2):
            ox = 14 + i * 14 + (row % 2) * 2
            oy = sy + 8
            cc = orb_cols[(row * 2 + i) % len(orb_cols)]
            d.ellipse([ox - 4, oy - 4, ox + 4, oy + 4], fill=hx(OUTL))
            d.ellipse([ox - 3, oy - 3, ox + 3, oy + 3], fill=hx(cc))
            d.point((ox - 1, oy - 2), fill=hx("#fff8e0"))
            d.rectangle([ox - 3, oy, ox + 3, oy + 3], fill=hx(cc))
            d.ellipse([ox - 3, oy - 3, ox + 3, oy + 3], fill=hx(cc))
            d.point((ox - 1, oy - 2), fill=hx("#fff8e0"))
            d.point((ox + 1, oy + 1), fill=hx("#000000", 70))
        # glass shine
        d.line([(8, sy + 2), (8, sy + 12)], fill=hx("#ffffff", 38))
        d.line([(37, sy + 2), (37, sy + 12)], fill=hx("#ffffff", 26))
        d.rectangle([4, sy + 14, 41, sy + 16], fill=hx(OUTL))
        d.line([(5, sy + 14), (40, sy + 14)], fill=hx("#7a7488"))
    save(im, "school_cabinet.png")

    # staircase to the dark upper floor 56x68
    w, h = 56, 68
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 55, 67], fill=hx(OUTL))
    d.rectangle([2, 2, 53, 67], fill=hx("#4b4960"))
    # dark opening
    d.rectangle([6, 6, 49, 67], fill=hx("#0c0a14"))
    # steps rising into darkness
    for i in range(7):
        y = 62 - i * 8
        shade = ["#514e66", "#464358", "#3c394e", "#322f44", "#292638", "#201d2e", "#181524"][i]
        d.rectangle([8 + i * 2, y - 6, 47 - i * 2, y], fill=hx(OUTL))
        d.rectangle([9 + i * 2, y - 5, 46 - i * 2, y - 1], fill=hx(shade))
        d.line([(10 + i * 2, y - 5), (45 - i * 2, y - 5)], fill=hx("#6e6a86", max(40, 160 - i * 20)))
    # banister
    d.line([(6, 66), (22, 18)], fill=hx(OUTL), width=3)
    d.line([(6, 65), (22, 17)], fill=hx("#8a6544"), width=1)
    d.line([(5, 60), (12, 58)], fill=hx(OUTL))
    # arch top shadow
    d.rectangle([4, 4, 51, 8], fill=hx("#2a2740"))
    save(im, "school_stairs.png")

    # stone fireplace 54x64 (grey stone)
    w, h = 54, 64
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([1, 3, 52, 63], fill=hx(OUTL))
    d.rectangle([3, 5, 50, 63], fill=hx("#5b596e"))
    rnd = random.Random(9)
    for row in range(7):
        yy = 8 + row * 8
        d.line([(4, yy + 7), (49, yy + 7)], fill=hx("#3c3a4e"))
        for xx in range(7 + (row % 2) * 7, 47, 14):
            d.line([(xx, yy), (xx, yy + 6)], fill=hx("#3c3a4e"))
            if rnd.random() < 0.6:
                d.point((xx + 4, yy + 3), fill=hx("#6f6d84"))
    # mantel shelf
    d.rectangle([0, 3, 53, 9], fill=hx(OUTL))
    d.rectangle([1, 4, 52, 7], fill=hx("#7d5538"))
    d.line([(2, 4), (51, 4)], fill=hx("#b08458"))
    # arch opening
    d.rectangle([13, 30, 42, 63], fill=hx(OUTL))
    d.pieslice([13, 18, 42, 44], 180, 360, fill=hx(OUTL))
    d.rectangle([15, 32, 40, 63], fill=hx("#150f16"))
    d.pieslice([15, 20, 40, 44], 180, 360, fill=hx("#150f16"))
    # fire
    d.rectangle([20, 46, 35, 62], fill=hx("#e8622b"))
    d.rectangle([22, 40, 33, 54], fill=hx("#ff9a3d"))
    d.rectangle([24, 36, 30, 48], fill=hx("#ffd27a"))
    d.rectangle([26, 42, 28, 50], fill=hx("#fff3c9"))
    d.rectangle([18, 60, 37, 63], fill=hx("#3a2418"))
    d.line([(21, 50), (21, 61)], fill=hx("#2a1a14"))
    d.line([(34, 48), (34, 61)], fill=hx("#2a1a14"))
    # mantel clock / candle
    d.rectangle([38, 0, 44, 4], fill=hx(OUTL))
    d.rectangle([39, 1, 43, 3], fill=hx("#c9963f"))
    save(im, "school_hearth.png")


# ===========================================================================
# TRAINING HALL
# ===========================================================================
def build_training():
    # straw training dummy 22x36
    w, h = 22, 36
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # post + base
    d.rectangle([10, 22, 12, 34], fill=hx("#4a2f20"))
    d.rectangle([5, 33, 17, 35], fill=hx(OUTL))
    d.rectangle([6, 34, 16, 35], fill=hx("#6a4a32"))
    # body (sackcloth)
    d.rectangle([3, 10, 18, 24], fill=hx(OUTL))
    d.rectangle([4, 11, 17, 23], fill=hx("#c2a25e"))
    d.line([(4, 15), (17, 15)], fill=hx("#8a6e3a"))
    d.line([(4, 20), (17, 20)], fill=hx("#8a6e3a"))
    for x in (7, 11, 14):
        d.point((x, 13), fill=hx("#e0c680"))
        d.point((x + 1, 18), fill=hx("#8a6e3a"))
    # arms (cross bar)
    d.rectangle([0, 12, 21, 15], fill=hx(OUTL))
    d.rectangle([1, 13, 20, 14], fill=hx("#a6874c"))
    # head burlap ball with rope
    d.ellipse([5, 2, 16, 11], fill=hx(OUTL))
    d.ellipse([6, 3, 15, 10], fill=hx("#d2b56c"))
    d.line([(7, 7), (14, 7)], fill=hx("#8a6e3a"))
    d.point((9, 5), fill=hx("#3a2a20"))
    d.point((12, 5), fill=hx("#3a2a20"))
    d.line([(8, 8), (13, 8)], fill=hx("#6a4a32"))
    # red target mark on chest
    d.rectangle([9, 17, 12, 18], fill=hx("#b8503a"))
    save(im, "train_dummy.png")

    # archery target on stand 26x30
    w, h = 26, 30
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # legs
    d.line([(10, 20), (4, 29)], fill=hx(OUTL), width=2)
    d.line([(16, 20), (22, 29)], fill=hx(OUTL), width=2)
    d.line([(13, 20), (13, 28)], fill=hx(OUTL), width=2)
    # target
    d.ellipse([1, 1, 24, 24], fill=hx(OUTL))
    d.ellipse([2, 2, 23, 23], fill=hx("#e9dcc0"))
    d.ellipse([5, 5, 20, 20], fill=hx("#b8503a"))
    d.ellipse([8, 8, 17, 17], fill=hx("#e9dcc0"))
    d.ellipse([11, 11, 14, 14], fill=hx("#b8503a"))
    # arrows
    d.line([(12, 12), (20, 5)], fill=hx("#3a2a20"))
    d.line([(11, 12), (5, 8)], fill=hx("#3a2a20"))
    d.point((20, 4), fill=hx("#e7d2a8"))
    save(im, "train_target.png")

    # weapon rack 52x54
    w, h = 52, 54
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 51, 53], fill=hx(OUTL))
    d.rectangle([2, 2, 49, 53], fill=hx("#5e3f2a"))
    d.rectangle([3, 3, 48, 8], fill=hx("#7d5538"))
    d.line([(4, 3), (47, 3)], fill=hx("#a2784c"))
    # staves
    for (sx, cc) in ((10, "#8a6544"), (20, "#6a4630")):
        d.line([(sx, 8), (sx + 2, 52)], fill=hx(OUTL), width=3)
        d.line([(sx, 9), (sx + 2, 51)], fill=hx(cc))
        d.rectangle([sx - 2, 6, sx + 4, 10], fill=hx(OUTL))
        d.rectangle([sx - 1, 7, sx + 3, 9], fill=hx("#9fc8e0"))
    # wooden swords
    for (sx, tilt) in ((33, 3), (42, -2)):
        d.line([(sx, 12), (sx + tilt, 40)], fill=hx(OUTL), width=4)
        d.line([(sx, 12), (sx + tilt, 40)], fill=hx("#c2a078"), width=2)
        d.line([(sx - 4, 38), (sx + 4, 38)], fill=hx(OUTL))
        d.line([(sx - 3, 38), (sx + 3, 38)], fill=hx("#e2b45a"))
        d.line([(sx, 39), (sx, 46)], fill=hx("#4a2f20"))
    # bottom box
    d.rectangle([5, 42, 46, 52], fill=hx(OUTL))
    d.rectangle([7, 43, 44, 50], fill=hx("#6a4630"))
    d.line([(7, 45), (44, 45)], fill=hx("#946c48"))
    d.rectangle([20, 41, 32, 43], fill=hx("#c2a078"))
    save(im, "train_rack.png")

    # bench with towel & bucket 46x24
    w, h = 46, 24
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # towel hanging
    d.rectangle([25, 4, 36, 14], fill=hx(OUTL))
    d.rectangle([26, 5, 35, 13], fill=hx("#e9dcc0"))
    d.line([(26, 9), (35, 9)], fill=hx("#4f7d9a"))
    d.line([(26, 11), (35, 11)], fill=hx("#4f7d9a"))
    # bench
    d.rectangle([2, 5, 28, 10], fill=hx(OUTL))
    d.rectangle([3, 6, 27, 8], fill=hx("#9a6d49"))
    d.line([(4, 6), (26, 6)], fill=hx("#c29362"))
    d.rectangle([4, 9, 26, 12], fill=hx(OUTL))
    d.rectangle([5, 10, 25, 11], fill=hx("#7d5538"))
    d.rectangle([5, 12, 8, 23], fill=hx(OUTL))
    d.rectangle([22, 12, 25, 23], fill=hx(OUTL))
    d.rectangle([6, 13, 7, 22], fill=hx("#5e3f2a"))
    d.rectangle([23, 13, 24, 22], fill=hx("#5e3f2a"))
    # bucket
    d.rectangle([32, 12, 44, 23], fill=hx(OUTL))
    d.polygon([(33, 13), (43, 13), (42, 22), (34, 22)], fill=hx("#7a6a58"))
    d.line([(34, 14), (34, 21)], fill=hx("#9a8a76"))
    d.arc([34, 9, 42, 17], 180, 360, fill=hx(OUTL))
    d.ellipse([33, 11, 43, 15], fill=hx("#3a5568"))
    d.line([(36, 12), (39, 12)], fill=hx("#7aa8c2"))
    save(im, "train_bench.png")

    # crossed staves emblem 30x26 (wall decor)
    w, h = 30, 26
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.line([(5, 3), (25, 23)], fill=hx(OUTL), width=5)
    d.line([(25, 3), (5, 23)], fill=hx(OUTL), width=5)
    d.line([(5, 3), (25, 23)], fill=hx("#8a6544"), width=3)
    d.line([(25, 3), (5, 23)], fill=hx("#a2784c"), width=3)
    d.ellipse([11, 9, 19, 17], fill=hx(OUTL))
    d.ellipse([12, 10, 18, 16], fill=hx("#e2b45a"))
    d.point((14, 12), fill=hx("#fff3c9"))
    d.line([(3, 3), (7, 3)], fill=hx("#9fc8e0"))
    d.line([(23, 3), (27, 3)], fill=hx("#9fc8e0"))
    save(im, "train_emblem.png")

    # sand mat decal 150x76 (arena sand ring)
    w, h = 150, 76
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.ellipse([2, 2, 147, 73], fill=hx("#3a2a1c", 150))
    d.ellipse([5, 5, 144, 70], fill=hx("#b89a6a"))
    d.ellipse([10, 8, 139, 67], fill=hx("#c4a878"))
    rnd = random.Random(17)
    for _ in range(160):
        x = rnd.randint(14, 134)
        y = rnd.randint(12, 62)
        p = im.getpixel((x, y))
        if p[3] > 200 and p[:3] != hx("#3a2a1c")[:3]:
            d.point((x, y), fill=hx("#d6bc8c") if rnd.random() < 0.5 else hx("#a3865a"))
    # chalk line
    d.ellipse([38, 24, 111, 52], outline=hx("#e9dcc0", 170))
    # scuff marks
    for (x0, y0, x1, y1) in ((50, 34, 66, 38), (84, 40, 100, 34), (66, 50, 80, 44)):
        d.line([(x0, y0), (x1, y1)], fill=hx("#a3865a"))
    save(im, "train_mat.png")


# ===========================================================================
# EXTRA DECOR (filler for every room)
# ===========================================================================
def build_extra():
    # potted plant 18x28
    w, h = 18, 28
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.polygon([(3, 17), (14, 17), (12, 27), (5, 27)], fill=hx(OUTL))
    d.polygon([(4, 18), (13, 18), (11, 26), (6, 26)], fill=hx("#a1503a"))
    d.line([(5, 19), (7, 25)], fill=hx("#c46a4c"))
    d.line([(11, 19), (10, 25)], fill=hx("#7d3a2a"))
    d.rectangle([2, 15, 15, 18], fill=hx(OUTL))
    d.rectangle([3, 16, 14, 17], fill=hx("#b85f44"))
    for (cx, cy, rx, ry, cc) in ((8, 8, 6, 6, "#3f6a4a"), (4, 11, 4, 4, "#4f7d58"),
                                 (13, 11, 4, 4, "#355a40"), (9, 4, 4, 4, "#5d9166")):
        d.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], fill=hx(OUTL))
        d.ellipse([cx - rx + 1, cy - ry + 1, cx + rx - 1, cy + ry - 1], fill=hx(cc))
    d.point((7, 4), fill=hx("#8fbf8f"))
    d.point((4, 9), fill=hx("#7ab88a"))
    d.point((11, 11), fill=hx("#2a4a36"))
    save(im, "plant.png")

    # wooden stool 14x14
    w, h = 14, 14
    im = new(w, h)
    d = ImageDraw.Draw(im)
    for lx in (3, 9):
        d.rectangle([lx, 7, lx + 1, 13], fill=hx(OUTL))
        d.point((lx, 8), fill=hx("#7a5636"))
    d.line([(4, 10), (9, 10)], fill=hx(OUTL))
    d.ellipse([1, 1, 12, 8], fill=hx(OUTL))
    d.ellipse([2, 2, 11, 6], fill=hx("#9a6d45"))
    d.line([(4, 3), (8, 3)], fill=hx("#c29362"))
    save(im, "stool.png")

    # small crate 18x18
    w, h = 18, 18
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([1, 3, 16, 17], fill=hx(OUTL))
    d.rectangle([3, 5, 14, 15], fill=hx("#8a6544"))
    d.rectangle([3, 5, 14, 7], fill=hx("#b08a60"))
    d.line([(3, 10), (14, 10)], fill=hx("#5c3f28"))
    d.line([(4, 11), (13, 11)], fill=hx("#5c3f28"))
    d.line([(5, 12), (12, 14)], fill=hx("#5c3f28"))
    d.line([(12, 12), (5, 14)], fill=hx("#5c3f28"))
    d.point((4, 6), fill=hx("#d4b488"))
    save(im, "crate_small.png")

    # plain barrel 16x22
    w, h = 16, 22
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([3, 4, 12, 21], fill=hx(OUTL))
    d.rectangle([2, 7, 13, 18], fill=hx(OUTL))
    d.polygon([(3, 5), (12, 5), (13, 7), (13, 18), (12, 20), (3, 20), (2, 18), (2, 7)], fill=hx("#7a5638"))
    d.line([(3, 6), (3, 19)], fill=hx("#9a7250"))
    d.line([(7, 6), (7, 19)], fill=hx("#5c3f28"))
    d.line([(10, 6), (10, 19)], fill=hx("#5c3f28"))
    for y in (8, 16):
        d.line([(2, y), (13, y)], fill=hx("#3a3540"))
        d.line([(2, y + 1), (13, y + 1)], fill=hx("#9a96a8"))
    d.ellipse([3, 2, 12, 7], fill=hx(OUTL))
    d.ellipse([4, 3, 11, 6], fill=hx("#8a6544"))
    d.point((5, 4), fill=hx("#b08a60"))
    save(im, "barrel.png")

    # burlap sack 20x18
    w, h = 20, 18
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.ellipse([1, 5, 18, 17], fill=hx(OUTL))
    d.ellipse([2, 6, 17, 16], fill=hx("#c2ae88"))
    d.polygon([(6, 6), (13, 6), (11, 2), (8, 2)], fill=hx(OUTL))
    d.polygon([(7, 5), (12, 5), (11, 3), (8, 3)], fill=hx("#d4c29c"))
    d.line([(6, 6), (13, 6)], fill=hx("#5c4a32"), width=2)
    d.arc([3, 8, 16, 18], 30, 140, fill=hx("#8f7a56"))
    d.point((6, 9), fill=hx("#eadfc2"))
    d.point((13, 12), fill=hx("#8f7a56"))
    save(im, "sack.png")

    # wooden chest with iron bands 30x22
    w, h = 30, 22
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([1, 7, 28, 21], fill=hx(OUTL))
    d.pieslice([1, 1, 28, 16], 180, 360, fill=hx(OUTL))
    d.rectangle([3, 9, 26, 19], fill=hx("#7a5636"))
    d.pieslice([3, 3, 26, 15], 180, 360, fill=hx("#8a6544"))
    d.line([(3, 10), (26, 10)], fill=hx(OUTL))
    d.line([(5, 5), (10, 4)], fill=hx("#b08a60"))
    for bx in (7, 22):
        d.rectangle([bx, 3, bx + 2, 20], fill=hx("#3a3540"))
        d.point((bx, 6), fill=hx("#8a8698"))
        d.point((bx + 1, 14), fill=hx("#8a8698"))
    d.rectangle([12, 9, 17, 14], fill=hx(OUTL))
    d.rectangle([13, 10, 16, 13], fill=hx("#e2b45a"))
    d.point((14, 11), fill=hx("#fff3c9"))
    d.rectangle([4, 19, 26, 20], fill=hx("#4c3122"))
    save(im, "chest.png")

    # leaning broom 12x36
    w, h = 12, 36
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.line([(7, 1), (5, 24)], fill=hx(OUTL), width=3)
    d.line([(7, 2), (5, 23)], fill=hx("#9a6d45"))
    d.polygon([(2, 23), (8, 22), (10, 35), (1, 35)], fill=hx(OUTL))
    d.polygon([(3, 24), (7, 23), (8, 34), (2, 34)], fill=hx("#c9a25c"))
    for x in (3, 5, 7):
        d.line([(x, 26), (x - 1 if x > 3 else x, 34)], fill=hx("#8a6e3a"))
    d.line([(2, 25), (8, 24)], fill=hx("#b8503a"))
    save(im, "broom.png")

    # coat rack with a cloak 16x44
    w, h = 16, 44
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([7, 0, 8, 41], fill=hx(OUTL))
    d.point((7, 2), fill=hx("#8a6544"))
    d.line([(4, 3), (11, 3)], fill=hx(OUTL), width=2)
    d.rectangle([3, 40, 12, 43], fill=hx(OUTL))
    d.rectangle([4, 41, 11, 42], fill=hx("#6a4a32"))
    # hanging cloak
    d.polygon([(3, 5), (9, 4), (12, 22), (11, 34), (3, 34), (2, 20)], fill=hx(OUTL))
    d.polygon([(4, 6), (8, 5), (11, 22), (10, 33), (4, 33), (3, 20)], fill=hx("#5a3f6a"))
    d.line([(5, 8), (4, 24)], fill=hx("#7a5a8c"))
    d.line([(8, 8), (10, 26)], fill=hx("#3c2a4a"))
    d.line([(6, 12), (6, 32)], fill=hx("#3c2a4a"))
    # scarf / hat on the left peg
    d.rectangle([1, 6, 3, 16], fill=hx(OUTL))
    d.rectangle([2, 7, 2, 15], fill=hx("#c9963f"))
    save(im, "coat_rack.png")

    # painting A: night landscape 28x22
    w, h = 28, 22
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 27, 21], fill=hx(OUTL))
    d.rectangle([1, 1, 26, 20], fill=hx("#a67a3c"))
    d.line([(2, 2), (25, 2)], fill=hx("#d9b05a"))
    d.line([(2, 19), (25, 19)], fill=hx("#6e4c22"))
    d.rectangle([3, 3, 24, 16], fill=hx("#1a2144"))
    d.rectangle([3, 12, 24, 16], fill=hx("#2a3a5c"))
    d.polygon([(3, 17), (8, 10), (13, 15), (18, 8), (24, 17)], fill=hx("#243054"))
    d.polygon([(3, 17), (9, 13), (15, 17)], fill=hx("#31426e"))
    d.ellipse([18, 5, 22, 9], fill=hx("#f2e9c9"))
    d.point((7, 6), fill=hx("#cfe0ff"))
    d.point((12, 5), fill=hx("#cfe0ff"))
    d.rectangle([6, 17, 21, 18], fill=hx("#3a3a48"))
    save(im, "painting_a.png")

    # painting B: portrait in oval frame 22x26
    w, h = 22, 26
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 21, 25], fill=hx(OUTL))
    d.rectangle([1, 1, 20, 24], fill=hx("#8a6a3a"))
    d.line([(2, 2), (19, 2)], fill=hx("#c9a25c"))
    d.rectangle([3, 3, 18, 22], fill=hx("#2a2440"))
    d.ellipse([4, 4, 17, 20], fill=hx("#3c3560"))
    # bust silhouette
    d.ellipse([8, 7, 14, 13], fill=hx("#c9a27a"))
    d.polygon([(5, 20), (7, 14), (11, 13), (15, 14), (17, 20)], fill=hx("#4c3f7a"))
    d.rectangle([9, 6, 13, 8], fill=hx("#2a2030"))
    d.point((10, 10), fill=hx("#2a2030"))
    d.point((12, 10), fill=hx("#2a2030"))
    d.line([(6, 15), (8, 19)], fill=hx("#6a5aa0"))
    save(im, "painting_b.png")

    # painting C: rune chart 32x22
    w, h = 32, 22
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 31, 21], fill=hx(OUTL))
    d.rectangle([1, 1, 30, 20], fill=hx("#6e4c2e"))
    d.line([(2, 2), (29, 2)], fill=hx("#a67a44"))
    d.rectangle([3, 3, 28, 17], fill=hx("#1f2a3a"))
    d.ellipse([8, 5, 18, 15], outline=hx("#e2c078"))
    d.line([(13, 6), (13, 14)], fill=hx("#e2c078"))
    d.line([(9, 10), (17, 10)], fill=hx("#e2c078"))
    d.point((13, 10), fill=hx("#fff3c9"))
    d.line([(20, 6), (26, 6)], fill=hx("#8fb4ff"))
    d.line([(20, 9), (25, 9)], fill=hx("#8fb4ff"))
    d.line([(20, 12), (26, 12)], fill=hx("#c9b4ff"))
    d.line([(20, 15), (23, 15)], fill=hx("#8fb4ff"))
    d.rectangle([3, 18, 28, 19], fill=hx("#3a2a1c"))
    save(im, "painting_c.png")

    # wall clock 16x22 (case + face + pendulum)
    w, h = 16, 22
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([3, 0, 12, 21], fill=hx(OUTL))
    d.rectangle([4, 1, 11, 20], fill=hx("#6e4a2e"))
    d.line([(5, 2), (5, 19)], fill=hx("#946a44"))
    d.ellipse([2, 2, 13, 13], fill=hx(OUTL))
    d.ellipse([3, 3, 12, 12], fill=hx("#e7d9b8"))
    d.line([(8, 5), (8, 8)], fill=hx("#3a2a20"))
    d.line([(8, 8), (10, 9)], fill=hx("#3a2a20"))
    d.point((8, 8), fill=hx("#8c3a3c"))
    for (px, py) in ((8, 4), (11, 8), (8, 11), (4, 8)):
        d.point((px, py), fill=hx("#6a5a44"))
    d.rectangle([6, 14, 9, 19], fill=hx("#1c1620"))
    d.line([(7, 14), (8, 17)], fill=hx("#e2b45a"))
    d.ellipse([7, 17, 9, 19], fill=hx("#e2b45a"))
    save(im, "clock.png")


# ===========================================================================
# NPCs
# ===========================================================================
def from_rows(rows, pal):
    w = len(rows[0])
    h = len(rows)
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = im.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in pal:
                px[x, y] = hx(pal[ch])
    return im


def build_npcs():
    lib = {
        "O": hx("#1b1620"), "H": hx("#8a8c9c"), "L": hx("#b0b2c4"), "S": hx("#f0c59a"),
        "E": hx("#201724"), "G": hx("#cfe0ff"), "R": hx("#3c3f6e"), "r": hx("#2c2f54"),
        "T": hx("#8f8cff"), "B": hx("#3a2a20"), "b": hx("#2a1c16"),
    }
    rows = [
        "................",
        "....OOOOOOOO....",
        "...OHHLLLLHHO...",
        "...OHSSSSSSHO...",
        "...OSGSSSGSO....",
        "....OSSSSSSO....",
        "...ORRSSSSRRO...",
        "...ORrTTTTrRO...",
        "..ORRRTTTTRRRO..",
        "..ORrRRRRRRrRO..",
        "..ORrRTTTTRrRO..",
        "..ORrRTTTTRrRO..",
        "..ORrRRRRRRrRO..",
        "..ORrRRRRRRrRO..",
        "...OrRRRRRRrO...",
        "...ORrRRRRrRO...",
        "....OBB..BBO....",
        "....OBB..BBO....",
        "....OBB..BBO....",
        "....Obb..bbO....",
        "................",
    ]
    save(from_rows(rows, lib), "npc_librarian.png")

    tr = {
        "O": hx("#1b1620"), "H": hx("#5a3a26"), "L": hx("#7a5236"), "S": hx("#e8b58a"),
        "E": hx("#201724"), "R": hx("#8c3a3c"), "r": hx("#6e2b32"), "W": hx("#f0e6d0"),
        "w": hx("#d4c4a4"), "T": hx("#e2b45a"), "B": hx("#4a3226"), "b": hx("#33221b"),
        "D": hx("#3f5a4a"),
    }
    rows = [
        "................",
        "....OOOOOOOO....",
        "...OHHLLLLHHO...",
        "...OHSSSSSSHO...",
        "....OSESSESO....",
        "....OSSSSSSO....",
        "...ORRRSSRRRO...",
        "..OWWRRTTTRRWO..",
        "..OWwRTTTTTRwO..",
        "..OSwRRTTTRRwSO.",
        "..OSwRTTTTTRwSO.",
        "..OSwRTTTTTRwSO.",
        "...OwRTTTTTRwO..",
        "...ORrRRRRRrRO..",
        "...ORrDDDDDrRO..",
        "....OrDDDDDrO...",
        "....ODD..DDO....",
        "....ODD..DDO....",
        "....OBB..BBO....",
        "....OBB..BBO....",
        "....Obb..bbO....",
        "................",
    ]
    save(from_rows(rows, tr), "npc_trainer.png")

    # the dark mentor: a tall hooded figure in a black-violet robe by the stairs to the dark
    # upper floor; the face is only shadow and two pale glowing eyes, violet trim on the robe
    dk = {
        "O": hx("#120c18"), "H": hx("#3a1a4e"), "L": hx("#5a2a78"), "S": hx("#160e20"),
        "s": hx("#241430"), "E": hx("#f0d0ff"), "R": hx("#2a1238"), "r": hx("#1c0c28"),
        "T": hx("#a03cd0"), "B": hx("#120a1a"), "b": hx("#0c0612"),
    }
    rows = [
        "................",
        "....OOOOOOOO....",
        "...OHHLLLLHHO...",
        "...OHLLLLLLHO...",
        "...OLSSSSSSLO...",
        "...OLSESSESLO...",
        "...OLSsSSsSLO...",
        "...ORRSSSSRRO...",
        "..ORRRTTTTRRRO..",
        "..ORrRTLLTRrRO..",
        "..ORrRTTTTRrRO..",
        "..ORrRRttRRrRO..",
        "..ORrrRRRRrrRO..",
        "..ORrrRRRRrrRO..",
        "...OrrRRRRrrO...",
        "...ORrRRRRrRO...",
        "...ORrrRRrrRO...",
        "...OrrR..RrrO...",
        "....OBB..BBO....",
        "....OBB..BBO....",
        "....Obb..bbO....",
        "................",
    ]
    save(from_rows(rows, dk), "npc_dark.png")


# ===========================================================================
# PREVIEW
# ===========================================================================
def build_preview():
    names = [
        "shop_counter.png", "shop_shelves.png", "shop_hearth.png", "shop_cat.png", "shop_cloth.png",
        "forge_hearth.png", "forge_anvil.png", "forge_runeplate.png", "forge_rack.png", "forge_tools.png",
        "lib_shelf_a.png", "lib_shelf_b.png", "lib_table.png", "lib_globe.png", "lib_pedestal.png",
        "school_desk.png", "school_pupit.png", "school_board.png", "school_cabinet.png", "school_stairs.png",
        "train_dummy.png", "train_target.png", "train_rack.png", "train_bench.png", "window_arch.png",
        "window_wide.png", "hanging_lamp.png", "door_front.png", "rug_red.png", "runering.png",
        "npc_librarian.png", "npc_trainer.png",
        "plant.png", "stool.png", "crate_small.png", "barrel.png", "sack.png", "chest.png",
        "broom.png", "coat_rack.png", "painting_a.png", "painting_b.png", "painting_c.png", "clock.png",
    ]
    scale = 2
    gap = 10
    imgs = [(n, Image.open(os.path.join(OUT, n)).convert("RGBA")) for n in names]
    total_w = 16 + sum(im.width * scale + gap for _, im in imgs)
    max_h = max(im.height * scale for _, im in imgs)
    sheet = Image.new("RGBA", (total_w, max_h + 28), hx("#2a2a3a"))
    x = 8
    for n, im in imgs:
        big = im.resize((im.width * scale, im.height * scale), Image.NEAREST)
        sheet.alpha_composite(big, (x, 14 + max_h - big.height))
        x += big.width + gap
    sheet.save(os.path.join(ROOT, "tools", "preview_interior.png"))

    # rooms preview: compose each theme into a rough mock-up
    sheet2 = Image.new("RGBA", (640 * 3 + 40, 368 * 2 + 30), hx("#101018"))
    themes = ["shop", "forge", "library", "school", "training"]
    for i, th in enumerate(themes):
        tiles = Image.open(os.path.join(OUT, th + "_tiles.png")).convert("RGBA")
        room = Image.new("RGBA", (400, 240), hx("#101018"))
        for ty in range(15):
            for tx in range(25):
                if ty < 11:
                    idx = (tx + ty * 3) % 4 if (tx * 7 + ty * 3) % 11 else 3
                else:
                    if ty == 14:
                        idx = 7
                    elif ty == 11:
                        idx = 6
                    else:
                        idx = 4 + ((tx + ty) % 2)
                t = tiles.crop((idx * 16, 0, idx * 16 + 16, 16))
                room.alpha_composite(t, (tx * 16, ty * 16))
        sheet2.alpha_composite(room, (10 + (i % 3) * 650, 10 + (i // 3) * 380))
    sheet2.save(os.path.join(ROOT, "tools", "preview_interior_rooms.png"))



# ===========================================================================
# SCHOOL OF TWO HALLS: partition wall, element altar and hall banners
# ===========================================================================
def build_school_halls():
    # --- partition wall segment 26x112 (stands on the floor, reaches into the back wall) ---
    w, h = 26, 112
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # wall face
    d.rectangle([0, 0, w - 1, h - 1], fill=hx(OUTL))
    d.rectangle([1, 1, w - 2, h - 2], fill=hx("#6a6885"))
    # plaster speckle across the face
    speckle(d, 2, 7, w - 3, 90, "#8280a0", "#514f6b", 90, 301)
    # lit left edge and shaded right edge (gives the wall some depth)
    d.line([(2, 6), (2, 91)], fill=hx("#8f8dae"))
    d.line([(3, 6), (3, 91)], fill=hx("#7c7a98"))
    d.line([(w - 3, 6), (w - 3, 91)], fill=hx("#4a4862"))
    d.line([(w - 4, 6), (w - 4, 91)], fill=hx("#5c5a76"))
    # cornice / cap
    d.rectangle([0, 0, w - 1, 5], fill=hx(OUTL))
    d.rectangle([1, 1, w - 2, 1], fill=hx("#9a98b6"))
    d.rectangle([1, 2, w - 2, 3], fill=hx("#6f6d8c"))
    d.rectangle([1, 4, w - 2, 4], fill=hx("#3d3b56"))
    d.line([(2, 2), (w - 3, 2)], fill=hx("#b0aed0"))
    # faint brick joints
    for yy in (20, 34, 48, 62, 76):
        d.line([(3, yy), (w - 5, yy)], fill=hx("#5a5874"))
        d.point((9 + (yy // 7) % 5 * 3, yy - 1), fill=hx("#7a7898"))
    # wainscot rail + panels
    d.rectangle([0, 92, w - 1, 95], fill=hx(OUTL))
    d.rectangle([1, 93, w - 2, 93], fill=hx("#8f8dae"))
    d.rectangle([1, 94, w - 2, 94], fill=hx("#514f6e"))
    d.rectangle([1, 96, w - 2, 108], fill=hx("#4f4d6c"))
    d.rectangle([2, 97, w - 3, 97], fill=hx("#3a3852"))
    # two panels with a lighter raised frame
    for px0, px1 in ((4, 11), (14, 21)):
        d.rectangle([px0, 99, px1, 107], outline=hx("#6f6d8c"))
        d.line([(px0 + 1, 100), (px1 - 1, 100)], fill=hx("#3a3852"))
        d.point((px0 + 1, 101), fill=hx("#8f8dae"))
    # small golden studs on the rail
    for sx in (5, 12, 19):
        d.point((sx, 93), fill=hx("#e2b45a"))
        d.point((sx, 95), fill=hx("#8a6a34"))
    # baseboard
    d.rectangle([0, 108, w - 1, h - 1], fill=hx(OUTL))
    d.rectangle([1, 109, w - 2, 109], fill=hx("#5e5c7a"))
    d.rectangle([1, 110, w - 2, 110], fill=hx("#2e2c44"))
    save(im, "school_partition.png")

    # --- Altar of the Elements 44x52: stone pedestal with a bowl holding four glowing orbs ---
    w, h = 44, 52
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # steps (drawn bottom-up: the lowest step is at the bottom of the sprite)
    d.rectangle([0, 40, 43, 51], fill=hx(OUTL))
    d.rectangle([2, 41, 41, 41], fill=hx("#8f8dae"))
    d.rectangle([2, 42, 41, 49], fill=hx("#62607e"))
    d.line([(3, 44), (40, 44)], fill=hx("#55536f"))
    d.line([(3, 47), (40, 47)], fill=hx("#4f4d6a"))
    d.rectangle([2, 50, 41, 50], fill=hx("#2c2a42"))
    d.rectangle([8, 30, 35, 41], fill=hx(OUTL))
    d.rectangle([10, 31, 33, 31], fill=hx("#9a98b8"))
    d.rectangle([10, 32, 33, 39], fill=hx("#74728f"))
    d.line([(11, 35), (32, 35)], fill=hx("#62607c"))
    d.rectangle([10, 40, 33, 40], fill=hx("#3a3854"))
    # pedestal shaft
    d.rectangle([14, 18, 29, 31], fill=hx(OUTL))
    d.rectangle([16, 19, 27, 30], fill=hx("#6f6d8c"))
    d.line([(16, 19), (16, 30)], fill=hx("#9896b6"))
    d.line([(27, 19), (27, 30)], fill=hx("#4c4a66"))
    # golden rune on the shaft: a diamond with a spark
    d.polygon([(22, 21), (26, 25), (22, 29), (18, 25)], outline=hx("#e2b45a"))
    d.point((22, 25), fill=hx("#fff0b8"))
    # bowl / basin
    d.ellipse([5, 6, 38, 22], fill=hx(OUTL))
    d.ellipse([7, 8, 36, 20], fill=hx("#55536f"))
    d.ellipse([7, 7, 36, 16], fill=hx("#2a2740"))
    d.arc([7, 7, 36, 19], 190, 350, fill=hx("#ffd27a"))
    d.arc([8, 9, 35, 18], 200, 340, fill=hx("#8a6a34"))
    # the four element orbs on the rim (fire, water, earth, air)
    orbs = [(11, 11, "#ff9a3d", "#ffe08a"), (17, 9, "#59b7e8", "#d6f3ff"),
            (25, 9, "#e0b25a", "#ffe9b0"), (31, 11, "#bfe6df", "#f4fffc")]
    for ox, oy, col, hi in orbs:
        d.rectangle([ox - 1, oy - 1, ox + 2, oy + 2], fill=hx(OUTL))
        d.rectangle([ox, oy, ox + 1, oy + 1], fill=hx(col))
        d.point((ox, oy), fill=hx(hi))
    # centre spark of the altar
    d.point((21, 12), fill=hx("#fff4d0"))
    d.point((22, 12), fill=hx("#ffd27a"))
    d.point((21, 11), fill=hx("#ffd27a"))
    d.point((22, 13), fill=hx("#c98a48"))
    save(im, "school_altar.png")

    # --- hall banners: ember/gold for the weapon hall, violet/runes for the rune hall ---
    def hall_banner(name, cloth, cloth_d, cloth_l, trim, emblem):
        w, h = 22, 46
        im = new(w, h)
        d = ImageDraw.Draw(im)
        # rod
        d.rectangle([0, 0, 21, 3], fill=hx(OUTL))
        d.rectangle([1, 1, 20, 1], fill=hx("#8a6544"))
        d.point((1, 2), fill=hx(trim))
        d.point((20, 2), fill=hx(trim))
        # swallowtail cloth
        d.polygon([(2, 3), (19, 3), (19, 45), (10, 37), (2, 45)], fill=hx(OUTL))
        d.polygon([(4, 4), (18, 4), (18, 40), (11, 34), (4, 41)], fill=hx(cloth))
        d.line([(5, 5), (5, 38)], fill=hx(cloth_l))
        d.line([(17, 5), (17, 39)], fill=hx(cloth_d))
        d.line([(7, 7), (16, 7)], fill=hx(trim))
        d.line([(7, 9), (16, 9)], fill=hx(trim))
        if emblem == "weapon":
            # flame over a short channel line
            d.polygon([(11, 14), (14, 19), (13, 24), (11, 27), (9, 24), (8, 19)], fill=hx(trim))
            d.polygon([(11, 19), (12, 22), (11, 24), (10, 22)], fill=hx(cloth))
            d.line([(7, 30), (15, 30)], fill=hx(trim))
            d.point((11, 32), fill=hx(trim))
        else:
            # angular rune: zigzag with a diamond
            d.line([(9, 15), (13, 19), (9, 23), (13, 27)], fill=hx(trim))
            d.polygon([(11, 28), (13, 30), (11, 32), (9, 30)], fill=hx(trim))
        save(im, name)

    hall_banner("hall_banner_weapon.png", "#8a4026", "#6a2c1a", "#b85832", "#ffd27a", "weapon")
    hall_banner("hall_banner_rune.png", "#4c3f7a", "#3a2f60", "#6a5aa0", "#e2b45a", "rune")


# ===========================================================================
# ROOM-SPECIFIC VARIETY (1.5.1): herbs & sign, grindstone & ingots, chandelier &
# map, arms plaque, trophies shelf, hanging sandbag — some of them interactive
# ===========================================================================
def build_extra2():
    # hanging herb bundles 28x34 (shop ceiling): rope, greenery, dried flowers, garlic
    w, h = 28, 34
    im = new(w, h)
    d = ImageDraw.Draw(im)
    for (sx, bx) in ((5, 6), (14, 14), (22, 21)):
        d.line([(sx, 0), (bx, 7)], fill=hx(OUTL))
        d.line([(sx, 1), (bx, 7)], fill=hx("#8a6a44"))
    # green bundle
    d.polygon([(1, 8), (11, 8), (9, 22), (6, 26), (3, 22)], fill=hx(OUTL))
    d.polygon([(2, 9), (10, 9), (8, 21), (6, 24), (4, 21)], fill=hx("#4f7d58"))
    for lx, ly in ((4, 11), (7, 12), (5, 16), (8, 17), (4, 19)):
        d.line([(lx, ly), (lx + 1, ly + 4)], fill=hx("#356046"))
    d.point((3, 10), fill=hx("#7ab88a"))
    d.point((7, 10), fill=hx("#6aa878"))
    d.rectangle([2, 10, 10, 11], fill=hx("#c9963f"))
    # dried flowers bundle
    d.polygon([(10, 9), (19, 9), (18, 23), (14, 28), (11, 23)], fill=hx(OUTL))
    d.polygon([(11, 10), (18, 10), (17, 22), (14, 26), (12, 22)], fill=hx("#8a7a4a"))
    for (fx, fy, cc) in ((13, 12, "#e2b45a"), (16, 14, "#d98a4a"), (13, 17, "#c9963f"), (16, 20, "#e2b45a"), (14, 23, "#d98a4a")):
        d.ellipse([fx - 1, fy - 1, fx + 1, fy + 1], fill=hx(OUTL))
        d.point((fx, fy), fill=hx(cc))
    d.rectangle([11, 10, 18, 11], fill=hx("#b8503a"))
    # garlic braid
    d.polygon([(18, 9), (26, 9), (27, 19), (24, 23), (19, 19)], fill=hx(OUTL))
    d.polygon([(19, 10), (25, 10), (26, 18), (24, 21), (20, 18)], fill=hx("#e9dcc0"))
    for (gx, gy) in ((21, 13), (24, 15), (22, 18), (25, 12)):
        d.line([(gx, gy), (gx, gy + 2)], fill=hx("#b8a888"))
    d.point((21, 12), fill=hx("#fff6e0"))
    d.line([(19, 11), (26, 11)], fill=hx("#8a6a44"))
    save(im, "shop_herbs.png")

    # painted shop sign 34x24 (wall): board, apple, coin
    w, h = 34, 24
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 2, 33, 23], fill=hx(OUTL))
    d.rectangle([2, 4, 31, 21], fill=hx("#7d5538"))
    d.line([(3, 5), (30, 5)], fill=hx("#a67a4c"))
    d.line([(3, 20), (30, 20)], fill=hx("#5a3a26"))
    d.line([(16, 0), (16, 3)], fill=hx(OUTL))
    d.ellipse([5, 7, 15, 18], fill=hx(OUTL))
    d.ellipse([6, 8, 14, 17], fill=hx("#c8403a"))
    d.line([(7, 9), (9, 9)], fill=hx("#f08a6a"))
    d.line([(10, 5), (11, 8)], fill=hx("#5e3f2a"))
    d.line([(11, 5), (12, 8)], fill=hx("#4f7d58"))
    d.ellipse([18, 7, 28, 18], fill=hx(OUTL))
    d.ellipse([19, 8, 27, 17], fill=hx("#e2b45a"))
    d.ellipse([21, 10, 25, 15], outline=hx("#a67a2c"))
    d.point((23, 12), fill=hx("#fff3c9"))
    save(im, "shop_sign.png")

    # grindstone on a wooden frame 28x26 (forge)
    w, h = 28, 26
    im = new(w, h)
    d = ImageDraw.Draw(im)
    # frame legs + trough
    d.rectangle([2, 12, 5, 25], fill=hx(OUTL))
    d.rectangle([22, 12, 25, 25], fill=hx(OUTL))
    d.rectangle([3, 13, 4, 24], fill=hx("#6a4630"))
    d.rectangle([23, 13, 24, 24], fill=hx("#6a4630"))
    d.rectangle([0, 22, 27, 25], fill=hx(OUTL))
    d.rectangle([2, 23, 25, 24], fill=hx("#3a5568"))
    d.line([(4, 23), (10, 23)], fill=hx("#7aa8c2"))
    # wheel
    d.ellipse([3, 3, 23, 23], fill=hx(OUTL))
    d.ellipse([5, 5, 21, 21], fill=hx("#8a8698"))
    d.ellipse([8, 8, 18, 18], fill=hx("#b0acbc"))
    d.ellipse([12, 12, 14, 14], fill=hx("#3a3540"))
    d.arc([6, 6, 20, 20], 200, 290, fill=hx("#d8d4e2"))
    d.line([(13, 13), (16, 1)], fill=hx(OUTL), width=3)
    d.line([(13, 13), (16, 2)], fill=hx("#9a6d45"))
    d.ellipse([14, 1, 19, 5], fill=hx(OUTL))
    d.ellipse([15, 2, 18, 4], fill=hx("#c29362"))
    save(im, "forge_grindstone.png")

    # stack of ingots with tongs 24x16 (forge floor)
    w, h = 24, 16
    im = new(w, h)
    d = ImageDraw.Draw(im)
    def ingot(x0, y0, x1, y1, cc):
        d.rectangle([x0, y0, x1, y1], fill=hx(OUTL))
        d.rectangle([x0 + 1, y0 + 1, x1 - 1, y1 - 1], fill=hx(cc))
        d.line([(x0 + 2, y0 + 2), (x1 - 3, y0 + 2)], fill=hx("#fff3c9"))
    ingot(1, 9, 11, 14, "#c98a3f")
    ingot(11, 9, 21, 14, "#b8763a")
    ingot(5, 4, 15, 9, "#e2b45a")
    ingot(16, 4, 22, 8, "#d9a44a")
    d.line([(18, 14), (23, 2)], fill=hx(OUTL), width=2)
    d.line([(19, 13), (23, 3)], fill=hx("#6a6a7a"))
    d.ellipse([21, 0, 23, 3], fill=hx(OUTL))
    save(im, "forge_ingots.png")

    # hanging candle chandelier 36x30 (library ceiling)
    w, h = 36, 30
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.line([(18, 0), (18, 9)], fill=hx(OUTL), width=2)
    d.line([(18, 1), (18, 9)], fill=hx("#9a7a4a"))
    # ring bar
    d.rectangle([3, 9, 32, 11], fill=hx(OUTL))
    d.rectangle([4, 10, 31, 10], fill=hx("#c9963f"))
    d.line([(8, 11), (11, 16)], fill=hx(OUTL))
    d.line([(27, 11), (24, 16)], fill=hx(OUTL))
    d.line([(18, 11), (18, 16)], fill=hx(OUTL))
    # candles
    for cx in (6, 13, 22, 29):
        d.rectangle([cx - 1, 3, cx + 1, 9], fill=hx(OUTL))
        d.rectangle([cx, 4, cx, 8], fill=hx("#e9dcc0"))
        d.point((cx, 2), fill=hx("#ffd27a"))
        d.point((cx, 1), fill=hx("#fff0b8"))
        # wax dish under each candle sits on the bar
    d.ellipse([10, 14, 26, 22], fill=hx(OUTL))
    d.ellipse([11, 15, 25, 21], fill=hx("#e2b45a"))
    d.ellipse([13, 16, 23, 20], fill=hx("#fff3c9"))
    d.point((18, 18), fill=hx("#c9963f"))
    save(im, "lib_chandelier.png")

    # framed parchment map 36x28 (library / school wall)
    w, h = 36, 28
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 35, 27], fill=hx(OUTL))
    d.rectangle([1, 1, 34, 26], fill=hx("#6e4a2e"))
    d.line([(2, 2), (33, 2)], fill=hx("#a67a44"))
    d.rectangle([3, 3, 32, 24], fill=hx("#d9c79a"))
    # sea + coast + roads
    d.polygon([(3, 16), (10, 14), (16, 18), (22, 17), (24, 23), (3, 23)], fill=hx("#7ea8b8"))
    d.line([(10, 14), (14, 9), (20, 10), (26, 6), (31, 9)], fill=hx("#8a6a44"))
    d.line([(14, 9), (15, 15), (22, 17)], fill=hx("#b8503a"))
    d.point((13, 8), fill=hx("#8c3a3c"))
    d.point((24, 7), fill=hx("#8c3a3c"))
    d.point((8, 18), fill=hx("#e9dcc0"))
    d.line([(27, 20), (27, 14)], fill=hx("#6e4a2e"))
    d.line([(27, 20), (31, 18)], fill=hx("#6e4a2e"))
    d.point((27, 20), fill=hx("#8c3a3c"))
    save(im, "lib_map.png")

    # wall plaque with crossed staves and a shield 30x26 (school)
    w, h = 30, 26
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([1, 2, 28, 23], fill=hx(OUTL))
    d.rectangle([2, 3, 27, 22], fill=hx("#6e4a2e"))
    d.line([(3, 4), (26, 4)], fill=hx("#a67a44"))
    d.line([(4, 6), (24, 20)], fill=hx(OUTL), width=5)
    d.line([(25, 6), (5, 20)], fill=hx(OUTL), width=5)
    d.line([(4, 6), (24, 20)], fill=hx("#a2784c"), width=3)
    d.line([(25, 6), (5, 20)], fill=hx("#8a6544"), width=3)
    d.ellipse([3, 4, 7, 8], fill=hx("#9fc8e0"))
    d.ellipse([23, 4, 27, 8], fill=hx("#ffd27a"))
    d.polygon([(15, 8), (21, 10), (21, 16), (15, 22), (9, 16), (9, 10)], fill=hx(OUTL))
    d.polygon([(15, 9), (20, 11), (20, 16), (15, 20), (10, 16), (10, 11)], fill=hx("#3c4f7a"))
    d.line([(15, 11), (15, 18)], fill=hx("#e2b45a"))
    d.line([(12, 14), (18, 14)], fill=hx("#e2b45a"))
    save(im, "school_arms.png")

    # trophy shelf 38x24 (training hall wall): cup, shield, medal
    w, h = 38, 24
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.rectangle([1, 18, 36, 21], fill=hx(OUTL))
    d.rectangle([2, 19, 35, 20], fill=hx("#9a6d45"))
    d.line([(2, 19), (35, 19)], fill=hx("#c29362"))
    # cup
    d.rectangle([6, 4, 14, 10], fill=hx(OUTL))
    d.rectangle([7, 5, 13, 9], fill=hx("#e2b45a"))
    d.line([(8, 6), (10, 6)], fill=hx("#fff3c9"))
    d.rectangle([4, 6, 6, 9], fill=hx(OUTL))
    d.rectangle([14, 6, 16, 9], fill=hx(OUTL))
    d.point((5, 7), fill=hx("#e2b45a"))
    d.point((15, 7), fill=hx("#e2b45a"))
    d.rectangle([9, 10, 11, 14], fill=hx(OUTL))
    d.rectangle([6, 14, 14, 17], fill=hx(OUTL))
    d.rectangle([7, 15, 13, 16], fill=hx("#a67a2c"))
    # shield
    d.polygon([(19, 5), (28, 7), (28, 13), (23, 18), (19, 13)], fill=hx(OUTL))
    d.polygon([(20, 6), (27, 8), (27, 13), (23, 16), (20, 13)], fill=hx("#8c3a3c"))
    d.line([(23, 8), (23, 15)], fill=hx("#e2b45a"))
    d.line([(21, 10), (26, 10)], fill=hx("#e2b45a"))
    # medal
    d.line([(31, 4), (31, 9)], fill=hx("#5a3f6a"))
    d.line([(33, 4), (33, 9)], fill=hx("#5a3f6a"))
    d.ellipse([30, 9, 34, 13], fill=hx(OUTL))
    d.ellipse([31, 10, 33, 12], fill=hx("#e2b45a"))
    save(im, "train_trophies.png")

    # hanging sandbag 18x38 (training hall): rope, sack with straps, patch
    w, h = 18, 38
    im = new(w, h)
    d = ImageDraw.Draw(im)
    d.line([(8, 0), (8, 9)], fill=hx(OUTL), width=2)
    d.line([(8, 1), (8, 8)], fill=hx("#8a6a44"))
    d.ellipse([6, 7, 11, 11], fill=hx(OUTL))
    d.rectangle([2, 10, 15, 36], fill=hx(OUTL))
    d.polygon([(3, 12), (14, 12), (15, 16), (15, 33), (13, 35), (4, 35), (2, 33), (2, 16)], fill=hx("#8a6a46"))
    d.line([(3, 13), (3, 33)], fill=hx("#a8865a"))
    d.line([(5, 14), (5, 34)], fill=hx("#6a4e32"))
    d.line([(11, 14), (11, 34)], fill=hx("#6a4e32"))
    for y in (14, 21, 30):
        d.line([(2, y), (15, y)], fill=hx(OUTL))
        d.line([(2, y + 1), (15, y + 1)], fill=hx("#3a3540"))
    d.rectangle([6, 23, 10, 28], fill=hx(OUTL))
    d.rectangle([7, 24, 9, 27], fill=hx("#c2a25e"))
    d.line([(7, 25), (9, 25)], fill=hx("#8a6e3a"))
    d.point((13, 17), fill=hx("#c2a25e"))
    d.point((13, 33), fill=hx("#c2a25e"))
    save(im, "train_sandbag.png")


def main():
    for th in ("shop", "forge", "library", "school", "training"):
        build_tiles(th)
    build_window_arch()
    build_window_wide()
    build_window_small()
    build_moon_shaft()
    build_rugs()
    build_runering()
    build_door_front()
    build_mat()
    build_sconce()
    build_hanging_lamp()
    build_shop()
    build_forge()
    build_crucible()
    build_library()
    build_school()
    build_school_halls()
    build_training()
    build_npcs()
    build_extra()
    build_extra2()
    build_preview()
    print("interior art generated in", OUT)


if __name__ == "__main__":
    main()
