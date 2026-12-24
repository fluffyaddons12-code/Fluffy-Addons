#!/usr/bin/env python3
"""Builds Fluffy Pack for Minecraft 26.3.

    python3 resourcepack/make.py <26.3 client.jar>

Items, blocks, hearts, food and the hotbar are drawn here from scratch. Menus,
buttons and worn armour recolour the client's own textures, so the jar is
needed to build (it also gives the list of files each set must cover).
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
jar = zipfile.ZipFile(sys.argv[1])
VANILLA = "assets/minecraft/textures/"
NAMES = {n[len(VANILLA):-4] for n in jar.namelist() if n.startswith(VANILLA) and n.endswith(".png")}


def rgb(h, a=255):
    return (int(h[:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


ACCENT, LIGHT, BG, SUNKEN = rgb("845ef7"), rgb("c9bcfb"), rgb("161222"), rgb("100d19")
CARD, HOVER, LINE, TEXT = rgb("221d30"), rgb("2c2540"), rgb("332c45"), rgb("f2eef9")
PINK, DPINK, WHITE, OUTLINE = rgb("ff9ecb"), rgb("d96aa3"), rgb("ffffff"), rgb("17101f")

# light, mid, dark
MATERIALS = {
    "wooden": ("d9a877", "a8764c", "6f4a30"),
    "stone": ("c3c0cc", "8d8a99", "5b5868"),
    "copper": ("ffb08a", "dd7653", "9c4a37"),
    "iron": ("ffffff", "d7d5e2", "9b98ab"),
    "golden": ("fff3a0", "ffcc3d", "cf8a1c"),
    "diamond": ("d8f4ff", "7fcdfa", "7c6cf0"),
    "netherite": ("8a6a93", "55405f", "2f2238"),
    "leather": ("dba06e", "a96c43", "6e4229"),
    "chainmail": ("cfd2dc", "8f93a3", "595d6e"),
}


def palette(light, mid, dark, **extra):
    pal = {"o": OUTLINE, "L": rgb(light), "M": rgb(mid), "D": rgb(dark),
           "k": rgb("2a2038"), "K": rgb("584477"), "a": ACCENT, "A": rgb("5b3bc4"),
           "l": LIGHT, "p": PINK, "P": DPINK, "w": WHITE, "W": rgb("e8e4f5", 200),
           "G": rgb("5ccf6a"), "Y": rgb("ffcc3d"), "y": rgb("fff3a0")}
    pal.update(extra)
    return pal


def draw(text, pal, size=None):
    rows = text.strip("\n").split("\n")
    w, h = size or (max(map(len, rows)), len(rows))
    im = Image.new("RGBA", (w, h))
    for y, row in enumerate(rows[:h]):
        for x, c in enumerate(row[:w]):
            if c != ".":
                im.putpixel((x, y), pal[c])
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
def items():
    shapes = {"sword": art.SWORD, "pickaxe": art.PICKAXE, "axe": art.AXE, "shovel": art.SHOVEL,
              "hoe": art.HOE, "spear": art.SPEAR, "helmet": art.HELMET,
              "chestplate": art.CHESTPLATE, "leggings": art.LEGGINGS, "boots": art.BOOTS}
    for mat, cols in MATERIALS.items():
        for kind, shape in shapes.items():
            name = f"item/{mat}_{kind}"
            if name in NAMES:
                im = draw(shape, palette(*cols))
                save(name, im)
                if mat == "leather" and name + "_overlay" in NAMES:
                    # Vanilla tints the base with the dye colour, so it has to be grey.
                    save(name, draw(shape, palette("ffffff", "d8d8d8", "a8a8a8", p=rgb("f0f0f0"))))
                    save(name + "_overlay", Image.new("RGBA", (16, 16)))

    bow = palette(*MATERIALS["wooden"], M=rgb("8a6ae0"), k=rgb("e0b47c"), l=WHITE)
    save("item/bow", draw(art.BOW[0], bow))
    for i in range(3):
        save(f"item/bow_pulling_{i}", draw(art.BOW[i + 1], bow))
    save("item/fishing_rod", draw(art.ROD, palette(*MATERIALS["iron"])))
    save("item/fishing_rod_cast", draw(art.ROD_CAST, palette(*MATERIALS["iron"])))
    save("item/arrow", draw(art.ARROW, palette(*MATERIALS["iron"])))
    save("item/spectral_arrow", draw(art.ARROW, palette(*MATERIALS["golden"])))
    save("item/ender_pearl", draw(art.YARN, palette("8ff0e0", "2fbfae", "17796f")))
    save("item/snowball", draw(art.SNOWCAT, palette(*MATERIALS["iron"])))
    save("item/golden_apple", draw(art.APPLE, palette(*MATERIALS["golden"])))
    save("item/apple", draw(art.APPLE, palette("ff9a9a", "e8404f", "a42236")))
    save("item/golden_carrot", draw(art.CARROT, palette(*MATERIALS["golden"])))
    save("item/carrot", draw(art.CARROT, palette("ffc27a", "ff8a26", "c45a12")))
    save("item/cooked_beef", draw(art.FISH, palette("ffd08a", "d98a43", "9a5526")))
    save("item/totem_of_undying", draw(art.LUCKYCAT, palette(*MATERIALS["iron"])))

    glass = draw(art.POTION, palette(*MATERIALS["iron"], W=rgb("dfe8ff", 190)))
    fill = draw(art.POTION_FILL, palette("ffffff", "e6e6e6", "b4b4b4", k=rgb("6a6a6a"), p=rgb("8a8a8a"), w=WHITE))
    save("item/potion", glass)
    save("item/potion_overlay", fill)  # tinted by the potion's colour
    splash = glass.copy()
    splash.alpha_composite(draw(art.SPLASH_CAP, palette(*MATERIALS["iron"]), (16, 16)))
    save("item/splash_potion", splash)
    ling = splash.copy()
    for x, y in ((1, 3), (14, 4), (13, 1), (2, 7), (0, 11), (15, 9)):
        ling.putpixel((x, y), PINK)
    save("item/lingering_potion", ling)

    for name, cols in (("diamond", MATERIALS["diamond"]), ("emerald", ("b8ffc9", "3ddc6d", "178a43"))):
        save("item/" + name, gem(*cols))
    for name, cols in (("iron_ingot", MATERIALS["iron"]), ("gold_ingot", MATERIALS["golden"]),
                       ("copper_ingot", MATERIALS["copper"]), ("netherite_ingot", MATERIALS["netherite"])):
        save("item/" + name, ingot(*cols))


def gem(light, mid, dark):
    """A cut gem with cat-ear corners."""
    shape = """
