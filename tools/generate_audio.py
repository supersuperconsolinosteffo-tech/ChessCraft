#!/usr/bin/env python3
"""
ChessCraft Procedural Sound Effect & Ambient Music Generator
Synthesizes 100% original, crisp, Minecraft-inspired 16-bit PCM WAV sound effects
and ambient calm craft-style background music loop. Zero copyrighted audio used.
"""

import math
import os
import random
import struct
import wave

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
AUDIO_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "audio")
SR = 22050  # 22.05 kHz mono 16-bit PCM: crisp retro-craft timbre & compact mobile footprint


def save_wav(filename, samples):
    os.makedirs(AUDIO_DIR, exist_ok=True)
    path = os.path.join(AUDIO_DIR, filename)
    peak = max(1e-6, max(abs(s) for s in samples))
    scale = min(1.0, 0.90 / peak)
    pcm = bytearray()
    for s in samples:
        v = max(-32767, min(32767, int(s * scale * 32767.0)))
        pcm.extend(struct.pack("<h", v))
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes(bytes(pcm))
    return path


def env_adsr(t, dur, a=0.008, d=0.05, s_lvl=0.5, r=0.06):
    if t < 0 or t >= dur:
        return 0.0
    if t < a:
        return t / max(1e-5, a)
    if t < a + d:
        return 1.0 - (1.0 - s_lvl) * ((t - a) / max(1e-5, d))
    if t < dur - r:
        return s_lvl
    return max(0.0, s_lvl * (1.0 - (t - (dur - r)) / max(1e-5, r)))


