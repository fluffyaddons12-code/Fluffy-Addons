# Fluffy Pack

A 16x PvP resource pack with cats for Minecraft 26.3: saturated blue diamond gear,
black grips, paw-print ores, cat-ear armor and navy menus.

**Using it:** it comes with Fluffy-Addons. In game, open Options > Resource Packs
and turn on Fluffy Pack. It is off until you do.

Without the mod, download `Fluffy-Pack-26.3.zip` and put it in the resource pack
folder. Menu titles are then hard to read: the game writes them dark, and only the
mod turns them light.

SkyBlock's black and gray filler panes almost disappear in the menus. Panes in
other colors stay easy to tell apart.

**Rebuild** (needs Pillow, numpy and the 26.3 client jar):

    python3 resourcepack/make.py path/to/26.3.jar

- `sprites/`: the 16x16 pictures cut from the Pawfall sheets. Edit these to change an item.
- `pixel-grids.json`: the exact pickaxes and tool handles, and the metal palettes.
- `art.py`: shapes the sheets don't have (axe, shovel, hoe, HUD icons, worn armor). The helmet ears and the slimmer armor shape come from the mod (`CatArmor.java`); `cat_armor.txt` in the pack turns them on, and their texture is `ear`.
- `make.py`: puts it all together. Textures the sheets don't show are the game's own,
  put through `grade()`. Fonts, masks, color tables and some interface icons stay as they are.
- `cut.py`: made `sprites/` from the sheets (needs scipy). Only for new sheets.
