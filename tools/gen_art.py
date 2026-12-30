"""Generates Learn Magic placeholder pixel art into assets/art.

All shapes are authored as tiny pixel maps / procedural pixel clusters so the
result stays crisp at the internal 480x270 resolution. Feel free to replace
the PNGs with hand-drawn art later: the game only relies on file names and
cell sizes.
"""
from __future__ import annotations

import os
import random
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ART = os.path.join(ROOT, "assets", "art")
os.makedirs(ART, exist_ok=True)


def hx(s: str, a: int = 255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def from_rows(rows, pal):
    w = len(rows[0])
    for i, r in enumerate(rows):
        if len(r) != w:
            raise ValueError(f"row {i} has len {len(r)} != {w}: {r!r}")
    img = Image.new("RGBA", (w, len(rows)), (0, 0, 0, 0))
    px = img.load()
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch != ".":
                if ch not in pal:
                    raise KeyError(f"unknown palette char {ch!r}")
                px[x, y] = pal[ch]
    return img


def flip(img):
    return img.transpose(Image.FLIP_LEFT_RIGHT)


def place(dst, src, x, y):
    dst.alpha_composite(src, (x, y))


def save(img, name):
    path = os.path.join(ART, name)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    return path


# --------------------------------------------------------------------------
# HERO  (sheet: 6 cols [idle, blink, walk0, walk1, walk2, walk3] x 4 rows [down, left, right, up], 16x20)
# --------------------------------------------------------------------------
HERO_PAL = {
    "O": hx("#1a2338"),  # outline
    "H": hx("#3c527f"),  # hood / cloak mid
    "L": hx("#5f80b8"),  # hood highlight
    "d": hx("#2a3858"),  # deep shade
    "S": hx("#f2c79b"),  # skin
    "K": hx("#d49a72"),  # skin shade / closed eyelid
    "E": hx("#201724"),  # eye
    "R": hx("#ea8c3a"),  # scarf
    "r": hx("#b65c2a"),  # scarf shade
    "Y": hx("#ffd066"),  # scarf spark
    "C": hx("#34486f"),  # robe
    "c": hx("#253356"),  # robe shade
    "T": hx("#f0d49a"),  # cream trim
    "G": hx("#e7b45a"),  # belt buckle / charm
    "B": hx("#5e3d2b"),  # boot
    "b": hx("#3a2419"),  # boot sole
}

HERO_DOWN = [
    "................",
    ".....OOOOOO.....",
    "....OHHLLLHO....",
    "....OHSSSSHO....",
    "....OSESSESO....",
    "....OSSKKSSO....",
    "....OOSSSSOO....",
    "...RYRRRRRRYR...",
    "..OCCRRRRRRCCO..",
    "..OCcTTTTTTcCO..",
    "..OCcCTTTTcCcO..",
    "..OCcCTGGTcCcO..",
    "..OCcCTGGTcCcO..",
    "..OCcCTTTTcCcO..",
    "...OcCCTTTCCO...",
]
HERO_DOWN_BLINK = list(HERO_DOWN)
HERO_DOWN_BLINK[4] = "....OSKSSKSO...."

HERO_UP = [
    "................",
    ".....OOOOOO.....",
    "....OHHLLLHO....",
    "....OHHLLHHO....",
    "....OHLLLLHO....",
    "....OHHLLHHO....",
    "....OHHHHHHO....",
    "...RYRRRRRRYR...",
    "..OCCRRRRRRCCO..",
    "..OCcCCCCCCcCO..",
    "..OCcCCCTCCCcO..",
    "..OCcCCCTCCCcO..",
    "..OCcCCCTCCCcO..",
    "..OCcCCCCCCcCO..",
    "...OcCCCCCCCO...",
]

HERO_SIDE = [
    "................",
    ".....OOOOOO.....",
    "....OHHLLLHO....",
    "....OHLLLSSO....",
    "....OHLLSSEO....",
    "....OHLSSSSO....",
    "....OHHSSSO.....",
    "...RYRRRRRRYR...",
    "..OCCRRRRRRCCO..",
    "..OCcTTTTTTcCO..",
    "..OCcCTTTTcCcO..",
    "..OCcCTGGTcCcO..",
    "..OCcCTGGTcCcO..",
    "..OCcCTTTTcCcO..",
    "...OcCCTTTCCO...",
]
HERO_SIDE_BLINK = list(HERO_SIDE)
HERO_SIDE_BLINK[4] = "....OHLLSSKO...."

BOOT = ["OBB", "OBB", "Obb"]


def hero_frame(body, leg_cols, left_off, right_off, body_dy=0):
    rows = [list("." * 16) for _ in range(20)]
    for i, line in enumerate(body):
        y = i + body_dy
        if 0 <= y < 20:
            rows[y] = list(line)
    for (cx, off) in ((leg_cols[0], left_off), (leg_cols[1], right_off)):
        for i, line in enumerate(BOOT):
            y = 16 + off + i
            if y >= 20:
                continue
            for j, ch in enumerate(line):
                if ch != ".":
                    rows[y][cx + j] = ch
    return from_rows(["".join(r) for r in rows], HERO_PAL)


def build_hero():
    # 6 columns: idle, blink, walk0..walk3 (pass frames bob the torso up by 1 px)
    sheet = Image.new("RGBA", (96, 80), (0, 0, 0, 0))
    down = [
        hero_frame(HERO_DOWN, (4, 9), 0, 0),
        hero_frame(HERO_DOWN_BLINK, (4, 9), 0, 0),
        hero_frame(HERO_DOWN, (4, 9), -1, 1, 0),
        hero_frame(HERO_DOWN, (4, 9), 0, 0, -1),
        hero_frame(HERO_DOWN, (4, 9), 1, -1, 0),
        hero_frame(HERO_DOWN, (4, 9), 0, 0, -1),
    ]
    up = [
        hero_frame(HERO_UP, (4, 9), 0, 0),
        hero_frame(HERO_UP, (4, 9), 0, 0),
        hero_frame(HERO_UP, (4, 9), -1, 1, 0),
        hero_frame(HERO_UP, (4, 9), 0, 0, -1),
        hero_frame(HERO_UP, (4, 9), 1, -1, 0),
        hero_frame(HERO_UP, (4, 9), 0, 0, -1),
    ]
    side = [
        hero_frame(HERO_SIDE, (4, 8), 0, 0),
        hero_frame(HERO_SIDE_BLINK, (4, 8), 0, 0),
        hero_frame(HERO_SIDE, (4, 8), -1, 1, 0),
        hero_frame(HERO_SIDE, (4, 8), 0, 0, -1),
        hero_frame(HERO_SIDE, (4, 8), 1, -1, 0),
        hero_frame(HERO_SIDE, (4, 8), 0, 0, -1),
    ]
    left = [flip(im) for im in side]
    rows = [down, left, side, up]
    for r, frames in enumerate(rows):
        for c, im in enumerate(frames):
            place(sheet, im, c * 16, r * 20)
    save(sheet, "hero.png")
    return sheet


# --------------------------------------------------------------------------
# ENEMIES
# --------------------------------------------------------------------------
IMP_PAL = {
    "O": hx("#1b1219"),
    "B": hx("#3d2a34"),
    "b": hx("#2a1c25"),
    "L": hx("#60413f"),
    "E": hx("#ffe08a"),
    "C": hx("#ff8f3c"),
    "F": hx("#ffc45e"),
}
IMP_0 = [
    "................",
    ".....C....C.....",
    "....OBBBBBBO....",
    "...OBBLLBBBBO...",
    "...OBEEBBEEBO...",
    "...OBBBBBBBBO...",
    "...OBBLCCBBBO...",
    "....OBBBBBBO....",
    "...OBBBBBBBBO...",
    "..OBBbBBBBbBBO..",
    "..OBBBO..OBBBO..",
    "...OOO....OOO...",
    "................",
    "................",
    "................",
    "................",
]
IMP_1 = [
    "................",
    "................",
    "....OBBBBBBO....",
    "...OBBLLBBBBO...",
    "...OBEEBBEEBO...",
    "...OBBBBBBBBO...",
    "...OBBLCCBBBO...",
    "....OBBBBBBO....",
    ".....C....C.....",
    "...OBBBBBBBBO...",
    "..OBBbBBBBbBBO..",
    "..OBBBO..OBBBO..",
    "...OOO....OOO...",
    "................",
    "................",
    "................",
]


def build_imp():
    sheet = Image.new("RGBA", (32, 16), (0, 0, 0, 0))
    place(sheet, from_rows(IMP_0, IMP_PAL), 0, 0)
    place(sheet, from_rows(IMP_1, IMP_PAL), 16, 0)
    save(sheet, "imp.png")
    return sheet


WISP_PAL = {
    "R": hx("#b8422a"),
    "F": hx("#ff8236"),
    "f": hx("#ffb14e"),
    "W": hx("#fff0bf"),
    "E": hx("#3a1a20"),
}


def wisp_frame(variant: int):
    tips = [
        [".......R........", "......RFR......."],
        ["......R..R......", ".......RFR......"],
        ["........R.......", ".......RFR......"],
        ["......R.R.......", ".......RFR......"],
    ][variant % 4]
    rows = [
        "................",
        tips[0],
        tips[1],
        ".....RFFFR......",
        "....RFFffFFR....",
        "...RFFfWWfFFR...",
        "...RFfWWWWfFR...",
        "...RFfEWWEfFR...",
        "...RFFfWWfFFR...",
        "....RFFffFFR....",
        "....RFFffFFR....",
        ".....RFffFR.....",
        "......RFFR......",
        ".......RR.......",
        "................",
        "................",
    ]
    # normalize width (some tip rows are 16 already); pad/truncate defensively
    fixed = []
    for r in rows:
        if len(r) < 16:
            pad = 16 - len(r)
            r = "." * (pad // 2) + r + "." * (pad - pad // 2)
        fixed.append(r[:16])
    return from_rows(fixed, WISP_PAL)


def build_wisp():
    sheet = Image.new("RGBA", (64, 16), (0, 0, 0, 0))
    for i in range(4):
        place(sheet, wisp_frame(i), i * 16, 0)
    save(sheet, "wisp.png")
    return sheet


# --------------------------------------------------------------------------
# ORBS (sheet 12x12 cells; 4 frames each for fire, water, earth, air, power, dark)
# --------------------------------------------------------------------------
# Orbs are glossy 12x12 pixel spheres with rim shading, a top-left highlight and
# animated sparks around the silhouette. Different kind palettes make them read
# as "collect me" against the calmer ground. The orb of power is LIGHT (a pale
# golden-white pearl), the dark orb is CORRUPTED (near-black violet with a
# smouldering magenta crack and a sickly violet halo).
ORB_PAL_FIRE = {
    "O": hx("#4a1a12"),  # dark rim
    "R": hx("#8c3418"),  # lower shade
    "F": hx("#e0561f"),  # body
    "f": hx("#ff8a33"),  # lit body
    "Y": hx("#ffc45a"),  # highlight
    "W": hx("#fff0c4"),  # specular
}
ORB_PAL = ORB_PAL_FIRE  # projectiles reuse the fire palette
# Orb of power: LIGHT. Pale golden-white pearl with a warm rim and white sparks.
ORB_PAL_POWER = {
    "O": hx("#8a6a34"),   # warm rim
    "R": hx("#c29a52"),   # lower shade
    "F": hx("#f0d488"),   # body
    "f": hx("#ffe9a8"),   # lit body
    "Y": hx("#fff7de"),   # highlight
    "W": hx("#ffffff"),   # specular
}
# Dark orb: CORRUPTED. Almost black violet, a jagged glowing crack and a smothered glint.
ORB_PAL_DARK = {
    "O": hx("#0d0714"),   # near-black rim
    "P": hx("#221132"),   # dark violet body
    "R": hx("#150a20"),   # lower shade
    "V": hx("#45206b"),   # violet body light
    "L": hx("#a03cd0"),   # glowing crack
    "M": hx("#ff5a8a"),   # hot magenta core of the corruption
    "W": hx("#d8b8ee"),   # dim, almost smothered specular
}
# One fixed palette per element + power; every orb shares the same glossy sphere
# geometry so players can tell them apart by colour and fixed HUD position.
ORB_PALETTES = {
    "fire": ORB_PAL_FIRE,
    "water": {
        "O": hx("#0e2c4a"),
        "R": hx("#184a7a"),
        "F": hx("#2a78d0"),
        "f": hx("#4aa8f5"),
        "Y": hx("#a8e0ff"),
        "W": hx("#f0fbff"),
    },
    "earth": {
        "O": hx("#33280f"),
        "R": hx("#5a4a1c"),
        "F": hx("#8f7a2c"),
        "f": hx("#c4a63e"),
        "Y": hx("#e8d070"),
        "W": hx("#fff6c8"),
    },
    "air": {
        "O": hx("#1c4a44"),
        "R": hx("#2f6e66"),
        "F": hx("#5fa89e"),
        "f": hx("#9ad8cc"),
        "Y": hx("#d6f6ee"),
        "W": hx("#f6fffd"),
    },
    "power": ORB_PAL_POWER,
    "dark": ORB_PAL_DARK,
}
ORB_SPHERE_BASE = [
    "............",
    "....OOOO....",
    "...OFFFFO...",
    "..OFfYYfFO..",
    "..OfYWWYfO..",
    ".OFfYWWYfFO.",
    ".OFfYYffFFO.",
    ".OFFfffFFRO.",
    "..OFFfFFRO..",
    "...OFFFRO...",
    "....OOOO....",
    "............",
]
ORB_SPHERE_BASE_B = [
    "............",
    "....OOOO....",
    "...OFFFFO...",
    "..OFfYYfFO..",
    "..OfYWWYfO..",
    ".OFfYWWYfFO.",
    ".OFfYYffFFO.",
    ".OFFfffFFRO.",
    "..OFFfFFRO..",
    "...ORFFRO...",
    "....OOOO....",
    "............",
]
# The orb of power is LIGHT and has its own silhouette: a radiant four-point star with a
# white-gold core (no other orb is a sphere-star), twinkling between two ray lengths.
ORB_POWER_BASE = [
    "............",
    ".....OO.....",
    "....OYYO....",
    "..O.OYWO.O..",
    "..OOYWWYOO..",
    ".OYYWWWWYYO.",
    "OOYWWWWWWYOO",
    ".OYYWWWWYYO.",
    "..OOYWWYOO..",
    "..O.OYWO.O..",
    "....OYYO....",
    ".....OO.....",
]
ORB_POWER_BASE_B = [
    "............",
    "....OYYO....",
    "....OYYO....",
    ".O..OYWO..O.",
    "..OOYWWYOO..",
    ".OYYWWWWYYO.",
    "OOYWWWWWWYOO",
    ".OYYWWWWYYO.",
    "..OOYWWYOO..",
    ".O..OYWO..O.",
    "....OYYO....",
    "....OYYO....",
]
# The corrupted dark orb: blackened rim, violet body, a bright magenta/violet
# crack running from the upper right down across the sphere, and a pale glint
# that is almost swallowed by the darkness.
ORB_DARK_BASE = [
    "............",
    "....OOOO....",
    "...OPPPPO...",
    "..OPPVVVPO..",
    "..OPVLMPPO..",
    ".OPPVLMMPPO.",
    ".OPPPVLMPPO.",
    ".ORPPVLMPPO.",
    "..ORPVLPPO..",
    "...ORPRRO...",
    "....OOOO....",
    "............",
]
# extra sparks around the orb: (x, y, palette char)
_ELEMENT_SPARKS = [
    [(2, 1, "Y"), (10, 3, "f"), (9, 10, "Y"), (1, 8, "F")],
    [(1, 3, "Y"), (10, 5, "f"), (8, 11, "Y"), (3, 9, "F")],
    [(3, 0, "Y"), (11, 4, "f"), (9, 9, "Y"), (0, 7, "F")],
    [(1, 1, "Y"), (9, 4, "f"), (10, 10, "Y"), (2, 9, "F")],
]
ORB_SPARKS = {k: _ELEMENT_SPARKS for k in ("fire", "water", "earth", "air")}
# light sparks around the orb of power: white / pale gold motes
ORB_SPARKS["power"] = [
    [(0, 1, "W"), (11, 2, "Y"), (10, 11, "W"), (1, 10, "Y")],
    [(2, 0, "Y"), (11, 5, "W"), (8, 11, "Y"), (0, 6, "W")],
    [(0, 4, "Y"), (10, 0, "W"), (11, 8, "Y"), (2, 11, "W")],
    [(3, 1, "W"), (11, 3, "Y"), (7, 11, "W"), (0, 8, "Y")],
]
# corrupted motes around the dark orb: dull violet with a couple of magenta embers
ORB_SPARKS["dark"] = [
    [(2, 1, "V"), (10, 3, "M"), (9, 10, "V"), (1, 8, "P")],
    [(1, 3, "P"), (10, 5, "L"), (8, 11, "V"), (3, 9, "M")],
    [(3, 0, "V"), (11, 4, "P"), (9, 9, "M"), (0, 7, "V")],
    [(1, 1, "L"), (9, 4, "V"), (10, 10, "P"), (2, 9, "V")],
]
ORB_ORDER = ["fire", "water", "earth", "air", "power", "dark"]

# Projectile palettes: the projectile pixel maps only use R (shade/outline), F (body),
# f (lit body) and W (hot core). The elemental orbs already have all four; the corrupted
# dark magic gets its own mapping (black rim, violet body, smouldering magenta core).
ORB_PROJ_PALETTES = {
    "water": ORB_PALETTES["water"],
    "earth": ORB_PALETTES["earth"],
    "air": ORB_PALETTES["air"],
    "dark": {
        "R": hx("#150a20"),
        "F": hx("#3a1a4e"),
        "f": hx("#8a34b8"),
        "W": hx("#f0c0ff"),
    },
}


def orb_frame(kind: str, i: int):
    pal = ORB_PALETTES[kind]
    if kind == "power":
        base = ORB_POWER_BASE if i % 2 == 0 else ORB_POWER_BASE_B
    elif kind == "dark":
        base = ORB_DARK_BASE
    else:
        base = ORB_SPHERE_BASE if i % 2 == 0 else ORB_SPHERE_BASE_B
    img = from_rows(base, pal)
    px = img.load()
    for (x, y, ch) in ORB_SPARKS[kind][i % 4]:
        px[x, y] = pal[ch]
    return img


def build_orbs():
    # 24 frames of 12x12: fire 0-3, water 4-7, earth 8-11, air 12-15, power 16-19, dark 20-23
    sheet = Image.new("RGBA", (12 * 4 * len(ORB_ORDER), 12), (0, 0, 0, 0))
    for k, kind in enumerate(ORB_ORDER):
        for i in range(4):
            place(sheet, orb_frame(kind, i), (k * 4 + i) * 12, 0)
    save(sheet, "orbs.png")
    return sheet


# --------------------------------------------------------------------------
# PROJECTILES
# --------------------------------------------------------------------------
def build_projectiles():
    """Projectile sprites. Fire uses the fire orb palette; the other elements (and the
    corrupted dark magic) are the same silhouettes recoloured with their own palettes,
    so a water bolt reads as water, a stone lance as earth and a dark orb as corruption."""
    bolt_rows = [
        "........",
        ".R......",
        ".Rf..f..",
        ".RFfWFf.",
        ".RfFWWF.",
        ".RFFfFf.",
        "..R.R...",
        "........",
    ]
    fire_rows = [
        "............",
        "....R..R....",
        "...RFFRFR...",
        "..RFfFFfFR..",
        "..RFfWWfFR..",
        "..RFfWWfFR..",
        "..RFFfWfFR..",
        "..RFFffFFR..",
        "...RFFFFR...",
        "....RFFR....",
        ".....RR.....",
        "............",
    ]
    lance_rows = [
        "....................",
        "..RR................",
        ".RFFR...............",
        "..RfFR....R.........",
        ".RFFfFR..RFR..R.....",
        ".RfFfWWFFFFFRfWFR...",
        "..RFfWWWWWWWWWWWWR..",
        "..RFFfFFFFFFFFFFR...",
        "....RFFR..RFR..R....",
        ".....R.....R........",
    ]
    # pad every row to width 20
    lance_rows = [r + "." * (20 - len(r)) for r in lance_rows]
    ember = from_rows([
        "......",
        "..Rf..",
        ".RFWF.",
        ".RFFR.",
        "..RR..",
        "......",
    ], ORB_PAL)
    save(from_rows(bolt_rows, ORB_PAL), "bolt.png")
    save(from_rows(fire_rows, ORB_PAL), "fireball.png")
    save(from_rows(lance_rows, ORB_PAL), "lance.png")
    save(ember, "ember.png")
    # recoloured variants: water / earth / air / dark
    for el in ("water", "earth", "air", "dark"):
        pal = ORB_PROJ_PALETTES[el]
        save(from_rows(bolt_rows, pal), "bolt_%s.png" % el)
        save(from_rows(fire_rows, pal), "fireball_%s.png" % el)
        save(from_rows(lance_rows, pal), "lance_%s.png" % el)


# --------------------------------------------------------------------------
# TILES (sheet: 8 tiles of 16x16 -> 128x16)
# --------------------------------------------------------------------------
def build_tiles():
    """Calm, low-contrast ground palette so spells, orbs and enemies pop against it."""
    W = 16
    sheet = Image.new("RGBA", (W * 8, W), (0, 0, 0, 0))
    palettes = {
        "grass": [hx("#30473b"), hx("#334b3e"), hx("#374f42"), hx("#2b4036"), hx("#3c5648")],
        "grass_dry": [hx("#48573f"), hx("#516047")],
        "dirt": [hx("#58483c"), hx("#5d4d40"), hx("#514238"), hx("#635245"), hx("#483b32")],
        "stone": [hx("#646271"), hx("#6a6878"), hx("#5c5a69"), hx("#737181"), hx("#52505f")],
        "flower_w": [hx("#cfc9ab"), hx("#a89a6d")],
        "flower_y": [hx("#c6ae6c"), hx("#9e8650")],
        "flower_b": [hx("#8a99bd"), hx("#c9c4ad")],
        "leaf": [hx("#806243"), hx("#927250")],
    }

    def base_tile(kind, seed):
        rng = random.Random(seed)
        im = Image.new("RGBA", (W, W), palettes[kind][0])
        px = im.load()
        pals = palettes[kind]
        for y in range(W):
            for x in range(W):
                r = rng.random()
                if r < 0.11:
                    px[x, y] = pals[1]
                elif r < 0.18:
                    px[x, y] = pals[2]
                elif r < 0.20:
                    px[x, y] = pals[3]
        # only a couple of very subtle blade marks
        for _ in range(2):
            x, y = rng.randrange(1, W - 1), rng.randrange(2, W - 3)
            px[x, y] = pals[min(len(pals) - 1, 2)]
            if kind == "grass":
                px[x, y - 1] = pals[4]
        return im

    def flower(im, x, y, pal_name, tall=True):
        px = im.load()
        stem = palettes["grass"][2]
        if tall:
            px[x, y + 2] = stem
            px[x, y + 1] = stem
        px[x, y] = palettes[pal_name][0]
        px[x - 1, y] = palettes[pal_name][1]
        px[x + 1, y] = palettes[pal_name][1]
        px[x, y - 1] = palettes[pal_name][1]

    t0 = base_tile("grass", 11)
    t1 = base_tile("grass", 23)
    # subtle blade tufts
    px = t1.load()
    for (x, y) in [(4, 6), (9, 11), (12, 4)]:
        px[x, y] = palettes["grass"][4]
        px[x, y - 1] = palettes["grass"][2]
        px[x - 1, y] = palettes["grass"][2]
    t2 = base_tile("grass", 37)
    flower(t2, 4, 5, "flower_w")
    flower(t2, 11, 10, "flower_b")
    t3 = base_tile("grass", 51)
    px = t3.load()
    for (x, y) in [(3, 4), (11, 11), (8, 7)]:
        px[x, y] = palettes["leaf"][0]
    px[5, 9] = palettes["grass_dry"][0]
    px[12, 3] = palettes["grass_dry"][1]

    t4 = base_tile("dirt", 61)
    t5 = base_tile("dirt", 73)
    px = t5.load()
    rng = random.Random(5)
    for _ in range(2):
        x, y = rng.randrange(3, 12), rng.randrange(3, 12)
        px[x, y] = palettes["stone"][2]
        px[x + 1, y] = palettes["stone"][3]
        px[x, y + 1] = palettes["stone"][4]
    # muted grass creeping in from one corner for a natural edge
    for (x, y) in [(0, 0), (1, 0), (0, 1), (0, 15), (1, 15), (0, 14)]:
        px[x, y] = palettes["grass"][0]

    # stone slab tile with a calm 1px border
    t6 = base_tile("stone", 89)
    px = t6.load()
    for x in range(W):
        px[x, 0] = palettes["stone"][4]
        px[x, W - 1] = palettes["stone"][2]
    for y in range(W):
        px[0, y] = palettes["stone"][4]
        px[W - 1, y] = palettes["stone"][2]
    px[3, 4] = palettes["stone"][3]
    px[10, 9] = palettes["stone"][3]
    px[7, 13] = palettes["stone"][2]
    px[8, 12] = palettes["stone"][2]

    t7 = base_tile("dirt", 97)
    px = t7.load()
    # a couple of darker pebbles instead of loud flowers
    for (x, y) in [(5, 6), (11, 10)]:
        px[x, y] = palettes["stone"][1]
        px[x + 1, y] = palettes["stone"][4]
        px[x, y + 1] = palettes["stone"][2]

    for i, im in enumerate([t0, t1, t2, t3, t4, t5, t6, t7]):
        place(sheet, im, i * W, 0)
    save(sheet, "tiles.png")
    return sheet


# --------------------------------------------------------------------------
# PROPS
# --------------------------------------------------------------------------
def build_tree1():
    rng = random.Random(101)
    w, h = 32, 40
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    outline = hx("#14231d")
    dk = hx("#1d362d")
    mid = hx("#294a3b")
    lt = hx("#385f4c")
    hi = hx("#4a7659")
    warm = hx("#ad743d")
    warm2 = hx("#c3904e")

    # trunk
    d.rectangle([13, 24, 18, 39], fill=hx("#3f2a20"), outline=hx("#2a1b15"))
    d.rectangle([14, 28, 15, 38], fill=hx("#573b2c"))
    d.rectangle([11, 37, 13, 39], fill=hx("#3f2a20"))
    d.rectangle([18, 37, 21, 39], fill=hx("#3f2a20"))
    d.line([12, 39, 22, 39], fill=hx("#231712"))

    # crown silhouette (clusters of pixels)
    blobs = [(16, 7, 8), (9, 12, 7), (23, 12, 7), (16, 14, 9), (11, 19, 7), (21, 19, 7), (16, 22, 7)]
    for (cx, cy, r) in blobs:
        d.ellipse([cx - r - 1, cy - r - 1, cx + r + 1, cy + r + 1], fill=outline)
    for (cx, cy, r) in blobs:
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=dk)
    # lit clumps (upper-left)
    for _ in range(30):
        cx = rng.randrange(6, 26)
        cy = rng.randrange(3, 22)
        if im.getpixel((cx, cy))[:3] == outline[:3]:
            continue
        r = rng.choice([1, 1, 2, 2])
        col = rng.choice([mid, mid, lt, lt, hi])
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=col)
    # dark lower-right under-shadow
    for _ in range(14):
        cx = rng.randrange(14, 27)
        cy = rng.randrange(14, 25)
        if im.getpixel((cx, cy))[:3] != outline[:3]:
            d.ellipse([cx - 1, cy - 1, cx + 1, cy + 1], fill=dk)
    # a few muted autumn accents (calm palette, no visual noise)
    for _ in range(3):
        cx = rng.randrange(7, 22)
        cy = rng.randrange(5, 19)
        if im.getpixel((cx, cy))[:3] not in (outline[:3], (0, 0, 0, 0)):
            im.putpixel((cx, cy), rng.choice([warm, warm2, warm2]))
            im.putpixel((cx + 1, cy), warm)
    save(im, "tree1.png")


