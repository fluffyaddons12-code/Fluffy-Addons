"""Shapes that are not on the Pawfall sheets. Digits are palette tones, 0 light to 5 dark."""

AXE = """
................
.......555..55..
......500155225.
.....5011222235.
.....5122224235.
......555242235.
.......W5422435.
......WH5224335.
.....WHK522435..
....WHKK53335...
...WHKK..5445...
..WHKK...555....
.WHKK...........
WHKK............
................
................
"""

SHOVEL = """
................
........555555..
.......50001125.
......500122235.
.....5001424235.
.....5014222435.
.....5122242235.
......512444335.
.....WH5222335..
....WHKK53335...
...WHKK..5445...
..WHKK....55....
.WHKK...........
WHKK............
................
................
"""

HOE = """
................
......555.......
.....50015......
.....501225.....
......5122255...
.......51222335.
.......W5333345.
......WHK54445..
.....WHKK.555...
....WHKK........
...WHKK.........
..WHKK..........
.WHKK...........
WHKK............
................
................
"""

# 9x9, tones as above
HEART = """
.........
.55...55.
5005.5125
501152235
512222345
.5222345.
..52345..
...545...
....5....
"""

FISH = """
.......5.
......525
..55555.5
.5001225.
50K12225.
51222235.
5222335..
.55555...
.........
"""

VEST = """
.........
555...555
501555125
511222235
.5122235.
.5122235.
.5122345.
.5233345.
..55555..
"""

PAW = """
..1..1..
..1..1..
1......1
1..11..1
..1111..
.111111.
.111111.
..1..1..
"""

SPARK = """
1......1
.2....2.
..2..2..
...33...
...33...
..2..2..
.2....2.
1......1
"""

# Worn armour, one drawing per face. M plate, L light, D dark relief.
WORN = {
    "head_top": """
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
LLMMMMLL
LDMMMMDL
LDDMMDDL
""",
    "head_front": """
LDDMMDDL
LMDMMDML
MMMMMMMM
MMMMMMMM
MM....MM
M......M
M......M
D......D
""",
    "head_side": """
MMMMMMLL
MMMMMMDL
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMM.
DDDDDDD.
""",
    "head_back": """
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
DDDDDDDD
""",
    "body_front": """
LM....MM
LMM..MMM
MMMMMMMM
MMDMMDMM
MDMMMMDM
MMMDDMMM
MMDDDDMM
MMDMMDMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
.DDDDDD.
""",
    "body_back": """
LMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
MMMMMMMM
.DDDDDD.
""",
    "body_side": """
MMMM
MMMM
MMMM
MMMM
MMMM
MMMM
MMMM
MMMM
MMMM
MMMM
DDDD
""",
    "arm_top": """
LLLL
LMMM
LMMM
MMMM
""",
    "arm_side": """
LMMM
LMMM
MMMM
MMMM
MMMM
DDDD
""",
    "boot_side": """
MMMM
MMMM
MMMM
MMMM
MMMM
DDDD
""",
    "boot_front": """
MMMM
MMMM
MMMM
MMMM
LDLL
LDLL
""",
    "belt_front": """
LLMMMMMM
MMMMMMMM
MMMDDMMM
MMMDDMMM
MMMDDMMM
""",
    "belt_back": """
MMMMMMMM
MMMMMMMM
MMMDDMMM
MMMDDMMM
MMMDDMMM
""",
    "belt_side": """
MMMM
MMMM
MMMM
MMMM
MMMM
""",
    "leg_front": """
MMMM
MMMM
MMMM
DMMD
MMMM
DMMD
MMMM
MMMM
DDDD
""",
    "leg_side": """
MMMM
MMMM
MMMM
DDMM
MMMM
MMDD
MMMM
MMMM
DDDD
""",
}
