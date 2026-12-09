#!/usr/bin/env python3
"""
ChessCraft Procedural Pixel-Art Asset Pipeline
Generates all original Minecraft-inspired 2D top-down sprites, weapons, items,
board tiles, particles, UI banners, icons, bitmap font sheet, and packed texture atlas.
All artwork is 100% original pixel art designed specifically for ChessCraft.
"""

import json
import math
import os
import random
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(ROOT, "app", "src", "main", "assets")
TEXTURES_DIR = os.path.join(ASSETS_DIR, "textures")
SPRITES_DIR = os.path.join(TEXTURES_DIR, "sprites")
RES_DIR = os.path.join(ROOT, "app", "src", "main", "res")


def rgba(hex_str, alpha=255):
    h = hex_str.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), alpha)


def shade(col, factor):
    return (
        max(0, min(255, int(col[0] * factor))),
        max(0, min(255, int(col[1] * factor))),
        max(0, min(255, int(col[2] * factor))),
        col[3],
    )


def new_img(w=32, h=32):
    return Image.new("RGBA", (w, h), (0, 0, 0, 0))


def put_rect(img, x0, y0, x1, y1, col):
    px = img.load()
    w, h = img.size
    for y in range(max(0, y0), min(h, y1 + 1)):
        for x in range(max(0, x0), min(w, x1 + 1)):
            px[x, y] = col


def put_px(img, x, y, col):
    w, h = img.size
    if 0 <= x < w and 0 <= y < h:
        img.putpixel((x, y), col)


def add_outline(img, outline_col=(18, 16, 24, 255)):
    """Adds a crisp 1px pixel-art dark outline around opaque pixels."""
    w, h = img.size
    src = img.load()
    out = img.copy()
    dst = out.load()
    for y in range(h):
        for x in range(w):
            if src[x, y][3] == 0:
                for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < w and 0 <= ny < h and src[nx, ny][3] > 200:
                        dst[x, y] = outline_col
                        break
    return out


def bevel_rect(img, x0, y0, x1, y1, base, hi_factor=1.22, lo_factor=0.75):
    """Draws a blocky Minecraft-style beveled rectangle with top-left highlight and bottom-right shadow."""
    put_rect(img, x0, y0, x1, y1, base)
    hi = shade(base, hi_factor)
    lo = shade(base, lo_factor)
    put_rect(img, x0, y0, x1, y0, hi)
    put_rect(img, x0, y0, x0, y1, hi)
    put_rect(img, x0, y1, x1, y1, lo)
    put_rect(img, x1, y0, x1, y1, lo)


def add_noise_texture(img, seed, strength=0.08):
    rng = random.Random(seed)
    px = img.load()
    w, h = img.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a > 0:
                f = 1.0 + rng.uniform(-strength, strength)
                px[x, y] = (
                    max(0, min(255, int(r * f))),
                    max(0, min(255, int(g * f))),
                    max(0, min(255, int(b * f))),
                    a,
                )