def build_tree2():
    rng = random.Random(202)
    w, h = 28, 44
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    outline = hx("#262018")
    leaf_d = hx("#50492a")
    leaf_m = hx("#676035")
    leaf_l = hx("#807541")
    leaf_h = hx("#978a51")
    orange = hx("#b0743e")
    orange2 = hx("#c68c52")

    # slender birch-like trunk (muted so the crown blends with the calm ground)
    d.rectangle([12, 20, 15, 43], fill=hx("#b3a180"), outline=outline)
    d.rectangle([13, 21, 14, 42], fill=hx("#ccbb98"))
    for y in (25, 31, 36, 39):
        d.point((13, y), fill=hx("#4c3e32"))
        d.point((14, y + 1), fill=hx("#4c3e32"))
        d.point((13, y + 2), fill=hx("#786650"))
    d.line([10, 43, 17, 43], fill=hx("#2a1f16"))

    blobs = [(14, 7, 7), (8, 12, 6), (20, 12, 6), (14, 14, 7), (10, 18, 5), (18, 18, 5)]
    for (cx, cy, r) in blobs:
        d.ellipse([cx - r - 1, cy - r - 1, cx + r + 1, cy + r + 1], fill=outline)
    for (cx, cy, r) in blobs:
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=leaf_d)
    for _ in range(34):
        cx = rng.randrange(4, 24)
        cy = rng.randrange(2, 21)
        if im.getpixel((cx, cy))[:3] == outline[:3]:
            continue
        r = rng.choice([1, 1, 2])
        col = rng.choice([leaf_m, leaf_m, leaf_l, leaf_l, leaf_h])
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=col)
    # just a hint of warm ochre, no loud orange spots or ground flakes
    for _ in range(3):
        cx, cy = rng.randrange(7, 21), rng.randrange(5, 19)
        if im.getpixel((cx, cy))[:3] not in (outline[:3], (0, 0, 0, 0)):
            im.putpixel((cx, cy), rng.choice([orange, orange2]))
    save(im, "tree2.png")