def make_sfx():
    rng = random.Random(42)

    # 1. ui_click.wav — Crisp stone button click
    n = int(SR * 0.075)
    s = []
    for i in range(n):
        t = i / SR
        e = math.exp(-t * 65.0)
        v = 0.65 * math.sin(2 * math.pi * (880 - 380 * (t / 0.075)) * t) + 0.35 * rng.uniform(-1, 1) * math.exp(-t * 110)
        s.append(v * e * 0.7)
    save_wav("ui_click.wav", s)

    # 2. move_step.wav — Grounded stone/wood block footstep (King running & UI placement)
    n = int(SR * 0.14)
    s = []
    for i in range(n):
        t = i / SR
        e = math.exp(-t * 36.0)
        thud = math.sin(2 * math.pi * (155 - 70 * (t / 0.14)) * t)
        grit = rng.uniform(-1, 1) * math.exp(-t * 55.0)
        s.append((0.7 * thud + 0.45 * grit) * e * 0.8)
    save_wav("move_step.wav", s)

    # 3. jump.wav — Bouncy craft jump + soft landing thud (Pawn 1-sq, Rook 1-sq, Knight takeoff)
    n = int(SR * 0.24)
    s = []
    for i in range(n):
        t = i / SR
        freq = 210 + 340 * (t / 0.24) ** 0.75
        e = math.exp(-t * 14.0) * (1.0 - t / 0.24)
        sq = 1.0 if math.sin(2 * math.pi * freq * t) >= 0 else -1.0
        v = 0.55 * math.sin(2 * math.pi * freq * t) + 0.25 * sq
        s.append(v * e * 0.75)
    save_wav("jump.wav", s)

    # 4. spear_lunge.wav — High-velocity Netherite Spear dash & energy whoosh (Pawn 2-sq, Rook 2-sq)
    n = int(SR * 0.34)
    s = []
    lp = 0.0
    for i in range(n):
        t = i / SR
        noise = rng.uniform(-1, 1)
        alpha = 0.15 + 0.55 * math.sin(math.pi * t / 0.34)
        lp = lp + alpha * (noise - lp)
        metallic = math.sin(2 * math.pi * (680 + 420 * (1 - t / 0.34)) * t) * math.exp(-t * 14.0)
        whoosh = lp * math.sin(math.pi * t / 0.34) ** 0.7
        s.append(0.75 * whoosh + 0.45 * metallic)
    save_wav("spear_lunge.wav", s)

    # 5. sword_slash.wav — Sharp Netherite Sword swing + slicing ring (Pawn capture)
    n = int(SR * 0.32)
    s = []
    for i in range(n):
        t = i / SR
        swish = rng.uniform(-1, 1) * math.sin(math.pi * min(1.0, t / 0.16)) * math.exp(-t * 12.0)
        blade = (
            math.sin(2 * math.pi * (1420 - 650 * t) * t) * 0.5
            + math.sin(2 * math.pi * 2340 * t) * 0.25
        ) * math.exp(-t * 16.0)
        s.append(0.65 * swish + 0.65 * blade)
    save_wav("sword_slash.wav", s)

    # 6. bow_draw.wav — Creaking bowstring draw tension (Bishop start)
    n = int(SR * 0.24)
    s = []
    for i in range(n):
        t = i / SR
        creak = math.sin(2 * math.pi * (120 + 65 * math.sin(42 * t)) * t)
        grain = (1.0 if int(t * 95) % 2 == 0 else 0.25)
        e = math.sin(math.pi * t / 0.24)
        s.append(creak * grain * e * 0.6)
    save_wav("bow_draw.wav", s)

    # 7. arrow_launch.wav — Snappy bowstring twang + arrow whistle (Bishop launch)
    n = int(SR * 0.28)
    s = []
    for i in range(n):
        t = i / SR
        twang = math.sin(2 * math.pi * (330 - 90 * t) * t) * math.exp(-t * 18.0)
        zip_air = rng.uniform(-1, 1) * math.exp(-t * 22.0) * 0.55
        s.append(0.75 * twang + zip_air)
    save_wav("arrow_launch.wav", s)

    # 8. arrow_impact.wav — Solid arrow thwack + knockback impact (Bishop capture)
    n = int(SR * 0.26)
    s = []
    for i in range(n):
        t = i / SR
        thwack = math.sin(2 * math.pi * (260 * math.exp(-t * 18)) * t) * math.exp(-t * 16.0)
        crack = rng.uniform(-1, 1) * math.exp(-t * 42.0)
        s.append(0.8 * thwack + 0.65 * crack)
    save_wav("arrow_impact.wav", s)

    # 9. mace_strike.wav — Metallic Heavy Core smash + shockwave ring (Knight/Rook/Queen Mace)
    n = int(SR * 0.48)
    s = []
    for i in range(n):
        t = i / SR
        sub_boom = math.sin(2 * math.pi * (95 * math.exp(-t * 5.5) + 38) * t) * math.exp(-t * 6.5)
        anvil = (
            0.45 * math.sin(2 * math.pi * 620 * t)
            + 0.35 * math.sin(2 * math.pi * 1190 * t)
            + 0.20 * math.sin(2 * math.pi * 1870 * t)
        ) * math.exp(-t * 13.0)
        crunch = rng.uniform(-1, 1) * math.exp(-t * 26.0)
        s.append(0.85 * sub_boom + 0.55 * anvil + 0.55 * crunch)
    save_wav("mace_strike.wav", s)

    # 10. heavy_impact.wav — Deep ground-shattering slam (Knight/Rook/Queen squash impact)
    n = int(SR * 0.42)
    s = []
    lp = 0.0
    for i in range(n):
        t = i / SR
        noise = rng.uniform(-1, 1)
        lp = lp + 0.18 * (noise - lp)
        boom = math.sin(2 * math.pi * (110 * math.exp(-t * 8.0) + 32) * t) * math.exp(-t * 7.5)
        s.append(0.9 * boom + 0.7 * lp * math.exp(-t * 11.0))
    save_wav("heavy_impact.wav", s)

    # 11. ender_pearl_throw.wav — Shimmering crystalline throw (Rook 3+ sq)
    n = int(SR * 0.28)
    s = []
    for i in range(n):
        t = i / SR
        f1 = 520 + 620 * (t / 0.28)
        v = 0.6 * math.sin(2 * math.pi * f1 * t) + 0.3 * math.sin(2 * math.pi * (f1 * 1.5) * t)
        air = rng.uniform(-1, 1) * 0.25
        s.append((v + air) * math.exp(-t * 10.5))
    save_wav("ender_pearl_throw.wav", s)

    # 12. ender_teleport.wav — Iconic End-inspired warbling dimensional phase shift (original synthesis)
    n = int(SR * 0.44)
    s = []
    phase = 0.0
    for i in range(n):
        t = i / SR
        mod = math.sin(2 * math.pi * 26.0 * t) * 145.0
        freq = 360.0 - 180.0 * (t / 0.44) + mod
        phase += 2 * math.pi * freq / SR
        v = 0.65 * math.sin(phase) + 0.30 * math.sin(phase * 2.01)
        shimmer = rng.uniform(-1, 1) * 0.22 * math.exp(-t * 9.0)
        s.append((v + shimmer) * math.exp(-t * 5.8))
    save_wav("ender_teleport.wav", s)

    # 13. wind_charge.wav — Explosive compressed air burst & upward gust (Rook Pearl+Mace & Castling)
    n = int(SR * 0.38)
    s = []
    bp = 0.0
    for i in range(n):
        t = i / SR
        noise = rng.uniform(-1, 1)
        bp = bp + (0.42 - 0.22 * (t / 0.38)) * (noise - bp)
        pop = math.sin(2 * math.pi * (240 * math.exp(-t * 14) + 70) * t) * math.exp(-t * 15.0)
        gust = bp * math.exp(-t * 7.0)
        s.append(0.75 * pop + 0.85 * gust)
    save_wav("wind_charge.wav", s)

    # 14. elytra_open.wav — Leather/cape wing snap unfurl (Queen takeoff)
    n = int(SR * 0.24)
    s = []
    lp = 0.0
    for i in range(n):
        t = i / SR
        lp = lp + 0.28 * (rng.uniform(-1, 1) - lp)
        flap = lp * (math.exp(-t * 18.0) + 0.6 * math.exp(-((t - 0.09) ** 2) * 900))
        s.append(flap)
    save_wav("elytra_open.wav", s)

    # 15. firework_launch.wav — Rocket ignition hiss + ascending whistle + crackle (Queen boost)
    n = int(SR * 0.46)
    s = []
    phase = 0.0
    for i in range(n):
        t = i / SR
        freq = 480 + 1350 * (t / 0.46) ** 1.25
        phase += 2 * math.pi * freq / SR
        whistle = 0.48 * math.sin(phase)
        hiss = rng.uniform(-1, 1) * 0.45 * math.exp(-t * 4.5)
        crackle = (0.5 if rng.random() < 0.04 else 0.0) * rng.choice([-1, 1])
        s.append((whistle + hiss + crackle) * (1.0 - 0.5 * (t / 0.46)))
    save_wav("firework_launch.wav", s)

    # 16. queen_flight.wav — Gliding high-altitude rush (Queen flight)
    n = int(SR * 0.40)
    s = []
    lp = 0.0
    for i in range(n):
        t = i / SR
        lp = lp + 0.14 * (rng.uniform(-1, 1) - lp)
        env = math.sin(math.pi * t / 0.40)
        hum = 0.25 * math.sin(2 * math.pi * (310 + 40 * math.sin(14 * t)) * t)
        s.append((0.8 * lp + hum) * env)
    save_wav("queen_flight.wav", s)

    # 17. king_punch.wav — Heavy voxel fist punch + knockback smack (King capture)
    n = int(SR * 0.30)
    s = []
    for i in range(n):
        t = i / SR
        punch = math.sin(2 * math.pi * (190 * math.exp(-t * 16) + 48) * t) * math.exp(-t * 11.0)
        slap = rng.uniform(-1, 1) * math.exp(-t * 38.0)
        s.append(0.9 * punch + 0.7 * slap)
    save_wav("king_punch.wav", s)

    # 18. castling.wav — Wind Charge hop + stone Rook slide + twin lock-in chime
    n = int(SR * 0.46)
    s = []
    for i in range(n):
        t = i / SR
        slide = rng.uniform(-1, 1) * 0.35 * math.sin(math.pi * min(1.0, t / 0.35))
        chime1 = math.sin(2 * math.pi * 523.25 * t) * math.exp(-max(0.0, t - 0.12) * 14.0) * (1 if t >= 0.12 else 0)
        chime2 = math.sin(2 * math.pi * 659.25 * t) * math.exp(-max(0.0, t - 0.24) * 12.0) * (1 if t >= 0.24 else 0)
        s.append(slide + 0.45 * chime1 + 0.5 * chime2)
    save_wav("castling.wav", s)

    # 19. promotion.wav — Level-up / enchanting table XP chime arpeggio
    n = int(SR * 0.62)
    notes = [(0.00, 523.25), (0.11, 659.25), (0.22, 783.99), (0.33, 1046.50)]
    s = [0.0] * n
    for start, freq in notes:
        for i in range(int(start * SR), n):
            t = (i / SR) - start
            v = (0.65 * math.sin(2 * math.pi * freq * t) + 0.25 * math.sin(4 * math.pi * freq * t)) * math.exp(-t * 7.5)
            s[i] += v
    save_wav("promotion.wav", s)

    # 20. check_alert.wav — Urgent note-block warning double-bell
    n = int(SR * 0.40)
    s = [0.0] * n
    for start, freq in [(0.0, 880.0), (0.15, 698.46)]:
        for i in range(int(start * SR), n):
            t = (i / SR) - start
            sq = 1.0 if math.sin(2 * math.pi * freq * t) >= 0 else -1.0
            s[i] += (0.6 * math.sin(2 * math.pi * freq * t) + 0.2 * sq) * math.exp(-t * 11.0)
    save_wav("check_alert.wav", s)

    # 21. checkmate.wav — Dramatic boss-defeat / totem resonance + fanfare hit
    n = int(SR * 0.85)
    s = [0.0] * n
    chord = [261.63, 329.63, 392.00, 523.25]
    for i in range(n):
        t = i / SR
        impact = math.sin(2 * math.pi * (85 * math.exp(-t * 6) + 35) * t) * math.exp(-t * 5.0)
        brass = sum(math.sin(2 * math.pi * f * t) for f in chord) * 0.22 * env_adsr(t, 0.85, 0.03, 0.15, 0.65, 0.25)
        s[i] = 0.6 * impact + 0.8 * brass
    save_wav("checkmate.wav", s)

    # 22. victory.wav — Triumphant craft fanfare arpeggio
    n = int(SR * 1.15)
    s = [0.0] * n
    melody = [(0.00, 523.25), (0.14, 659.25), (0.28, 783.99), (0.44, 1046.50), (0.62, 1318.51)]
    for start, freq in melody:
        for i in range(int(start * SR), n):
            t = (i / SR) - start
            v = (
                0.65 * math.sin(2 * math.pi * freq * t)
                + 0.25 * math.sin(2 * math.pi * freq * 2 * t)
                + 0.15 * math.sin(2 * math.pi * freq * 0.5 * t)
            ) * math.exp(-t * 4.2)
            s[i] += v
    save_wav("victory.wav", s)

    # 23. defeat.wav — Somber descending craft horn/chime
    n = int(SR * 1.05)
    s = [0.0] * n
    melody = [(0.00, 392.00), (0.22, 349.23), (0.44, 311.13), (0.66, 261.63)]
    for start, freq in melody:
        for i in range(int(start * SR), n):
            t = (i / SR) - start
            v = (0.7 * math.sin(2 * math.pi * freq * t) + 0.25 * math.sin(2 * math.pi * freq * 0.5 * t)) * math.exp(-t * 3.8)
            s[i] += v
    save_wav("defeat.wav", s)

    # 24. ui_hover.wav — Feather-light menu hover tick
    n = int(SR * 0.03)
    s = []
    for i in range(n):
        t = i / SR
        e = math.exp(-t * 90.0)
        s.append(0.35 * math.sin(2 * math.pi * 1600 * t) * e)
    save_wav("ui_hover.wav", s)

    # 25. ui_back.wav — Soft low back-navigation thunk
    n = int(SR * 0.09)
    s = []
    for i in range(n):
        t = i / SR
        e = math.exp(-t * 55.0)
        s.append(0.5 * math.sin(2 * math.pi * (330 - 120 * (t / 0.09)) * t) * e)
    save_wav("ui_back.wav", s)

    # 26. ui_error.wav — Dull buzz for invalid actions
    n = int(SR * 0.16)
    s = []
    for i in range(n):
        t = i / SR
        e = math.exp(-t * 22.0)
        sq = 1.0 if math.sin(2 * math.pi * 140 * t) >= 0 else -1.0
        s.append((0.45 * sq + 0.2 * math.sin(2 * math.pi * 70 * t)) * e * 0.7)
    save_wav("ui_error.wav", s)

    # 27. piece_land.wav — Wooden board clack when a piece settles
    n = int(SR * 0.08)
    s = []
    for i in range(n):
        t = i / SR
        e = math.exp(-t * 85.0)
        thock = math.sin(2 * math.pi * (900 - 420 * (t / 0.08)) * t)
        noise = rng.uniform(-1, 1) * math.exp(-t * 140.0)
        s.append((0.6 * thock + 0.4 * noise) * e * 0.85)
    save_wav("piece_land.wav", s)

    # 28. pawn_jump.wav — Short springy hop (unused alias safe)
    n = int(SR * 0.12)
    s = []
    for i in range(n):
        t = i / SR
        freq = 300 + 500 * (t / 0.12)
        e = math.exp(-t * 30.0) * (1.0 - t / 0.12)
        s.append(0.6 * math.sin(2 * math.pi * freq * t) * e)
    save_wav("pawn_jump.wav", s)

    # 29. capture_generic.wav — Chunky sandwich-board capture thunk
    n = int(SR * 0.18)
    s = []
    for i in range(n):
        t = i / SR
        e = math.exp(-t * 28.0)
        body = math.sin(2 * math.pi * (220 - 130 * (t / 0.18)) * t)
        grit = rng.uniform(-1, 1) * math.exp(-t * 60.0)
        s.append((0.7 * body + 0.35 * grit) * e * 0.85)
    save_wav("capture_generic.wav", s)

    # 30. draw.wav — Neutral unresolved chime
    n = int(SR * 0.6)
    s = [0.0] * n
    for start, freq in [(0.0, 440.0), (0.18, 523.25)]:
        for i in range(int(start * SR), n):
            t = (i / SR) - start
            s[i] += 0.45 * math.sin(2 * math.pi * freq * t) * math.exp(-t * 5.5)
    save_wav("draw.wav", s)

    # 31. game_start.wav — Crafty round horn to open a match
    n = int(SR * 0.7)
    s = [0.0] * n
    for start, freq in [(0.0, 392.00), (0.16, 523.25)]:
        for i in range(int(start * SR), n):
            t = (i / SR) - start
            v = (0.6 * math.sin(2 * math.pi * freq * t) + 0.3 * math.sin(2 * math.pi * freq * 2 * t)) * math.exp(-t * 4.6)
            s[i] += v
    save_wav("game_start.wav", s)

    # 32. chesscraft_music.wav — Seamless 12-second serene piano/marimba craft-inspired ambient loop
    loop_dur = 12.0
    n = int(SR * loop_dur)
    s = [0.0] * n
    # Gentle Cmaj7 -> Am7 -> Fmaj7 -> G6 peaceful sandbox progression
    prog = [
        (0.0, [261.63, 329.63, 392.00, 493.88]),
        (1.5, [392.00, 523.25]),
        (3.0, [220.00, 261.63, 329.63, 392.00]),
        (4.5, [329.63, 440.00]),
        (6.0, [174.61, 261.63, 349.23, 440.00]),
        (7.5, [349.23, 523.25]),
        (9.0, [196.00, 246.94, 329.63, 392.00]),
        (10.5, [293.66, 392.00]),
    ]
    for start, chord in prog:
        for idx, freq in enumerate(chord):
            ns = start + idx * 0.18
            for k in range(int(2.4 * SR)):
                i = (int(ns * SR) + k) % n  # wrap seamlessly across loop boundary!
                t = k / SR
                env = min(1.0, t / 0.025) * math.exp(-t * 1.9)
                tone = 0.75 * math.sin(2 * math.pi * freq * t) + 0.20 * math.sin(4 * math.pi * freq * t) * math.exp(-t * 4.0)
                s[i] += tone * env * 0.22
    save_wav("chesscraft_music.wav", s)


if __name__ == "__main__":
    make_sfx()
    files = sorted(os.listdir(AUDIO_DIR))
    print(f"Synthesized {len(files)} WAV audio assets -> {AUDIO_DIR}: {', '.join(files)}")
