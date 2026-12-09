# ChessCraft

**A fully offline, production-grade 2D chess game for Android, played on a strict top-down
Minecraft-inspired board.** Every one of the 12 piece variants has its own hand-crafted
pixel sprite and its own combat animation — from the pawn's Netherite spear lunge to the
queen's Elytra rocket assault. No ISOMETRIC board. No 3D. No proprietary Minecraft assets.
Just fast, fair, tactical chess with a lot of soul.

![ChessCraft board preview](docs/qa/board_preview.png)

*Software-composed preview of the in-game board renderer (same draw order and atlas
sprites as the OpenGL ES 2.0 pipeline).*

---

## Highlights

- **Complete chess, completely fair.** Legal move validation, check, checkmate, stalemate,
  kingside/queenside castling (both colors, every validation), en passant — including the
  discovered-check rule — promotion (Queen, Rook, Bishop, Knight), insufficient material,
  fifty-move rule, threefold repetition (Zobrist), resignation, restart, SAN move history,
  per-move legality the app verifies *before* animating.
- **A real AI, not a dice roll.** Minimax with alpha-beta pruning, iterative deepening,
  quiescence search, Zobrist transposition tables, MVV-LVA + killer/history ordering,
  piece-square tables, mobility and king-safety terms — on a background thread, never on
  the render loop. Four meaningful strengths: Novice, Casual, Advanced, Master.
- **Deterministic animation engine.** Delta-time timeline with easing functions, parabolic
  arcs, squash-and-stretch, split-halves decapitation dissolves, weapon draws, trails and
  pooled particles. Playing through and pressing *skip* produce **bit-identical** final
  state (proven by tests). Animation speed and quality are user settings.
- **Full White/Black parity.** Every animation, sound, sprite and effect exists for both
  sides. The build enforces it: `structuralSignature()` snapshots of both colors'
  timelines are asserted equal in the test suite.
- **Three board worlds.** Overworld, Nether and The End board tints. Pixel-perfect
  `NEAREST` filtering atlas, nearest-match pixel art generated from scratch.
- **Everything works offline.** Zero permissions requested — not even `INTERNET`.
  Synthesized 16-bit PCM sound effects and an original ambient music loop, distance-based
  cooldowns to prevent audio spam.
- **Friendly to pick up.** Play as White or Black against the bot, or hand the same device
  to a friend — turns switch automatically after the animation lands. There is deliberately
  **no** "Pass the phone" / handoff / privacy screen.

## Game modes

| Mode | Description |
| --- | --- |
| **Play Against BOT** | Pick your side (White or Black) and a difficulty (Novice / Casual / Advanced / Master), then play. The bot triggers the full animation set for both colors. |
| **Play With a Friend** | Local same-device chess. White moves, then Black — automatically. No ceremony, no interstitials. |

Continue any match later: ChessCraft autosaves after every move and offers
**Continue Match** on the main menu.

## Animation catalogue

| Piece | Move | Capture |
| --- | --- | --- |
| **Pawn** (1-sq) | Parabolic hop with scale + shadow | Netherite Sword downward slash — the victim splits into sliding halves and dissolves |
| **Pawn** (2-sq) | Netherite Spear forward lunge with cyan/white trail | Same sword execution |
| **Knight** | High parabolic L-jump, large mid-air scale, shadow | Mace strike on descent — enemy squashed into the ground, impact particles, board shake |
| **Bishop** | Draws the bow, becomes the arrow, accelerates along the diagonal with trail, reforms on arrival | Arrow impacts, launching the enemy rolling off the board |
| **Rook** (1-2 sq) | Parabolic hop | Spear lunge, pushes the victim off the board along the spear vector |
| **Rook** (3+ sq) | Throws an Ender Pearl, vanishes, teleports with purple burst | **Pearl Catch + Mace**: pearl + Wind Charge upward burst, teleports suspended above the pearl, equips the Mace and dives — squashes the enemy with purple impact and heavy shake |
| **Queen** | Elytra wings + Firework Rocket takeoff, scales up, flies over the board, graceful landing | Same takeoff, then a violent mace dive, squashing the enemy with a heavy shake |
| **King** | Fast grounded run, forward lean, rapid step bounces | Runs in front of the enemy and punches them flying (pixel-art punching arm) |
| **Castle** | Wind Charge air burst at the king's feet; king jumps while the rook slides underneath | — |
| **Promotion** | Golden pillar eruption; pawn transforms with a flash | — |

En passant captures execute against the *captured pawn's* square, discovered checks are
detected by the rules engine before the animation starts, and every animation end-state
is verified to match the committed chess state.

## Settings

- Master / Music / SFX volume sliders and independent mute toggles
- Animation playback speed (Cinematic / Normal / Fast / Blink)
- Particle quality (Low / Medium / High) and a master particle on/off switch
- Screen shake on heavy hits (on/off)
- Skip move animations (state is applied instantly, identically)
- Legal move hints on/off
- Board theme (Overworld / Nether / The End)
- Default BOT difficulty
- Fully resettable to factory defaults

## Audio

Original synthesized 16-bit PCM WAV assets — jumps, spear lunges, slashes, mace slams,
impacts, pearl teleports, wind bursts, fireworks, promotion fanfares, check/checkmate/
victory/defeat/draw cues, UI clicks and footsteps — plus a seamless 12-second ambient
craft-marimba loop. Per-sound cooldowns prevent overlap fatigue. **No proprietary
Minecraft audio of any kind is bundled.**