def build_bush():
    rng = random.Random(303)
    w, h = 16, 12
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    out = hx("#14231d")
    dk, mid, lt, hi = hx("#1d362d"), hx("#294a3b"), hx("#375c4b"), hx("#4f7a5c")
    blobs = [(5, 6, 4), (10, 6, 4), (8, 4, 4), (7, 8, 3), (11, 8, 3)]
    for cx, cy, r in blobs:
        d.ellipse([cx - r - 1, cy - r - 1, cx + r + 1, cy + r + 1], fill=out)
    for cx, cy, r in blobs:
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=dk)
    for _ in range(12):
        x, y = rng.randrange(2, 14), rng.randrange(1, 10)
        if im.getpixel((x, y))[:3] != out[:3]:
            im.putpixel((x, y), rng.choice([mid, lt, lt, hi]))
    for x, y in [(4, 6), (11, 5)]:
        im.putpixel((x, y), hx("#9e4a3f"))
        im.putpixel((x, y - 1), hx("#b96555"))
    save(im, "bush.png")


def build_rocks():
    rng = random.Random(404)
    # small rock 12x10
    w, h = 12, 10
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    out = hx("#2c2836")
    base, dark, light, hi = hx("#656273"), hx("#4a4757"), hx("#838092"), hx("#a09caf")
    poly = [(2, 8), (1, 4), (4, 1), (8, 1), (10, 4), (10, 8), (8, 9), (3, 9)]
    d.polygon(poly, fill=base, outline=out)
    d.polygon([(2, 7), (2, 4), (4, 2), (6, 2), (5, 5), (4, 8)], fill=light)
    d.line([(6, 2), (6, 5), (5, 7)], fill=dark)
    d.point((4, 2), fill=hi)
    d.point((3, 3), fill=hi)
    d.line([(7, 8), (10, 8)], fill=dark)
    save(im, "rock_small.png")

    # big rock 24x18
    w, h = 24, 18
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    poly = [(3, 16), (1, 9), (4, 4), (9, 1), (16, 2), (21, 6), (23, 12), (21, 16), (16, 17), (6, 17)]
    d.polygon(poly, fill=base, outline=out)
    d.polygon([(3, 9), (5, 5), (9, 2), (15, 3), (13, 7), (9, 10), (7, 14), (4, 15)], fill=light)
    d.polygon([(13, 7), (16, 3), (20, 6), (22, 11), (20, 15), (16, 16), (14, 12)], fill=dark)
    d.line([(9, 10), (12, 11), (14, 12)], fill=out)
    d.line([(12, 4), (13, 8), (16, 10)], fill=out)
    for p in [(6, 5), (7, 4), (9, 3), (10, 3), (5, 8), (8, 6)]:
        im.putpixel(p, hi)
    # moss on top
    for p in [(7, 2), (8, 2), (10, 2), (11, 3), (6, 3)]:
        im.putpixel(p, hx("#4c7a55"))
    save(im, "rock_big.png")