................
................
...o........o...
...oo......oo...
...oLo....oLo...
...oLLooooMMo...
..oLwwLLMMMMDo..
..oLwLLMMMMDDo..
...oLLMMMMDDo...
....oLMMMDDo....
.....oMMDDo.....
......oDDo......
.......oo.......
................
................
................
"""
    return draw(shape, palette(light, mid, dark))


def ingot(light, mid, dark):
    shape = """
................
................
................
................
......oooooooo..
.....oLLLLLLLMo.
....oLwLLLLLMDo.
...oLLLLLLLMDDo.
..oooooooooDDDo.
..oMMpMpMMoDDo..
..oMMMpMMMoDo...
..oMMpppMMoo....
..ooooooooo.....
................
................
................
"""
    return draw(shape, palette(light, mid, dark, p=mix(rgb(mid), rgb(dark), .7)))


# ---------------------------------------------------------------- blocks
def noise(base, spread, seed, cell=2):
    """Calm two-tone noise: flat enough to read players against."""
    r = random.Random(seed)
    im = Image.new("RGBA", (16, 16), base)
    for y in range(0, 16, cell):
        for x in range(0, 16, cell):
            t = r.choice((-spread, 0, 0, 0, spread))
            c = mix(base, WHITE if t > 0 else OUTLINE, abs(t))
            for dy in range(cell):
                for dx in range(cell):
                    im.putpixel((x + dx, y + dy), c)
    return im


def stamp(im, text, colour, ox, oy, alpha=1.0):
    for y, row in enumerate(text.strip("\n").split("\n")):
        for x, c in enumerate(row):
            if c == "#" and 0 <= x + ox < 16 and 0 <= y + oy < 16:
                im.putpixel((x + ox, y + oy), mix(im.getpixel((x + ox, y + oy)), colour, alpha))
    return im


def frame(im, light, dark):
    for i in range(16):
        im.putpixel((i, 0), light)
        im.putpixel((0, i), light)
        im.putpixel((i, 15), dark)
        im.putpixel((15, i), dark)
    return im


def ore(base, colour, light):
    im = base.copy()
    mask = {(x, y) for y, row in enumerate(art.ORE_PAWS.strip("\n").split("\n"))
            for x, c in enumerate(row) if c == "#"}
    for x, y in mask:
        for nx, ny in ((x + 1, y), (x, y + 1), (x - 1, y), (x, y - 1)):
            if (nx, ny) not in mask and 0 <= nx < 16 and 0 <= ny < 16:
                im.putpixel((nx, ny), mix(im.getpixel((nx, ny)), OUTLINE, .45))
    for x, y in mask:
        im.putpixel((x, y), light if (x, y - 1) not in mask else colour)
    return frame(im, light, mix(colour, OUTLINE, .35))


def planks(c, seed):
    r = random.Random(seed)
    im = Image.new("RGBA", (16, 16), c)
    for row in range(4):
        tone = mix(c, WHITE if row % 2 else OUTLINE, .06)
        seam = (5, 12, 2, 9)[row]
        for y in range(row * 4, row * 4 + 4):
            for x in range(16):
                col = tone
                if y == row * 4:
                    col = mix(tone, WHITE, .14)
                if y == row * 4 + 3 or x == seam:
                    col = mix(c, OUTLINE, .38)
                im.putpixel((x, y), col)
        x = r.randrange(1, 12)
        for dx in range(3):
            if x + dx != seam:
                im.putpixel((x + dx, row * 4 + 2), mix(tone, OUTLINE, .15))
    return im


def cobble(base, seed):
    r = random.Random(seed)
    pts = [(r.uniform(0, 16), r.uniform(0, 16), r.uniform(-.1, .1)) for _ in range(9)]

    def near(x, y):
        d = sorted((math.hypot(min(abs(x - px), 16 - abs(x - px)), min(abs(y - py), 16 - abs(y - py))), i)
                   for i, (px, py, _) in enumerate(pts))
        return d[0][1], d[1][0] - d[0][0]

    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            i, edge = near(x, y)
            t = pts[i][2]
            c = mix(base, WHITE if t > 0 else OUTLINE, abs(t))
            if edge < 1.0:
                c = mix(base, OUTLINE, .42)
            elif near((x - 1) % 16, (y - 1) % 16)[0] != i:
                c = mix(c, WHITE, .18)
            im.putpixel((x, y), c)
    return im


def glass(colour, fill_alpha):
    im = Image.new("RGBA", (16, 16), colour[:3] + (fill_alpha,))
    edge = colour[:3] + (255,)
    frame(im, edge, edge)
    for x, y in ((1, 1), (2, 1), (1, 2), (3, 3), (4, 4), (13, 13), (14, 14), (12, 14), (14, 12)):
        im.putpixel((x, y), mix(colour, WHITE, .6))
    # little cat ears in the top corners
    for x, y in ((2, 2), (13, 1), (14, 1), (14, 2), (13, 2)):
        im.putpixel((x, y), edge)
    return im


WOOL = {"white": "ececf4", "orange": "f5882f", "magenta": "cf52cf", "light_blue": "56b8f0",
        "yellow": "f8d038", "lime": "83d62b", "pink": "f79ac0", "gray": "4a4a5a",
        "light_gray": "a6a5b4", "cyan": "1fa3ab", "purple": "8b45c9", "blue": "3f55d4",
        "brown": "85533a", "green": "5f8a2c", "red": "d13a45", "black": "1d1a26"}

PLANKS = {"oak": "b8905c", "spruce": "755433", "birch": "d5c185", "jungle": "a9795a",
          "acacia": "b25f36", "dark_oak": "4a2f1a", "mangrove": "7b3b36", "cherry": "e8b4ae",
          "pale_oak": "e2dbd5", "bamboo": "c9b055", "crimson": "70334e", "warped": "2f7a74",
          "poplar": "b9a06a"}


def blocks():
    stone = noise(rgb("8b8896"), .09, 1)
    deep = noise(rgb("4b4857"), .10, 2)
    save("block/stone", stone)
    save("block/deepslate", deep)
    ores = {"coal": ("34313d", "6a6676"), "iron": ("e2c3ac", "fff0e4"), "copper": ("e07a52", "ffb597"),
            "gold": ("ffc52e", "fff29a"), "redstone": ("e5293a", "ff8a8a"), "lapis": ("2f5bd8", "8fb0ff"),
            "diamond": ("5fd6f2", "dcfbff"), "emerald": ("2fd46a", "b6ffce")}
    for name, (colour, light) in ores.items():
        save(f"block/{name}_ore", ore(stone, rgb(colour), rgb(light)))
        save(f"block/deepslate_{name}_ore", ore(deep, rgb(colour), rgb(light)))
    save("block/nether_gold_ore", ore(noise(rgb("6b2c34"), .12, 3), rgb("ffc52e"), rgb("fff29a")))
    save("block/nether_quartz_ore", ore(noise(rgb("6b2c34"), .12, 3), rgb("e4ded4"), rgb("ffffff")))

    for name, c in WOOL.items():
        col = rgb(c)
        im = noise(col, .04, 5)
        stamp(im, art.PAWPRINT, WHITE if sum(col[:3]) < 300 else OUTLINE, 3, 4, .14)
        save(f"block/{name}_wool", frame(im, mix(col, WHITE, .22), mix(col, OUTLINE, .25)))
        g = rgb(c)
        if f"block/{name}_stained_glass" in NAMES:
            save(f"block/{name}_stained_glass", glass(g, 70))
            top = Image.new("RGBA", (16, 16))
            for y in range(16):
                for x in (7, 8):
                    top.putpixel((x, y), g)
            save(f"block/{name}_stained_glass_pane_top", top)
    save("block/glass", glass(LIGHT, 0))
    top = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in (7, 8):
            top.putpixel((x, y), LIGHT)
    save("block/glass_pane_top", top)

    for i, (name, c) in enumerate(PLANKS.items()):
        if f"block/{name}_planks" in NAMES:
            save(f"block/{name}_planks", planks(rgb(c), 10 + i))

    save("block/cobblestone", cobble(rgb("8b8896"), 7))
    save("block/dirt", noise(rgb("80573d"), .10, 8))
    save("block/sand", noise(rgb("e3d3a0"), .05, 9))
    save("block/end_stone", cobble(rgb("e2e2a6"), 12))
    obsidian = noise(rgb("1b1230"), .10, 13)
    stamp(obsidian, art.PAWPRINT, ACCENT, 3, 4, .45)
    save("block/obsidian", frame(obsidian, rgb("5b3bc4"), rgb("0d0818")))

    # Vanilla tints the top of a grass block with the biome colour, so it stays grey.
    save("block/grass_block_top", noise(rgb("a0a0a0"), .08, 14))
    side = noise(rgb("80573d"), .10, 8)
    for x in range(16):
        h = (4, 3, 3, 4, 5, 3, 3, 3, 4, 4, 3, 5, 3, 3, 4, 3)[x]
        for y in range(h):
            side.putpixel((x, y), rgb("7cc04f") if y < h - 1 else rgb("5a9a38"))
    save("block/grass_block_side", side)

    for name, base in (("tnt_side", "8b5cf0"), ("tnt_top", "8b5cf0"), ("tnt_bottom", "6a42c4")):
        im = Image.new("RGBA", (16, 16), rgb(base))
        for x in range(0, 16, 4):
            for y in range(16):
                im.putpixel((x + 3, y), rgb("5a36ae"))
        if name == "tnt_side":
            for y in range(4, 13):
                for x in range(16):
                    im.putpixel((x, y), TEXT)
            stamp(im, art.CATFACE, OUTLINE, 3, 4)
        elif name == "tnt_top":
            stamp(im, art.PAWPRINT, TEXT, 3, 4)
        save("block/" + name, im)

    ladder = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in (2, 3, 12, 13):
            ladder.putpixel((x, y), rgb("8a5e38") if x in (2, 12) else rgb("5e3d24"))
    for y in (1, 5, 9, 13):
        for x in range(1, 15):
            ladder.putpixel((x, y), rgb("c09060"))
            ladder.putpixel((x, y + 1), rgb("7a5232"))
    save("block/ladder", ladder)

    fire("fire_0", 0, ("845ef7", "b88cff", "ffd6f0"))
    fire("fire_1", 1, ("845ef7", "b88cff", "ffd6f0"))
    fire("soul_fire_0", 0, ("2f9fd0", "6fe0f0", "e8ffff"))
    fire("soul_fire_1", 1, ("2f9fd0", "6fe0f0", "e8ffff"))


def fire(name, seed, cols):
    """Low fire: flames fill the bottom half at most, so little of the screen is covered."""
    outer, mid, core = map(rgb, cols)
    r = random.Random(40 + seed)
    phase = [r.uniform(0, math.tau) for _ in range(16)]
    frames = 16
    sheet = Image.new("RGBA", (16, 16 * frames))
    for f in range(frames):
        t = f / frames * math.tau
        for x in range(16):
            h = 7 + 1.4 * math.sin(t + phase[x]) + .9 * math.sin(2 * t + x * 1.7 + seed)
            h = max(5, min(9, round(h)))
            for i in range(h):
                c = core if i < h * .4 else mid if i < h * .75 else outer
                sheet.putpixel((x, f * 16 + 15 - i), c)
    save("block/" + name, sheet)
    mcmeta("block/" + name, {"animation": {"frametime": 2}})


# ---------------------------------------------------------------- HUD
def hud():
    hearts = {"": ("ff6fa8", "c93b7c"), "poisoned_": ("9bd33a", "5f8a1c"), "withered_": ("4a4254", "241e2e"),
              "absorbing_": ("ffd23d", "c98a12"), "frozen_": ("a8e8ff", "5aa6dc")}
    for path in [n for n in NAMES if n.startswith("gui/sprites/hud/heart/")]:
        name = path.rsplit("/", 1)[1]
        blink = name.endswith("blinking")
        kind = next((k for k in hearts if k and name.startswith(k)), "")
        mid, dark = map(rgb, hearts[kind])
        if "hardcore" in name:
            dark = mix(dark, OUTLINE, .5)
        if blink:
            mid, dark = mix(mid, WHITE, .45), mix(dark, WHITE, .3)
        pal = palette(*MATERIALS["iron"], M=mid, D=dark, w=mix(mid, WHITE, .7))
        if "container" in name:
            pal = palette(*MATERIALS["iron"], M=SUNKEN, D=SUNKEN, w=SUNKEN, o=WHITE if blink else OUTLINE)
        im = draw(art.CATHEART, pal)
        if "half" in name:
            im.paste((0, 0, 0, 0), (5, 0, 9, 9))
        save(path, im)

    for suffix, mid, dark in (("", "f2a05c", "c06a2c"), ("_hunger", "8ea33a", "56641c")):
        pal = palette("ffd9a0", mid, dark)
        full = draw(art.FISHFOOD, pal)
        empty = draw(art.FISHFOOD, palette("100d19", "100d19", "100d19", k=SUNKEN))
        half = full.copy()
        half.paste((0, 0, 0, 0), (0, 0, 4, 9))
        save("gui/sprites/hud/food_full" + suffix, full)
        save("gui/sprites/hud/food_half" + suffix, half)
        save("gui/sprites/hud/food_empty" + suffix, empty)

    full = draw(art.CATARMOR, palette("ffffff", "c9bcfb", "845ef7", w=WHITE))
    empty = draw(art.CATARMOR, palette("100d19", "100d19", "100d19", w=SUNKEN, k=SUNKEN, p=SUNKEN))
    half = empty.copy()
    half.paste(full.crop((0, 0, 5, 9)), (0, 0))
    save("gui/sprites/hud/armor_full", full)
    save("gui/sprites/hud/armor_half", half)
    save("gui/sprites/hud/armor_empty", empty)

    bubble = draw(art.BUBBLE, {"o": LIGHT, "w": WHITE})
    save("gui/sprites/hud/air", bubble)
    burst = Image.new("RGBA", (9, 9))
    for p in ((1, 1), (7, 1), (4, 0), (0, 4), (8, 4), (1, 7), (7, 7), (4, 8)):
        burst.putpixel(p, LIGHT)
    save("gui/sprites/hud/air_bursting", burst)

    # Hotbar: nine 20px slots inside a 1px border.
    bar = Image.new("RGBA", (182, 22), BG[:3] + (150,))
    for x in range(182):
        bar.putpixel((x, 0), OUTLINE)
        bar.putpixel((x, 21), OUTLINE)
    for y in range(22):
        bar.putpixel((0, y), OUTLINE)
        bar.putpixel((181, y), OUTLINE)
    for i in range(1, 9):
        for y in range(3, 19):
            bar.putpixel((i * 20 + 1, y), LINE)
    save("gui/sprites/hud/hotbar", bar)

    sel = Image.new("RGBA", (24, 23))
    for x in range(24):
        for y in range(23):
            edge = min(x, y, 23 - x, 22 - y)
            if edge == 0:
                sel.putpixel((x, y), mix(LIGHT, ACCENT, y / 22))
            elif edge == 1:
                sel.putpixel((x, y), mix(ACCENT, OUTLINE, y / 40))
    for x, y in ((2, 2), (3, 2), (2, 3), (21, 2), (20, 2), (21, 3)):  # cat ears
        sel.putpixel((x, y), LIGHT)
    save("gui/sprites/hud/hotbar_selection", sel)

    for side, ox in (("left", 0), ("right", 7)):
        off = Image.new("RGBA", (29, 24))
        for x in range(22):
            for y in range(22):
                edge = min(x, y, 21 - x, 21 - y)
                off.putpixel((ox + x, y + 1), OUTLINE if edge == 0 else BG[:3] + (150,))
        save("gui/sprites/hud/hotbar_offhand_" + side, off)

    cross = Image.new("RGBA", (15, 15))
    for i in (3, 4, 5, 9, 10, 11):
        cross.putpixel((7, i), WHITE)
        cross.putpixel((i, 7), WHITE)
    cross.putpixel((7, 7), WHITE)
    save("gui/sprites/hud/crosshair", cross)

    for name, top, bottom in (("background", LINE, SUNKEN), ("progress", LIGHT, ACCENT)):
        im = Image.new("RGBA", (182, 5))
        for x in range(182):
            for y in range(5):
                c = OUTLINE if y in (0, 4) or x in (0, 181) else mix(top, bottom, (y - 1) / 2)
                if name == "progress" and y in (0, 4):
                    c = (0, 0, 0, 0)
                im.putpixel((x, y), c)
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


# Menus stay light: the game writes dark text on them and a pack can't change that.
PANEL = [(0, "17101f"), (55, "3d2a6b"), (85, "6a52ab"), (139, "a290d8"),
         (198, "ddd4fb"), (255, "faf7ff")]
BUTTON = [(0, "100d19"), (60, "241c3a"), (110, "3b2d63"), (170, "6d55b5"), (255, "d9ccff")]


def menus():
    for path in sorted(NAMES):
        if path.startswith("gui/container/") or path == "gui/recipe_book" \
                or path.startswith("gui/sprites/container/"):
            if "/slot/" not in path and "slot_highlight" not in path and "villager" not in path[:0]:
                im = vanilla(path)
                out = remap(im, PANEL)
                if out.tobytes() != im.tobytes():
                    save(path, out)
                    copy_meta(path)
    for name in ("button", "button_highlighted", "button_disabled", "slider", "slider_highlighted",
                 "slider_handle", "slider_handle_highlighted", "text_field", "text_field_highlighted"):
        path = "gui/sprites/widget/" + name
        stops = BUTTON
        if name.endswith("highlighted") and name != "text_field_highlighted":
            stops = [(0, "100d19"), (60, "3b2d63"), (110, "6c4bd8"), (170, "a98cff"), (255, "ffffff")]
        if name.startswith("text_field"):
            stops = [(0, "100d19"), (90, "332c45"), (160, "845ef7"), (255, "c9bcfb")]
        save(path, remap(vanilla(path), stops))
        copy_meta(path)


def copy_meta(path):
    try:
        data = jar.read(VANILLA + path + ".png.mcmeta")
    except KeyError:
        return
    (TEX / (path + ".png.mcmeta")).write_bytes(data)


# ---------------------------------------------------------------- worn armour, sky, extras
def worn():
    for mat, key in (("chainmail", "chainmail"), ("copper", "copper"), ("diamond", "diamond"),
                     ("gold", "golden"), ("iron", "iron"), ("netherite", "netherite")):
        light, mid, dark = MATERIALS[key]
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
                    if c[3]:
                        t = (lum(c) - lo) / max(1, hi - lo)
                        col = (mix(mix(OUTLINE, rgb(dark), .5), rgb(dark), t * 3) if t < .33 else
                               mix(rgb(dark), rgb(mid), (t - .33) * 3) if t < .66 else
                               mix(rgb(mid), rgb(light), (t - .66) * 3))
                        px[x, y] = col[:3] + (c[3],)
            if folder == "humanoid":  # paw on the chest plate (body front is at 20,20)
                for dx, dy in ((2, 2), (3, 1), (4, 1), (5, 2), (3, 4), (4, 4), (2, 5), (3, 5), (4, 5), (5, 5)):
                    if px[20 + dx, 20 + dy][3]:
                        px[20 + dx, 20 + dy] = PINK
            save(path, im)


def sky():
    sun = Image.new("RGBA", (32, 32))
    pal = {"o": rgb("ffb347"), "M": rgb("ffe58a"), "w": rgb("fffbe0"), "k": (0, 0, 0, 0), "p": (0, 0, 0, 0)}
    face = """
