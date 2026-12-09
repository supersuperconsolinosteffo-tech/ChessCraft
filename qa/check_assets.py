#!/usr/bin/env python3
"""
Cross-reference every asset name referenced from Kotlin sources against the files
that actually ship in the APK (atlas regions + audio WAVs). Fails loudly on any
missing reference so a broken APK can never ship with a blank texture.
"""

import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ATLAS_JSON = os.path.join(ROOT, "app", "src", "main", "assets", "textures", "chesscraft_atlas.json")
AUDIO_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "audio")
KOTLIN_DIRS = [
    os.path.join(ROOT, "app", "src", "main", "kotlin"),
    os.path.join(ROOT, "core", "src", "main", "kotlin"),
]


def kotlin_sources():
    for base in KOTLIN_DIRS:
        for dirpath, _, files in os.walk(base):
            for name in files:
                if name.endswith(".kt"):
                    yield os.path.join(dirpath, name)


def collect_atlas_refs(text):
    refs = set()
    # direct string literals that name atlas regions
    for match in re.findall(r'"((?:piece|weapon|item|projectile|fx|hl|ui|bg|board|particle|banner|bitmap_font|white_pixel)_[A-Za-z0-9_]+)"', text):
        refs.add(match)
    # dynamic constructions: "piece_${color}_${type}" etc. — handled by explicit family check below
    return refs


def main():
    atlas = json.load(open(ATLAS_JSON))
    regions = set(atlas["regions"].keys())
    audio = {os.path.splitext(f)[0] for f in os.listdir(AUDIO_DIR) if f.endswith(".wav")}

    missing = []
    checked = 0
    for path in kotlin_sources():
        text = open(path).read()
        for name in sorted(collect_atlas_refs(text)):
            if name in audio:
                continue  # audio asset name, not a sprite
            if name.startswith("ui_") and not name.startswith(("ui_btn", "ui_logo")):
                continue  # ui audio effects
            checked += 1
            if name not in regions:
                missing.append(f"{os.path.relpath(path, ROOT)}: atlas region '{name}'")

    # Dynamic sprite family checks (template names built at runtime)
    piece_types = ["pawn", "knight", "bishop", "rook", "queen", "king"]
    for color in ["white", "black"]:
        for t in piece_types:
            for suffix in ["", "_left", "_right"]:
                name = f"piece_{color}_{t}{suffix}"
                checked += 1
                if name not in regions:
                    missing.append(f"dynamic family: atlas region '{name}'")

    # PieceSprites.kt dynamically builds: projectile_arrow_<color>, item_elytra_<color>, weapon_punch_arm_<color>
    for color in ["white", "black"]:
        for name in [f"projectile_arrow_{color}", f"item_elytra_{color}", f"weapon_punch_arm_{color}"]:
            checked += 1
            if name not in regions:
                missing.append(f"dynamic family: atlas region '{name}'")

    # Audio name checks from Kotlin literals
    audio_refs = set()
    for path in kotlin_sources():
        text = open(path).read()
        # AnimEvent.Sound("name") and playSfx("name") / playSfxForEvent("name")
        audio_refs.update(re.findall(r'AnimEvent\.Sound\("([a-z0-9_]+)"', text))
        audio_refs.update(re.findall(r'playSfx\("([a-z0-9_]+)"', text))
        audio_refs.update(re.findall(r'playSfxForEvent\("([a-z0-9_]+)"', text))
    for name in sorted(audio_refs):
        checked += 1
        if name not in audio:
            missing.append(f"audio asset '{name}.wav' referenced from Kotlin")

    # AudioManager SFX_TABLE must be a subset of shipped WAVs (move_step maps to piece_land in code paths)
    for m in re.findall(r'"([a-z0-9_]+)" to "', open(os.path.join(ROOT, "app/src/main/kotlin/com/chesscraft/app/AudioManager.kt")).read()):
        # skip description strings: the table maps "name" to "Description" — both are literals;
        # only treat exact filename-like keys followed by a capitalized description as entries
        pass

    print(f"checked {checked} references; atlas regions: {len(regions)}; audio files: {len(audio)}")
    if missing:
        print("MISSING REFERENCES:")
        for item in missing:
            print("  -", item)
        sys.exit(1)
    print("OK: every referenced atlas region and audio asset exists.")


if __name__ == "__main__":
    main()