def build_brazier():
    w, h = 16, 24
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    out = hx("#211a24")
    stone_d, stone, stone_l = hx("#4e4b5b"), hx("#6f6b7d"), hx("#9590a5")
    iron_d, iron, iron_l = hx("#2b2730"), hx("#45404e"), hx("#6a6377")
    # pedestal
    d.polygon([(4, 23), (5, 15), (10, 15), (11, 23)], fill=stone, outline=out)
    d.line([(6, 16), (6, 22)], fill=stone_l)
    d.line([(9, 16), (9, 22)], fill=stone_d)
    d.rectangle([2, 21, 13, 23], fill=stone_d, outline=out)
    d.line([(3, 22), (12, 22)], fill=stone)
    # bowl
    d.polygon([(2, 12), (3, 9), (12, 9), (13, 12), (11, 15), (4, 15)], fill=iron, outline=out)
    d.line([(3, 10), (12, 10)], fill=iron_l)
    d.line([(4, 14), (11, 14)], fill=iron_d)
    # embers inside bowl
    rng = random.Random(77)
    for x in range(4, 12):
        if rng.random() < 0.85:
            im.putpixel((x, 9), rng.choice([hx("#ff9a3d"), hx("#ffce6b"), hx("#e05a28")]))
    for x in range(5, 11):
        if rng.random() < 0.6:
            im.putpixel((x, 8), rng.choice([hx("#ffb14e"), hx("#e05a28")]))
    save(im, "brazier.png")