## Building

### Release APK (this repository)

`releases/ChessCraft-v1.0-debug.apk` — signed with the Android *debug* key (v2 + v3
schemes, certificate CN=Android Debug), built with the repository's offline pipeline:

```bash
bash tools/build_apk.sh
```

The script runs `aapt2` (resources) → `kotlinc-jvm 1.9.25` (Kotlin) → `d8` (dex) →
`qa/pack_apk.py` (alignment-aware packaging — `resources.arsc` is stored uncompressed at a
4-byte-aligned offset, and every STORED entry is 4-byte aligned, as required by Android
11+) → `qa/verify_apk.py` (strict structural verification, must exit 0) → `apksigner`
(v2+v3 signing; v1/v3.1/v4 disabled) → `qa/verify_apk.py` again on the signed APK. It is
self-contained and network-free. `tools/run_tests.sh` executes the full JVM unit-test
suite against the core engine.

**Why the packaging step exists.** The first build re-zipped the merged archive with a
generic zip tool, which silently re-compressed `resources.arsc` and destroyed the 4-byte
alignment of every stored entry. Android 11+ (API 30+) *requires* `resources.arsc` to be
stored uncompressed and aligned; when it isn't, the PackageManager rejects the install
with "App not installed" even though `apksigner verify` passes. v1.0's shipped APK had
this defect. The pipeline now guarantees the property structurally and asserts it on every
build — see `DEVELOPMENT_LOG.md` for the full postmortem.

### Gradle (any machine with the Android SDK)

Standard Gradle configuration is included (`settings.gradle.kts`, `app/build.gradle.kts`,
`core/build.gradle.kts`, Kotlin 1.9.25, AGP 8.2.2, `compileSdk 34`, `minSdk 26`,
`targetSdk 34`). With `ANDROID_HOME` set: `./gradlew :app:assembleRelease`.

## Testing

```bash
bash tools/run_tests.sh
```

**29,387 assertions pass across rules, AI, animation, mode, soak, persistence, pawn-capture and cross-piece pipeline stress regression tests**, including:

- en passant discovered-check FEN positions, pinned pieces, castling rights in every corner,
- AI legality at every difficulty, mate-in-one solving as White and as Black,
- animation timeline determinism, `skip() == full playback` bit equality, White/Black
  structural parity for all 20 move/color combinations, promotion transformation,
  particle pool bounds, shake decay,
- 36 pseudo-random full games: every move's animation builds and terminates, and saving +
  restoring the UCI move list reproduces the exact FEN (also exercises castling, promotions
  and en passant organically),
- a 100-scenario attacker×victim capture matrix for every piece kind in both colors, and
  80 combat-biased random legal games run through the full animation pipeline with a
  per-tick atlas sprite sweep and save/restore fidelity checks,
- a `CrashReporter` captures any fatal exception (any thread) into a persistent in-app
  diagnostic log with thread stacks, shown on next launch — nothing is suppressed.

## Project layout

```
app/src/main/kotlin/com/chesscraft/app     Android app: MainActivity, screens, GL renderer,
                                           audio, settings, autosave
app/src/main/assets                        Atlas + WAV SFX + music (original assets)
core/src/main/kotlin/com/chesscraft/core   Pure Kotlin engine: chess rules, AI, animations
core/src/test                              821-test JVM suite (tools/run_tests.sh)
tools/                                     Asset/audio generators, test runner, APK builder
docs/qa/                                   QA renderings (board preview, icon sheets)
qa/check_assets.py                         Cross-references Kotlin asset names vs APK contents
qa/pack_apk.py                             Alignment-aware APK packaging (Android 11+ rules)
qa/verify_apk.py                           Strict structural APK verification (CRCs, layout)
releases/ChessCraft-v1.0-debug.apk         Installable debug build
```

## Asset & IP statement

All pixel art and all audio in this repository were **generated procedurally by the
scripts in `tools/`** and are original works released with this repository. No textures,
sprites, sounds or music from Minecraft or any other copyrighted work are included.
The game is "Minecraft-inspired" the way any blocky sandbox aesthetic is — the designs
are ours.

## Known limitations

- The release APK uses the standard Android **debug** key signature (v2+v3). A production
  Play Store release would be signed with a private upload key — we never invent signing
  credentials, so none is bundled here.
- The corrected v1.0 APK was verified structurally (format, alignment, CRCs, manifest,
  signature schemes) with `qa/verify_apk.py` and `aapt2`/`androguard`, and then confirmed
  by the user to **install and launch on a physical Galaxy A55 5G (Android 15)** — the
  device that previously rejected the build with "App not installed".
- A critical gameplay crash was found after that first on-device run and fixed on
  2026-12-09: every pawn capture built half-piece atlas names with a double underscore
  (`piece_black_pawn__left`), `Atlas.region()` threw on the GL render thread, and the app
  died on the first frame of the capture animation. The fix is covered by a regression
  suite (`PawnCaptureTest`) that failed on the broken build and now passes, and by an
  atlas-existence sweep of every capture animation. The APK carrying the fix has been
  verified structurally and rebuilt reproducibly, but **not yet re-verified on the
  physical device** from this environment (no adb/emulator).
- `minSdk 26` (Android 8.0+). No tablet-specific layouts yet; portrait phone layout
  scales cleanly.
- No online multiplayer (by design — the game is 100% offline).

## Changelog

See [DEVELOPMENT_LOG.md](DEVELOPMENT_LOG.md) for the full milestone-by-milestone log.
