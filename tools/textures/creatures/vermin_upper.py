"""Vermin of Floors 1 to 3: what lives behind the skirting, under the machines and in the thatch."""

from drawing import Skin
from .shape import Shape

DUST = Skin("#a29cb4", "wool")
FLUFF = Skin("#cbc6d6", "wool")
GREY = Skin("#757088", "wool")
MARBLE = Skin("#dcd8d0", "marble")
CHIPPED = Skin("#c4c0ba", "marble")
MOSS = Skin("#6f8450", "wool")
STUB = Skin("#6d6a66", "hide")

PALETTE = {"k": "#17141a", "w": "#f7f3ea", "p": "#e79aa6", "r": "#c43a34", "h": "#d8c9a0", "c": "#cfcabf", "g": "#6f8450", "o": "#d9822b"}

dust_bunny = Shape("dust_bunny", PALETTE)
body = dust_bunny.part("body", at=(0, 1, 0))
body.box((-4, 0, -3), (8, 6, 8), DUST, art={"left": ["", "..h.....", "...h....", "......c."], "right": ["", ".c......", "....hh.."],
                                          "top": ["", "...h....", "....h...", "", ".c......", "......c."]})
body.box((-3.5, 0.5, -2.5), (7, 5, 7), FLUFF, inflate=0.9)
tail = body.part("tail", at=(0, 3, 5))
tail.box((-1.5, -1.5, 0), (3, 3, 3), FLUFF)
head = body.part("head", at=(0, 5, -3))
head.box((-3, -2, -4), (6, 5, 5), DUST, art={"front": ["......", "kw..wk", "kk..kk", "..pp..", "..ww.."]})
for side, sign in (("right", -1), ("left", 1)):
    ear = head.part(side + "_ear", at=(sign * 1.7, 3, -1), turn=(-14, 0, sign * 12))
    ear.box((-1, 0, -0.5), (2, 5, 1), FLUFF, art={"front": ["", "pp", "pp", "pp"]})
    for place, z in (("front", -2), ("hind", 4)):
        leg = dust_bunny.part(f"{side}_{place}_leg", at=(sign * 2.6, 2, z))
        leg.box((-1, -2, -2), (2, 2, 3), GREY)

stray_cobble = Shape("stray_cobble", PALETTE)
body = stray_cobble.part("body", at=(0, 3, 0))
body.box((-5, 0, -5), (10, 5, 10), CHIPPED, art={"front": ["", "..kk..kk..", "..kr..rk..", "", "..k.kk.k.."]})
body.box((-4, 5, -4), (8, 1, 8), MARBLE, art={"top": ["gg......", "ggg.....", ".g......"]})
body.box((-5.5, 3, 1), (4, 2, 4), MOSS)
for side, sign in (("right", -1), ("left", 1)):
    for place, z, yaw in (("front", -3, -24), ("mid", 0, 0), ("hind", 3, 24)):
        leg = stray_cobble.part(f"{side}_{place}_leg", at=(sign * 4, 3, z), turn=(0, sign * -yaw, 0))
        leg.box((0 if sign > 0 else -4, -1, -1), (4, 2, 2), STUB)
        leg.box((3 if sign > 0 else -4, -3, -0.5), (1, 3, 1), STUB)

RUST = Skin("#a55b32", "metal")
STEEL = Skin("#8d949b", "metal")
DARK_STEEL = Skin("#5b6168", "metal")
BRASS = Skin("#c79a45", "metal")

swarf_mite = Shape("swarf_mite", PALETTE)
body = swarf_mite.part("body", at=(0, 3, 0))
body.box((-3, 0, -3), (6, 4, 8), STEEL, art={"top": ["r....r", ".r..r.", "..rr..", ".r..r."]})
for number, (x, z, lean) in enumerate(((-2, -1, -24), (1, 1, 20), (-1, 3, -8))):
    curl = body.part(f"curl_{number}", at=(x, 4, z), turn=(lean, 0, lean))
    curl.box((0, 0, 0), (1, 4, 1), BRASS)
    curl.box((0, 4, 0), (3, 1, 1), BRASS)
    curl.box((2, 2, 0), (1, 2, 1), BRASS)