def build_pillar():
    w, h = 16, 38
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    out = hx("#252230")
    stone_d, stone, stone_l, stone_h = hx("#565364"), hx("#767287"), hx("#9994a8"), hx("#bcb6c8")
    # broken top silhouette
    d.polygon([(3, 4), (5, 2), (7, 3), (9, 1), (12, 3), (13, 6), (13, 37), (2, 37), (2, 7)], fill=stone, outline=out)
    # fluting
    for x in (4, 7, 10):
        d.line([(x, 6), (x, 35)], fill=stone_d)
    for x in (5, 8, 11):
        d.line([(x, 7), (x, 34)], fill=stone_l)
    d.line([(11, 5), (11, 30)], fill=stone_h)
    # base
    d.rectangle([1, 32, 14, 36], fill=stone_d, outline=out)
    d.line([(2, 33), (13, 33)], fill=stone)
    d.line([(2, 35), (13, 35)], fill=hx("#3e3b4a"))
    # moss / ivy
    for p in [(3, 7), (3, 8), (2, 9), (3, 12), (4, 13), (3, 14), (12, 30), (13, 29)]:
        im.putpixel(p, hx("#4c7a55"))
    for p in [(3, 10), (3, 11), (12, 31)]:
        im.putpixel(p, hx("#6aa062"))
    save(im, "pillar.png")