# ==============================================================================
# 1. CHESSBOARD & ENVIRONMENT TILES (32x32 top-down voxel block faces)
# ==============================================================================
def make_board_tiles():
    tiles = {}

    # Light square: Carved Birch / Quartz Sandstone top-down craft block
    light = new_img(32, 32)
    rng = random.Random(101)
    base_l = rgba("#E5D5B5")
    for y in range(32):
        for x in range(32):
            f = 1.0 + rng.choice([-0.04, -0.02, 0.0, 0.02, 0.04])
            # subtle wood/stone plank grain
            if (y // 8 + x // 16) % 2 == 0:
                f += 0.02
            col = shade(base_l, f)
            put_px(light, x, y, col)
    # Subtle craft block border bevel
    for i in range(32):
        put_px(light, i, 0, shade(base_l, 1.09))
        put_px(light, 0, i, shade(base_l, 1.07))
        put_px(light, i, 31, shade(base_l, 0.88))
        put_px(light, 31, i, shade(base_l, 0.90))
    # Subtle carved corner rivets
    for cx, cy in [(2, 2), (29, 2), (2, 29), (29, 29)]:
        put_px(light, cx, cy, shade(base_l, 0.82))
    tiles["board_light"] = light

    # Dark square: Dark Oak / Deepslate Mossy Carved Tile
    dark = new_img(32, 32)
    rng = random.Random(202)
    base_d = rgba("#5C7447")  # Rich Minecraft grass/emerald-oak dark square for great contrast with both W & B pieces!
    for y in range(32):
        for x in range(32):
            f = 1.0 + rng.choice([-0.05, -0.025, 0.0, 0.025, 0.05])
            if (x // 8 + y // 8) % 2 == 0:
                f -= 0.02
            put_px(dark, x, y, shade(base_d, f))
    for i in range(32):
        put_px(dark, i, 0, shade(base_d, 1.12))
        put_px(dark, 0, i, shade(base_d, 1.09))
        put_px(dark, i, 31, shade(base_d, 0.84))
        put_px(dark, 31, i, shade(base_d, 0.86))
    for cx, cy in [(2, 2), (29, 2), (2, 29), (29, 29)]:
        put_px(dark, cx, cy, shade(base_d, 0.76))
    tiles["board_dark"] = dark

    # Board frame block: Polished Deepslate + Gold trim
    frame = new_img(32, 32)
    rng = random.Random(303)
    base_f = rgba("#333640")
    for y in range(32):
        for x in range(32):
            f = 1.0 + rng.choice([-0.06, -0.03, 0.0, 0.03, 0.06])
            put_px(frame, x, y, shade(base_f, f))
    bevel_rect(frame, 0, 0, 31, 31, base_f, 1.25, 0.72)
    add_noise_texture(frame, 304, 0.05)
    tiles["board_frame"] = frame

    # Menu background tile: Cobblestone / Deepslate brick pattern
    bg = new_img(32, 32)
    base_bg = rgba("#232730")
    put_rect(bg, 0, 0, 31, 31, base_bg)
    bevel_rect(bg, 0, 0, 15, 15, rgba("#2A2F3A"), 1.15, 0.80)
    bevel_rect(bg, 16, 0, 31, 15, rgba("#262B35"), 1.15, 0.80)
    bevel_rect(bg, 8, 16, 23, 31, rgba("#292E39"), 1.15, 0.80)
    bevel_rect(bg, 0, 16, 7, 31, rgba("#252A34"), 1.15, 0.80)
    bevel_rect(bg, 24, 16, 31, 31, rgba("#252A34"), 1.15, 0.80)
    add_noise_texture(bg, 404, 0.04)
    tiles["bg_brick"] = bg

    # Selection highlight, legal move dot, capture target brackets, check glow
    sel = new_img(32, 32)
    gold = rgba("#FFE047", 230)
    put_rect(sel, 0, 0, 31, 2, gold)
    put_rect(sel, 0, 29, 31, 31, gold)
    put_rect(sel, 0, 0, 2, 31, gold)
    put_rect(sel, 29, 0, 31, 31, gold)
    put_rect(sel, 3, 3, 28, 28, rgba("#FFE047", 55))
    tiles["hl_selected"] = sel

    move_dot = new_img(32, 32)
    bevel_rect(move_dot, 12, 12, 19, 19, rgba("#3BF07A", 215), 1.2, 0.78)
    put_rect(move_dot, 11, 12, 11, 19, rgba("#12381F", 180))
    put_rect(move_dot, 20, 12, 20, 19, rgba("#12381F", 180))
    put_rect(move_dot, 12, 11, 19, 11, rgba("#12381F", 180))
    put_rect(move_dot, 12, 20, 19, 20, rgba("#12381F", 180))
    tiles["hl_legal_move"] = move_dot

    cap_ring = new_img(32, 32)
    red_c = rgba("#FF4242", 235)
    # Pixel corner targeting brackets
    for x0, y0 in [(1, 1), (23, 1), (1, 23), (23, 23)]:
        put_rect(cap_ring, x0, y0, x0 + 7, y0 + 2, red_c)
        put_rect(cap_ring, x0, y0, x0 + 2, y0 + 7, red_c)
    put_rect(cap_ring, 23, 28, 30, 30, red_c)
    put_rect(cap_ring, 28, 23, 30, 30, red_c)
    put_rect(cap_ring, 28, 1, 30, 8, red_c)
    put_rect(cap_ring, 1, 28, 8, 30, red_c)
    put_rect(cap_ring, 3, 3, 28, 28, rgba("#FF3B3B", 48))
    tiles["hl_legal_capture"] = cap_ring

    last_mv = new_img(32, 32)
    put_rect(last_mv, 0, 0, 31, 31, rgba("#5CE1E6", 78))
    put_rect(last_mv, 0, 0, 31, 1, rgba("#5CE1E6", 150))
    put_rect(last_mv, 0, 30, 31, 31, rgba("#5CE1E6", 150))
    tiles["hl_last_move"] = last_mv

    chk = new_img(32, 32)
    for y in range(32):
        for x in range(32):
            dist = math.hypot(x - 15.5, y - 15.5) / 16.0
            a = int(max(0.0, min(1.0, 1.15 - dist * 0.85)) * 185)
            put_px(chk, x, y, (255, 36, 36, a))
    put_rect(chk, 0, 0, 31, 2, rgba("#FF1E1E", 240))
    put_rect(chk, 0, 29, 31, 31, rgba("#FF1E1E", 240))
    put_rect(chk, 0, 0, 2, 31, rgba("#FF1E1E", 240))
    put_rect(chk, 29, 0, 31, 31, rgba("#FF1E1E", 240))
    tiles["hl_check"] = chk

    # Soft pixelated oval shadow for jumping / flying pieces
    shadow = new_img(32, 32)
    for y in range(32):
        for x in range(32):
            dx = (x - 15.5) / 10.5
            dy = (y - 15.5) / 7.5
            d = dx * dx + dy * dy
            if d <= 1.0:
                a = int((1.0 - d * 0.65) * 145)
                put_px(shadow, x, y, (8, 10, 14, a))
    tiles["piece_shadow"] = shadow

    # White solid pixel for UI bars / procedural tint quads
    white_px = new_img(8, 8)
    put_rect(white_px, 0, 0, 7, 7, (255, 255, 255, 255))
    tiles["white_pixel"] = white_px

    return tiles


# ==============================================================================
# 2. ALL 12 CHESS PIECE SPRITES (Pure 2D Top-Down Minecraft Character/Statue Style)
# Distinct custom geometry, shading, emblem, and trim for White AND Black!
# ==============================================================================
WHITE_PAL = {
    "base": rgba("#DCE6EE"),       # Polished Iron / Quartz armor
    "dark": rgba("#9FB0C2"),       # Steel shadow
    "core": rgba("#F7FAFC"),       # Bright crown/helm top
    "accent": rgba("#2CE8F5"),     # Diamond cyan trim
    "accent2": rgba("#FFD84D"),    # Gold royal trim
    "skin": rgba("#F2C69D"),       # Villager/Hero warm tone
    "eye": rgba("#1B6CA8"),
    "outline": (20, 24, 34, 255),
}

BLACK_PAL = {
    "base": rgba("#3C3546"),       # Netherite / Polished Blackstone armor
    "dark": rgba("#241F2C"),       # Deep obsidian shadow
    "core": rgba("#574E66"),       # Netherite highlight plate
    "accent": rgba("#D946EF"),     # Ender/Crying Obsidian magenta-purple trim
    "accent2": rgba("#FF6B35"),    # Magma / Crimson gold trim
    "skin": rgba("#6E657A"),       # Nether warrior ash tone
    "eye": rgba("#FF3B5C"),        # Glowing crimson eyes
    "outline": (10, 8, 14, 255),
}


def make_pawn(is_white):
    p = WHITE_PAL if is_white else BLACK_PAL
    img = new_img(32, 32)
    # Top-down shoulders / tunic armor
    bevel_rect(img, 8, 10, 23, 22, p["dark"], 1.18, 0.78)
    # Shoulder pads
    bevel_rect(img, 6, 12, 10, 20, p["base"], 1.2, 0.78)
    bevel_rect(img, 21, 12, 25, 20, p["base"], 1.2, 0.78)
    # Square Minecraft head (top-down helmet)
    bevel_rect(img, 10, 9, 21, 20, p["base"], 1.22, 0.76)
    bevel_rect(img, 12, 11, 19, 18, p["core"], 1.12, 0.88)
    if is_white:
        # Iron soldier nose-guard + diamond stud
        put_rect(img, 15, 9, 16, 13, p["accent"])
        put_rect(img, 12, 19, 13, 20, p["eye"])
        put_rect(img, 18, 19, 19, 20, p["eye"])
    else:
        # Netherite horned vanguard visor + crimson eyes
        put_rect(img, 9, 8, 11, 10, p["accent2"])
        put_rect(img, 20, 8, 22, 10, p["accent2"])
        put_rect(img, 14, 13, 17, 16, p["accent"])
        put_rect(img, 12, 19, 13, 20, p["eye"])
        put_rect(img, 18, 19, 19, 20, p["eye"])
    add_noise_texture(img, 11 if is_white else 12, 0.04)
    return add_outline(img, p["outline"])


def make_knight(is_white):
    p = WHITE_PAL if is_white else BLACK_PAL
    img = new_img(32, 32)
    # Top-down armored steed + rider shoulders
    bevel_rect(img, 6, 11, 25, 24, p["dark"], 1.18, 0.76)
    # Left & right pauldrons
    bevel_rect(img, 5, 13, 9, 22, p["base"], 1.22, 0.76)
    bevel_rect(img, 22, 13, 26, 22, p["base"], 1.22, 0.76)
    # Blocky horse head extending forward/up in top-down view
    bevel_rect(img, 11, 5, 20, 17, p["base"], 1.24, 0.76)
    bevel_rect(img, 12, 4, 19, 9, p["core"], 1.15, 0.85)
    # Horse ears
    put_rect(img, 10, 6, 12, 8, p["dark"])
    put_rect(img, 19, 6, 21, 8, p["dark"])
    # Mane crest running down center
    if is_white:
        # Diamond barding crest & golden bridle
        put_rect(img, 15, 5, 16, 22, p["accent"])
        put_rect(img, 11, 9, 20, 10, p["accent2"])
        put_rect(img, 12, 7, 13, 8, p["eye"])
        put_rect(img, 18, 7, 19, 8, p["eye"])
    else:
        # Netherite skeletal/crimson warhorse crest & magma bridle
        put_rect(img, 15, 5, 16, 22, p["accent2"])
        put_rect(img, 11, 9, 20, 10, p["accent"])
        put_rect(img, 12, 7, 13, 8, p["eye"])
        put_rect(img, 18, 7, 19, 8, p["eye"])
    add_noise_texture(img, 21 if is_white else 22, 0.04)
    return add_outline(img, p["outline"])


def make_bishop(is_white):
    p = WHITE_PAL if is_white else BLACK_PAL
    img = new_img(32, 32)
    # Top-down enchanter/cleric robe shoulders
    bevel_rect(img, 6, 9, 25, 24, p["dark"], 1.18, 0.75)
    # Gold/Crimson stole/trim across shoulders
    put_rect(img, 8, 10, 10, 23, p["accent2"])
    put_rect(img, 21, 10, 23, 23, p["accent2"])
    # Pointed hood / mitre viewed from top-down
    bevel_rect(img, 10, 8, 21, 21, p["base"], 1.24, 0.76)
    bevel_rect(img, 12, 10, 19, 19, p["core"], 1.15, 0.85)
    # Mitre cross / arcane rune on crown
    if is_white:
        put_rect(img, 15, 10, 16, 18, p["accent"])
        put_rect(img, 12, 13, 19, 14, p["accent"])
        put_px(img, 15, 13, p["accent2"])
        put_px(img, 16, 14, p["accent2"])
    else:
        # Evoker / Ender Archmage diamond rune
        put_rect(img, 14, 11, 17, 17, p["accent"])
        put_rect(img, 13, 13, 18, 15, p["accent"])
        put_rect(img, 15, 13, 16, 15, p["accent2"])
        put_rect(img, 12, 20, 13, 21, p["eye"])
        put_rect(img, 18, 20, 19, 21, p["eye"])
    add_noise_texture(img, 31 if is_white else 32, 0.04)
    return add_outline(img, p["outline"])


def make_rook(is_white):
    p = WHITE_PAL if is_white else BLACK_PAL
    img = new_img(32, 32)
    # Top-down fortress tower / Iron-Golem bastion turret!
    bevel_rect(img, 5, 5, 26, 26, p["dark"], 1.18, 0.74)
    bevel_rect(img, 8, 8, 23, 23, p["base"], 1.16, 0.80)
    # 4 corner battlements (crenellations) + 4 mid-wall merlons
    merlons = [
        (4, 4, 9, 9),
        (22, 4, 27, 9),
        (4, 22, 9, 27),
        (22, 22, 27, 27),
        (13, 4, 18, 8),
        (13, 23, 18, 27),
        (4, 13, 8, 18),
        (23, 13, 27, 18),
    ]
    for x0, y0, x1, y1 in merlons:
        bevel_rect(img, x0, y0, x1, y1, p["core"], 1.18, 0.78)
    # Center glowing core emblem
    if is_white:
        bevel_rect(img, 12, 12, 19, 19, p["accent"], 1.2, 0.78)
        put_rect(img, 14, 14, 17, 17, rgba("#FFFFFF"))
    else:
        bevel_rect(img, 12, 12, 19, 19, p["accent"], 1.2, 0.78)
        put_rect(img, 14, 14, 17, 17, p["accent2"])
    add_noise_texture(img, 41 if is_white else 42, 0.05)
    return add_outline(img, p["outline"])


def make_queen(is_white):
    p = WHITE_PAL if is_white else BLACK_PAL
    img = new_img(32, 32)
    # Royal cape & armored shoulders (top-down)
    cape = rgba("#1E5AA8") if is_white else rgba("#581C87")
    bevel_rect(img, 5, 8, 26, 25, cape, 1.22, 0.72)
    # Ornate shoulder plates
    bevel_rect(img, 5, 11, 10, 21, p["base"], 1.22, 0.76)
    bevel_rect(img, 21, 11, 26, 21, p["base"], 1.22, 0.76)
    # Head
    bevel_rect(img, 9, 8, 22, 21, p["base"], 1.22, 0.78)
    # Multi-pronged diadem/tiara viewed from top-down (8-point star crown)
    crown_col = p["accent2"]
    bevel_rect(img, 9, 7, 22, 19, crown_col, 1.22, 0.78)
    bevel_rect(img, 11, 9, 20, 17, p["core"], 1.12, 0.86)
    # Gems on crown points
    gems = [(10, 8), (15, 7), (21, 8), (10, 18), (21, 18)]
    for gx, gy in gems:
        put_rect(img, gx, gy, gx + 1, gy + 1, p["accent"])
    # Center royal jewel
    bevel_rect(img, 14, 11, 17, 15, p["accent"], 1.25, 0.75)
    put_rect(img, 12, 20, 13, 21, p["eye"])
    put_rect(img, 18, 20, 19, 21, p["eye"])
    add_noise_texture(img, 51 if is_white else 52, 0.04)
    return add_outline(img, p["outline"])


def make_king(is_white):
    p = WHITE_PAL if is_white else BLACK_PAL
    img = new_img(32, 32)
    # Broad heavy royal mantle & shoulders (top-down)
    mantle = rgba("#B91C1C") if is_white else rgba("#7C2D12")
    bevel_rect(img, 4, 7, 27, 26, mantle, 1.22, 0.72)
    # Ermine / gold trim border
    trim = rgba("#F8FAFC") if is_white else p["accent2"]
    put_rect(img, 4, 24, 27, 26, trim)
    # Heavy pauldrons
    bevel_rect(img, 4, 10, 9, 22, p["base"], 1.24, 0.75)
    bevel_rect(img, 22, 10, 27, 22, p["base"], 1.24, 0.75)
    # Grand square royal crown (top-down)
    bevel_rect(img, 8, 7, 23, 22, p["accent2"], 1.25, 0.75)
    bevel_rect(img, 10, 9, 21, 20, p["core"], 1.12, 0.85)
    # Bold Sovereign Cross right on top of the King's crown (unmistakable in top-down!)
    put_rect(img, 14, 9, 17, 20, p["accent2"])
    put_rect(img, 10, 13, 21, 16, p["accent2"])
    # Center diamond/ender gem inside cross
    put_rect(img, 14, 13, 17, 16, p["accent"])
    put_rect(img, 15, 14, 16, 15, rgba("#FFFFFF"))
    add_noise_texture(img, 61 if is_white else 62, 0.04)
    return add_outline(img, p["outline"])


# ==============================================================================
# 3. WEAPONS, ITEMS & ABILITY OVERLAYS (Minecraft-Inspired Original Pixel Art)
# ==============================================================================
def make_weapons_and_items():
    items = {}

    # 1. Netherite Spear (pointing UP along -Y/+Y; rotated dynamically to travel angle)
    spear = new_img(32, 32)
    # Wooden/crimson shaft
    put_rect(spear, 15, 11, 16, 29, rgba("#6D4C3D"))
    put_rect(spear, 15, 11, 15, 29, rgba("#8B624F"))
    put_rect(spear, 14, 27, 17, 29, rgba("#473C4F"))  # pommel
    # Crossguard with cyan diamond wrap
    put_rect(spear, 12, 11, 19, 13, rgba("#3D3546"))
    put_rect(spear, 14, 11, 17, 12, rgba("#3DF5FF"))
    # Broad Netherite spearhead
    put_rect(spear, 13, 6, 18, 11, rgba("#4B4254"))
    put_rect(spear, 14, 3, 17, 6, rgba("#635870"))
    put_rect(spear, 15, 1, 16, 3, rgba("#A5F3FC"))  # energized tip
    put_rect(spear, 15, 4, 16, 10, rgba("#38BDF8"))  # cyan rune core
    items["weapon_netherite_spear"] = add_outline(spear)

    # 2. Netherite Sword (diagonal pixel-art blade, classic 16-32px craft silhouette)
    sword = new_img(32, 32)
    # Pommel at bottom-left, tip at top-right
    put_rect(sword, 4, 25, 7, 28, rgba("#3A3242"))
    put_rect(sword, 5, 26, 6, 27, rgba("#D946EF"))
    # Grip
    for i in range(5):
        put_rect(sword, 7 + i, 23 - i, 9 + i, 25 - i, rgba("#78492A"))
    # Guard
    put_rect(sword, 9, 17, 13, 21, rgba("#4C4357"))
    put_rect(sword, 7, 15, 10, 18, rgba("#635770"))
    put_rect(sword, 12, 20, 15, 23, rgba("#635770"))
    put_rect(sword, 10, 18, 12, 20, rgba("#FACC15"))
    # Netherite Blade
    for i in range(13):
        bx = 12 + i
        by = 17 - i
        put_rect(sword, bx, by, bx + 3, by + 3, rgba("#453D4F"))
        put_px(sword, bx, by, rgba("#8B7E9B"))  # upper edge gleam
        put_px(sword, bx + 2, by + 2, rgba("#2B2533"))  # lower bevel
    put_rect(sword, 25, 4, 27, 6, rgba("#9D8FB0"))
    items["weapon_netherite_sword"] = add_outline(sword)

    # 3. Heavy Mace (Heavy Core + Breeze Rod handle, Minecraft 1.21 inspired original art)
    mace = new_img(32, 32)
    # Breeze rod handle (cyan/slate)
    put_rect(mace, 14, 15, 17, 29, rgba("#64748B"))
    put_rect(mace, 15, 15, 15, 29, rgba("#94A3B8"))
    for ry in (18, 22, 26):
        put_rect(mace, 14, ry, 17, ry, rgba("#38BDF8"))
    put_rect(mace, 13, 28, 18, 30, rgba("#334155"))
    # Massive cubic Heavy Core head with studs
    bevel_rect(mace, 8, 3, 23, 15, rgba("#475569"), 1.3, 0.68)
    bevel_rect(mace, 10, 5, 21, 13, rgba("#64748B"), 1.2, 0.75)
    # Corner iron spikes/studs
    for sx, sy in [(6, 4), (23, 4), (6, 12), (23, 12), (14, 1)]:
        bevel_rect(mace, sx, sy, sx + 2, sy + 2, rgba("#CBD5E1"), 1.2, 0.7)
    # Glowing wind-charged core slot
    put_rect(mace, 14, 7, 17, 11, rgba("#7DD3FC"))
    put_rect(mace, 15, 8, 16, 10, rgba("#FFFFFF"))
    items["weapon_mace"] = add_outline(mace)

    # 4. Tensioned Bow (pointing UP, string pulled back with nocked arrow)
    bow = new_img(32, 32)
    # Curved wooden limbs
    limb_pts = [
        (6, 18), (7, 15), (9, 12), (12, 9), (15, 8), (16, 8),
        (19, 9), (22, 12), (24, 15), (25, 18),
    ]
    for lx, ly in limb_pts:
        put_rect(bow, lx, ly, lx + 1, ly + 2, rgba("#8B5A2B"))
        put_px(bow, lx, ly, rgba("#B87A3D"))
    # Grip wrap
    put_rect(bow, 14, 7, 17, 10, rgba("#475569"))
    # Pulled bowstring (V-shape pulled down to y=25)
    draw = ImageDraw.Draw(bow)
    draw.line([(6, 19), (15, 26)], fill=rgba("#E2E8F0"), width=1)
    draw.line([(25, 19), (16, 26)], fill=rgba("#E2E8F0"), width=1)
    # Nocked arrow in bow
    put_rect(bow, 15, 4, 16, 25, rgba("#C68E53"))
    put_rect(bow, 14, 2, 17, 5, rgba("#E2E8F0"))
    put_rect(bow, 13, 23, 18, 26, rgba("#F8FAFC"))
    items["weapon_bow_drawn"] = add_outline(bow)

    # 5. Projectile Arrow (White & Black tinted feather variants or neutral bright)
    for suffix, fletch in [("white", "#38BDF8"), ("black", "#E879F9")]:
        arr = new_img(32, 32)
        # Shaft pointing UP
        put_rect(arr, 15, 7, 16, 26, rgba("#B87E44"))
        put_px(arr, 15, 7, rgba("#D69E63"))
        # Flint/Iron broadhead
        put_rect(arr, 13, 6, 18, 8, rgba("#CBD5E1"))
        put_rect(arr, 14, 4, 17, 6, rgba("#F1F5F9"))
        put_rect(arr, 15, 2, 16, 4, rgba("#FFFFFF"))
        # Pixel feather fletching
        put_rect(arr, 12, 23, 14, 28, rgba(fletch))
        put_rect(arr, 17, 23, 19, 28, rgba(fletch))
        put_rect(arr, 13, 25, 18, 29, rgba("#F8FAFC"))
        items[f"projectile_arrow_{suffix}"] = add_outline(arr)

    # 6. Ender Pearl
    pearl = new_img(32, 32)
    for y in range(7, 25):
        for x in range(7, 25):
            d = math.hypot(x - 15.5, y - 15.5)
            if d <= 8.2:
                if d > 6.6:
                    col = rgba("#0F3D3E")
                elif d > 4.2:
                    col = rgba("#0D9488")
                else:
                    col = rgba("#2DD4BF")
                put_px(pearl, x, y, col)
    # Specular pixel highlights + mystic purple core glint
    put_rect(pearl, 11, 10, 13, 12, rgba("#CCFBF1"))
    put_rect(pearl, 15, 15, 17, 17, rgba("#C084FC"))
    items["item_ender_pearl"] = add_outline(pearl)

    # 7. Wind Charge (Swirling white/cyan air orb)
    wind = new_img(32, 32)
    for y in range(4, 28):
        for x in range(4, 28):
            dx, dy = x - 15.5, y - 15.5
            d = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            swirl = math.sin(ang * 3.0 + d * 0.65)
            if d <= 10.5 and swirl > -0.35:
                col = rgba("#FFFFFF") if swirl > 0.35 else rgba("#BAE6FD")
                put_px(wind, x, y, col)
    put_rect(wind, 13, 13, 18, 18, rgba("#F0F9FF"))
    items["item_wind_charge"] = add_outline(wind, (56, 189, 248, 220))

    # 8. Elytra Wings (Spread top-down behind Queen)
    for suffix, wing_base, wing_hi, wing_trim in [
        ("white", "#64748B", "#CBD5E1", "#38BDF8"),
        ("black", "#3B274C", "#6B4687", "#F43F5E"),
    ]:
        elytra = new_img(32, 32)
        # Left wing & Right wing spread wide
        for side in (-1, 1):
            for wy in range(6, 28):
                span = min(13, 4 + (wy - 6) // 2)
                for wx in range(2, span):
                    px_x = 15 + side * wx if side == -1 else 16 + side * wx
                    col = rgba(wing_hi) if wx > span - 3 else rgba(wing_base)
                    if wy > 23:
                        col = rgba(wing_trim)
                    put_px(elytra, px_x, wy, col)
        # Collar clasp
        put_rect(elytra, 13, 7, 18, 10, rgba("#FACC15"))
        items[f"item_elytra_{suffix}"] = add_outline(elytra)

    # 9. Firework Rocket (Red/White striped craft rocket)
    fw = new_img(32, 32)
    # Paper body
    put_rect(fw, 12, 9, 19, 23, rgba("#F8FAFC"))
    # Diagonal red stripes
    for y in range(10, 23):
        for x in range(12, 20):
            if ((x + y) // 3) % 2 == 0:
                put_px(fw, x, y, rgba("#EF4444"))
    # Red cone nose
    put_rect(fw, 11, 7, 20, 9, rgba("#DC2626"))
    put_rect(fw, 13, 4, 18, 7, rgba("#EF4444"))
    put_rect(fw, 15, 2, 16, 4, rgba("#FCA5A5"))
    # Wooden stick + fuse spark
    put_rect(fw, 17, 23, 18, 30, rgba("#8B5A2B"))
    put_rect(fw, 14, 24, 16, 27, rgba("#FDE047"))
    items["item_firework_rocket"] = add_outline(fw)

    # 10. Pixel-Art Punching Arm (White armored gauntlet & Black Netherite gauntlet)
    for suffix, sleeve, cuff, fist in [
        ("white", "#1D4ED8", "#FACC15", "#E2E8F0"),
        ("black", "#7C2D12", "#D946EF", "#4B4254"),
    ]:
        arm = new_img(32, 32)
        # Pointing UP toward target: chunky voxel arm + big pixelated fist
        bevel_rect(arm, 12, 14, 19, 28, rgba(sleeve), 1.22, 0.74)
        bevel_rect(arm, 11, 11, 20, 14, rgba(cuff), 1.25, 0.75)
        # Big blocky pixel fist with knuckles
        bevel_rect(arm, 9, 3, 22, 11, rgba(fist), 1.25, 0.72)
        for kx in (10, 13, 16, 19):
            put_rect(arm, kx, 3, kx + 1, 5, shade(rgba(fist), 1.3))
        items[f"weapon_punch_arm_{suffix}"] = add_outline(arm)

    # 11. Slash Arc FX (crescent energy wave for Pawn Netherite Sword slash)
    slash = new_img(32, 32)
    for y in range(2, 30):
        for x in range(2, 30):
            dx, dy = x - 14.0, y - 18.0
            d = math.hypot(dx, dy)
            if 8.0 <= d <= 13.5 and dx + (-dy) > 2.0:
                col = rgba("#FFFFFF") if d > 11.2 else rgba("#38BDF8", 220)
                if 8.0 <= d < 9.5:
                    col = rgba("#A855F7", 190)
                put_px(slash, x, y, col)
    items["fx_sword_slash_arc"] = slash

    # 12. Particle Sprites (16x16 crisp pixel particles)
    # Square pixel spark
    p_spark = new_img(16, 16)
    put_rect(p_spark, 3, 3, 12, 12, (255, 255, 255, 255))
    put_rect(p_spark, 5, 5, 10, 10, (255, 255, 255, 255))
    items["particle_pixel"] = p_spark

    # Ender / Magic Rune cross particle
    p_ender = new_img(16, 16)
    put_rect(p_ender, 6, 2, 9, 13, (255, 255, 255, 255))
    put_rect(p_ender, 2, 6, 13, 9, (255, 255, 255, 255))
    put_rect(p_ender, 4, 4, 5, 5, (255, 255, 255, 200))
    put_rect(p_ender, 10, 10, 11, 11, (255, 255, 255, 200))
    items["particle_star"] = p_ender

    # Smoke / Wind puff ring particle
    p_puff = new_img(16, 16)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if 3.2 <= d <= 6.8:
                put_px(p_puff, x, y, (255, 255, 255, 235))
            elif d < 3.2:
                put_px(p_puff, x, y, (255, 255, 255, 120))
    items["particle_puff"] = p_puff

    # Impact flash burst (32x32)
    p_flash = new_img(32, 32)
    for y in range(32):
        for x in range(32):
            dx, dy = abs(x - 15.5), abs(y - 15.5)
            d = math.hypot(dx, dy)
            ray = min(dx, dy) < 2.2 and d < 14.5
            core = d < 7.5
            if core or ray:
                put_px(p_flash, x, y, (255, 255, 255, 245 if core else 200))
    items["fx_impact_flash"] = p_flash

    return items


# ==============================================================================
# 4. PIXEL-ART LOGO, VICTORY/DEFEAT BANNERS & UI ICONS
# ==============================================================================
FONT_5X7 = {
    " ": ["00000"] * 7,
    "A": ["01110", "10001", "10001", "11111", "10001", "10001", "10001"],
    "B": ["11110", "10001", "10001", "11110", "10001", "10001", "11110"],
    "C": ["01111", "10000", "10000", "10000", "10000", "10000", "01111"],
    "D": ["11110", "10001", "10001", "10001", "10001", "10001", "11110"],
    "E": ["11111", "10000", "10000", "11110", "10000", "10000", "11111"],
    "F": ["11111", "10000", "10000", "11110", "10000", "10000", "10000"],
    "G": ["01111", "10000", "10000", "10111", "10001", "10001", "01111"],
    "H": ["10001", "10001", "10001", "11111", "10001", "10001", "10001"],
    "I": ["11111", "00100", "00100", "00100", "00100", "00100", "11111"],
    "J": ["00111", "00010", "00010", "00010", "10010", "10010", "01100"],
    "K": ["10001", "10010", "10100", "11000", "10100", "10010", "10001"],
    "L": ["10000", "10000", "10000", "10000", "10000", "10000", "11111"],
    "M": ["10001", "11011", "10101", "10101", "10001", "10001", "10001"],
    "N": ["10001", "11001", "10101", "10011", "10001", "10001", "10001"],
    "O": ["01110", "10001", "10001", "10001", "10001", "10001", "01110"],
    "P": ["11110", "10001", "10001", "11110", "10000", "10000", "10000"],
    "Q": ["01110", "10001", "10001", "10001", "10101", "10010", "01101"],
    "R": ["11110", "10001", "10001", "11110", "10100", "10010", "10001"],
    "S": ["01111", "10000", "10000", "01110", "00001", "00001", "11110"],
    "T": ["11111", "00100", "00100", "00100", "00100", "00100", "00100"],
    "U": ["10001", "10001", "10001", "10001", "10001", "10001", "01110"],
    "V": ["10001", "10001", "10001", "10001", "10001", "01010", "00100"],
    "W": ["10001", "10001", "10001", "10101", "10101", "11011", "10001"],
    "X": ["10001", "10001", "01010", "00100", "01010", "10001", "10001"],
    "Y": ["10001", "10001", "01010", "00100", "00100", "00100", "00100"],
    "Z": ["11111", "00001", "00010", "00100", "01000", "10000", "11111"],
    "0": ["01110", "10011", "10101", "10101", "11001", "10001", "01110"],
    "1": ["00100", "01100", "00100", "00100", "00100", "00100", "01110"],
    "2": ["01110", "10001", "00001", "00110", "01000", "10000", "11111"],
    "3": ["11110", "00001", "00001", "01110", "00001", "00001", "11110"],
    "4": ["00010", "00110", "01010", "10010", "11111", "00010", "00010"],
    "5": ["11111", "10000", "10000", "11110", "00001", "00001", "11110"],
    "6": ["01110", "10000", "10000", "11110", "10001", "10001", "01110"],
    "7": ["11111", "00001", "00010", "00100", "01000", "01000", "01000"],
    "8": ["01110", "10001", "10001", "01110", "10001", "10001", "01110"],
    "9": ["01110", "10001", "10001", "01111", "00001", "00001", "01110"],
    ":": ["00000", "00100", "00100", "00000", "00100", "00100", "00000"],
    ".": ["00000", "00000", "00000", "00000", "00000", "00110", "00110"],
    ",": ["00000", "00000", "00000", "00000", "00110", "00010", "00100"],
    "-": ["00000", "00000", "00000", "11111", "00000", "00000", "00000"],
    "+": ["00000", "00100", "00100", "11111", "00100", "00100", "00000"],
    "#": ["01010", "11111", "01010", "01010", "11111", "01010", "00000"],
    "!": ["00100", "00100", "00100", "00100", "00100", "00000", "00100"],
    "?": ["01110", "10001", "00010", "00100", "00100", "00000", "00100"],
    "/": ["00001", "00010", "00100", "00100", "01000", "10000", "00000"],
    "(": ["00010", "00100", "01000", "01000", "01000", "00100", "00010"],
    ")": ["01000", "00100", "00010", "00010", "00010", "00100", "01000"],
    "%": ["11001", "11010", "00100", "00100", "01011", "10011", "00000"],
    "=": ["00000", "00000", "11111", "00000", "11111", "00000", "00000"],
    "'": ["00100", "00100", "00000", "00000", "00000", "00000", "00000"],
    "\"": ["01010", "01010", "00000", "00000", "00000", "00000", "00000"],
    ">": ["10000", "01000", "00100", "00010", "00100", "01000", "10000"],
    "<": ["00001", "00010", "00100", "01000", "00100", "00010", "00001"],
    "[": ["01110", "01000", "01000", "01000", "01000", "01000", "01110"],
    "]": ["01110", "00010", "00010", "00010", "00010", "00010", "01110"],
    "_": ["00000", "00000", "00000", "00000", "00000", "00000", "11111"],
    "*": ["00000", "10101", "01110", "11111", "01110", "10101", "00000"],
    "&": ["01100", "10010", "10100", "01000", "10101", "10010", "01101"],
    ";": ["00000", "00100", "00100", "00000", "00100", "00100", "01000"],
}

FONT_LOWER_5X7 = {
    "a": ["00000", "00000", "01110", "00001", "01111", "10001", "01111"],
    "b": ["10000", "10000", "11110", "10001", "10001", "10001", "11110"],
    "c": ["00000", "00000", "01110", "10000", "10000", "10001", "01110"],
    "d": ["00001", "00001", "01111", "10001", "10001", "10001", "01111"],
    "e": ["00000", "00000", "01110", "10001", "11111", "10000", "01110"],
    "f": ["00110", "01001", "01000", "11110", "01000", "01000", "01000"],
    "g": ["00000", "01111", "10001", "10001", "01111", "00001", "01110"],
    "h": ["10000", "10000", "11110", "10001", "10001", "10001", "10001"],
    "i": ["00100", "00000", "01100", "00100", "00100", "00100", "01110"],
    "j": ["00010", "00000", "00110", "00010", "00010", "10010", "01100"],
    "k": ["10000", "10000", "10010", "10100", "11000", "10100", "10010"],
    "l": ["01100", "00100", "00100", "00100", "00100", "00100", "01110"],
    "m": ["00000", "00000", "11010", "10101", "10101", "10001", "10001"],
    "n": ["00000", "00000", "11110", "10001", "10001", "10001", "10001"],
    "o": ["00000", "00000", "01110", "10001", "10001", "10001", "01110"],
    "p": ["00000", "11110", "10001", "10001", "11110", "10000", "10000"],
    "q": ["00000", "01111", "10001", "10001", "01111", "00001", "00001"],
    "r": ["00000", "00000", "10110", "11001", "10000", "10000", "10000"],
    "s": ["00000", "00000", "01111", "10000", "01110", "00001", "11110"],
    "t": ["01000", "01000", "11110", "01000", "01000", "01001", "00110"],
    "u": ["00000", "00000", "10001", "10001", "10001", "10011", "01101"],
    "v": ["00000", "00000", "10001", "10001", "10001", "01010", "00100"],
    "w": ["00000", "00000", "10001", "10001", "10101", "10101", "01010"],
    "x": ["00000", "00000", "10001", "01010", "00100", "01010", "10001"],
    "y": ["00000", "10001", "10001", "10001", "01111", "00001", "01110"],
    "z": ["00000", "00000", "11111", "00010", "00100", "01000", "11111"],
}


def draw_pixel_text(img, text, x0, y0, scale, top_col, bot_col, shadow_col):
    cx = x0
    for ch in text.upper():
        glyph = FONT_5X7.get(ch, FONT_5X7["?"])
        for gy in range(7):
            col = top_col if gy < 3 else bot_col
            for gx in range(5):
                if glyph[gy][gx] == "1":
                    # Drop shadow / 3D block extrusion
                    put_rect(
                        img,
                        cx + gx * scale + scale,
                        y0 + gy * scale + scale,
                        cx + (gx + 1) * scale - 1 + scale,
                        y0 + (gy + 1) * scale - 1 + scale,
                        shadow_col,
                    )
        for gy in range(7):
            col = top_col if gy < 3 else bot_col
            for gx in range(5):
                if glyph[gy][gx] == "1":
                    put_rect(
                        img,
                        cx + gx * scale,
                        y0 + gy * scale,
                        cx + (gx + 1) * scale - 1,
                        y0 + (gy + 1) * scale - 1,
                        col,
                    )
        cx += 6 * scale


def make_ui_and_banners(pieces, weapons):
    ui = {}

    # 1. ChessCraft Logo (256 x 72) — Minecraft-inspired blocky stone/gold/emerald logo!
    logo = new_img(256, 72)
    # Stone plaque backdrop with emerald/gold studs
    bevel_rect(logo, 4, 8, 251, 63, rgba("#2B303C"), 1.25, 0.70)
    bevel_rect(logo, 8, 12, 247, 59, rgba("#383F4E"), 1.18, 0.78)
    for sx, sy in [(11, 15), (241, 15), (11, 53), (241, 53)]:
        bevel_rect(logo, sx, sy, sx + 3, sy + 3, rgba("#34D399"), 1.2, 0.7)
    # CHESS in Diamond/Gold + CRAFT in Emerald/Stone
    draw_pixel_text(
        logo, "CHESS", 18, 19, 4,
        rgba("#FEF08A"), rgba("#F59E0B"), rgba("#1E1B18")
    )
    draw_pixel_text(
        logo, "CRAFT", 138, 19, 4,
        rgba("#6EE7B7"), rgba("#10B981"), rgba("#0F291E")
    )
    # Subtitle bar
    bevel_rect(logo, 56, 52, 199, 66, rgba("#1E293B"), 1.2, 0.75)
    draw_pixel_text(
        logo, "2D COMBAT CHESS", 69, 55, 1,
        rgba("#E2E8F0"), rgba("#94A3B8"), rgba("#0F172A")
    )
    ui["ui_logo"] = add_outline(logo)

    # 2. Victory Banner (192 x 56)
    vic = new_img(192, 56)
    bevel_rect(vic, 4, 6, 187, 49, rgba("#14532D"), 1.28, 0.70)
    bevel_rect(vic, 8, 10, 183, 45, rgba("#166534"), 1.20, 0.78)
    draw_pixel_text(
        vic, "VICTORY!", 28, 17, 3,
        rgba("#FEF08A"), rgba("#F59E0B"), rgba("#052E16")
    )
    ui["banner_victory"] = add_outline(vic)

    # 3. Defeat Banner (192 x 56)
    defeat = new_img(192, 56)
    bevel_rect(defeat, 4, 6, 187, 49, rgba("#7F1D1D"), 1.25, 0.68)
    bevel_rect(defeat, 8, 10, 183, 45, rgba("#991B1B"), 1.18, 0.76)
    draw_pixel_text(
        defeat, "DEFEAT", 42, 17, 3,
        rgba("#FCA5A5"), rgba("#EF4444"), rgba("#450A0A")
    )
    ui["banner_defeat"] = add_outline(defeat)

    # 4. Draw Banner (192 x 56)
    drw = new_img(192, 56)
    bevel_rect(drw, 4, 6, 187, 49, rgba("#1E3A8A"), 1.25, 0.70)
    bevel_rect(drw, 8, 10, 183, 45, rgba("#1D4ED8"), 1.18, 0.78)
    draw_pixel_text(
        drw, "DRAW GAME", 19, 17, 3,
        rgba("#BAE6FD"), rgba("#38BDF8"), rgba("#0F172A")
    )
    ui["banner_draw"] = add_outline(drw)

    # 5. Minecraft-style Stone Button Normal / Accent / Dark Panel (64x24)
    btn_norm = new_img(64, 24)
    bevel_rect(btn_norm, 1, 1, 62, 22, rgba("#64748B"), 1.28, 0.68)
    add_noise_texture(btn_norm, 701, 0.05)
    ui["ui_btn_stone"] = add_outline(btn_norm)

    btn_emerald = new_img(64, 24)
    bevel_rect(btn_emerald, 1, 1, 62, 22, rgba("#16A34A"), 1.28, 0.68)
    add_noise_texture(btn_emerald, 702, 0.05)
    ui["ui_btn_emerald"] = add_outline(btn_emerald)

    btn_gold = new_img(64, 24)
    bevel_rect(btn_gold, 1, 1, 62, 22, rgba("#D97706"), 1.28, 0.68)
    add_noise_texture(btn_gold, 703, 0.05)
    ui["ui_btn_gold"] = add_outline(btn_gold)

    btn_crimson = new_img(64, 24)
    bevel_rect(btn_crimson, 1, 1, 62, 22, rgba("#B91C1C"), 1.28, 0.68)
    add_noise_texture(btn_crimson, 704, 0.05)
    ui["ui_btn_crimson"] = add_outline(btn_crimson)

    # 6. UI Icons (24x24): BOT head, Two-Player swords, Gear settings, Restart, Back arrow, Speaker
    ic_bot = new_img(24, 24)
    bevel_rect(ic_bot, 4, 5, 19, 19, rgba("#94A3B8"), 1.22, 0.74)
    put_rect(ic_bot, 11, 2, 12, 5, rgba("#38BDF8"))
    put_rect(ic_bot, 7, 9, 9, 11, rgba("#22D3EE"))
    put_rect(ic_bot, 14, 9, 16, 11, rgba("#22D3EE"))
    put_rect(ic_bot, 8, 15, 15, 16, rgba("#334155"))
    ui["icon_bot"] = add_outline(ic_bot)

    ic_friend = new_img(24, 24)
    bevel_rect(ic_friend, 2, 6, 11, 17, rgba("#E2E8F0"), 1.2, 0.75)
    bevel_rect(ic_friend, 12, 6, 21, 17, rgba("#4B4254"), 1.2, 0.75)
    put_rect(ic_friend, 5, 10, 8, 12, rgba("#38BDF8"))
    put_rect(ic_friend, 15, 10, 18, 12, rgba("#F43F5E"))
    ui["icon_friends"] = add_outline(ic_friend)

    ic_gear = new_img(24, 24)
    for y in range(24):
        for x in range(24):
            d = math.hypot(x - 11.5, y - 11.5)
            if 4.0 <= d <= 8.2:
                put_px(ic_gear, x, y, rgba("#CBD5E1"))
    for gx, gy in [(10, 2), (10, 19), (2, 10), (19, 10), (4, 4), (17, 17), (17, 4), (4, 17)]:
        put_rect(ic_gear, gx, gy, gx + 3, gy + 3, rgba("#94A3B8"))
    ui["icon_settings"] = add_outline(ic_gear)

    # 7. Crisp Pixel Font Atlas Sheet (16 cols x 6 rows of 8x10 cells covering ASCII 32..127)
    font_img = new_img(128, 64)
    for code in range(32, 128):
        raw_ch = chr(code)
        col_idx = (code - 32) % 16
        row_idx = (code - 32) // 16
        ox = col_idx * 8 + 1
        oy = row_idx * 10 + 1
        if raw_ch in FONT_LOWER_5X7:
            glyph = FONT_LOWER_5X7[raw_ch]
        elif raw_ch in FONT_5X7:
            glyph = FONT_5X7[raw_ch]
        else:
            glyph = FONT_5X7.get(raw_ch.upper(), FONT_5X7[" "])
        for gy in range(7):
            for gx in range(5):
                if glyph[gy][gx] == "1":
                    # Subtle dark outline on font for guaranteed readability over any background
                    for dx, dy in ((1, 0), (0, 1), (1, 1)):
                        if font_img.getpixel((ox + gx + dx, oy + gy + dy))[3] == 0:
                            put_px(font_img, ox + gx + dx, oy + gy + dy, (15, 18, 26, 220))
        for gy in range(7):
            for gx in range(5):
                if glyph[gy][gx] == "1":
                    put_px(font_img, ox + gx, oy + gy, (255, 255, 255, 255))
    ui["bitmap_font"] = font_img

    return ui


# ==============================================================================
# 5. PACK EVERYTHING INTO A SINGLE POWER-OF-TWO TEXTURE ATLAS + APP LAUNCHER ICON
# ==============================================================================
def pack_atlas(all_sprites):
    atlas_w, atlas_h = 1024, 512
    atlas = new_img(atlas_w, atlas_h)
    meta = {"atlasWidth": atlas_w, "atlasHeight": atlas_h, "regions": {}}

    # Sort tallest first for clean shelf packing with 2px padding (prevents UV bleeding!)
    sorted_items = sorted(all_sprites.items(), key=lambda kv: (-kv[1].size[1], -kv[1].size[0], kv[0]))

    pad = 2
    cx, cy, shelf_h = pad, pad, 0
    for name, img in sorted_items:
        w, h = img.size
        if cx + w + pad > atlas_w:
            cx = pad
            cy += shelf_h + pad
            shelf_h = 0
        if cy + h + pad > atlas_h:
            raise RuntimeError(f"Atlas overflow packing {name}")
        atlas.paste(img, (cx, cy))
        meta["regions"][name] = {"x": cx, "y": cy, "w": w, "h": h}

        # Also create split left/right halves for all 12 chess pieces (for Pawn Sword capture!)
        if name.startswith("piece_"):
            half_w = w // 2
            left_img = new_img(w, h)
            right_img = new_img(w, h)
            left_img.paste(img.crop((0, 0, half_w, h)), (0, 0))
            right_img.paste(img.crop((half_w, 0, w, h)), (half_w, 0))
            # Add bright cyan/magenta slash edge along x = half_w - 1 / half_w
            for sy in range(h):
                if img.getpixel((half_w - 1, sy))[3] > 0:
                    put_px(left_img, half_w - 1, sy, rgba("#67E8F9"))
                if img.getpixel((half_w, sy))[3] > 0:
                    put_px(right_img, half_w, sy, rgba("#67E8F9"))
            for sub_name, sub_img in [(f"{name}_left", left_img), (f"{name}_right", right_img)]:
                cx += w + pad
                if cx + w + pad > atlas_w:
                    cx = pad
                    cy += shelf_h + pad
                    shelf_h = 0
                atlas.paste(sub_img, (cx, cy))
                meta["regions"][sub_name] = {"x": cx, "y": cy, "w": w, "h": h}
                shelf_h = max(shelf_h, h)

        cx += w + pad
        shelf_h = max(shelf_h, h)

    return atlas, meta


def make_launcher_icons(pieces, weapons):
    # Create crisp pixel-art app icon (48, 72, 96, 144, 192 px)
    base = new_img(64, 64)
    bevel_rect(base, 0, 0, 63, 63, rgba("#1E293B"), 1.25, 0.72)
    # Mini 2x2 craft chessboard inside icon
    bevel_rect(base, 6, 6, 31, 31, rgba("#E5D5B5"), 1.1, 0.85)
    bevel_rect(base, 32, 6, 57, 31, rgba("#5C7447"), 1.1, 0.85)
    bevel_rect(base, 6, 32, 31, 57, rgba("#5C7447"), 1.1, 0.85)
    bevel_rect(base, 32, 32, 57, 57, rgba("#E5D5B5"), 1.1, 0.85)
    # Composite White King + Netherite Sword
    king = pieces["piece_white_king"]
    sword = weapons["weapon_netherite_sword"]
    base.alpha_composite(king, (8, 18))
    base.alpha_composite(sword, (26, 10))
    # Gold border
    put_rect(base, 0, 0, 63, 2, rgba("#FACC15"))
    put_rect(base, 0, 61, 63, 63, rgba("#D97706"))
    put_rect(base, 0, 0, 2, 63, rgba("#FACC15"))
    put_rect(base, 61, 0, 63, 63, rgba("#D97706"))

    densities = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    for folder, size in densities.items():
        dpath = os.path.join(RES_DIR, folder)
        os.makedirs(dpath, exist_ok=True)
        scaled = base.resize((size, size), Image.Resampling.NEAREST)
        scaled.save(os.path.join(dpath, "ic_launcher.png"))


def main():
    os.makedirs(SPRITES_DIR, exist_ok=True)
    tiles = make_board_tiles()
    pieces = {
        "piece_white_pawn": make_pawn(True),
        "piece_black_pawn": make_pawn(False),
        "piece_white_knight": make_knight(True),
        "piece_black_knight": make_knight(False),
        "piece_white_bishop": make_bishop(True),
        "piece_black_bishop": make_bishop(False),
        "piece_white_rook": make_rook(True),
        "piece_black_rook": make_rook(False),
        "piece_white_queen": make_queen(True),
        "piece_black_queen": make_queen(False),
        "piece_white_king": make_king(True),
        "piece_black_king": make_king(False),
    }
    weapons = make_weapons_and_items()
    ui = make_ui_and_banners(pieces, weapons)

    all_sprites = {}
    all_sprites.update(tiles)
    all_sprites.update(pieces)
    all_sprites.update(weapons)
    all_sprites.update(ui)

    # Save individual sprites for inspection & documentation
    for name, img in all_sprites.items():
        img.save(os.path.join(SPRITES_DIR, f"{name}.png"))

    atlas, meta = pack_atlas(all_sprites)
    atlas_path = os.path.join(TEXTURES_DIR, "chesscraft_atlas.png")
    meta_path = os.path.join(TEXTURES_DIR, "chesscraft_atlas.json")
    atlas.save(atlas_path)
    with open(meta_path, "w", encoding="utf-8") as f:
        json.dump(meta, f, indent=2, sort_keys=True)

    make_launcher_icons(pieces, weapons)
    print(f"Generated {len(all_sprites)} standalone sprites + {len(meta['regions'])} atlas regions -> {atlas_path}")


if __name__ == "__main__":
    main()