o..........o
oo........oo
oMo......oMo
oMMooooooMMo
oMwMMMMMMMMo
oMkkMMMMkkMo
oMMMMppMMMMo
oMMMkMMkMMMo
oMMMMMMMMMMo
.oMMMMMMMMo.
..oooooooo..
"""
    sun.paste(draw(face, pal).transpose(Image.FLIP_TOP_BOTTOM), (10, 10))
    save("environment/celestial/sun", sun)
    r = 8.5
    phases = ["full_moon", "waning_gibbous", "third_quarter", "waning_crescent", "new_moon",
              "waxing_crescent", "first_quarter", "waxing_gibbous"]
    for i, name in enumerate(phases):
        im = Image.new("RGBA", (32, 32))
        k = math.cos(i / 8 * math.tau)  # 1 full, -1 new
        for y in range(32):
            for x in range(32):
                dx, dy = x - 15.5, y - 16.5
                inside = math.hypot(dx, dy) <= r
                ear = -11.5 <= dy <= -6 and abs(abs(dx) - 5.5) <= (dy + 11.5) * .5
                if not (inside or ear):
                    continue
                half = math.sqrt(max(0, r * r - dy * dy)) or 4
                u = max(-1, min(1, dx / half))
                lit = u >= -k if i > 4 else u <= k
                col = rgb("ece6ff") if lit and name != "new_moon" else rgb("3b2d63")
                im.putpixel((x, y), col)
        for x, y in ((12, 15), (13, 15), (18, 15), (19, 15), (15, 19), (16, 19)):
            im.putpixel((x, y), rgb("845ef7"))
        save("environment/celestial/moon/" + name, im)


def extras():
    for name in ("critical_hit", "enchanted_hit"):
        if "particle/" + name in NAMES:
            paw = Image.new("RGBA", (8, 8))
            colour = PINK if name == "critical_hit" else LIGHT
            for x, y in ((2, 1), (5, 1), (0, 3), (7, 3), (3, 3), (4, 3), (2, 4), (3, 4), (4, 4), (5, 4),
                         (2, 5), (3, 5), (4, 5), (5, 5)):
                paw.putpixel((x, y), colour)
            save("particle/" + name, paw)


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
    meta = {"pack": {"description": "§d=^.^= §7Fluffy-Addons\n§716x PvP, cat edition",
                     "min_format": [97, 0], "max_format": 97}}
    (OUT / "pack.mcmeta").write_text(json.dumps(meta, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    Image.open(HERE.parent / "src/main/resources/assets/fluffyaddons/icon.png").convert("RGBA") \
        .resize((128, 128), Image.LANCZOS).save(OUT / "pack.png")

    missing = [str(p.relative_to(TEX))[:-4] for p in TEX.rglob("*.png")
               if str(p.relative_to(TEX))[:-4] not in NAMES]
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
