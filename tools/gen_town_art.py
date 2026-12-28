"""Generates Hearthglen town pixel art into assets/art/town/.

Covers the first Hearthglen slice: cobble/dirt/grass tiles, five core buildings
(school, library, forge, shop, training hall), two houses, the portal arch,
street props and two NPC sprites. Run after tweaking and check tools/preview_town.png.
"""
from __future__ import annotations

import os
import random
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "assets", "art", "town")
os.makedirs(OUT, exist_ok=True)


def hx(s: str, a: int = 255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def save(img, name):
    img.save(os.path.join(OUT, name))


def from_rows(rows, pal):
    w = len(rows[0])
    for i, r in enumerate(rows):
        assert len(r) == w, (i, len(r), w, r)
    img = Image.new("RGBA", (w, len(rows)), (0, 0, 0, 0))
    px = img.load()
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch != ".":
                px[x, y] = pal[ch]
    return img


OUTLINE = hx("#1b1620")


def draw_window(d: ImageDraw.ImageDraw, x, y, w, h, lit=True, arch=False, bars=True):
    """Window with frame, glass gradient and optional cross bars."""
    d.rectangle([x - 1, y - 1, x + w, y + h], fill=OUTLINE)
    if lit:
        top, mid, bot = hx("#ffe7a6"), hx("#f2b75a"), hx("#c97d3e")
    else:
        top, mid, bot = hx("#5d7489"), hx("#3d5068"), hx("#2b394d")
    third = max(1, h // 3)
    d.rectangle([x, y, x + w - 1, y + third], fill=top)
    d.rectangle([x, y + third, x + w - 1, y + 2 * third], fill=mid)
    d.rectangle([x, y + 2 * third, x + w - 1, y + h - 1], fill=bot)
    # glass shine
    d.line([(x + 1, y + 1), (x + 1, y + h - 3)], fill=hx("#fff6d8") if lit else hx("#8fa7bd"))
    if bars:
        mx = x + w // 2
        my = y + h // 2
        d.line([(mx, y), (mx, y + h - 1)], fill=OUTLINE)
        d.line([(x, my), (x + w - 1, my)], fill=OUTLINE)
    if arch:
        d.ellipse([x - 1, y - w // 2, x + w, y + w // 2], fill=OUTLINE)
        d.ellipse([x, y - w // 2 + 1, x + w - 1, y + w // 2 - 1], fill=top)


def draw_door(d: ImageDraw.ImageDraw, cx, bottom, w, h, double=False, warm=True):
    x0 = cx - w // 2
    y0 = bottom - h
    d.rectangle([x0 - 2, y0 - 2, x0 + w + 1, bottom], fill=OUTLINE)
    d.rectangle([x0, y0, x0 + w - 1, bottom - 1], fill=hx("#5a3b29"))
    d.rectangle([x0 + 2, y0 + 2, x0 + w // 2 - 1, bottom - 4], fill=hx("#6d4a32"))
    d.rectangle([x0 + w // 2 + 1, y0 + 2, x0 + w - 3, bottom - 4], fill=hx("#6d4a32"))
    if warm:
        d.rectangle([x0 + 3, y0 + 4, x0 + w // 2 - 2, y0 + 4 + max(2, h // 4)], fill=hx("#e9b35c"))
        d.rectangle([x0 + w // 2 + 2, y0 + 4, x0 + w - 4, y0 + 4 + max(2, h // 4)], fill=hx("#e9b35c"))
    if double:
        d.line([(cx, y0 + 1), (cx, bottom - 2)], fill=OUTLINE)
    else:
        d.line([(cx, y0 + 1), (cx, bottom - 2)], fill=hx("#4a2f21"))
    # handle
    hx_ = x0 + w - 5 if not double else cx - 3
    d.point((hx_, bottom - h // 2), fill=hx("#f3d27a"))
    d.point((hx_ + 1, bottom - h // 2), fill=hx("#f3d27a"))
    # stone step
    d.rectangle([x0 - 4, bottom, x0 + w + 3, bottom + 3], fill=OUTLINE)
    d.rectangle([x0 - 3, bottom, x0 + w + 2, bottom + 2], fill=hx("#8b879b"))
    d.line([(x0 - 2, bottom), (x0 + w + 1, bottom)], fill=hx("#a6a2b5"))


def wall_panel(d, x0, y0, x1, y1, base, light, dark, brick=False, rng=None):
    d.rectangle([x0, y0, x1, y1], fill=base)
    d.line([(x0, y0), (x1, y0)], fill=light)
    d.line([(x0, y1), (x1, y1)], fill=dark)
    if brick:
        rng = rng or random.Random(1)
        for y in range(y0 + 5, y1 - 1, 6):
            d.line([(x0 + 1, y), (x1 - 1, y)], fill=dark)
            off = 0 if ((y - y0) // 6) % 2 == 0 else 5
            for x in range(x0 + 3 + off, x1 - 2, 10):
                d.line([(x, y), (x, min(y1 - 1, y + 5))], fill=dark)


def timber_frame(d, x0, y0, x1, y1, beam=OUTLINE, inner=hx("#5a412f")):
    d.rectangle([x0, y0, x1, y1], outline=beam, width=2)
    d.line([(x0, (y0 + y1) // 2), (x1, (y0 + y1) // 2)], fill=inner)
    for x in (x0 + (x1 - x0) // 4, x0 + (x1 - x0) // 2, x0 + 3 * (x1 - x0) // 4):
        d.line([(x, y0), (x, y1)], fill=inner)


def pitched_roof(d, x0, x1, top_y, bottom_y, base, light, dark, ridge_inset=10, rows=4):
    """Roof polygon with ridge on top, eaves at bottom_y."""
    # outline
    d.polygon([(x0 + ridge_inset - 2, top_y - 2), (x1 - ridge_inset + 2, top_y - 2),
               (x1 + 2, bottom_y + 2), (x0 - 2, bottom_y + 2)], fill=OUTLINE)
    d.polygon([(x0 + ridge_inset, top_y), (x1 - ridge_inset, top_y),
               (x1, bottom_y), (x0, bottom_y)], fill=base)
    # ridge highlight
    d.line([(x0 + ridge_inset, top_y), (x1 - ridge_inset, top_y)], fill=light)
    # shingle rows, clipped to the sloped roof so nothing sticks out past the silhouette
    for i in range(1, rows + 1):
        t = i / (rows + 1)
        y = int(round(top_y + (bottom_y - top_y) * t))
        xl = int(round(x0 + ridge_inset * (1.0 - t))) + 1
        xr = int(round(x1 - ridge_inset * (1.0 - t))) - 1
        if xr > xl:
            d.line([(xl, y), (xr, y)], fill=dark)
    # eave shadow
    d.line([(x0, bottom_y), (x1, bottom_y)], fill=dark)
    d.line([(x0, bottom_y - 1), (x1, bottom_y - 1)], fill=dark)
    # light on left slope
    d.line([(x0 + ridge_inset, top_y + 2), (x0 + 2, bottom_y - 3)], fill=light)


# ---------------------------------------------------------------------------
# TILES  (8 tiles of 16x16)
# ---------------------------------------------------------------------------
def build_tiles():
    W = 16
    sheet = Image.new("RGBA", (W * 8, W), (0, 0, 0, 0))
    grass = [hx("#30473b"), hx("#334b3e"), hx("#374f42"), hx("#2b4036"), hx("#3c5648")]
    dirt = [hx("#58483c"), hx("#5d4d40"), hx("#514238"), hx("#635245")]
    cobble = [hx("#666473"), hx("#6c6a7a"), hx("#5c5a69"), hx("#737181"), hx("#514f5e")]

    def grass_tile(seed):
        rng = random.Random(seed)
        im = Image.new("RGBA", (W, W), grass[0])
        px = im.load()
        for y in range(W):
            for x in range(W):
                r = rng.random()
                if r < 0.11:
                    px[x, y] = grass[1]
                elif r < 0.18:
                    px[x, y] = grass[2]
                elif r < 0.20:
                    px[x, y] = grass[3]
        for _ in range(2):
            x, y = rng.randrange(1, W - 1), rng.randrange(2, W - 3)
            px[x, y] = grass[4]
            px[x, y - 1] = grass[2]
        return im

    def dirt_tile(seed, detail=False):
        rng = random.Random(seed)
        im = Image.new("RGBA", (W, W), dirt[0])
        px = im.load()
        for y in range(W):
            for x in range(W):
                r = rng.random()
                if r < 0.12:
                    px[x, y] = dirt[1]
                elif r < 0.20:
                    px[x, y] = dirt[2]
                elif r < 0.22:
                    px[x, y] = dirt[3]
        if detail:
            for (x, y) in [(4, 5), (11, 10)]:
                px[x, y] = cobble[2]
                px[x + 1, y] = cobble[3]
                px[x, y + 1] = cobble[4]
        return im

    def cobble_tile(seed, trim=False):
        rng = random.Random(seed)
        im = Image.new("RGBA", (W, W), cobble[2])
        px = im.load()
        # irregular stone blocks
        for y in range(W):
            for x in range(W):
                r = rng.random()
                if r < 0.45:
                    px[x, y] = cobble[0]
                elif r < 0.72:
                    px[x, y] = cobble[1]
                elif r < 0.84:
                    px[x, y] = cobble[3]
        # joints grid (brick-like)
        for y in (0, 8, 15):
            for x in range(W):
                px[x, y] = cobble[4]
        for x in (0, 8, 15):
            for y in range(W):
                px[x, y] = cobble[4]
        # offset joints
        for y in range(1, 7):
            px[4, y] = cobble[4] if y % 2 else cobble[2]
        for y in range(9, 14):
            px[12, y] = cobble[4]
        # highlights inside stones
        for (x, y) in [(2, 2), (10, 3), (6, 11), (2, 10)]:
            px[x, y] = cobble[3]
        if trim:
            for x in range(W):
                px[x, 0] = cobble[4]
                px[x, 15] = cobble[2]
        return im

    t0 = grass_tile(11)
    t1 = grass_tile(23)
    px = t1.load()
    for (x, y) in [(4, 6), (9, 11), (12, 4)]:
        px[x, y] = grass[4]
        px[x, y - 1] = grass[2]
        px[x - 1, y] = grass[2]
    t2 = grass_tile(37)
    for (x, y) in [(4, 5), (11, 10)]:
        t2.putpixel((x, y), hx("#cfc9ab"))
        t2.putpixel((x - 1, y), hx("#a89a6d"))
        t2.putpixel((x + 1, y), hx("#a89a6d"))
        t2.putpixel((x, y - 1), hx("#a89a6d"))
        t2.putpixel((x, y + 1), grass[2])
    t3 = cobble_tile(51)
    t4 = cobble_tile(67)
    t5 = dirt_tile(61)
    t6 = dirt_tile(73, detail=True)
    t7 = cobble_tile(89, trim=True)
    for i, im in enumerate([t0, t1, t2, t3, t4, t5, t6, t7]):
        sheet.alpha_composite(im, (i * W, 0))
    save(sheet, "tiles.png")
    return sheet


# ---------------------------------------------------------------------------
# BUILDINGS
# ---------------------------------------------------------------------------
def build_school():
    w, h = 128, 124
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    # wall
    wall_panel(d, 8, 50, 119, 118, hx("#6f6b80"), hx("#827e94"), hx("#585468"), brick=True, rng=random.Random(3))
    d.rectangle([8, 44, 119, 52], fill=OUTLINE)
    d.rectangle([9, 46, 118, 51], fill=hx("#8c88a0"))
    d.line([(10, 47), (117, 47)], fill=hx("#a5a1b8"))
    # roof
    pitched_roof(d, 4, 123, 10, 50, hx("#2f5068"), hx("#42708c"), hx("#233c50"), ridge_inset=24, rows=5)
    # central gable
    d.polygon([(42, 50), (64, 4), (86, 50)], fill=OUTLINE)
    d.polygon([(46, 48), (64, 12), (82, 48)], fill=hx("#3b637d"))
    d.line([(46, 48), (64, 12), (82, 48)], fill=hx("#5b8ba8"))
    # gable emblem: open book / star
    d.rectangle([58, 28, 70, 40], fill=OUTLINE)
    d.rectangle([59, 29, 64, 39], fill=hx("#f3d27a"))
    d.rectangle([65, 29, 69, 39], fill=hx("#e2b456"))
    d.line([(64, 29), (64, 39)], fill=hx("#8a5c28"))
    # small round gable window
    d.ellipse([60, 14, 68, 22], fill=OUTLINE)
    d.ellipse([61, 15, 67, 21], fill=hx("#ffe2a0"))
    d.line([(64, 15), (64, 21)], fill=OUTLINE)
    # windows
    draw_window(d, 22, 66, 16, 30, lit=True, arch=True)
    draw_window(d, 90, 66, 16, 30, lit=True, arch=True)
    draw_window(d, 46, 62, 10, 20, lit=True)
    draw_window(d, 72, 62, 10, 20, lit=True)
    # pilasters
    for x in (12, 114):
        d.line([(x, 54), (x, 116)], fill=hx("#8b879c"))
    # door
    draw_door(d, 64, 122, 24, 38, double=True)
    # lanterns beside door
    for x in (46, 82):
        d.rectangle([x, 96, x + 3, 104], fill=OUTLINE)
        d.rectangle([x + 1, 97, x + 2, 103], fill=hx("#ffe2a0"))
    # base plinth
    d.rectangle([10, 118, 117, 123], fill=OUTLINE)
    d.rectangle([10, 118, 117, 121], fill=hx("#7d798d"))
    save(im, "school.png")


def build_library():
    w, h = 84, 100
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    wall_panel(d, 6, 36, 77, 94, hx("#7a6a5f"), hx("#8f7e70"), hx("#5f5148"), brick=True, rng=random.Random(8))
    d.rectangle([6, 32, 77, 38], fill=OUTLINE)
    d.rectangle([7, 34, 76, 37], fill=hx("#a08f7e"))
    pitched_roof(d, 2, 81, 6, 36, hx("#3c3c68"), hx("#55558c"), hx("#2a2a4a"), ridge_inset=16, rows=4)
    # three tall windows
    draw_window(d, 13, 46, 10, 28, lit=True, arch=True)
    draw_window(d, 56, 46, 10, 28, lit=True, arch=True)
    draw_window(d, 34, 42, 12, 16, lit=True)
    # book sign over the door
    d.rectangle([32, 60, 47, 70], fill=OUTLINE)
    d.rectangle([33, 61, 39, 69], fill=hx("#f1d38a"))
    d.rectangle([40, 61, 46, 69], fill=hx("#dfb55c"))
    d.line([(40, 61), (40, 69)], fill=hx("#7d5226"))
    draw_door(d, 40, 98, 18, 28)
    d.rectangle([8, 94, 75, 99], fill=OUTLINE)
    d.rectangle([8, 94, 75, 97], fill=hx("#7d798d"))
    save(im, "library.png")


def build_forge():
    w, h = 84, 96
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    wall_panel(d, 6, 34, 77, 92, hx("#58525c"), hx("#6d6772"), hx("#403b45"), brick=True, rng=random.Random(12))
    d.rectangle([6, 30, 77, 36], fill=OUTLINE)
    d.rectangle([7, 32, 76, 35], fill=hx("#7a7482"))
    pitched_roof(d, 2, 81, 8, 34, hx("#2f2b33"), hx("#4a4452"), hx("#1f1c22"), ridge_inset=14, rows=4)
    # chimney on the right
    d.rectangle([58, 0, 68, 26], fill=OUTLINE)
    d.rectangle([60, 2, 66, 24], fill=hx("#6a6472"))
    d.line([(61, 4), (61, 23)], fill=hx("#85808f"))
    d.rectangle([57, 0, 69, 4], fill=hx("#3a3540"))
    d.point((63, 2), fill=hx("#ff9a3d"))
    d.point((64, 2), fill=hx("#ffcf6b"))
    # glowing furnace window
    d.rectangle([9, 50, 27, 72], fill=OUTLINE)
    d.rectangle([11, 52, 25, 70], fill=hx("#3a1f1a"))
    d.rectangle([12, 56, 24, 70], fill=hx("#e8622b"))
    d.rectangle([13, 62, 23, 70], fill=hx("#ff9a3d"))
    d.rectangle([15, 66, 21, 70], fill=hx("#ffd27a"))
    for x in (16, 20):
        d.line([(x, 54), (x, 60)], fill=hx("#1e1418"))
    # door + anvil sign
    draw_door(d, 46, 94, 18, 30, warm=True)
    d.rectangle([60, 58, 75, 68], fill=OUTLINE)
    d.rectangle([61, 59, 74, 67], fill=hx("#3b3540"))
    d.polygon([(63, 61), (72, 61), (70, 63), (68, 63), (68, 65), (66, 65), (66, 63), (63, 63)], fill=hx("#cfc9b0"))
    d.rectangle([8, 92, 75, 95], fill=hx("#3d3942"))
    save(im, "forge.png")


def build_shop():
    w, h = 76, 92
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    wall_panel(d, 6, 34, 69, 88, hx("#b8a98c"), hx("#cdbf9f"), hx("#94856c"), brick=False)
    timber_frame(d, 7, 36, 68, 86, beam=OUTLINE, inner=hx("#5a412f"))
    d.rectangle([6, 30, 69, 36], fill=OUTLINE)
    d.rectangle([7, 32, 68, 35], fill=hx("#8c6f52"))
    pitched_roof(d, 2, 73, 8, 34, hx("#7a4a34"), hx("#9c6246"), hx("#5a3324"), ridge_inset=12, rows=4)
    # striped awning
    ax0, ax1, ay0, ay1 = 10, 58, 46, 56
    for x in range(ax0, ax1):
        col = hx("#b8503a") if ((x - ax0) // 5) % 2 == 0 else hx("#e7d2a8")
        d.line([(x, ay0), (x, ay1)], fill=col)
    d.line([(ax0, ay0), (ax1, ay0)], fill=OUTLINE)
    d.line([(ax0, ay1), (ax1, ay1)], fill=OUTLINE)
    # shop window
    draw_window(d, 14, 58, 40, 18, lit=True)
    # door
    draw_door(d, 62, 90, 14, 28)
    # hanging coin sign
    d.rectangle([4, 54, 12, 62], fill=OUTLINE)
    d.rectangle([5, 55, 11, 61], fill=hx("#e2b456"))
    d.rectangle([7, 56, 9, 60], fill=hx("#fff0b4"))
    d.rectangle([8, 90, 67, 91], fill=hx("#3d3942"))
    save(im, "shop.png")


def build_training():
    w, h = 92, 100
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    wall_panel(d, 6, 38, 85, 96, hx("#8a7d68"), hx("#a0927a"), hx("#6b6050"), brick=False)
    timber_frame(d, 7, 40, 84, 94, beam=OUTLINE, inner=hx("#4e3a29"))
    d.rectangle([6, 34, 85, 40], fill=OUTLINE)
    d.rectangle([7, 36, 84, 39], fill=hx("#9b8264"))
    pitched_roof(d, 2, 89, 8, 38, hx("#5b4a36"), hx("#776348"), hx("#3f3224"), ridge_inset=16, rows=4)
    # crossed staves emblem
    d.rectangle([35, 44, 56, 62], fill=OUTLINE)
    d.rectangle([36, 45, 55, 61], fill=hx("#3d2f24"))
    d.line([(40, 47), (52, 59)], fill=hx("#e6c684"), width=2)
    d.line([(52, 47), (40, 59)], fill=hx("#e6c684"), width=2)
    d.point((46, 50), fill=hx("#ffcf6b"))
    # windows + wide door
    draw_window(d, 13, 56, 12, 20, lit=True)
    draw_window(d, 67, 56, 12, 20, lit=True)
    draw_door(d, 46, 98, 22, 32, double=True)
    d.rectangle([8, 96, 83, 99], fill=hx("#3d3942"))
    save(im, "training.png")


def build_house(name, w, h, roof_base, roof_light, roof_dark, wall, wall_light, wall_dark, door_x=None):
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    overhang = 4
    wall_top = int(h * 0.40)
    wall_panel(d, overhang, wall_top, w - 1 - overhang, h - 5, wall, wall_light, wall_dark)
    timber_frame(d, overhang + 1, wall_top + 2, w - 2 - overhang, h - 7, beam=OUTLINE, inner=hx("#4e3a29"))
    d.rectangle([overhang, wall_top - 5, w - 1 - overhang, wall_top + 1], fill=OUTLINE)
    d.rectangle([overhang + 1, wall_top - 3, w - 2 - overhang, wall_top], fill=hx("#8c7a66"))
    pitched_roof(d, 2, w - 3, 5, wall_top - 3, roof_base, roof_light, roof_dark, ridge_inset=12, rows=4)
    cx = door_x if door_x is not None else w // 2
    draw_window(d, 8, wall_top + 8, 12, 14, lit=True)
    draw_window(d, w - 20, wall_top + 8, 12, 14, lit=True)
    draw_door(d, cx, h - 1, 14, int(h * 0.28))
    # little chimney
    d.rectangle([w - 18, 1, w - 12, 10], fill=OUTLINE)
    d.rectangle([w - 17, 2, w - 13, 9], fill=hx("#6d6772"))
    save(im, name)


def build_portal():
    w, h = 48, 60
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    stone_d, stone, stone_l, stone_h = hx("#4b4858"), hx("#696677"), hx("#8d8a9d"), hx("#b0acc2")
    # inner dark swirl
    d.ellipse([10, 8, 37, 50], fill=hx("#141026"))
    d.ellipse([14, 14, 33, 46], fill=hx("#241a4a"))
    d.ellipse([18, 20, 29, 42], fill=hx("#3b2b72"))
    # two pillars
    for x0, x1 in ((4, 13), (34, 43)):
        d.rectangle([x0, 22, x1, 57], fill=OUTLINE)
        d.rectangle([x0 + 1, 23, x1 - 1, 56], fill=stone)
        d.line([(x0 + 2, 25), (x0 + 2, 54)], fill=stone_l)
        d.line([(x1 - 2, 25), (x1 - 2, 54)], fill=stone_d)
        # rune notch
        d.rectangle([x0 + 3, 36, x1 - 3, 42], fill=OUTLINE)
        d.rectangle([x0 + 4, 37, x1 - 4, 41], fill=hx("#9d8cff"))
    # arch
    d.arc([2, 2, 45, 40], 180, 360, fill=OUTLINE, width=11)
    d.arc([4, 4, 43, 38], 180, 360, fill=stone, width=8)
    d.arc([5, 5, 42, 36], 180, 220, fill=stone_l, width=3)
    for a in ((12, 10), (20, 6), (28, 6), (36, 10)):
        d.rectangle([a[0] - 2, a[1] - 2, a[0] + 2, a[1] + 2], fill=hx("#9d8cff"))
        d.point(a, fill=hx("#f3ecff"))
    # steps
    d.rectangle([1, 56, 46, 59], fill=OUTLINE)
    d.rectangle([2, 56, 45, 58], fill=stone_l)
    d.line([(3, 57), (44, 57)], fill=stone_h)
    save(im, "portal.png")


def build_props():
    # street lamp 16x34
    w, h = 16, 34
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle([6, 12, 9, 32], fill=hx("#2a2530"))
    d.rectangle([7, 13, 8, 31], fill=hx("#4a4452"))
    d.rectangle([4, 31, 11, 33], fill=hx("#1f1b24"))
    d.rectangle([3, 5, 12, 7], fill=hx("#2a2530"))
    # lantern housing
    d.polygon([(4, 8), (11, 8), (13, 12), (2, 12)], fill=hx("#2a2530"))
    d.rectangle([4, 12, 11, 21], fill=OUTLINE)
    d.rectangle([5, 13, 10, 20], fill=hx("#ffd27a"))
    d.rectangle([6, 14, 8, 18], fill=hx("#fff3c9"))
    d.line([(7, 13), (7, 20)], fill=hx("#a5662f"))
    d.line([(8, 13), (8, 20)], fill=hx("#a5662f"))
    d.rectangle([4, 21, 11, 23], fill=hx("#2a2530"))
    save(im, "lamp.png")

    # well 24x28
    w, h = 24, 28
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle([5, 10, 6, 24], fill=hx("#3f2c20"))
    d.rectangle([17, 10, 18, 24], fill=hx("#3f2c20"))
    d.polygon([(1, 11), (12, 4), (23, 11)], fill=OUTLINE)
    d.polygon([(3, 10), (12, 5), (21, 10)], fill=hx("#6a4a34"))
    d.line([(5, 9), (12, 5)], fill=hx("#8a6548"))
    d.rectangle([3, 20, 20, 27], fill=OUTLINE)
    d.ellipse([3, 16, 20, 24], fill=hx("#5a5766"))
    d.ellipse([5, 17, 18, 22], fill=hx("#2a3b4a"))
    d.rectangle([4, 21, 19, 26], fill=hx("#6f6b7d"))
    d.line([(5, 22), (18, 22)], fill=hx("#8d8a9d"))
    d.line([(5, 25), (18, 25)], fill=hx("#514f5e"))
    save(im, "well.png")

    # bench 24x14
    w, h = 24, 14
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle([2, 6, 21, 9], fill=hx("#6a4a32"))
    d.line([(2, 6), (21, 6)], fill=hx("#8d6a4a"))
    for x in (3, 19):
        d.line([(x, 10), (x, 13)], fill=hx("#3a2a20"))
        d.line([(x + 1, 10), (x + 1, 13)], fill=hx("#3a2a20"))
    d.rectangle([1, 4, 22, 6], fill=hx("#5a3d2a"))
    save(im, "bench.png")


# ---------------------------------------------------------------------------
# NPC SPRITES (16 px wide)
# ---------------------------------------------------------------------------
def build_npc_director():
    pal = {
        "O": hx("#181420"), "H": hx("#3e4d6e"), "L": hx("#5a6d94"), "S": hx("#f0c59a"),
        "E": hx("#201724"), "W": hx("#eef0f2"), "w": hx("#c7ccd6"), "T": hx("#e3c88e"),
        "C": hx("#384768"), "c": hx("#2b3752"), "G": hx("#f3d27a"), "B": hx("#3a2a20"), "b": hx("#2a1c16"),
    }
    rows = [
        "................",
        ".....OOOOOO.....",
        "....OHLLLLHO....",
        "....OHSSSSHO....",
        "....OSESSESO....",
        "....OSSWSSSO....",
        "....OWWWWWWO....",
        "...OWwWWWWwO....",
        "..OCCWWWWWWCO...",
        "..OHCCWWWWCCO...",
        "..OHCcTTTTcCO...",
        "..OHCcTTTTcCO...",
        "..OHCcTTTTcCO...",
        "..OHCcTTTTcCO...",
        "..OGCcTTTTcCO...",
        "...OcCCTTTCCO...",
        "....OcCCCCCO....",
        "....OBB..BBO....",
        "....OBB..BBO....",
        "....OBB..BBO....",
        "....Obb..bbO....",
        "................",
    ]
    save(from_rows(rows, pal), "npc_director.png")


def build_npc_villager():
    pal = {
        "O": hx("#1b1620"), "H": hx("#7a4a2e"), "L": hx("#9c623c"), "S": hx("#f0c59a"),
        "E": hx("#201724"), "R": hx("#b8503a"), "r": hx("#8f3a2c"), "D": hx("#3f5a4a"),
        "d": hx("#2f463a"), "T": hx("#e7d2a8"), "B": hx("#4a3226"), "b": hx("#33221b"),
    }
    rows = [
        "................",
        ".....OOOOOO.....",
        "....OHLLLLHO....",
        "....OHSSSSHO....",
        "....OSESSESO....",
        "....OSSSSSSO....",
        "...ORRSSSSRRO...",
        "...ORrTTTTrRO...",
        "..ODDTRRRRTDDO..",
        "..ODDdTTTTdDDO..",
        "..ODDdTTTTdDDO..",
        "..ODDdTTTTdDDO..",
        "..ODDdTTTTdDDO..",
        "..ODDdTTTTdDDO..",
        "...ODdTTTTdDO...",
        "....OdDDDDdO....",
        "....OBB..BBO....",
        "....OBB..BBO....",
        "....OBB..BBO....",
        "....Obb..bbO....",
        "................",
    ]
    save(from_rows(rows, pal), "npc_villager.png")


def build_life_props():
    # market stall 46x40: wooden counter, striped awning, produce on top
    w, h = 46, 40
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for x in (4, 40):
        d.rectangle([x, 12, x + 2, 38], fill=OUTLINE)
        d.rectangle([x + 1, 13, x + 1, 37], fill=hx("#6a4a32"))
    # goods sitting on the counter
    # crate of apples (left)
    d.rectangle([5, 22, 17, 28], fill=OUTLINE)
    d.rectangle([6, 23, 16, 27], fill=hx("#8a5c38"))
    for cx, cy, cc in ((8, 22, "#c8453a"), (11, 21, "#d95a45"), (14, 22, "#c8453a"), (9, 20, "#d95a45"), (13, 20, "#e0704f")):
        d.ellipse([cx - 2, cy - 2, cx + 2, cy + 2], fill=OUTLINE)
        d.ellipse([cx - 1, cy - 1, cx + 1, cy + 1], fill=hx(cc))
        d.point((cx - 1, cy - 1), fill=hx("#ffb09a"))
    # loaves (middle)
    for bx0, by0 in ((21, 23), (27, 24), (24, 21)):
        d.ellipse([bx0, by0, bx0 + 7, by0 + 4], fill=OUTLINE)
        d.ellipse([bx0 + 1, by0 + 1, bx0 + 6, by0 + 3], fill=hx("#d9a052"))
        d.point((bx0 + 3, by0 + 1), fill=hx("#f3d27a"))
    # jars / bottles (right)
    for bx, top, col in ((35, 17, "#4f8fa6"), (38, 19, "#7a5aa6"), (41, 18, "#4f8fa6")):
        d.rectangle([bx, top + 2, bx + 2, 27], fill=OUTLINE)
        d.rectangle([bx + 1, top + 3, bx + 1, 26], fill=hx(col))
        d.rectangle([bx, top, bx + 2, top + 1], fill=OUTLINE)
        d.point((bx + 1, top), fill=hx("#e7d2a8"))
    # counter
    d.rectangle([2, 27, 43, 39], fill=OUTLINE)
    d.rectangle([3, 28, 42, 38], fill=hx("#7a5638"))
    d.line([(4, 29), (41, 29)], fill=hx("#9a7250"))
    for x in range(6, 42, 7):
        d.line([(x, 31), (x, 38)], fill=hx("#5c3f28"))
    d.line([(3, 35), (42, 35)], fill=hx("#5c3f28"))
    # striped awning (trapezoid) + scalloped edge
    cols = [hx("#3f7d7a"), hx("#e7d2a8")]
    n = 7
    for i in range(n):
        x0t = int(round(6 + i * 34 / n)); x1t = int(round(6 + (i + 1) * 34 / n))
        x0b = int(round(i * 46 / n)); x1b = int(round((i + 1) * 46 / n))
        cc = cols[i % 2]
        d.polygon([(x0t, 1), (x1t, 1), (x1b, 14), (x0b, 14)], fill=cc)
        d.rectangle([x0b, 14, max(x0b, x1b - 1), 16], fill=cc)
    d.line([(6, 1), (40, 1)], fill=OUTLINE)
    d.line([(6, 1), (0, 14)], fill=OUTLINE)
    d.line([(40, 1), (45, 14)], fill=OUTLINE)
    for x in range(0, 46, 7):
        d.line([(x, 16), (min(45, x + 3), 17)], fill=OUTLINE)
    save(im, "stall.png")

    # barrel 14x18
    w, h = 14, 18
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle([2, 1, 11, 16], fill=OUTLINE)
    d.rectangle([1, 4, 12, 13], fill=OUTLINE)
    d.polygon([(2, 2), (11, 2), (12, 4), (12, 13), (11, 15), (2, 15), (1, 13), (1, 4)], fill=hx("#7a5638"))
    d.line([(2, 3), (2, 14)], fill=hx("#9a7250"))
    d.line([(6, 3), (6, 14)], fill=hx("#5c3f28"))
    d.line([(9, 3), (9, 14)], fill=hx("#5c3f28"))
    for y in (5, 12):
        d.line([(1, y), (12, y)], fill=hx("#3a3540"))
        d.line([(1, y + 1), (12, y + 1)], fill=hx("#9a96a8"))
    d.ellipse([2, 1, 11, 4], fill=hx("#8a6544"))
    d.line([(3, 2), (10, 2)], fill=hx("#5c3f28"))
    save(im, "barrel.png")

    # crate 18x15
    w, h = 18, 15
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle([1, 1, 16, 13], fill=OUTLINE)
    d.rectangle([2, 2, 15, 12], fill=hx("#8a6544"))
    d.rectangle([2, 2, 15, 4], fill=hx("#a47e58"))
    d.line([(2, 8), (15, 8)], fill=hx("#5c3f28"))
    d.line([(3, 4), (14, 12)], fill=hx("#5c3f28"))
    d.line([(14, 4), (3, 12)], fill=hx("#5c3f28"))
    d.line([(2, 2), (15, 2)], fill=hx("#c2a078"))
    save(im, "crate.png")

    # signpost 20x30
    w, h = 20, 30
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle([9, 4, 11, 28], fill=OUTLINE)
    d.rectangle([10, 5, 10, 27], fill=hx("#6a4a32"))
    d.rectangle([8, 27, 12, 29], fill=OUTLINE)
    # top board pointing right
    d.polygon([(2, 5), (14, 5), (18, 8), (14, 12), (2, 12)], fill=OUTLINE)
    d.polygon([(3, 6), (13, 6), (16, 8), (13, 11), (3, 11)], fill=hx("#a47e58"))
    d.line([(4, 6), (13, 6)], fill=hx("#c2a078"))
    d.line([(6, 8), (12, 8)], fill=hx("#5c3f28"))
    # bottom board pointing left
    d.polygon([(18, 14), (6, 14), (2, 17), (6, 21), (18, 21)], fill=OUTLINE)
    d.polygon([(17, 15), (7, 15), (4, 17), (7, 20), (17, 20)], fill=hx("#8a6544"))
    d.line([(8, 17), (15, 17)], fill=hx("#5c3f28"))
    d.rectangle([9, 22, 11, 23], fill=hx("#b0acc2"))
    save(im, "signpost.png")


def build_npc_merchant():
    pal = {
        "O": hx("#1b1620"), "H": hx("#b9812f"), "L": hx("#e2b45a"), "S": hx("#f0c59a"),
        "E": hx("#201724"), "R": hx("#3f6a58"), "r": hx("#2f5143"), "T": hx("#eadfc2"),
        "A": hx("#c9b58f"), "B": hx("#4a3226"), "b": hx("#33221b"),
    }
    rows = [
        "................",
        "....OOOOOOOO....",
        "...OHHLLLLHHO...",
        "...OHSSSSSSHO...",
        "...OSESSESSO....",
        "....OSSSSSSO....",
        "...OHRSSSSRHO...",
        "...OHRTTTTRHO...",
        "..ORRRTTTTRRRO..",
        "..ORrTTTTTTrRO..",
        "..ORrTTAATTrRO..",
        "..ORrTTAATTrRO..",
        "..ORrTTTTTTrRO..",
        "..ORrTTTTTTrRO..",
        "...OrTTTTTTrO...",
        "...ORrRRRRrRO...",
        "....OBB..BBO....",
        "....OBB..BBO....",
        "....OBB..BBO....",
        "....Obb..bbO....",
        "................",
    ]
    save(from_rows(rows, pal), "npc_merchant.png")


def build_npc_smith():
    pal = {
        "O": hx("#17131c"), "H": hx("#5a3a26"), "L": hx("#7a5236"), "S": hx("#e8b58a"),
        "E": hx("#201724"), "B": hx("#3a2a22"), "b": hx("#2a1d18"), "D": hx("#5a4636"),
        "d": hx("#44352a"), "A": hx("#8a5a34"), "a": hx("#6f4628"), "C": hx("#3d3a44"),
        "c": hx("#2c2a32"), "M": hx("#c9c4d2"),
    }
    rows = [
        "................",
        "....OOOOOOOO....",
        "...OHLLLLLLHO...",
        "...OLSSSSSSLO...",
        "....OSESSESO....",
        "....OBSSSSBO....",
        "...OBbBBBBbBO...",
        "..ODDbABBBAdDO..",
        "..ODDAAAAAADDO..",
        "..ODdAaaaaAdDO..",
        "..OSdAaaaaAdSO..",
        "..OSdAaaaaAdSO..",
        "..OSdAaaaaAdSO..",
        "...OdAaaaaAdO...",
        "...OSdAaaAdSO...",
        "....OdAAAAAdO...",
        "....OCcCCcCO....",
        "....OCC..CCO....",
        "....OCC..CCO....",
        "....OBB..BBO....",
        "....Obb..bbO....",
        "................",
    ]
    save(from_rows(rows, pal), "npc_smith.png")


def build_preview():
    names = ["tiles.png", "school.png", "library.png", "forge.png", "shop.png", "training.png",
             "house1.png", "house2.png", "portal.png", "lamp.png", "well.png", "bench.png",
             "stall.png", "barrel.png", "crate.png", "signpost.png",
             "npc_director.png", "npc_villager.png", "npc_merchant.png", "npc_smith.png"]
    scale = 3
    gap = 14
    imgs = [(n, Image.open(os.path.join(OUT, n)).convert("RGBA")) for n in names]
    total_w = 16 + sum(im.width * scale + gap for _, im in imgs)
    max_h = max(im.height * scale for _, im in imgs)
    sheet = Image.new("RGBA", (total_w, max_h + 32), hx("#2e3a36"))
    x = 8
    for n, im in imgs:
        big = im.resize((im.width * scale, im.height * scale), Image.NEAREST)
        sheet.alpha_composite(big, (x, 16 + max_h - big.height))
        x += big.width + gap
    sheet.save(os.path.join(ROOT, "tools", "preview_town.png"))


def main():
    build_tiles()
    build_school()
    build_library()
    build_forge()
    build_shop()
    build_training()
    build_house("house1.png", 60, 74, hx("#6b3f3a"), hx("#8b544c"), hx("#4e2c29"),
                hx("#b3a488"), hx("#cbbda0"), hx("#8d7f67"))
    build_house("house2.png", 56, 70, hx("#345062"), hx("#44687f"), hx("#263b4a"),
                hx("#a9a58f"), hx("#c1bda5"), hx("#85816d"))
    build_portal()
    build_props()
    build_life_props()
    build_npc_director()
    build_npc_villager()
    build_npc_merchant()
    build_npc_smith()
    build_preview()
    print("town art generated in", OUT)


if __name__ == "__main__":
    main()