def build_lantern_post():
    w, h = 16, 30
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    out = hx("#1c1822")
    wood_d, wood, wood_l = hx("#3a2a24"), hx("#553c2e"), hx("#7a583e")
    # post
    d.rectangle([7, 8, 9, 28], fill=wood, outline=out)
    d.line([(8, 9), (8, 27)], fill=wood_l)
    d.rectangle([5, 27, 11, 29], fill=wood_d, outline=out)
    # arm
    d.rectangle([3, 5, 11, 7], fill=wood_d, outline=out)
    d.line([(4, 5), (10, 5)], fill=wood_l)
    # hanging lantern
    d.line([(4, 8), (4, 10)], fill=out)
    d.rectangle([2, 11, 6, 17], fill=hx("#2b2730"), outline=out)
    d.rectangle([3, 12, 5, 16], fill=hx("#ffcf6b"))
    d.point((4, 13), fill=hx("#fff5d6"))
    d.point((3, 14), fill=hx("#ff9a3d"))
    d.line([(3, 17), (5, 17)], fill=out)
    save(im, "lantern.png")


def build_preview():
    """Human-readable upscaled contact sheet for tools/preview_art.png."""
    names = ["hero.png", "imp.png", "wisp.png", "orbs.png", "bolt.png", "fireball.png", "lance.png",
             "ember.png", "tiles.png", "tree1.png", "tree2.png", "bush.png", "rock_small.png",
             "rock_big.png", "brazier.png", "pillar.png", "lantern.png"]
    scale = 5
    pad = 12
    widths = []
    imgs = []
    for n in names:
        im = Image.open(os.path.join(ART, n)).convert("RGBA")
        imgs.append((n, im))
        widths.append(im.width * scale)
    total_w = 16 + sum(widths) + pad * (len(imgs) - 1)
    total_h = 80 + max(im.height * scale for _, im in imgs) + 24
    sheet = Image.new("RGBA", (total_w, total_h), hx("#2a2f3a"))
    x = 8
    for n, im in imgs:
        big = im.resize((im.width * scale, im.height * scale), Image.NEAREST)
        sheet.alpha_composite(big, (x, 16))
        x += big.width + pad
    sheet.save(os.path.join(ROOT, "tools", "preview_art.png"))


def main():
    build_hero()
    build_imp()
    build_wisp()
    build_orbs()
    build_projectiles()
    build_tiles()
    build_tree1()
    build_tree2()
    build_bush()
    build_rocks()
    build_brazier()
    build_pillar()
    build_lantern_post()
    build_preview()
    print("art generated in", ART)


if __name__ == "__main__":
    main()
