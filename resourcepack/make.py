#!/usr/bin/env python3
"""Builds Fluffy Pack for Minecraft 26.3 in the Pawfall look.

    python3 resourcepack/make.py <26.3 client.jar>      (needs Pillow and numpy)

sprites/ holds the 16x16 pictures that cut.py took from the Pawfall sheets and
pixel-grids.json the exact pickaxes and handles. Families (dyes, woods, ores in
deepslate) are the same pictures in other palettes. art.py holds the few shapes
the sheets lack. Everything else is the client's own texture put through grade().
"""
import colorsys
import io
import json
import math
import re
import shutil
import sys
import zipfile
from pathlib import Path

import numpy as np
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
OWN = set()  # pictures the game has no file for, used by this pack's own models
GRID = json.loads((HERE / "pixel-grids.json").read_text())
CLEAR = (0, 0, 0, 0)


def rgb(h, a=255):
    h = h.lstrip("#")
    return (int(h[:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (255,)


def fade(c, a):
    return c[:3] + (a,)


def lum(c):
    return (c[0] * 299 + c[1] * 587 + c[2] * 114) / 1000


WHITE, BLACK, INK = rgb("ffffff"), rgb("000000"), rgb("0a0e18")
# Six tones each, light to dark.
PALETTE = {k: [rgb(c) for c in v] for k, v in GRID["palette"].items()}


def ramp_of(colour):
    """Six stepped tones around one colour: lights lean warm and bright, darks stay saturated."""
    r, g, b = (c / 255 for c in rgb(colour)[:3])
    h, s, v = colorsys.rgb_to_hsv(r, g, b)
    out = []
    for dv, ds in ((1.5, .62), (1.22, .85), (1, 1), (.76, 1.1), (.52, 1.18), (.26, 1.2)):
        nv = v * dv
        ns = s * ds * (.8 if nv > 1.15 else 1)
        out.append(tuple(round(c * 255) for c in colorsys.hsv_to_rgb(h, min(1, ns), min(1, nv))) + (255,))
    return out


def tone(ramp, v):
    """A colour from a ramp, v from 0 (dark) to 1 (light)."""
    ramp = PALETTE[ramp] if isinstance(ramp, str) else ramp
    v = (1 - max(0, min(1, v))) * (len(ramp) - 1)
    i = min(int(v), len(ramp) - 2)
    return mix(ramp[i], ramp[i + 1], v - i)


def cells(text):
    return {(x, y): c for y, row in enumerate(text.strip("\n").split("\n"))
            for x, c in enumerate(row) if c != "."}


def drawn(text, ramp, size=16):
    """A shape in palette digits; K, H, W and G are the sheets' fixed neutrals."""
    im = Image.new("RGBA", (size, size))
    for p, c in cells(text).items():
        im.putpixel(p, ramp[int(c)] if c.isdigit() else rgb(GRID["key"][c]))
    return im


def sword(ramp):
    """A sword that mirrors exactly along its own diagonal, so blade, guard and handle share one line."""
    im = Image.new("RGBA", (16, 16))
    shape = {}
    for y in range(16):
        for x in range(16):
            across, along = x + y - 15, x - y  # across: 0 is the middle line; along: grows toward the tip
            if along >= -2 and abs(across) <= 2 and x < 15 and y > 0:
                shape[x, y] = tone(ramp, .93 - .13 * (across + 2) + .012 * (along - 6))
            elif along in (-4, -3) and abs(across) <= 5:
                shape[x, y] = rgb("6a7288" if across < 0 else "4a5266")
            elif along < -12 and abs(across) <= 1 and x > 0 and y < 15:
                shape[x, y] = rgb("6a7288" if across < 0 else "4a5266")
            elif along < -4 and across == 0 and x > 0 and y < 15:
                shape[x, y] = rgb("3a4152")
    for (x, y) in shape:
        for p in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
            if p not in shape:
                im.putpixel(p, (0, 0, 0, 255))
    for p, c in shape.items():
        im.putpixel(p, c)
    return im


def sprite(name):
    return Image.open(HERE / "sprites" / (name + ".png")).convert("RGBA")


def save(name, im):
    path = TEX / (name + ".png")
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


def vanilla(name):
    return Image.open(io.BytesIO(jar.read(VANILLA + name + ".png"))).convert("RGBA")


def mcmeta(name, data):
    (TEX / (name + ".png.mcmeta")).write_text(json.dumps(data, indent=2) + "\n")


def each(im, change):
    """Changes every visible pixel."""
    out = im.copy()
    for y in range(im.height):
        for x in range(im.width):
            c = im.getpixel((x, y))
            if c[3]:
                out.putpixel((x, y), change(x, y, c))
    return out


def chroma(c):
    return max(c[:3]) - min(c[:3])


def dye(im, ramp, keep=lambda c: False):
    """The same picture in another palette. Outlines and anything `keep` picks stay."""
    ramp = ramp_of(ramp) if isinstance(ramp, str) else ramp
    seen = sorted(lum(c) for c in im.get_flattened_data() if c[3] and lum(c) > 34 and not keep(c))
    low, high = seen[len(seen) // 50], seen[-1 - len(seen) // 50]
    return each(im, lambda x, y, c: c if lum(c) <= 34 or keep(c)
                else tone(ramp, .12 + .88 * (lum(c) - low) / max(1, high - low)))


def gray(im, mean=None, top=None):
    """Neutral, for textures the game tints itself."""
    seen = [lum(c) for c in im.get_flattened_data() if c[3]]
    k = mean / (sum(seen) / len(seen)) if mean else top / max(seen)
    return each(im, lambda x, y, c: (min(255, round(lum(c) * k)),) * 3 + (c[3],))


def outline(im, colour=INK):
    out = im.copy()
    for y in range(im.height):
        for x in range(im.width):
            if not im.getpixel((x, y))[3] and any(
                    0 <= x + dx < im.width and 0 <= y + dy < im.height and im.getpixel((x + dx, y + dy))[3]
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                out.putpixel((x, y), colour)
    return out


# ---------------------------------------------------------------- items
DYES = {"white": "dfe8f8", "orange": "f57c12", "magenta": "cf45c4", "light_blue": "45bdf2",
        "yellow": "fcc516", "lime": "63d020", "pink": "f58ab4", "gray": "4a5266",
        "light_gray": "98a0b2", "cyan": "11a0a8", "purple": "8b35dc", "blue": "1559ec",
        "brown": "865230", "green": "4a8a20", "red": "d42430", "black": "22262f"}
PLANKS = {"oak": "d69a4c", "spruce": "8a5630", "birch": "e6d29c", "jungle": "c08256",
          "acacia": "d0683a", "dark_oak": "5c3a20", "mangrove": "963a36", "cherry": "f0b4b8",
          "pale_oak": "e8dedc", "bamboo": "e2c654", "crimson": "8c3a5e", "warped": "2f908a", "poplar": "e2a856"}
BARK = {"spruce": "553520", "jungle": "76592a", "acacia": "76706a", "dark_oak": "463020",
        "mangrove": "6e4a34", "cherry": "4e2c3c", "pale_oak": "8c8480"}
METAL = {"exposed": "b8876c", "weathered": "5fa07a", "oxidized": "3fae90"}


def line(a, b):
    n = max(abs(a[0] - b[0]), abs(a[1] - b[1])) or 1
    return [(round(a[0] + (b[0] - a[0]) * i / n), round(a[1] + (b[1] - a[1]) * i / n)) for i in range(n + 1)]


def bow(pull):
    """The sheet's bow turned to the diagonal the game holds it at: charcoal limbs, blue grip and tips."""
    limb = {}
    for y, x0, x1 in ((2, 7, 13), (3, 5, 13), (4, 4, 7), (5, 4, 5)):
        for x in range(x0, x1 + 1):  # the lower limb mirrors the upper one
            limb[x, y] = limb[y, x] = "b" if abs(x - y) <= 1 or x > 11 else "h"
    body = Image.new("RGBA", (16, 16))
    char = [rgb(c) for c in ("8c94a8", "6a7288", "4e566a", "394050", "272c3a", "12151e")]
    for (x, y), part in limb.items():
        v = .9 - .035 * (x + y) - .25 * ((x, y - 1) in limb and (x - 1, y) in limb)
        body.putpixel((x, y), tone("diamond" if part == "b" else char, v))
    body = outline(body)
    im = Image.new("RGBA", (16, 16))
    top, bottom = (13, 4), (4, 13)
    nock = (8 + pull, 8 + pull)
    for p in line(top, nock) + line(nock, bottom) if pull else line(top, bottom):
        im.putpixel(p, rgb("aeb8cc"))
    if pull:
        for i in range(9):
            x = y = nock[0] - i
            c = tone("diamond", .95 - .3 * i) if i < 2 else tone("iron", .95) if i > 6 else rgb("4e566a")
            im.putpixel((x, y), c)
            im.putpixel((x, y - 1), mix(c, BLACK, .35))
    im.alpha_composite(body)
    return im


def hoe(ramp):
    """A short straight blade at a right angle to the shaft, widest at its cutting edge."""
    im = drawn("\n".join(GRID["masks"]["hoe_shaft_only"]), ramp)
    blade = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            out, up = x + y, x - y  # how far out the blade, how far up the shaft
            if 7 <= out <= 17 and 4 <= up <= 7 and (out, up) not in ((7, 7), (17, 7)) or 7 <= out <= 9 and 2 <= up <= 7:
                blade.putpixel((x, y), ramp[0 if out <= 8 else min(4, max(0, (7 - up) // 2 + (out > 11) + (out > 14)))])
    im.alpha_composite(outline(blade, ramp[5]))
    return im


def liquid(c):
    return c[0] > 90 and c[0] > c[1] * 2 and c[0] > c[2] * 1.7


def potions():
    bottle = sprite("potion")
    cork = lambda x, y, c: y < 4 and c[0] > c[2] + 20
    fill = Image.new("RGBA", (16, 16))
    glass = bottle.copy()
    for y in range(16):
        for x in range(16):
            c = bottle.getpixel((x, y))
            if c[3] and y > 5 and liquid(c):
                fill.putpixel((x, y), c)
                glass.putpixel((x, y), rgb("9cd4ff", 40))
            elif c[3] and y > 5 and c[0] > c[2] + 12:  # liquid seen through the rim
                glass.putpixel((x, y), rgb("5cb8ee" if lum(c) > 60 else "0a0e18"))
    fill = gray(fill, top=255)
    save("item/potion_overlay", fill)  # tinted by the potion's colour
    save("item/potion", glass)
    empty = each(glass, lambda x, y, c: CLEAR if cork(x, y, c) else c)
    save("item/glass_bottle", empty)
    for name, ramp in (("splash_potion", PALETTE["iron"]), ("lingering_potion", PALETTE["netherite"])):
        save("item/" + name, each(glass, lambda x, y, c: tone(ramp, lum(c) / 190) if cork(x, y, c) else c))
    for name, colour in (("experience_bottle", "9be82a"), ("honey_bottle", "f59a16"),
                         ("dragon_breath", "e04ae0"), ("ominous_bottle", "2c5c6c")):
        im, ramp = glass.copy(), ramp_of(colour)
        for y in range(16):
            for x in range(16):
                if fill.getpixel((x, y))[3]:
                    im.putpixel((x, y), tone(ramp, lum(fill.getpixel((x, y))) / 255))
        save("item/" + name, im)


def dials():
    """Compass and clock frames: the sheet's cases with the needle and dial the game expects."""
    case = sprite("compass")
    face = each(case, lambda x, y, c: rgb("1a2030") if math.hypot(x - 7.5, y - 9) < 5 and
                (c[0] > c[2] + 30 or lum(c) > 60) and math.hypot(x - 7.5, y - 9) < 4.3 else c)
    for path in sorted(NAMES):
        base = path[5:]
        if not path.startswith("item/") or not re.fullmatch(r"(recovery_)?compass_\d+", base):
            continue
        # where the game's needle points in this frame
        old, xs, ys, n = vanilla(path), 0, 0, 0
        for y in range(16):
            for x in range(16):
                r, g, b, a = old.getpixel((x, y))
                hot = r > 120 and r > g * 2 if "recovery" not in base else b > 120 and b > r * 1.6 and g > 90
                if a and hot and math.hypot(x - 7.5, y - 7.5) < 6:
                    xs, ys, n = xs + x - 7.5, ys + y - 7.5, n + 1
        angle = math.atan2(ys, xs) if n and math.hypot(xs, ys) > .5 else \
            (int(base.rsplit("_", 1)[1]) / 32 + .25) * math.tau
        im = face.copy() if "recovery" not in base else dye(face, "2a8a94")
        for i in range(-3, 5):
            x, y = 7.5 + math.cos(angle) * i, 8.7 + math.sin(angle) * i
            if i < 0:
                c = rgb("e8f0ff") if i > -3 else rgb("a8b6d0")
            else:
                c = rgb("ff4a38" if i < 3 else "d02020") if "recovery" not in base else rgb("4af0f0")
            im.putpixel((round(x), round(y)), c)
        save(path, im)
    case = sprite("clock")
    inside = {(x, y) for x in range(16) for y in range(16) if math.hypot(x - 7.5, y - 8.8) < 4.4}
    for path in sorted(NAMES):
        if re.fullmatch(r"item/clock_\d+", path):
            turn = int(path[-2:]) / 64 * math.tau  # frame 0 is noon
            im = case.copy()
            for x, y in inside:
                dx, dy = x - 7.5, y - 8.8
                up = -dy * math.cos(turn) + dx * math.sin(turn)  # above the horizon by day
                c = mix(rgb("29b8ff"), rgb("9ae4ff"), min(1, max(0, up / 4))) if up > -.3 else \
                    mix(rgb("0b3aa8"), rgb("0a1440"), min(1, -up / 4))
                im.putpixel((x, y), c)
            for sign, tones in ((1, ("fff9a1", "ffc20f")), (-1, ("f8fcff", "b8c9e5"))):
                cx, cy = 7.5 + math.sin(turn) * 2.6 * sign, 8.8 - math.cos(turn) * 2.6 * sign
                for x, y in inside:
                    if abs(x - cx) <= 1 and abs(y - cy) <= 1:
                        im.putpixel((x, y), rgb(tones[0] if x + y < cx + cy + .6 else tones[1]))
            save(path, im)


def buckets():
    full = sprite("water_bucket")
    wet = lambda c: c[2] > 150 and c[2] > c[0] * 2.2
    for name, ramp in (("milk_bucket", ramp_of("e4ecf8")), ("powder_snow_bucket", ramp_of("cfe8fa"))):
        save("item/" + name, each(full, lambda x, y, c: tone(ramp, .35 + lum(c) / 230) if wet(c) else c))
    water = vanilla("item/water_bucket")
    for name in ("cod", "salmon", "tropical_fish", "pufferfish", "axolotl", "tadpole", "sulfur_cube"):
        path = f"item/{name}_bucket"
        if path in NAMES:
            im, old = full.copy(), vanilla(path)
            for y in range(9):
                for x in range(16):
                    c = old.getpixel((x, y))
                    if c[3] and c != water.getpixel((x, y)) and chroma(c) > 12:
                        im.putpixel((x, min(15, y + 1)), mix(c, WHITE, .06))
            save(path, im)


def items():
    masks = GRID["masks"]
    for mat, ramp in PALETTE.items():
        for kind, shape in (("pickaxe", "\n".join(masks["pickaxe"])),
                            ("axe", art.AXE), ("shovel", art.SHOVEL)):
            save(f"item/{mat}_{kind}", drawn(shape, ramp))
        save(f"item/{mat}_sword", sword(ramp))
        save(f"item/{mat}_hoe", hoe(ramp))
        save(f"item/{mat}_spear", dye(sprite("iron_spear"), ramp, lambda c: lum(c) < 75) if mat == "copper"
             else sprite(f"{mat}_spear"))
        big = vanilla(f"item/{mat}_spear_in_hand")
        shaft = [rgb(c) for c in ("6a7288", "4a5266", "363c4c", "272c3a", "1a1e28", "0a0c12")]
        save(f"item/{mat}_spear_in_hand", each(big, lambda x, y, c: tone(
            ramp if x + y < big.width * .62 or x + y > big.width * 1.8 else shaft, lum(c) / 215)))
    for piece in ("helmet", "chestplate", "leggings", "boots"):
        for mat in ("chainmail", "copper", "iron", "golden", "diamond", "netherite"):
            save(f"item/{mat}_{piece}", sprite(f"{mat}_{piece}"))
        hide = sprite("leather_" + piece)  # SkyBlock dyes most of its armor, so it is gray
        save(f"item/leather_{piece}", gray(hide, top=255))
        # the undyed layer keeps the outline black under any dye
        edge = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                c = hide.getpixel((x, y))
                if c[3] and lum(c) < 34:
                    edge.putpixel((x, y), c)
        save(f"item/leather_{piece}_overlay", edge)

    for i, name in enumerate(("bow", "bow_pulling_0", "bow_pulling_1", "bow_pulling_2")):
        save("item/" + name, bow(i))
    straight = """trident flint_and_steel shears ender_pearl ender_eye snowball egg fire_charge firework_rocket
        bucket water_bucket lava_bucket totem_of_undying arrow apple golden_apple carrot golden_carrot bread
        cooked_beef cooked_porkchop cooked_chicken cookie melon_slice cooked_salmon coal iron_ingot copper_ingot
        gold_ingot diamond emerald redstone lapis_lazuli amethyst_shard quartz nether_star
        fishing_rod mace wind_charge breeze_rod elytra nautilus_shell brush copper_lantern poplar_boat poplar_sign"""
    for name in straight.split():
        save("item/" + name, sprite(name))
    save("item/netherite_ingot", dye(sprite("iron_ingot"), "5c4e74"))
    save("item/charcoal", dye(sprite("coal"), "5a4638"))
    save("item/spectral_arrow", dye(sprite("arrow"), "fcc516", lambda c: chroma(c) < 60 and lum(c) < 90))
    save("item/blue_egg", dye(sprite("egg"), "7cc0e4"))
    save("item/brown_egg", dye(sprite("egg"), "b87848"))
    save("item/buried_treasure_map", sprite("treasure_map"))
    save("item/abandoned_camp_map", sprite("forest_map"))
    for state, colour in METAL.items():
        save(f"item/{state}_copper_lantern", dye(sprite("copper_lantern"), colour, lambda c: c[0] > 225 and c[1] > 180))
    save("item/lantern", dye(sprite("copper_lantern"), "5c6680", lambda c: c[0] > 225 and c[1] > 180))

    rod = sprite("fishing_rod")  # the live line comes from the game, so the cast rod has none
    cast = each(rod, lambda x, y, c: CLEAR if x + y > 17 else c)
    save("item/fishing_rod_cast", cast)
    for name, bait in (("carrot_on_a_stick", "carrot"), ("warped_fungus_on_a_stick", None)):
        im = cast.copy()
        for y in range(4, 10):
            im.putpixel((14, y), rgb("aeb8cc"))
        lure = sprite("carrot").resize((7, 7), Image.NEAREST) if bait else \
            vanilla("item/" + name).crop((8, 8, 16, 16)).resize((7, 7), Image.NEAREST)
        im.alpha_composite(lure, (9, 9))
        save("item/" + name, im)

    # The enchanted apple gets its own picture; the game reuses the golden one.
    save("item/enchanted_golden_apple", sprite("enchanted_golden_apple"))
    OWN.add("item/enchanted_golden_apple")
    MODELS.mkdir(parents=True, exist_ok=True)
    flat("enchanted_golden_apple")

    for name, colour in DYES.items():
        pillow = HERE / f"sprites/{name}_cushion.png"
        save(f"item/{name}_cushion", sprite(f"{name}_cushion") if pillow.exists() else dye(sprite("blue_cushion"), colour))
        save(f"item/{name}_bundle", sprite("purple_bundle") if name == "purple" else
             dye(sprite("purple_bundle"), colour, lambda c: c[0] > c[2] + 20))
        save(f"item/{name}_harness", sprite("blue_harness") if name == "blue" else
             dye(sprite("blue_harness"), colour, lambda c: chroma(c) < 50))
    save("item/bundle", dye(sprite("purple_bundle"), "b0703c", lambda c: c[0] > c[2] + 20))
    for wood, colour in PLANKS.items():
        if wood != "poplar":
            for kind in ("boat", "sign"):
                if f"item/{wood}_{kind}" in NAMES:
                    save(f"item/{wood}_{kind}", dye(sprite("poplar_" + kind), colour))
    potions()
    dials()
    buckets()


def flat(item):
    (MODELS / (item + ".json")).write_text(json.dumps(
        {"parent": "minecraft:item/generated", "textures": {"layer0": "minecraft:item/" + item}}, indent=2) + "\n")


# ---------------------------------------------------------------- blocks
# How strongly a pane shows in a menu. SkyBlock fills its menus with black and gray ones,
# so those almost vanish; the others carry meaning (locked, done, wrong) and stay readable.
PANE_ALPHA = {"black": 40, "gray": 60, "light_gray": 90, "white": 150}


def glass():
    ring = {(x, y) for x in range(16) for y in range(16) if min(x, y, 15 - x, 15 - y) == 0}

    def sheet(alpha, ramp, inner):
        im = Image.new("RGBA", (16, 16), fade(inner, alpha))
        for x, y in ring:
            im.putpixel((x, y), fade(tone(ramp, .95 - .024 * (x + y)), 255 if alpha == 0 else 210))
        for x, y in ((3, 4), (4, 3), (5, 2), (11, 13), (12, 12), (13, 11)):
            im.putpixel((x, y), fade(tone(ramp, 1), 235 if alpha == 0 else 170))
        return im

    ice = [c for c in (rgb("c4f0ff"), rgb("8fd8fa"), rgb("5cb8ee"), rgb("3a90d8"), rgb("2468b0"), rgb("123a6c"))]
    save("block/glass", sheet(0, ice, WHITE))
    top = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in (7, 8):
            top.putpixel((x, y), tone(ice, .8 - .03 * y))
    save("block/glass_pane_top", top)
    pane("glass_pane", rgb("8fd8fa"), 40)
    for name, c in DYES.items():
        save(f"block/{name}_stained_glass", sheet(96, ramp_of(c), rgb(c)))
        save(f"block/{name}_stained_glass_pane_top", each(top, lambda x, y, p: fade(tone(ramp_of(c), .8 - .03 * y), 210)))
        pane(f"{name}_stained_glass_pane", rgb(c), PANE_ALPHA.get(name, 190))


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
    flat(item)


def veins(name):
    """The paw prints of an ore, without the stone behind them."""
    im = sprite(name)
    out = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = im.getpixel((x, y))
            hit = {"coal_ore": lum(c) < 52, "iron_ore": c[0] > c[2] + 6,
                   "nether_quartz_ore": chroma(c) < 40 and lum(c) > 90}.get(name, chroma(c) > 62)
            if hit:
                out.putpixel((x, y), c)
    return out


def ore(base, paw):
    im = base.copy()
    for y in range(16):
        for x in range(16):
            if paw.getpixel((x, y))[3]:
                for p in ((x + 1, y), (x, y + 1)):
                    if max(p) < 16 and not paw.getpixel(p)[3]:
                        im.putpixel(p, mix(base.getpixel(p), BLACK, .4))
    im.alpha_composite(paw)
    return im


def wood():
    boards, bark, rings = sprite("oak_planks"), sprite("oak_log"), sprite("oak_log_top")
    for name, colour in PLANKS.items():
        ramp = ramp_of(colour)
        own = name in ("oak", "spruce", "poplar")
        plank = sprite(name + "_planks") if own else dye(boards, ramp)
        if name != "bamboo":
            save(f"block/{name}_planks", plank)
        if name in ("bamboo", "crimson", "warped"):
            continue
        side = bark if name == "oak" else sprite("poplar_log") if name == "poplar" else \
            sprite("birch_log").rotate(90) if name == "birch" else dye(bark, BARK[name])
        save(f"block/{name}_log", side)
        # the growth rings in the plank's colours, inside a rim of this tree's bark
        disc = sprite("poplar_log_top") if name == "poplar" else rings if name == "oak" else dye(rings, ramp)
        rim = lambda x, y: min(x, y, 15 - x, 15 - y) == 0
        end = disc if name in ("oak", "poplar") else each(disc, lambda x, y, c: side.getpixel((x, y)) if rim(x, y) else c)
        save(f"block/{name}_log_top", end)
        bare = sprite("stripped_poplar_log")
        save(f"block/stripped_{name}_log", bare if name == "poplar" else dye(bare, ramp))
        save(f"block/stripped_{name}_log_top", each(disc, lambda x, y, c: tone(ramp, .55 - .012 * (x + y)) if rim(x, y)
             or lum(c) < 60 else c))


def leaves():
    leaf = sprite("oak_leaves")
    dark = sorted(lum(c) for c in leaf.get_flattened_data())[30]  # gaps between the leaves

    def open_up(im):
        return each(im, lambda x, y, c: CLEAR if lum(leaf.getpixel((x, y))) < dark else c)

    for name in ("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove"):
        old = [lum(c) for c in vanilla(f"block/{name}_leaves").get_flattened_data() if c[3]]
        save(f"block/{name}_leaves", open_up(gray(leaf, mean=sum(old) / len(old))))
    for name, colour in (("cherry", "f49cc4"), ("azalea", "6a9a34"), ("pale_oak", "8c9484")):
        save(f"block/{name}_leaves", open_up(dye(leaf, colour)))
    flower = open_up(dye(leaf, "6a9a34"))
    for x, y in ((3, 3), (4, 3), (3, 4), (11, 6), (12, 6), (12, 7), (5, 11), (6, 11), (6, 12), (13, 13)):
        flower.putpixel((x, y), rgb("e468cc" if (x + y) % 2 else "ff9ae4"))
    save("block/flowering_azalea_leaves", flower)
    for name in ("red", "orange", "yellow"):
        path = f"block/{name}_poplar_leaves"
        if path in NAMES:
            im = sprite(name + "_leaves")
            low = sorted(lum(c) for c in im.get_flattened_data())[24]
            save(path, each(im, lambda x, y, c: CLEAR if lum(c) < low else c))


def blocks():
    for name in """stone cobblestone stone_bricks deepslate_bricks obsidian end_stone netherrack sulfur cinnabar
            resin_bricks dirt sand gravel ice crafting_table_front furnace_front_on bookshelf tnt_side
            poplar_sapling red_shrub""".split():
        if f"block/{name}" in NAMES:
            save("block/" + name, sprite(name))
    stone = sprite("stone")
    deep = each(stone, lambda x, y, c: mix(c, rgb("0c1020"), .48))
    save("block/deepslate", deep)
    save("block/cobbled_deepslate", each(sprite("cobblestone"), lambda x, y, c: mix(c, rgb("0c1020"), .48)))
    for name in ("coal", "iron", "copper", "gold", "redstone", "lapis", "diamond", "emerald"):
        paw = veins(name + "_ore")
        save(f"block/{name}_ore", sprite(name + "_ore"))
        save(f"block/deepslate_{name}_ore", ore(deep, paw))
    save("block/nether_quartz_ore", sprite("nether_quartz_ore"))
    save("block/nether_gold_ore", ore(sprite("netherrack"), veins("gold_ore")))
    save("block/ancient_debris_side", sprite("ancient"))
    for name in ("iron", "gold", "diamond", "emerald", "redstone", "lapis"):
        save(f"block/{name}_block", sprite(name + "_block"))
    slab = sprite("iron_block")
    save("block/netherite_block", dye(slab, ramp_of("56486a")))
    save("block/coal_block", dye(slab, ramp_of("2c303c")))
    save("block/copper_block", dye(slab, PALETTE["copper"]))
    for state, colour in METAL.items():
        save(f"block/{state}_copper", dye(slab, colour))
    save("block/packed_ice", dye(sprite("ice"), "8ab8f4"))
    save("block/blue_ice", dye(sprite("ice"), "5a9cf4"))
    save("block/red_sand", dye(sprite("sand"), "d07430"))

    for name, colour in DYES.items():
        weave = HERE / f"sprites/{name}_wool.png"
        save(f"block/{name}_wool", sprite(f"{name}_wool") if weave.exists() else dye(sprite("blue_wool"), colour))
    glass()
    wood()
    leaves()

    # The game tints grass with the biome's colour, so the green parts are gray.
    dirt, side = sprite("dirt"), sprite("grass_block_side")
    save("block/grass_block_top", gray(sprite("grass_block_top"), mean=147))
    over, under = Image.new("RGBA", (16, 16)), side.copy()
    for y in range(9):
        for x in range(16):
            c = side.getpixel((x, y))
            if c[1] > c[0] + 8:
                over.putpixel((x, y), c)
                under.putpixel((x, y), dirt.getpixel((x, y)))
    save("block/grass_block_side", side)
    save("block/grass_block_side_overlay", gray(over, mean=147))

    # The bench's top: the front's orange cloth with the grid drawn in.
    bench, cloth = sprite("oak_planks"), ramp_of("e07038")
    top = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            grid = 3 <= x <= 12 and 3 <= y <= 12 and (x in (3, 6, 9, 12) or y in (3, 6, 9, 12))
            top.putpixel((x, y), bench.getpixel((x, y)) if edge == 0 else tone(cloth, .2 if grid else .85 - .02 * (x + y)))
    save("block/crafting_table_top", top)
    save("block/crafting_table_side", sprite("crafting_table_front"))
    save("block/furnace_front", each(sprite("furnace_front_on"), lambda x, y, c:
         mix(rgb("1a2030"), BLACK, .1 * (y - 10)) if c[0] > c[2] + 30 else c))
    tnt()
    fluids()
    ladder = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x, v in ((2, .8), (3, .4), (12, .8), (13, .4)):
            ladder.putpixel((x, y), tone("wooden", v))
    for y in (1, 5, 9, 13):
        for x in range(1, 15):
            ladder.putpixel((x, y), tone("wooden", .9))
            ladder.putpixel((x, y + 1), tone("wooden", .4))
    save("block/ladder", ladder)

    warm, soul = "a81810 e83c10 ff7a10 ffb820 ffe878", "0b3ab8 0b5ae7 148dfc 4bd6fe d0f8ff"
    for name, seed, ramp in (("fire_0", 0, warm), ("fire_1", 1, warm), ("soul_fire_0", 0, soul), ("soul_fire_1", 1, soul)):
        fire(name, seed, [rgb(c) for c in ramp.split()][::-1])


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
    # Clear, nearly flat water. It is gray because the game tints it with the biome's colour.
    def water(v):
        g = round(138 + 34 * v)
        return g, g, g, 150

    lava = [rgb(c) for c in "ffc81e ffa010 ff7c08 f45a04 dc3c04".split()]
    # stepped tones, as on the sheet
    step = lambda v: tone(lava, round(v * 7) / 7)
    fluid("water", water, ((1, 1, 1, 0, .4), (1, -2, -1, 2, .3), (0, 2, 1, 4, .3)), 2)
    fluid("lava", step, ((1, 2, 1, 1, .3), (2, -1, -1, 3, .3), (1, -1, 1, 5, .2), (3, 1, -1, 2, .22), (1, 3, 1, 4, .2)), 1)
    save("block/water_overlay", Image.new("RGBA", vanilla("block/water_overlay").size, water(.5)))


def tnt():
    stick = ramp_of("d81c1c")
    for name in ("tnt_top", "tnt_bottom"):
        im = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                d = math.hypot(x % 4 - 1.5, y % 4 - 1.5)
                im.putpixel((x, y), rgb("5a1010") if name == "tnt_top" and d < .8 else tone(stick, .9 - .3 * d))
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
    ramps = {"": PALETTE["diamond"], "poisoned_": ramp_of("7cc020"), "withered_": ramp_of("3c3a48"),
             "absorbing_": PALETTE["golden"], "frozen_": ramp_of("9cdcff")}
    for path in [n for n in NAMES if n.startswith("gui/sprites/hud/heart/")]:
        name = path.rsplit("/", 1)[1]
        blink = name.endswith("blinking")
        im = Image.new("RGBA", (9, 9))
        for (x, y), c in cells(art.HEART).items():
            if "container" in name:
                im.putpixel((x, y), rgb("e0edff") if blink and c == "5" else rgb("0a0e18") if c == "5" else rgb("1c2436"))
            elif c != "5" and not ("half" in name and x > 4):
                ramp = ramps[next((k for k in ramps if k and name.startswith(k)), "")]
                colour = ramp[max(0, int(c) - blink)]
                if "hardcore" in name and (x, y) in ((2, 3), (6, 3), (4, 5)):  # a small skull
                    colour = ramp[5]
                im.putpixel((x, y), WHITE if c == "0" and not blink else colour)
        save(path, im)

    def icons(shape, base, ramp, suffix="", right=False):
        full = Image.new("RGBA", (9, 9))
        empty = Image.new("RGBA", (9, 9))
        for p, c in cells(shape).items():
            full.putpixel(p, INK if c in "5K" else ramp[int(c)])
            empty.putpixel(p, INK if c == "5" else rgb("1c2436"))
        # the game draws food over its empty shape, but armor on its own
        half = empty.copy() if base == "armor" else Image.new("RGBA", (9, 9))
        box = (4, 0, 9, 9) if right else (0, 0, 5, 9)
        half.paste(full.crop(box), box[:2])
        for kind, im in (("full", full), ("half", half), ("empty", empty)):
            save(f"gui/sprites/hud/{base}_{kind}{suffix}", im)

    icons(art.FISH, "food", ramp_of("f0a030"), right=True)
    icons(art.FISH, "food", ramp_of("8aa030"), "_hunger", True)
    icons(art.VEST, "armor", PALETTE["iron"])

    bubble = Image.new("RGBA", (9, 9))
    for y in range(9):
        for x in range(9):
            d = math.hypot(x - 4, y - 4)
            if d <= 4:
                bubble.putpixel((x, y), tone("diamond", .95 - .05 * (x + y)) if d > 2.9 else rgb("0f2a5c", 120))
    for p in ((2, 3), (3, 2), (3, 3)):
        bubble.putpixel(p, rgb("d0f8ff"))
    save("gui/sprites/hud/air", bubble)
    burst = Image.new("RGBA", (9, 9))
    for p in ((1, 1), (7, 1), (4, 0), (0, 4), (8, 4), (1, 7), (7, 7), (4, 8)):
        burst.putpixel(p, rgb("4bd6fe"))
    save("gui/sprites/hud/air_bursting", burst)

    # Hotbar: navy slots between slate lines.
    slate, navy = rgb("6a7090"), rgb("121726", 215)
    bar = Image.new("RGBA", (182, 22), navy)
    for x in range(182):
        for y in range(22):
            if y in (0, 21) or x in (0, 181) or x % 20 == 1 and 1 < x < 180:
                bar.putpixel((x, y), mix(slate, BLACK, .012 * y))
    save("gui/sprites/hud/hotbar", bar)
    for side, ox in (("left", 0), ("right", 7)):
        off = Image.new("RGBA", (29, 24))
        off.paste(slate, (ox, 1, ox + 22, 23))
        off.paste(navy, (ox + 1, 2, ox + 21, 22))
        save("gui/sprites/hud/hotbar_offhand_" + side, off)
    sel = Image.new("RGBA", (24, 23))
    for x in range(24):
        for y in range(23):
            edge = min(x, y, 23 - x, 22 - y)
            corner = min(x, 23 - x) + y  # the ears
            if edge <= 1 and not (y == 0 and corner > 4):
                sel.putpixel((x, y), tone("diamond", 1 - .032 * y - (.12 if edge else 0)))
            elif corner <= 5:
                sel.putpixel((x, y), rgb("0b5ae7"))
    save("gui/sprites/hud/hotbar_selection", sel)

    cross = Image.new("RGBA", (15, 15))
    for i in (4, 5, 6, 8, 9, 10):
        cross.putpixel((7, i), WHITE)
        cross.putpixel((i, 7), WHITE)
    save("gui/sprites/hud/crosshair", cross)

    for name in ("background", "progress"):
        im = Image.new("RGBA", (182, 5))
        for x in range(182):
            for y in range(5):
                rim = y in (0, 4) or x in (0, 181)
                im.putpixel((x, y), (INK if rim else rgb("1c2436")) if name == "background" else
                            INK if rim else tone("diamond", (1, .82, .62)[y - 1] - .0014 * x))
        save("gui/sprites/hud/experience_bar_" + name, im)


# ---------------------------------------------------------------- menus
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


# Navy panels with slate slots. The game writes dark labels on its menus; the mod turns those
# light while this pack is on (see core/ui/DarkMenus).
PANEL = [(0, "0a0e18"), (55, "5c6484"), (85, "5c6484"), (139, "121726"), (160, "39415c"),
         (198, "1c2236"), (225, "4a5270"), (255, "6a7294")]


def ears(im):
    """Blue frame around a menu panel, with an ear in each top corner."""
    w, h = im.size
    a = np.asarray(im)[..., 3] > 0
    if not a[2, 8]:
        return im
    # a panel is the part joined to the top left corner
    right = next((x for x in range(8, w) if not a[8, x]), w) - 1
    bottom = next((y for y in range(8, h) if not a[y, 8]), h) - 1
    out = im.copy()
    for y in range(bottom + 1):
        for x in range(right + 1):
            if not a[y, x]:
                continue
            edge = min(x, y, right - x, bottom - y)
            corner = min(x, right - x) + y
            if edge == 0:
                c = rgb("071946")
            elif edge == 1:
                c = tone("diamond", .95 - .55 * y / max(1, bottom))
            elif edge == 2:
                c = tone("diamond", .55 - .3 * y / max(1, bottom))
            elif corner <= 11:
                c = tone("diamond", .85) if corner == 11 else tone("diamond", .55) if corner == 10 else rgb("092eb2")
            else:
                continue
            out.putpixel((x, y), c)
    return out


def marks(im):
    """The arrows printed on a menu: gray like a slot's inside, but standing free on the panel."""
    gray_at = {(x, y) for y in range(im.height) for x in range(im.width) if im.getpixel((x, y)) == (139, 139, 139, 255)}
    found = set()
    while gray_at:
        todo, group, free = [gray_at.pop()], set(), False
        while todo:
            x, y = todo.pop()
            group.add((x, y))
            for p in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
                if p in gray_at:
                    gray_at.remove(p)
                    todo.append(p)
                elif 0 <= p[0] < im.width and 0 <= p[1] < im.height and p not in group \
                        and im.getpixel(p)[:3] == (198, 198, 198):
                    free = True
        if free and len(group) > 12:
            found |= group
    return found


def button(ramp, alpha, size=(200, 20)):
    w, h = size
    im = Image.new("RGBA", size)
    for y in range(h):
        for x in range(w):
            edge = min(x, y, w - 1 - x, h - 1 - y)
            c = ramp[2] if edge == 0 else ramp[0] if y == 1 else ramp[1]
            im.putpixel((x, y), fade(c, alpha))
    return im


def menus():
    for path in sorted(NAMES):
        if path.startswith("gui/container/") or path in ("gui/recipe_book", "gui/advancements/window") \
                or path.startswith(("gui/sprites/container/", "gui/sprites/recipe_book/")):
            if "/slot/" in path or "slot_highlight" in path:
                continue
            im = vanilla(path)
            if "progress" in path and "/container/" in path:
                blue = [rgb(c) for c in ("4bd6fe", "29b8ff", "148dfc", "0b5ae7", "092eb2", "071946")]
                out = each(im, lambda x, y, c: fade(tone(blue, .3 + lum(c) / 365), c[3]) if chroma(c) < 25 else c)
            else:
                out = remap(im, PANEL)
                if path.startswith("gui/container/") or path == "gui/recipe_book":
                    out = ears(out)
                    for p in marks(im):
                        out.putpixel(p, rgb("0b5ae7"))
            if out.tobytes() != im.tobytes():
                save(path, out)
                copy_meta(path)
    save("gui/sprites/container/slot_highlight_back", each(vanilla("gui/sprites/container/slot_highlight_back"),
         lambda x, y, c: fade(rgb("29b8ff"), 90)))
    look = lambda *c: [rgb(x) for x in c]
    normal, hover, off = look("39415c", "1c2236", "0a0e18"), look("4bd6fe", "0b5ae7", "071946"), \
        look("1c2236", "141826", "0a0e18")
    for name, ramp, alpha in (("button", normal, 235), ("button_highlighted", hover, 245), ("button_disabled", off, 205),
                              ("slider", off, 225), ("slider_highlighted", normal, 235)):
        save("gui/sprites/widget/" + name, button(ramp, alpha))
        copy_meta("gui/sprites/widget/" + name)
    for name, ramp in (("slider_handle", look("29b8ff", "148dfc", "071946")),
                       ("slider_handle_highlighted", look("d0f8ff", "4bd6fe", "071946"))):
        save("gui/sprites/widget/" + name, button(ramp, 255, vanilla("gui/sprites/widget/" + name).size))
        copy_meta("gui/sprites/widget/" + name)


# ---------------------------------------------------------------- everything else
# Tinted by the game: these must stay gray.
TINTED = re.compile(r"block/(.*_overlay|short_grass|tall_grass.*|fern|large_fern.*|vine|lily_pad|sugar_cane|bush|"
                    r"(attached_)?(melon|pumpkin)_stem|redstone_dust.*|water.*|leaf_litter|.*_stem$|potted_fern)$"
                    r"|item/(.*_overlay|tipped_arrow_head|filled_map.*|leather_.*|wolf_armor.*)$")
# Left as the game has them: letters, masks, colour tables, creator tools and pictures of nothing.
SKIP = re.compile(r"(item|block)/(light_\d+$|barrier|structure_void|debug|destroy_)|item/empty_"
                  r"|entity/(banner|shield/(?!shield_base)|decorated_pot/(?!decorated)|player)|entity/.*(end_portal|end_gateway)"
                  r"|particle/sga_")


def grade(im, item=False, tinted=False, blue=False, violet=False):
    """The Pawfall look for a texture the sheets don't show: fewer, stronger tones, saturated
    colour, cool grays, light from the top left and, on items, a dark edge of the same hue."""
    a = np.asarray(im).astype(float) / 255
    c, alpha = a[..., :3].copy(), a[..., 3]
    seen = alpha > 0
    if not seen.any():
        return im
    v = c.max(2)
    lo = c.min(2)
    sat = np.where(v > 0, (v - lo) / np.maximum(v, 1e-6), 0)
    if not tinted:
        if blue:  # the game's teal diamond things
            teal = (c[..., 1] > c[..., 0] + .07) & (c[..., 2] > c[..., 0] + .07) & (abs(c[..., 1] - c[..., 2]) < .18)
            ramp = np.array([p[:3] for p in PALETTE["diamond"]]) / 255
            k = np.clip((1 - (v - .15) / .85) * 5, 0, 5)
            i = np.minimum(k.astype(int), 4)
            blend = ramp[i] + (ramp[i + 1] - ramp[i]) * (k - i)[..., None]
            c = np.where(teal[..., None], blend, c)
        elif violet:
            ramp = np.array([(x * .75 + g * .25) for x, g in zip(np.array([p[:3] for p in PALETTE["netherite"]]) / 255,
                                                                [.9, .7, .5, .35, .22, .1])])
            k = np.clip((1 - v * 1.5) * 5, 0, 5)
            i = np.minimum(k.astype(int), 4)
            c = np.where((sat < .3)[..., None], ramp[i] + (ramp[i + 1] - ramp[i]) * (k - i)[..., None], c)
        mean = c.mean(2, keepdims=True)
        c = mean + (c - mean) * 1.32
        cool = np.clip((.16 - sat) / .16, 0, 1)[..., None] * np.clip(1.15 - mean, 0, 1)
        c = c * (1 + cool * np.array([-.09, -.02, .17]))
    # stronger contrast, then a limited number of steps
    light = c.max(2)
    mid = float(np.average(light[seen]))
    want = np.clip(mid + (light - mid) * (1.18 if not tinted else 1.08), 0, 1)
    if item:
        h, w = light.shape
        y, x = np.mgrid[:h, :w]
        want = np.clip(want * (1.1 - .2 * (x + y) / (h + w)), 0, 1)
    want = np.where(want > .03, (np.round(want * 11) / 11) * .8 + want * .2, want)
    c = np.clip(c * (want / np.maximum(light, 1e-3))[..., None], 0, 1)
    if item and not tinted:
        pad = np.pad(seen, 1)
        inner = pad[:-2, 1:-1] & pad[2:, 1:-1] & pad[1:-1, :-2] & pad[1:-1, 2:]
        rim = seen & ~inner
        if (seen & inner).sum() > 14 and seen.mean() < .97:
            c = np.where(rim[..., None], c * .3 + np.array([.02, .03, .055]), c)
    return Image.fromarray(np.dstack([(c * 255).round(), alpha * 255]).round().astype(np.uint8), "RGBA")


def rest():
    """Every item, block, creature, particle and effect icon the sheets don't show."""
    for path in sorted(NAMES):
        folder = path.split("/", 1)[0]
        if folder not in ("item", "block", "entity", "particle", "mob_effect", "painting", "environment") \
                or SKIP.match(path) or (TEX / (path + ".png")).exists():
            continue
        im = vanilla(path)
        colours = [c for c in im.get_flattened_data() if c[3]]
        if not colours:
            continue
        plain = max(map(chroma, colours)) < 8
        tinted = bool(TINTED.match(path)) or plain and folder in ("particle", "environment", "entity")
        w, h = im.size
        size = w if folder in ("item", "block") and h % w == 0 else h  # animations are a column of frames
        out = Image.new("RGBA", im.size)
        for top in range(0, h, size):
            out.paste(grade(im.crop((0, top, w, top + size)), folder == "item", tinted,
                            "diamond" in path, "netherite" in path), (0, top))
        if re.fullmatch(r"entity/chest/(normal|trapped).*", path):  # a golden latch
            for y in range(6):
                for x in range(6):
                    c = out.getpixel((x, y))
                    if c[3]:
                        out.putpixel((x, y), tone("golden", .15 + lum(c) / 260))
        save(path, out)


def copy_meta(path):
    try:
        data = jar.read(VANILLA + path + ".png.mcmeta")
    except KeyError:
        return
    (TEX / (path + ".png.mcmeta")).write_bytes(data)


# ---------------------------------------------------------------- worn armor, sky, extras
def worn():
    w = art.WORN

    def flip(shape):
        return "\n".join(row[::-1] for row in shape.strip("\n").split("\n"))

    # Where each side sits on the 64x32 sheet, as the game lays it out.
    upper = [(8, 0, w["head_top"]), (0, 8, w["head_side"]), (8, 8, w["head_front"]),
             (16, 8, flip(w["head_side"])), (24, 8, w["head_back"]),
             (16, 20, w["body_side"]), (20, 20, w["body_front"]), (28, 20, w["body_side"]), (32, 20, w["body_back"]),
             (44, 16, w["arm_top"]), (8, 16, w["boot_bottom"])]
    upper += [(x, 20, w["arm_side"]) for x in (40, 44, 48, 52)]
    upper += [(x, 27, w["boot_side"]) for x in (0, 4, 8, 12)]
    # The mod's 3D ears (CatArmor.java) take their sides from corners no other armor part uses.
    upper += [(24, 0, w["ear"])]
    lower = [(16, 27, w["belt_side"]), (20, 27, w["belt_front"]), (28, 27, w["belt_side"]), (32, 27, w["belt_back"])]
    lower += [(x, 20, w["leg_back" if x == 12 else "leg_side"]) for x in (0, 4, 8, 12)]

    ramps = {"chainmail": ramp_of("98a0b2"), "copper": PALETTE["copper"], "diamond": PALETTE["diamond"],
             "gold": PALETTE["golden"], "iron": ramp_of("b4bccf"), "netherite": ramp_of("5c4e74"),
             "leather": [(g, g, g, 255) for g in (255, 230, 200, 162, 104, 48)]}

    def side(shape, ramp, mesh):
        im = Image.new("RGBA", (12, 12))
        for (x, y), c in cells(shape).items():
            n = int(c)
            if mesh and n < 4 and (x + y) % 2:
                n += 1
            im.putpixel((x, y), ramp[n])
        return im

    for folder, sides in (("humanoid", upper), ("humanoid_leggings", lower)):
        for mat, ramp in ramps.items():
            im = Image.new("RGBA", (64, 32))
            for x, y, shape in sides:
                im.alpha_composite(side(shape, ramp, mat == "chainmail"), (x, y))
            save(f"entity/equipment/{folder}/{mat}", im)
        save(f"entity/equipment/{folder}/leather_overlay", Image.new("RGBA", (64, 32)))


def sky():
    disc = sprite("sun")
    sun = Image.new("RGBA", (32, 32), BLACK)
    for y in range(16):
        for x in range(16):
            c = disc.getpixel((x, y))
            if c[3]:
                sun.putpixel((x + 8, y + 8), c)
    save("environment/celestial/sun", each(sun, lambda x, y, c: CLEAR if c == BLACK else c))
    phases = ["full_moon", "waning_gibbous", "third_quarter", "waning_crescent", "new_moon",
              "waxing_crescent", "first_quarter", "waxing_gibbous"]
    moon = sprite("full_moon")
    for i, name in enumerate(phases):
        im = Image.new("RGBA", (32, 32))
        k = math.cos(i / 8 * math.tau)  # 1 full, -1 new
        for y in range(16):
            for x in range(16):
                c = moon.getpixel((x, y))
                if not c[3]:
                    continue
                dx, dy = x - 7.5, y - 7.8
                u = dx / max(1, math.sqrt(max(0, 6.6 ** 2 - dy * dy)))
                lit = name != "new_moon" and (u >= -k if i > 4 else u <= k)
                im.putpixel((x + 8, y + 8), c if lit else rgb("10182c"))
        save("environment/celestial/moon/" + name, im)


def extras():
    for name, shape, ramp in (("critical_hit", art.PAW, [WHITE] * 6), ("enchanted_hit", art.SPARK, PALETTE["diamond"])):
        save("particle/" + name, drawn(shape, ramp, 8))
    heart = Image.new("RGBA", (8, 8))
    for (x, y), c in cells(art.HEART).items():
        if c != "5" and 0 < y:
            heart.putpixel((min(7, x), y - 1), ramp_of("f03038")[int(c)])
    save("particle/heart", heart)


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
    rest()
    # A replaced texture loses the game's own settings for it (mipmaps), so carry them over.
    for p in TEX.rglob("*.png"):
        if not Path(str(p) + ".mcmeta").exists():
            copy_meta(str(p.relative_to(TEX))[:-4])
    # Tells the mod that menus are dark, so it draws their labels light.
    flag = OUT / "assets/fluffyaddons/dark_menus.txt"
    flag.parent.mkdir(parents=True, exist_ok=True)
    flag.write_text("on\n")
    # Tells the mod to use its slimmer armor shape with 3D cat ears.
    flag.with_name("cat_armor.txt").write_text("on\n")
    meta = {"pack": {"description": "§b=^.^= §7Fluffy-Addons\n§716x PvP",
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