head = body.part("head", at=(0, 2, -3))
head.box((-2.5, -2, -3), (5, 4, 3), RUST, art={"front": [".....", "o.k.o", ".....", "wk.kw"]})
for side, sign in (("right", -1), ("left", 1)):
    jaw = head.part(side + "_nipper", at=(sign * 1.5, -1, -3), turn=(0, sign * 14, 0))
    jaw.box((-0.5, -0.5, -2), (1, 1, 2), STEEL)
    for place, z, yaw in (("front", -2, -26), ("mid", 1, 0), ("hind", 4, 26)):
        leg = swarf_mite.part(f"{side}_{place}_leg", at=(sign * 3, 3, z), turn=(0, sign * -yaw, 0))
        leg.box((0 if sign > 0 else -3, 0, -0.5), (3, 1, 1), DARK_STEEL)
        leg.box((2 if sign > 0 else -3, -3, -0.5), (1, 3, 1), DARK_STEEL)

loose_washer = Shape("loose_washer", PALETTE)
wheel = loose_washer.part("wheel", at=(0, 6, 0))
for corner, size in (((-1, 3, -4), (2, 3, 8)), ((-1, -6, -4), (2, 3, 8)), ((-1, -4, 3), (2, 8, 3)), ((-1, -4, -6), (2, 8, 3))):
    wheel.box(corner, size, BRASS)
for corner in ((-1, 3, -5), (-1, 3, 4), (-1, -5, -5), (-1, -5, 4)):
    wheel.box(corner, (2, 2, 1), RUST)
face = loose_washer.part("body", at=(0, 6, 0))
face.box((-1.5, -2, -2), (3, 4, 4), DARK_STEEL, art={"left": ["....", "wk.k", "....", ".kk."], "right": ["....", "k.kw", "....", ".kk."],
                                                 "front": ["...", "k.k", "...", "kkk"]})

STRAW = Skin("#b99a4e", "wool")
STRAW_DARK = Skin("#8a6f36", "wool")
FUR = Skin("#5f4a38", "wool")
SKIN = Skin("#c79a86", "hide")
TURNIP = Skin("#e9dfcf", "plain")
TURNIP_TOP = Skin("#8d3f78", "plain")
LEAF = Skin("#5d8a3a", "plain")

thatch_rat = Shape("thatch_rat", PALETTE)
body = thatch_rat.part("body", at=(0, 2, 0))
body.box((-3, 0, -4), (6, 5, 10), FUR)
body.box((-4, 4, -3), (8, 2, 9), STRAW, art={"top": ["..k...k.", "", ".k...k..", "", "...k...k"]})
body.box((-4.5, 1, -2), (1, 4, 7), STRAW_DARK)
body.box((3.5, 1, -2), (1, 4, 7), STRAW_DARK)
tail = body.part("tail", at=(0, 2, 6), turn=(-12, 0, 0))
tail.box((-0.5, -0.5, 0), (1, 1, 8), SKIN)
head = body.part("head", at=(0, 3, -4))
head.box((-2.5, -2, -4), (5, 4, 4), FUR, art={"front": [".....", "r...r", ".....", ".www."]})
head.box((-1, -2, -6), (2, 2, 2), SKIN, art={"front": ["pp", "ww"]})
for side, sign in (("right", -1), ("left", 1)):
    ear = head.part(side + "_ear", at=(sign * 2, 2, -1), turn=(0, 0, sign * -16))
    ear.box((-1, 0, -0.5), (2, 2, 1), SKIN)
    for place, z in (("front", -2), ("hind", 4)):
        leg = thatch_rat.part(f"{side}_{place}_leg", at=(sign * 2.2, 2, z))
        leg.box((-0.5, -2, -1), (1, 2, 2), SKIN)

feral_turnip = Shape("feral_turnip", PALETTE)
body = feral_turnip.part("body", at=(0, 3, 0))
body.box((-4, 1, -4), (8, 6, 8), TURNIP, art={"front": ["", ".kk..kk.", ".rk..kr.", "", ".kwkwkk.", "..wkwk.."]})
body.box((-4.5, 6, -4.5), (9, 2, 9), TURNIP_TOP)
body.box((-2.5, 0, -2.5), (5, 1, 5), TURNIP)
for number, (yaw, lean) in enumerate(((0, 26), (120, 30), (240, 18))):
    leaf = body.part(f"leaf_{number}", at=(0, 8, 0), turn=(lean, yaw, 0))
    leaf.box((-1.5, 0, -0.5), (3, 6, 1), LEAF)
for side, sign in (("right", -1), ("left", 1)):
    arm = body.part(side + "_arm", at=(sign * 4, 4, 0), turn=(-20, 0, 0))
    arm.box((0 if sign > 0 else -1, -4, -0.5), (1, 4, 1), TURNIP)
    leg = feral_turnip.part(side + "_leg", at=(sign * 1.8, 3, 0))
    leg.box((-1, -3, -1), (2, 3, 2), TURNIP)
