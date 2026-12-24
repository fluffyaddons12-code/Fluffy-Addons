#!/usr/bin/env python3
"""Builds Fluffy Pack for Minecraft 26.3.

    python3 resourcepack/make.py <26.3 client.jar>

Items, blocks and the HUD are drawn here: art.py holds the shapes and shade()
lights them, with no outlines. Menus and worn armour recolour the client's own
textures, so the jar is needed to build (it also gives the list of files each
set must cover).
"""
import io
import json
import math
import random
import shutil
import sys
import zipfile
from pathlib import Path

from PIL import Image

import art

HERE = Path(__file__).parent
# Inside the mod, so it is listed in the game's Resource Packs menu.
OUT = HERE.parent / "src/main/resources/resourcepacks/fluffy_pack"
TEX = OUT / "assets/minecraft/textures"
MODELS = OUT / "assets/minecraft/models/item"
jar = zipfile.ZipFile(sys.argv[1])
VANILLA = "assets/minecraft/textures/"
NAMES = {n[len(VANILLA):-4] for n in jar.namelist() if n.startswith(VANILLA) and n.endswith(".png")}
CLEAR = (0, 0, 0, 0)


def rgb(h, a=255):
    return (int(h[:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


def fade(c, a):
    return c[:3] + (a,)


WHITE, BLACK = rgb("ffffff"), rgb("000000")
ACCENT, LIGHT = rgb("845ef7"), rgb("c9bcfb")

# Five tones each, dark to light.
RAMPS = {
    "wooden": "4a2f1c 6f4a2c 94683f b78a58 d8b080",
    "stone": "44444a 606066 828288 a6a6ab cdcdd0",
    "copper": "6e2f22 9c4a34 cc6c4c e89272 f7c3a4",
    "iron": "6f6f7a 9a9aa6 c4c4ce e4e4ea ffffff",
    "golden": "95560f cc861a f2b630 ffd95a fff2ac",
    "diamond": "4a3fb4 6f78e8 7fb4f8 a9e0ff effcff",
    "netherite": "1d1821 332a39 4d4353 6b6071 978b9c",
    "leather": "4d2c18 6f4226 935d39 b47c52 d3a17a",
    "chainmail": "3f4149 5f626c 83868f a8abb3 d2d4da",
    "emerald": "0b5a30 159a4c 2fd06c 7df0a2 dcffe6",
    "hilt": "1a1722 28242f 3a3546 524b61 756d8a",
    "violet": "2c1c5e 4a2fa0 6d48dc 9676fa c9bcfb",
    "string": "8d7fc4 a698dc c0b4f0 d9d0fb f4f0ff",
    "pink": "8c2f62 c04d8a e773ae f7a2cb ffd6e9",
    "leaf": "1f5a1c 2f8428 4db13a 7fd35a b8f08c",
    "apple": "6d0f18 a01a26 d42f38 ee5f5c ffb0a4",
    "carrot": "a34508 d4640f f5861f ffab4a ffd796",
    "steak": "3e1d12 5b2c1b 7a3f27 985538 b87350",
    "fat": "9a6a48 c08e66 dcb48c efd2b0 fdeeda",
    "pearl": "0c2f38 125a62 1c8f8c 4fcab8 c4fff0",
    "snow": "9fb4cc bfd0e2 dce8f3 f1f7fc ffffff",
    "cat": "5c48a8 8b76d6 b3a0f2 cfc2fc f1ebff",
}
RAMPS = {k: [rgb(c) for c in v.split()] for k, v in RAMPS.items()}


def tone(ramp, v):
    """A colour from a ramp, v from 0 (dark) to 1 (light)."""
    ramp = RAMPS[ramp] if isinstance(ramp, str) else ramp
    v = max(0, min(1, v)) * (len(ramp) - 1)
    i = min(int(v), len(ramp) - 2)
    return mix(ramp[i], ramp[i + 1], v - i)


def cells(text):
    return {(x, y): c for y, row in enumerate(text.strip("\n").split("\n"))
            for x, c in enumerate(row) if c != "."}


def shade(text, ramps, size=16, form="flat"):
    """Lights a shape from the top left. Edges take a tone of their own colour, never an outline."""
    grid = cells(text) if isinstance(text, str) else text
    im = Image.new("RGBA", (size, size))
    for (x, y), part in grid.items():
        def same(dx, dy):  # both sides of a folded blade are one piece
            return (grid.get((x + dx, y + dy)) or ".").replace("D", "B") == part.replace("D", "B")
        peers = [p for p, c in grid.items() if c == part]
        x0, x1 = min(p[0] for p in peers), max(p[0] for p in peers)
        y0, y1 = min(p[1] for p in peers), max(p[1] for p in peers)
        u = (x - x0) / max(1, x1 - x0)
        w = (y - y0) / max(1, y1 - y0)
        if form == "round" and part == "M":
            v = 1.0 - 1.02 * math.hypot(u - .3, w - .26)
        else:
            v = .62 - .2 * (u + w - 1)
            v += .2 * ((not same(-1, 0)) + (not same(0, -1))) / 2
            v -= .3 * ((not same(1, 0)) + (not same(0, 1))) / 2
        im.putpixel((x, y), tone(ramps[part], v))
    return im


def save(name, im):
    path = TEX / (name + ".png")
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


def vanilla(name):
    return Image.open(io.BytesIO(jar.read(VANILLA + name + ".png"))).convert("RGBA")


def mcmeta(name, data):
    (TEX / (name + ".png.mcmeta")).write_text(json.dumps(data, indent=2) + "\n")


# ---------------------------------------------------------------- items
SWORDS = {  # light, mid, dark
    "wooden": "d9a877 a8764c 6f4a30", "stone": "c3c0cc 8d8a99 5b5868", "copper": "ffb08a dd7653 9c4a37",
    "iron": "ffffff d7d5e2 9b98ab", "golden": "fff3a0 ffcc3d cf8a1c", "diamond": "d8f4ff 7fcdfa 7c6cf0",
    "netherite": "8a6a93 55405f 2f2238",
}


def sword(material):
    """A stout blade with a paw pommel."""
    colours = dict(zip("LMD", map(rgb, SWORDS[material].split())))
    colours |= {"k": rgb("2a2038"), "K": rgb("584477"), "a": ACCENT, "A": rgb("5b3bc4"),
                "l": LIGHT, "p": rgb("ff9ecb"), "P": rgb("d96aa3")}
    im = Image.new("RGBA", (16, 16))
    for p, c in cells(art.SWORD).items():
        im.putpixel(p, colours[c])
    return im


def line(a, b):
    n = max(abs(a[0] - b[0]), abs(a[1] - b[1])) or 1
    return [(round(a[0] + (b[0] - a[0]) * i / n), round(a[1] + (b[1] - a[1]) * i / n)) for i in range(n + 1)]


# Long items run from the lower left to the upper right corner. "along" is x - y,
# "across" is x + y, and 15 is the middle line.
def bow(pull):
    limb = {}
    for y, x0, x1 in ((1, 9, 12), (2, 6, 14), (3, 4, 14), (4, 4, 8), (5, 5, 6)):
        for x in range(x0, x1 + 1):  # the lower limb mirrors the upper one
            limb[x, y] = limb[y, x] = "g" if x - y <= 2 else "h"
    im = Image.new("RGBA", (16, 16))
    top, bottom = (13, 4), (4, 13)
    nock = (8 + pull, 8 + pull)
    points = line(top, nock) + line(nock, bottom) if pull else line(top, bottom)
    for i, p in enumerate(points):
        im.putpixel(p, tone("string", 1 - .5 * i / len(points)))
    if pull:
        for i in range(9):
            x = y = nock[0] - i
            ramp, v = ("string", .8) if i < 2 else ("iron", .95) if i > 6 else ("wooden", .75)
            im.putpixel((x, y), tone(ramp, v))
            im.putpixel((x, y - 1), tone(ramp, v - .25))
    im.alpha_composite(shade(limb, {"h": "hilt", "g": "violet"}))
    return im


def spade():
    """A square-shouldered blade folded along its middle, B the lit half and D the shaded one."""
    grid = {}
    for y in range(16):
        for x in range(16):
            along, across = x - y, x + y - 15
            if 4 <= along <= 12 and abs(across) <= min(3, 14 - along):
                grid[x, y] = "B" if across <= 0 else "D"
            elif abs(across) <= 1 and -12 <= along <= 6:
                grid[x, y] = "g" if along >= 2 or along <= -10 else "h"
    return grid


def hoe():
    """A short straight blade at a right angle to the shaft."""
    grid = {}
    for y in range(16):
        for x in range(16):
            along, across = x - y, x + y - 15
            if 5 <= along <= 7 and -10 <= across <= -2:
                grid[x, y] = "B"
            elif abs(across) <= 1 and -12 <= along <= 8:
                grid[x, y] = "g" if along >= 5 or -8 <= along <= -5 else "h"
    return grid


def rod(cast):
    """An even rod with a wooden grip and a small reel; the bobber is gone while the line is out."""
    grid = {}
    for y in range(16):
        for x in range(16):
            along, across = x - y, x + y
            if 14 <= across <= 16 and -12 <= along <= 11:
                grid[x, y] = "w" if along <= -6 else "g" if along in (-5, -4, 5) else "h"
    for p in ((8, 9), (9, 9), (7, 10), (8, 10), (9, 10), (8, 11)):  # reel
        grid[p] = "r"
    if not cast:
        for y in range(3, 10):
            grid[14, y] = "s"
        for x in (13, 14, 15):
            grid[x, 10] = grid[x, 11] = "b"
            grid[x, 12] = "f"
    return shade(grid, {"h": "hilt", "g": "violet", "w": "wooden", "r": "iron", "s": "string",
                        "b": "apple", "f": "snow"})


def arrow(head):
    grid = {}
    for y in range(1, 15):
        for x in range(1, 15):
            along, across = x - y, x + y
            if along >= 9:
                grid[x, y] = "B"
            elif 14 <= across <= 16 and along >= -11:
                grid[x, y] = "h"
            elif 12 <= across <= 18 and -11 <= along <= -5:
                grid[x, y] = "f"
    return shade(grid, {"B": head, "h": "wooden", "f": "string"})


def orb(ramp, radius, cx=7.5, cy=7.5):
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            dx, dy = (x - cx) / radius, (y - cy) / radius
            if dx * dx + dy * dy <= 1.02:
                im.putpixel((x, y), tone(ramp, 1.02 - .62 * math.hypot(dx + .4, dy + .45)))
    return im


def items():
    shapes = {"pickaxe": art.PICKAXE, "axe": art.AXE, "shovel": spade(), "hoe": hoe(),
              "spear": art.SPEAR, "helmet": art.HELMET, "chestplate": art.CHESTPLATE,
              "leggings": art.LEGGINGS, "boots": art.BOOTS}
    materials = ("wooden", "stone", "copper", "iron", "golden", "diamond", "netherite", "leather", "chainmail")
    grey = [rgb(c * 3) for c in ("6e", "92", "b4", "d6", "f4")]
    for mat in materials:
        if f"item/{mat}_sword" in NAMES:
            save(f"item/{mat}_sword", sword(mat))
        for kind, shape in shapes.items():
            name = f"item/{mat}_{kind}"
            if name not in NAMES:
                continue
            if mat == "leather":  # dyed by the game, so the base is grey; SkyBlock dyes most armour
                save(name, shade(shape, {"M": grey}))
                save(name + "_overlay", Image.new("RGBA", (16, 16)))
            else:
                shaded = [mix(c, BLACK, .3) for c in RAMPS[mat]]
                save(name, shade(shape, {"M": mat, "B": mat, "D": shaded, "h": "hilt", "g": "violet"}))

    save("item/bow", bow(0))
    for i in range(3):
        save(f"item/bow_pulling_{i}", bow(i + 1))
    save("item/fishing_rod", rod(False))
    save("item/fishing_rod_cast", rod(True))
    save("item/arrow", arrow("iron"))
    save("item/spectral_arrow", arrow("golden"))

    pearl = orb("pearl", 6.3)
    for y, half in ((5, 0), (6, 1), (7, 1), (8, 1), (9, 1), (10, 0)):  # a cat's pupil
        for x in range(7, 8 + half):
            pearl.putpixel((x, y), tone("pearl", .02 + .03 * (x - 7)))
    save("item/ender_pearl", pearl)
    save("item/snowball", orb("snow", 5.4))
    for name, ramp in (("golden_apple", "golden"), ("apple", "apple")):
        save("item/" + name, shade(art.APPLE, {"M": ramp, "s": "wooden", "l": "leaf"}, form="round"))
    for name, ramp in (("golden_carrot", "golden"), ("carrot", "carrot")):
        im = shade(art.CARROT, {"M": ramp, "l": "leaf"})
        for p in ((7, 7), (8, 7), (5, 9), (6, 9), (4, 11)):
            im.putpixel(p, mix(im.getpixel(p), tone(ramp, 0), .35))
        save("item/" + name, im)
    steak = shade(art.STEAK, {"M": "steak", "f": "fat"})
    for (x, y), c in cells(art.STEAK).items():
        if c == "M" and (x + 2 * y) % 6 == 0:
            steak.putpixel((x, y), mix(steak.getpixel((x, y)), tone("steak", 0), .45))
    save("item/cooked_beef", steak)
    save("item/totem_of_undying", shade(art.TOTEM, {"M": "golden", "g": "violet", "f": "emerald"}))

    potions()
    save("item/diamond", gem(art.GEM, "diamond"))
    save("item/emerald", gem(art.EMERALD, "emerald"))
    for name, ramp in (("iron", "iron"), ("gold", "golden"), ("copper", "copper"), ("netherite", "netherite")):
        im = Image.new("RGBA", (16, 16))
        for (x, y), c in cells(art.INGOT).items():
            v = {"T": .98 - .02 * x, "M": .72 - .035 * (y - 8) - .012 * x, "D": .34 - .02 * (y - 5)}[c]
            im.putpixel((x, y), tone(ramp, v))
        save(f"item/{name}_ingot", im)


def gem(shape, ramp):
    """Facets: a bright table, light on the left, dark at the lower right."""
    im = Image.new("RGBA", (16, 16))
    grid = cells(shape)
    top = min(y for _, y in grid)
    for x, y in grid:
        dx = x - 7.5
        v = .66 - .055 * dx - .03 * (y - top)
        if y - top < 3 and abs(dx) < 3:
            v += .2
        elif abs(dx) > 1.5 and dx > 0 and y - top > 4:
            v -= .1
        im.putpixel((x, y), tone(ramp, v))
    return im


def potions():
    glass, fill = Image.new("RGBA", (16, 16)), Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 9.8)
            if d <= 4.9:
                rim = d > 3.8
                glass.putpixel((x, y), rgb("e6ecf6", 190 if rim and x + y < 17 else 120 if rim else 34))
                if d <= 3.9 and y >= 8:
                    g = round(255 - 13 * math.hypot(x - 5.5, y - 8) ** 1.1)
                    fill.putpixel((x, y), (g, g, g, 255))
    for y in (4, 5):
        for x in range(6, 10):
            glass.putpixel((x, y), rgb("e6ecf6", 170 if x in (6, 9) else 60))
    for x in range(6, 10):
        for y in (2, 3):
            glass.putpixel((x, y), tone("wooden", .85 - .12 * (x - 6) - .15 * (y - 2)))
    save("item/potion", glass)
    save("item/potion_overlay", fill)  # tinted by the potion's colour
    for name, ramp in (("splash_potion", "stone"), ("lingering_potion", "violet")):
        im = glass.copy()
        for x in range(5, 11):
            for y in (2, 3):
                im.putpixel((x, y), tone(ramp, .85 - .1 * (x - 5) - .15 * (y - 2)))
        save("item/" + name, im)


# ---------------------------------------------------------------- blocks
def grain(base, amount, seed, soft=.6):
    """Smooth tiling noise: large soft patches with a little fine grain on top."""
    r = random.Random(seed)
    coarse = [[r.uniform(-1, 1) for _ in range(4)] for _ in range(4)]
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            fx, fy = x / 4, y / 4
            ix, iy = int(fx), int(fy)
            tx, ty = (3 * (fx - ix) ** 2 - 2 * (fx - ix) ** 3), (3 * (fy - iy) ** 2 - 2 * (fy - iy) ** 3)
            a = coarse[iy][ix] * (1 - tx) + coarse[iy][(ix + 1) % 4] * tx
            b = coarse[(iy + 1) % 4][ix] * (1 - tx) + coarse[(iy + 1) % 4][(ix + 1) % 4] * tx
            t = amount * (soft * (a * (1 - ty) + b * ty) + (1 - soft) * r.uniform(-1, 1))
            im.putpixel((x, y), mix(base, WHITE if t > 0 else BLACK, abs(t)))
    return im


def ore(base, ramp):
    """Bright smooth clusters in calm stone, easy to spot without a frame."""
    im = base.copy()
    mask = cells(art.ORE)
    for x, y in mask:
        for p in ((x + 1, y), (x, y + 1)):
            if p not in mask and max(p) < 16:
                im.putpixel(p, mix(im.getpixel(p), BLACK, .28))
    for x, y in mask:
        v = .62 + .2 * ((x, y - 1) not in mask) + .14 * ((x - 1, y) not in mask) \
            - .24 * ((x, y + 1) not in mask) - .16 * ((x + 1, y) not in mask)
        im.putpixel((x, y), tone(ramp, v))
    return im


def planks(c, seed):
    r = random.Random(seed)
    im = Image.new("RGBA", (16, 16))
    for row in range(4):
        seam = (5, 12, 2, 9)[row]
        shift = r.uniform(-.05, .05)
        for i in range(4):
            streak = r.uniform(-.035, .035)
            for x in range(16):
                t = shift + streak + r.uniform(-.015, .015) + (.06 if i == 0 else 0)
                if i == 3:
                    t = -.24
                elif x == seam:
                    t = -.18
                im.putpixel((x, row * 4 + i), mix(c, WHITE if t > 0 else BLACK, abs(t)))
    return im


def cobble(base, seed, seam=.24):
    """Rounded stones with soft seams."""
    r = random.Random(seed)
    pts = [(r.uniform(0, 16), r.uniform(0, 16), r.uniform(-.05, .05)) for _ in range(10)]
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            near = []
            for px, py, t in pts:
                dx, dy = (x - px + 8) % 16 - 8, (y - py + 8) % 16 - 8
                near.append((math.hypot(dx, dy), dx, dy, t))
            near.sort()
            d, dx, dy, t = near[0]
            edge = near[1][0] - d
            v = t - .022 * (dx + dy) + r.uniform(-.02, .02)
            if edge < 1.3:
                v = -seam * (1 - edge / 2.6)
            im.putpixel((x, y), mix(base, WHITE if v > 0 else BLACK, min(1, abs(v))))
    return im


WOOL = {"white": "e9ecec", "orange": "f07613", "magenta": "bd44b3", "light_blue": "3aafd9",
        "yellow": "f8c527", "lime": "70b919", "pink": "ed8dac", "gray": "3e4447",
        "light_gray": "8e8e86", "cyan": "158991", "purple": "792aac", "blue": "35399d",
        "brown": "724728", "green": "546d1b", "red": "a02722", "black": "141519"}
# Close to the game's own colours, so islands built from both still match.
PLANKS = {"oak": "a9895a", "spruce": "775936", "birch": "c8b783", "jungle": "a87b58",
          "acacia": "b0613a", "dark_oak": "482f18", "mangrove": "7b3a34", "cherry": "e4b7b0",
          "pale_oak": "e4dbd9", "bamboo": "c5b156", "crimson": "69354b", "warped": "2f6f6a",
          "poplar": "998d82"}
# How strongly a pane shows in a menu. SkyBlock fills its menus with black and gray ones,
# so those almost vanish; the others carry meaning (locked, done, wrong) and stay readable.
PANE_ALPHA = {"black": 26, "gray": 70, "light_gray": 90, "white": 150}


def glass():
    def sheet(alpha, colour, glint):
        im = Image.new("RGBA", (16, 16), fade(colour, alpha))
        for p in glint:
            im.putpixel(p, fade(mix(colour, WHITE, .7), min(255, alpha + 110)))
        return im

    glint = ((2, 4), (3, 3), (4, 2), (12, 13), (13, 12))
    save("block/glass", sheet(0, WHITE, glint))
    save("block/glass_pane_top", Image.new("RGBA", (16, 16)))
    pane("glass_pane", rgb("dfe8f5"), 26)
    for name, c in WOOL.items():
        col = mix(rgb(c), WHITE, .12)
        save(f"block/{name}_stained_glass", sheet(84, col, ()))
        top = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in (7, 8):
                top.putpixel((x, y), fade(col, 84))
        save(f"block/{name}_stained_glass_pane_top", top)
        pane(f"{name}_stained_glass_pane", col, PANE_ALPHA.get(name, 190))


def pane(item, colour, alpha):
    """Pane items get their own flat picture, so menus look calm whatever the block looks like."""
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = mix(colour, WHITE, .10 * (1 - y / 15))
            im.putpixel((x, y), fade(c, alpha))
    save("item/" + item, im)
    OWN.add("item/" + item)
    MODELS.mkdir(parents=True, exist_ok=True)
    (MODELS / (item + ".json")).write_text(json.dumps(
        {"parent": "minecraft:item/generated", "textures": {"layer0": "minecraft:item/" + item}}, indent=2) + "\n")


OWN = set()  # pictures the game has no file for, used by this pack's own models


def blocks():
    stone, deep = grain(rgb("7d7d7f"), .11, 1), grain(rgb("505054"), .13, 2)
    nether = grain(rgb("612a2a"), .2, 3)
    save("block/stone", stone)
    save("block/deepslate", deep)
    ores = {"coal": "1a1a1e 26262b 36363c 4c4c54 6c6c76", "iron": "8a6048 b48668 d8ae92 efd0ba fff0e4",
            "copper": "8a3f28 b85c3e e07f58 f4a480 ffd2b8", "gold": "a8650e dc981c fcc93a ffe272 fff6c4",
            "redstone": "6a0a10 a01018 dc1e26 ff5a54 ffb4a8", "lapis": "142a7c 1f45b4 3568e4 6c9afc bcd4ff",
            "diamond": "1c7c9c 2cb0cc 58dcec 98f4fa e8ffff", "emerald": "0b6a34 129c4c 26d068 70f09c d0ffe0"}
    for name, ramp in ores.items():
        ramp = [rgb(c) for c in ramp.split()]
        save(f"block/{name}_ore", ore(stone, ramp))
        save(f"block/deepslate_{name}_ore", ore(deep, ramp))
        if name == "gold":
            save("block/nether_gold_ore", ore(nether, ramp))
    save("block/nether_quartz_ore", ore(nether, [rgb(c) for c in "9a8c84 c4b8b0 e4dcd6 f4f0ec ffffff".split()]))

    for name, c in WOOL.items():
        col = rgb(c)
        im = grain(col, .05, 5, .5)
        for y in range(16):
            for x in range(16):
                # a fine weave, one thread per pixel
                t = (.05 if y % 2 else 0) + (.035 if (x + y // 2 * 2) % 4 == 0 else 0)
                im.putpixel((x, y), mix(im.getpixel((x, y)), BLACK, t))
        save(f"block/{name}_wool", im)
    glass()
    for i, (name, c) in enumerate(PLANKS.items()):
        if f"block/{name}_planks" in NAMES:
            save(f"block/{name}_planks", planks(rgb(c), 10 + i))

    dirt = grain(rgb("866043"), .16, 8)
    save("block/cobblestone", cobble(rgb("828284"), 7))
    save("block/dirt", dirt)
    save("block/sand", grain(rgb("dbcfa3"), .08, 9))
    save("block/end_stone", cobble(rgb("dfe0a8"), 12, .1))
    obsidian = grain(rgb("150e22"), .12, 13)
    for x, y in ((3, 4), (4, 3), (10, 6), (11, 5), (6, 11), (7, 10), (13, 12)):
        obsidian.putpixel((x, y), rgb("3a2768"))
    save("block/obsidian", obsidian)

    # The game tints the top of a grass block with the biome colour, so it stays grey.
    # Its green side comes from an overlay the game tints as well.
    save("block/grass_block_top", grain(rgb("969696"), .14, 14))
    side, over = dirt.copy(), Image.new("RGBA", (16, 16))
    blade = grain(rgb("969696"), .14, 14)
    for x in range(16):
        h = (3, 3, 2, 3, 4, 3, 2, 3, 3, 4, 3, 2, 3, 4, 3, 2)[x]
        for y in range(h):
            over.putpixel((x, y), blade.getpixel((x, y)))
            side.putpixel((x, y), mix(blade.getpixel((x, y)), rgb("7cbd4a"), .7))
        side.putpixel((x, h), mix(side.getpixel((x, h)), BLACK, .22))
    save("block/grass_block_side", side)
    save("block/grass_block_side_overlay", over)

    tnt()
    fluids()
    ladder = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x, v in ((2, .72), (3, .45), (12, .72), (13, .45)):
            ladder.putpixel((x, y), tone("wooden", v))
    for y in (1, 5, 9, 13):
        for x in range(1, 15):
            ladder.putpixel((x, y), tone("wooden", .85))
            ladder.putpixel((x, y + 1), tone("wooden", .5))
    save("block/ladder", ladder)

    violet, soul = "3a1f9c 6a45e8 9a7cff d2bcff fff0fc", "0f5a8c 1f94c4 4fd0ea a4f2fa f2ffff"
    for name, seed, ramp in (("fire_0", 0, violet), ("fire_1", 1, violet),
                             ("soul_fire_0", 0, soul), ("soul_fire_1", 1, soul)):
        fire(name, seed, [rgb(c) for c in ramp.split()])


def swell(x, y, t, waves):
    """Slow rolling waves from -1 to 1. Whole numbers in waves keep it seamless in space and time."""
    a, b = x / 16 * math.tau, y / 16 * math.tau
    a, b = a + .55 * math.sin(b + t), b + .55 * math.sin(a - t)
    return sum(w * math.sin(kx * a + ky * b + n * t + phase) for kx, ky, n, phase, w in waves)


def fluid(name, colour, waves, fall):
    """Still and flowing sheets with the frame counts and speed of the game's own, so they cost the same."""
    for kind, size, frames, ticks in (("still", 16, 32, 2), ("flow", 32, 32, 1 if fall > 1 else 3)):
        sheet = Image.new("RGBA", (size, size * frames))
        px = sheet.load()
        for f in range(frames):
            t = f / frames * math.tau
            for y in range(size):
                for x in range(size):
                    if kind == "still":
                        v = swell(x, y, t, waves)
                    else:  # the sheet slides down; whole tiles per loop, so it never jumps
                        v = swell(x, y - f * fall / 2, 0, waves)
                    px[x, y + f * size] = colour(max(0, min(1, .5 + v / 2)))
        save(f"block/{name}_{kind}", sheet)
        mcmeta(f"block/{name}_{kind}", {"animation": {"frametime": ticks}})


def fluids():
    # Clear, nearly flat water. It is grey because the game tints it with the biome's colour.
    def water(v):
        g = round(136 + 26 * v)
        return g, g, g, 140

    lava = [rgb(c) for c in "c03c0a d04c10 df5d18 ec7222 f68c34".split()]
    fluid("water", water, ((1, 1, 1, 0, .4), (1, -2, -1, 2, .3), (0, 2, 1, 4, .3)), 2)
    fluid("lava", lambda v: tone(lava, v), ((1, 0, 1, 1, .24), (0, 1, -1, 3, .24), (1, 1, 1, 5, .16), (1, -1, -1, 2, .16)), 1)
    save("block/water_overlay", Image.new("RGBA", vanilla("block/water_overlay").size, water(.5)))


def tnt():
    violet = [rgb(c) for c in "4a1620 7c2230 ab3442 cc5560 e88a90".split()]
    for name in ("tnt_side", "tnt_top", "tnt_bottom"):
        im = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                if name == "tnt_side":
                    im.putpixel((x, y), tone(violet, (.62, .72, .55, .3)[x % 4]))
                else:
                    d = math.hypot(x % 4 - 1.5, y % 4 - 1.5)
                    im.putpixel((x, y), tone(violet, .7 - .22 * d))
        if name == "tnt_side":
            for y in range(5, 11):
                for x in range(16):
                    im.putpixel((x, y), mix(rgb("efeaf4"), BLACK, .02 * (y - 5)))
            for x, y in cells(art.TNT):
                im.putpixel((x + 2, y + 6), rgb("2c2438"))
        save("block/" + name, im)


def fire(name, seed, ramp):
    """Low fire: smooth tongues in the bottom half at most, so little of the screen is covered."""
    frames = 16
    sheet = Image.new("RGBA", (16, 16 * frames))
    for f in range(frames):
        t = f / frames * math.tau
        for x in range(16):
            a = x / 16 * math.tau
            h = 5.6 + 1.6 * math.sin(3 * a + t + seed) + 1.3 * math.sin(5 * a - 2 * t + seed * 2) \
                + .7 * math.sin(7 * a + 3 * t)
            for i in range(9):
                left = h - i
                if left > 0:
                    alpha = 255 if left >= 1 else 150
                    sheet.putpixel((x, f * 16 + 15 - i), fade(tone(ramp, .12 + left / 8), alpha))
    save("block/" + name, sheet)
    mcmeta("block/" + name, {"animation": {"frametime": 2}})


# ---------------------------------------------------------------- HUD
def hud():
    hearts = {"": "cat", "poisoned_": [rgb(c) for c in "33520e 4f7a16 76a824 a0cf48 dcf2a4".split()],
              "withered_": [rgb(c) for c in "141216 211e25 34303a 4c4754 746e7e".split()],
              "absorbing_": "golden",
              "frozen_": [rgb(c) for c in "2c6c9c 4898c8 7cc4ec b0e2fa f0fcff".split()]}
    empty = {p: rgb("0c0a12", 150) for p in cells(art.CAT)}
    for path in [n for n in NAMES if n.startswith("gui/sprites/hud/heart/")]:
        name = path.rsplit("/", 1)[1]
        blink = name.endswith("blinking")
        im = Image.new("RGBA", (9, 9))
        if "container" in name:
            for p, c in empty.items():
                im.putpixel(p, rgb("ffffff", 150) if blink else c)
        else:
            ramp = hearts[next((k for k in hearts if k and name.startswith(k)), "")]
            if "hardcore" in name:
                ramp = [mix(c, BLACK, .18) for c in (RAMPS[ramp] if isinstance(ramp, str) else ramp)]
            for (x, y), c in cells(art.CAT).items():
                if "half" in name and x > 4:
                    continue
                v = .95 - .05 * (y - 1) - .035 * (x - 1) + (.2 if blink else 0)
                im.putpixel((x, y), {"M": tone(ramp, v), "k": rgb("1c1430"), "p": rgb("ff8fc0")}[c])
        save(path, im)

    def icons(shape, base, ramps, suffix="", right=False):
        full = shade(shape, ramps, 9, "round")
        dark = Image.new("RGBA", (9, 9))
        for p in cells(shape):
            dark.putpixel(p, rgb("0c0a12", 150))
        half = dark.copy() if base == "armor" else Image.new("RGBA", (9, 9))
        box = (4, 0, 9, 9) if right else (0, 0, 5, 9)
        half.paste(full.crop(box), box[:2])
        for kind, im in (("full", full), ("half", half), ("empty", dark)):
            save(f"gui/sprites/hud/{base}_{kind}{suffix}", im)

    icons(art.FOOD, "food", {"M": [rgb(c) for c in "5a2c14 8a4a22 b87038 dc9c5c f8d09c".split()], "f": "fat"}, right=True)
    icons(art.FOOD, "food", {"M": [rgb(c) for c in "33400e 4f6018 748a2a 9cb04c ccd890".split()], "f": "fat"},
          "_hunger", True)
    icons(art.ARMOR, "armor", {"M": "iron"})

    bubble = Image.new("RGBA", (9, 9))
    for y in range(9):
        for x in range(9):
            d = math.hypot(x - 4, y - 4)
            if d <= 3.7:
                bubble.putpixel((x, y), rgb("9fd4ff", 210 if d > 2.7 else 90))
    bubble.putpixel((3, 2), WHITE)
    save("gui/sprites/hud/air", bubble)
    burst = Image.new("RGBA", (9, 9))
    for p in ((1, 1), (7, 1), (4, 0), (0, 4), (8, 4), (1, 7), (7, 7), (4, 8)):
        burst.putpixel(p, rgb("9fd4ff", 200))
    save("gui/sprites/hud/air_bursting", burst)

    # Hotbar: a dark see-through strip; faint dividers, no border.
    back = rgb("0e0b16", 135)
    bar = Image.new("RGBA", (182, 22), back)
    for i in range(1, 9):
        for y in range(4, 18):
            bar.putpixel((i * 20 + 1, y), rgb("2f2a3d", 150))
    save("gui/sprites/hud/hotbar", bar)
    for side, ox in (("left", 0), ("right", 7)):
        off = Image.new("RGBA", (29, 24))
        off.paste(back, (ox, 1, ox + 22, 23))
        save("gui/sprites/hud/hotbar_offhand_" + side, off)
    sel = Image.new("RGBA", (24, 23))
    for x in range(1, 23):
        for y in range(1, 22):
            edge = min(x - 1, y - 1, 22 - x, 21 - y)
            c = mix(LIGHT, ACCENT, y / 22)
            sel.putpixel((x, y), c if edge == 0 else fade(c, 34))
    save("gui/sprites/hud/hotbar_selection", sel)

    cross = Image.new("RGBA", (15, 15))
    for i in (4, 5, 6, 8, 9, 10):
        cross.putpixel((7, i), WHITE)
        cross.putpixel((i, 7), WHITE)
    save("gui/sprites/hud/crosshair", cross)

    for name in ("background", "progress"):
        im = Image.new("RGBA", (182, 5))
        for x in range(182):
            for y in range(1, 4):
                im.putpixel((x, y), rgb("0e0b16", 150) if name == "background"
                            else mix(ACCENT, LIGHT, .15 + .7 * x / 181 - .12 * (y - 1)))
        save("gui/sprites/hud/experience_bar_" + name, im)


# ---------------------------------------------------------------- menus
def lum(c):
    return (c[0] * 299 + c[1] * 587 + c[2] * 114) / 1000


def remap(im, stops):
    """Recolours the greys of a vanilla menu; coloured pixels are left alone."""
    out = im.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a == 0 or max(r, g, b) - min(r, g, b) > 24:
                continue
            v = lum((r, g, b))
            for (v0, c0), (v1, c1) in zip(stops, stops[1:]):
                if v0 <= v <= v1:
                    px[x, y] = mix(rgb(c0), rgb(c1), (v - v0) / (v1 - v0))[:3] + (a,)
                    break
    return out


# Flat and nearly neutral, with quiet slots and no black edge. Menus stay light: the game
# writes dark text on them and a pack can't change that.
PANEL = [(0, "8b8896"), (55, "9f9caa"), (85, "a9a6b4"), (139, "adaab9"),
         (198, "cbc9d3"), (255, "d8d6df")]


def button(top, bottom, line, alpha):
    im = Image.new("RGBA", (200, 20))
    for y in range(20):
        c = mix(rgb(top), rgb(bottom), y / 19)
        for x in range(200):
            im.putpixel((x, y), fade(rgb(line) if y == 19 else c, alpha))
    return im


def menus():
    for path in sorted(NAMES):
        if path.startswith("gui/container/") or path == "gui/recipe_book" \
                or path.startswith("gui/sprites/container/"):
            if "/slot/" not in path and "slot_highlight" not in path:
                im = vanilla(path)
                out = remap(im, PANEL)
                if out.tobytes() != im.tobytes():
                    save(path, out)
                    copy_meta(path)
    normal, hover, off = ("2b2638", "221e2d", "3d3650"), ("5a43a8", "47348a", "9676fa"), ("1a1822", "16141d", "1f1c29")
    for name, look, alpha in (("button", normal, 225), ("button_highlighted", hover, 240),
                              ("button_disabled", off, 190), ("slider", off, 215),
                              ("slider_highlighted", normal, 225)):
        save("gui/sprites/widget/" + name, button(*look, alpha))
        copy_meta("gui/sprites/widget/" + name)
    for name, look in (("slider_handle", ("845ef7", "6b48d8", "5a3bc0")),
                       ("slider_handle_highlighted", ("a98cff", "845ef7", "c9bcfb"))):
        w, h = vanilla("gui/sprites/widget/" + name).size
        save("gui/sprites/widget/" + name, button(*look, 255).resize((w, h), Image.NEAREST))
        copy_meta("gui/sprites/widget/" + name)


def copy_meta(path):
    try:
        data = jar.read(VANILLA + path + ".png.mcmeta")
    except KeyError:
        return
    (TEX / (path + ".png.mcmeta")).write_bytes(data)


# ---------------------------------------------------------------- worn armour, sky, extras
def worn():
    for mat, ramp in (("chainmail", "chainmail"), ("copper", "copper"), ("diamond", "diamond"),
                      ("gold", "golden"), ("iron", "iron"), ("netherite", "netherite")):
        for folder in ("humanoid", "humanoid_leggings"):
            path = f"entity/equipment/{folder}/{mat}"
            if path not in NAMES:
                continue
            im = vanilla(path)
            values = [lum(c) for _, c in im.getcolors(4096) if c[3]]
            lo, hi = min(values), max(values)
            px = im.load()
            for y in range(im.height):
                for x in range(im.width):
                    c = px[x, y]
                    if c[3]:  # squeezed range: smooth plates instead of dark edges
                        px[x, y] = fade(tone(ramp, .28 + .56 * (lum(c) - lo) / max(1, hi - lo)), c[3])
            save(path, im)


def sky():
    sun = Image.new("RGBA", (32, 32))
    for y in range(32):
        for x in range(32):
            d = math.hypot(x - 15.5, y - 15.5)
            glow = 1 if d <= 4.6 else max(0, 1 - (d - 4.6) / 6) ** 2 * .5
            if glow > .01:  # added onto the sky, so darker means fainter
                sun.putpixel((x, y), tuple(round(c * glow) for c in (255, 232, 176)) + (255,))
    save("environment/celestial/sun", sun)
    phases = ["full_moon", "waning_gibbous", "third_quarter", "waning_crescent", "new_moon",
              "waxing_crescent", "first_quarter", "waxing_gibbous"]
    paw = {(15, 18), (16, 18), (14, 19), (15, 19), (16, 19), (17, 19), (13, 16), (15, 15), (17, 15), (19, 16)}
    for i, name in enumerate(phases):
        im = Image.new("RGBA", (32, 32))
        k = math.cos(i / 8 * math.tau)  # 1 full, -1 new
        for y in range(32):
            for x in range(32):
                dx, dy = x - 15.5, y - 15.5
                if math.hypot(dx, dy) > 6.6:
                    continue
                u = dx / max(1, math.sqrt(max(0, 6.6 ** 2 - dy * dy)))
                lit = name != "new_moon" and (u >= -k if i > 4 else u <= k)
                c = mix(rgb("f4f2fb"), rgb("bdb8d2"), min(1, math.hypot(dx + 2, dy + 2) / 11))
                if (x, y) in paw:  # craters
                    c = mix(c, rgb("9b94b8"), .4)
                im.putpixel((x, y), c if lit else rgb("1c1a28"))
        save("environment/celestial/moon/" + name, im)


def extras():
    spark = {(3, 0): .5, (3, 1): .8, (3, 2): 1, (3, 3): 1, (3, 4): 1, (3, 5): .8, (3, 6): .5,
             (0, 3): .5, (1, 3): .8, (2, 3): 1, (4, 3): 1, (5, 3): .8, (6, 3): .5,
             (2, 2): .6, (4, 2): .6, (2, 4): .6, (4, 4): .6}
    for name, colour in (("critical_hit", WHITE), ("enchanted_hit", LIGHT)):
        if "particle/" + name in NAMES:
            im = Image.new("RGBA", (8, 8))
            for p, a in spark.items():
                im.putpixel(p, fade(colour, round(255 * a)))
            save("particle/" + name, im)


def held():
    """Swords and tools sit lower and smaller in first person, so they hide less of the fight."""
    model = json.loads(jar.read("assets/minecraft/models/item/handheld.json"))
    for hand in ("firstperson_righthand", "firstperson_lefthand"):
        model["display"][hand]["translation"] = [1.13, 2.4, 1.13]
        model["display"][hand]["scale"] = [0.48, 0.48, 0.48]
    path = OUT / "assets/minecraft/models/item/handheld.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(model, indent=2) + "\n")


def main():
    shutil.rmtree(OUT, ignore_errors=True)
    OUT.mkdir(parents=True)
    items()
    blocks()
    hud()
    menus()
    worn()
    sky()
    extras()
    held()
    # A replaced texture loses the game's own settings for it (mipmaps), so carry them over.
    for p in TEX.rglob("*.png"):
        if not Path(str(p) + ".mcmeta").exists():
            copy_meta(str(p.relative_to(TEX))[:-4])
    meta = {"pack": {"description": "§d=^.^= §7Fluffy-Addons\n§716x PvP",
                     "min_format": [97, 0], "max_format": 97}}
    (OUT / "pack.mcmeta").write_text(json.dumps(meta, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    Image.open(HERE.parent / "src/main/resources/assets/fluffyaddons/icon.png").convert("RGBA") \
        .resize((128, 128), Image.LANCZOS).save(OUT / "pack.png")

    missing = [str(p.relative_to(TEX))[:-4] for p in TEX.rglob("*.png")
               if str(p.relative_to(TEX))[:-4] not in NAMES | OWN]
    if missing:
        sys.exit(f"not in the game, would never show: {missing}")
    target = HERE / "Fluffy-Pack-26.3.zip"
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as z:
        for p in sorted(OUT.rglob("*")):
            if p.is_file():
                z.writestr(zipfile.ZipInfo(str(p.relative_to(OUT)), (2026, 1, 1, 0, 0, 0)),
                           p.read_bytes(), zipfile.ZIP_DEFLATED)
    print(len(list(TEX.rglob("*.png"))), "textures,", target.stat().st_size, "bytes")


if __name__ == "__main__":
    main()
