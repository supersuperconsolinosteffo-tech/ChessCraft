# ChessCraft — Development Plan & Log

## 1. Environment & Repository Assessment
- **Repository:** `supersuperconsolinosteffo-tech/ChessCraft` (`/home/user/ChessCraft`)
- **Branch:** `arena/35ba2147-chesscraft` (branched from `main` @ `23043fe`)
- **Initial State:** Clean starter repository containing only `README.md`.
- **Android Build Toolchain (verified, all offline):**
  - `jdk4py` OpenJDK runtime (JRE only — no `javac`; Android Java compiled with `ecj 3.45.0`)
  - Kotlin JVM compiler `1.9.25` (`kotlinc-jvm`)
  - `aapt2 2.20` (resources), `d8` (dex, via `@drxiaozhi/minapk`)
  - `android.jar` (compile classpath), `apksigner` (v2+v3), `zipalign` present but unused
  - `androguard` for APK structural verification
  - No Gradle wrapper distribution download possible — standard Gradle project files
    (`settings.gradle.kts`, `app/build.gradle.kts`, `core/build.gradle.kts`, `gradle.properties`)
    are provided for networked machines; the shipped APK was built by `tools/build_apk.sh`
    (same pipeline stages) inside the sandbox.

## 2. Architecture Overview
ChessCraft enforces strict modular separation across seven subsystems:
1. **Android Application & Menus (`app`)**: single-Activity host, portrait lock, immersive
   fullscreen theme, Android lifecycle handling (music pauses/resumes), GL board in a
   `GLSurfaceView`, Canvas-drawn HUD/menus sharing the sprite atlas pipeline.
2. **Chess Rules Engine (`core/.../chess`)**: pure Kotlin, zero UI dependencies. FIDE rules:
   movement, check, checkmate, stalemate, castling (king/queenside, both colors, full
   rights/occupancy/attack validation), en passant incl. discovered checks, promotion
   (Q/R/B/N), insufficient material, 50-move rule, threefold repetition (Zobrist), resignation,
   restart, FEN import/export, SAN history, UCI move list for save/restore.
3. **Local AI Engine (`core/.../ai`)**: negamax + alpha-beta + iterative deepening +
   quiescence + Zobrist transposition table + MVV-LVA/killer/history ordering + PST +
   mobility & king safety. Four levels: Novice / Casual / Advanced / Master. Runs on a
   single-thread executor off the render thread; searches a `Position` copy.
4. **Animation Timeline & Particle Engine (`core/.../anim`)**: deterministic delta-time
   timeline — tweens with easings, instant snap steps (ordered with tweens), events,
   `update(dt)`, `skip()` bit-identical to full playback, `structuralSignature()` for
   White/Black parity tests. Fixed-capacity particle pool with quality scaling; decaying
   layered-sine screen shake with settings kill-switch.
5. **Rendering & Sprite Atlas (`app/.../render`, `app/.../ui`)**: pure 2D strict top-down
   orthographic camera; one GL ES 2.0 textured-quad batch (`SpriteBatch`) over a 1024x512
   nearest-filtered atlas; all UI (menu, settings, bot setup, HUD, promotion, results)
   drawn with Canvas + the same atlas; captured-piece trays, move-history marquee,
   turn chip, check flash banner, coordinate overlay.
6. **Centralized Audio Manager (`app/.../audio`)**: `SoundPool` (12 streams) + looping
   `MediaPlayer` for the ambient track; per-sound cooldowns; independent Master/Music/SFX
   volume + mutes; 32 original synthesized 16-bit PCM WAV files.
7. **Persistence & Settings (`app/...`)**: `SharedPreferences` settings store (all values
   clamped) + autosave of the move list (UCI) with crash-safe rename-into-place; resume
   replays against the authoritative rules engine.

## 3. Milestones
- [x] **Milestone 0:** Workspace inspection, toolchain verification, architecture & plan setup.
- [x] **Milestone 1:** Original pixel-art asset generators (sprites/atlas/UI) & synthesized WAV audio generator (`tools/`).
- [x] **Milestone 2:** Complete chess rules engine (`core/chess`) + rules/SAN/FEN/castling/en-passant/pins/draw-rules test suites.
- [x] **Milestone 3:** Local AI engine (`core/ai`) + legality/tactics/mate-in-one/difficulty tests.
- [x] **Milestone 4:** Deterministic delta-time animation engine: timeline, particles, screen shake, all 12 piece combat animations incl. both castles, promotion transformation, White/Black parity tests.
- [x] **Milestone 5:** Game controller & mode state machine: BOT (White/Black + 4 difficulties) / Friend (auto turn switch, zero handoff screens), promotion flow, skip/speed handling, autosave/resume, resignation, settings.
- [x] **Milestone 6:** Android GL ES 2.0 top-down renderer, menu/HUD/promotion/result/settings screens, audio manager, lifecycle & persistence (`app/`).
- [x] **Milestone 7:** QA renderings, full test suite, offline APK build + signature verification + asset cross-reference, documentation (this file, README).

---

## 4. Progress Log
- **2026-12-09 (Init):** Repository inspected; toolchain verified end-to-end (APK pipeline
  prototype built, signed, `androguard`-verified). Plan written.
- **2026-12-09 (M1):** `tools/generate_assets.py` produces all pixel art deterministically:
  12 piece sprites (White & Black individually crafted), split-halves pieces for slash
  deaths, weapon sheet (Netherite spear/sword, bow, mace, punching arm x2), projectile
  arrows x2, Elytra x2, Ender Pearl, Wind Charge, Firework Rocket, FX (slash arc, impact
  flash), particles (pixel/star/puff), board squares/frame/brick, highlights (selected,
  last-move, legal move, legal capture, check), UI buttons x4, logo, banners, launcher
  icons (7 densities), bitmap glyphs. 79 atlas regions (1024x512). `tools/generate_audio.py`
  synthesizes 32 original WAVs incl. a seamless ambient loop.
- **2026-12-09 (M2):** Rules engine delivered & hardened: castling with full validation,
  en passant incl. discovered-check FEN positions, SAN disambiguation, repetition via
  Zobrist, 50-move, insufficient material, resignation (`resign`/`resignedSide`,
  `GameStatus.RESIGNED`). **137 rules tests green.**
- **2026-12-09 (M3):** AI delivered: negamax, alpha-beta, iterative deepening with
  time/depth limits, quiescence, TT, move ordering, PSTs, mobility, king safety.
  `AiPlayer.chooseMove(Position, difficulty)` searches a copy (thread-safe for UI offload).
  **165 tests green** (incl. mate-in-one both colors).
- **2026-12-09 (M4):** Animation engine delivered. `MoveAnimator` builds per-piece
  timelines (pawn hop/spear lunge/sword-slash split death, knight L-jump mace squash,
  bishop bow-to-arrow transform flight, rook hop / spear lunge / Ender Pearl teleport /
  Pearl-Catch-Mace dive, queen Elytra+Firework flight & mace dive, king run/punch,
  castling Wind Charge + rook-underneath, promotion golden transformation). Mover is
  committed to state **before** animating; `hiddenStateSquares()` hides the post-move
  squares from the board so visuals and state never double-draw. **Skip equals playback
  bit-for-bit** (tested from t=0 and mid-animation). White/Black structural parity asserted
  for all move families. **746 tests green.**
- **2026-12-09 (M5/M6):** App layer delivered. `GameController` (Choreographer frame loop,
  off-thread bot searches with generation guard, event-to-audio/haptics/particles/shake
  routing), strict top-down fixed White-bottom orientation, tap input with legal targets
  + capture brackets, skip-on-tap during animations, HUD (captured trays, move history,
  turn chip, check flash), promotion modal with transformation animation, result overlay
  with victory/defeat/draw artwork, autosave/resume, full settings page, bot setup
  (side + difficulty), menu with animated ember backdrop. **821 tests green** including
  a 36-game pseudo-random soak validating every animation build + FEN-exact save/restore.
  Asset cross-check (`qa/check_assets.py`) green (105 references).
- **2026-12-09 (M7):** APK built offline via `tools/build_apk.sh`:
  - `aapt2 compile`/`link` (AndroidManifest with `package="com.chesscraft.app"`,
    `-0 png -0 wav` to keep pixel art uncompressed), Kotlin 1.9.25 jvm-target 11,
    d8 min-api 26, re-zip with manifest at root, apksigner **v2+v3** (standard Android
    *debug* key — no invented credentials), `apksigner verify` OK.
  - **`releases/ChessCraft-v1.0-debug.apk` — 1,801,844 bytes,**
    **SHA-256 `7e5469146ceff17858108d91fe295dc02590eff4d34ca0c41c7d22e75ab96986`.**
  - `androguard` validates: package `com.chesscraft.app`, `minSdk 26` / `targetSdk 34`,
    launcher `MainActivity`, **zero permissions**, 87 assets
    (53 sprites + 32 WAV + atlas + JSON + fonts... see APK listing for exact contents).

## 5. Known Limitations & Notes
- Debug-key signature only; no release keystore is fabricated (by policy).
- No emulator/adb in the build sandbox: runtime correctness is backed by 821 JVM tests,
  static GL/Android review, APK structural verification, and software QA renderings of the
  exact draw calls (see `docs/qa/`). The first on-device run may surface purely cosmetic
  issues.
- Board orientation fixed White-bottom; en-passant death renders at the captured pawn's
  square (tested).
- `minSdk 26`, portrait phone layout; tablets use the same layout scaled up.
- No network code anywhere, by design.

## 6. Postmortem — "App not installed" on Galaxy A55 5G (Android 15), 2026-12-09
**Symptom.** The v1.0 APK (`releases/ChessCraft-v1.0-debug.apk` as committed at `b493a95`)
would not install on a Samsung Galaxy A55 5G running Android 15. Android 15 repeatedly
showed "App not installed". This was the *first* release; signature-vs-previous-install and
version-downgrade causes were deprioritized (no prior install existed; `com.chesscraft.app`
matched no known conflicting package).

**What was ruled out (with evidence).**
- Signature validity: `apksigner verify --print-certs` passes — Signer #1 certificate
  DN `CN=Android Debug, O=Android, C=US` (standard debug key), SHA-256 digest
  `483f475dbcbac2caf73cfe0bf639a73cbceb16c4f39245babc048daec3c0fbf1`. Verification
  proves the signature is *internally* valid — it says nothing about PackageManager
  install-time acceptance, and was never sufficient evidence.
- Package metadata: `aapt2 dump badging` reports package `com.chesscraft.app`,
  versionCode 1 / versionName 1.0, minSdk 26 / targetSdk 34, launcher
  `com.chesscraft.app.MainActivity`, **zero permissions**, portrait, compileSdk 34.
- dex validity: `classes.dex` magic `dex\n038\0`, d8 output for min-api 26.
- Manifest/asset integrity, absence of duplicate entries, CRCs: all clean.

**Root cause (proven, not guessed).** The original offline pipeline re-packed the merged
archive with a generic zip tool after `aapt2 link` and `d8`. That step **re-compressed
`resources.arsc`** (it must be stored *uncompressed*) and **destroyed the 4-byte
alignment of every STORED entry**. Concretely, on the shipped APK:
- `resources.arsc`: stored DEFLATED at data offset 1065451 (mod 4 = 3). Android 11+ (API 30+)
  PackageManager strictly requires `resources.arsc` to be uncompressed and 4-byte aligned;
  when it is not, the install is rejected with "App not installed".
- ~30 additional STORED entries (the uncompressed PNG/WAV assets) had data offsets not
  divisible by 4.
- This is why `apksigner verify` passed while the device refused to install: signing happens
  over the bytes as packed, so a structurally invalid-for-installation archive can be a
  perfectly validly-signed archive.

**Fix.** The pipeline was corrected rather than the symptom worked around:
- New `qa/pack_apk.py` replaces the generic re-zip. It merges the `aapt2` base APK with the
  d8 `classes.dex` **preserving aapt2's base layout**, keeps `resources.arsc` STORED and
  4-byte aligned (offset 9836 on the shipped build), and aligns every STORED entry to 4
  bytes (4096 for `.so`) using padded `0xD935` extra fields.
- New `qa/verify_apk.py` is a strict structural verifier run on **both** the unsigned and
  the signed APK at the end of `tools/build_apk.sh`: CRC-32 of every entry, `resources.arsc`
  stored + 4-aligned, STORED-entry alignment, manifest/dex presence and magic, duplicates,
  encryption and streaming descriptors. Exit 1 fails the build.
- `tools/run_tests.sh` no longer hard-codes the cache toolchain path (falls back to
  `/tmp/toolchain`); new `tools/setup_toolchain.sh` reproduces the whole offline toolchain
  (npm `minapk` / `aaptjs3` / `kotlin-compiler`, pip `jdk4py==21.0.13.1` +
  `androguard==4.1.4`).
- No package rename, no feature removal, no minSdk change, no credential fabrication.

**Result.** Rebuilt `releases/ChessCraft-v1.0-debug.apk`:
1,887,860 bytes, SHA-256 `b760bc20225fc755b0e2ea5d5b52f63b9d18523af626e7adfa0558672db65e80`,
v2+v3 signing only, 95 entries, `qa/verify_apk.py` OK, `aapt2 dump badging` consistent.
**On-device acceptance (final).** On 2026-12-09, after the fix was built and delivered, the
user installed `releases/ChessCraft-v1.0-debug.apk` on the Samsung Galaxy A55 5G (Android 15)
and confirmed the app installs and launches successfully (menu reachable, BOT/friend games
startable). This closes the install-failure report. Note: the build sandbox itself has no
adb/emulator, so this confirmation came from the user's physical device.

**Verification after the fix.** Full JVM suite re-run and green (821 passed / 0 failed);
asset cross-reference re-run and green (106 references, 79 atlas regions, 32 audio files).

## 7. Postmortem — Pawn capture crashes the app on Galaxy A55 5G (Android 15), 2026-12-09
**Symptom.** After the APK-install fix landed, the user reported that the game runs
(menus, boards, BOT/friend games) but **whenever a pawn captures any piece, the app
crashes immediately upon the capturing tap** — before any movement, Netherite Sword
slash, sprite-splitting, particles, or other capture animation becomes visible. Reported
for both colors and against every capturable piece type.

**What was ruled out (with evidence).**
- Chess engine: all legal-move generation, capture legality and `applyMove` paths are
  exercised by the 821-test suite (perft, rules, AI, soak) — green before and after.
- Click-match logic: `selectedMoves.firstOrNull { it.to.index == tapped }` is pure list
  selection; verified by the new regression suite's tap-replay harness.
- `game.applyMove` non-IAE exceptions: none observed across the capture battery; the
  commitMove IAE guard cannot mask a crash (the process died, it did not swallow).
- Dex integrity: `androguard` disassembled `MoveAnimator.splitIntoHalves` and
  `PieceSprites` in the shipped `classes.dex` — faithful to source.
- Audio/haptics/particles/settings: all guarded or no-op on failure; not reachable before
  the first visible frame.
- Atlas contents: every named region referenced by pawn-capture timelines exists in
  `chesscraft_atlas.png`/`.json` (verified programmatically).
- **APK packaging anomaly (fixed anyway):** all 95 entries in the previously shipped APK
  carried unix external mode **0** (`aapt2` emits 0644). `qa/pack_apk.py` now writes
  `0o100644` external attrs and `qa/verify_apk.py` rejects entries without regular-file
  unix modes. This was a real packaging defect, unrelated to the crash.

**Root cause (proven).** `PieceSprites.pieceHalf(piece, half)` built the half-piece atlas
region name as `"${piece(piece)}_$half"` while callers passed `half` = `"_left"` /
`"_right"`, producing **`piece_black_pawn__left` / `piece_black_pawn__right`** (double
underscore). The atlas only contains single-underscore names
(`piece_black_pawn_left`). `Fx/DrawSprite` → `Atlas.region("piece_black_pawn__left")`
therefore threw `IllegalArgumentException` on the **GL render thread on the first frame
after the capture tap** — after the state commit and scene publish but before any pixel
of the animation was drawn — taking the process down. This is why *every* pawn capture
crashed, for both colors, against every captured piece type, and why non-pawn captures
(which never call `splitIntoHalves`) were unaffected.

This is also why `apksigner verify` and even `aapt2`-install checks pass: the APK was
well-formed; the renderer asked for a sprite that does not exist.

**Regression test that proves it.** New `PawnCaptureTest` (core/src/test) replays the
exact click pipeline (`legalMovesFrom` → tap-match by destination index → `applyMove` →
`hiddenStateSquares` → `MoveAnimator.build` → per-tick playback + skip()) across 21
scenario FENs (both colors × pawn/knight/bishop/rook/queen captures × edges/ranks/en
passant/promotion captures) plus consecutive captures in one game and a full-capture-family
"every emitted sprite name exists in the shipped atlas" sweep. Running it against the
pre-fix source failed with exactly the missing halves
(`piece_black_pawn__left` …); after the fix it passes (1,534 total assertions green).

**Fix.**
- `PieceSprites.pieceHalf` normalizes to a single underscore (accepts "left"/"right" and
  legacy "_left"/"_right"); call sites pass bare "left"/"right".
- No behavior change to the intended Netherite Sword → slash → split-into-halves →
  slide-and-fade animation; it is fully intact and now reachable.
- `qa/verify_apk.py` gained a central-directory external-attributes walk (unix regular
  file type + non-zero mode); the build fails if packing ever emits unreadable entries.

**Result.** Rebuilt `releases/ChessCraft-v1.0-debug.apk`: 1,887,860 bytes, SHA-256
`48ae7b76c68d5601dd3a26958104232c570ceb8b1de75d2124e74158f403257f`, two consecutive clean
builds byte-identical, v2+v3 debug signature (same key — installs as an update over the
previous build without uninstall/data loss), `qa/verify_apk.py` OK on unsigned and signed,
`apksigner verify` OK, all 1,534 JVM tests green, `qa/check_assets.py` green.
**On-device re-verification not yet performed** — no adb/emulator in this environment;
the first pawn-capture attempt on the Galaxy A55 is the acceptance test. If the crash
persists, the next datum is the device's stack trace (`adb logcat`).

## 8. Cross-piece stability audit (bishop/queen/knight captures & movement) — 2026-12-09
**Symptom report.** After the pawn-capture fix shipped untested, the user reported on the
Galaxy A55 5G (Android 15): bishop captures crash; queen movement crashes intermittently
even without capturing; knight captures crash intermittently. Treated as a probable shared
gameplay-execution-infrastructure defect (intermittent, cross-piece, capture-heavy), not as
three independent piece bugs.

**Investigation (static + automated, no device available in the sandbox).**
- Full audit of the shared execution pipeline every piece uses: `GameController` (input →
  validation → commit → animation), `BoardGLSurfaceView`/`ChessRenderer`/`SpriteBatch`/
  `Atlas` (GL draw), `AnimationTimeline`/`AnimationTimeline.update`, `ParticleSystem`,
  `MoveAnimator` (all eight builders), bot search thread, save/restore, audio, lifecycle.
- Sprite-name sweep across the whole codebase vs the shipped atlas: every sprite literal
  and every sprite produced by simulation exists; the earlier 6 flagged names were
  confirmed non-sprite sound/settings keys (false positives). The pawn-fix class of defect
  (missing atlas region → GL-thread IAE) is fully exhausted.
- Static review confirmed these lifecycle/threading defects (each could produce stray
  crashes or corrupted matches, none required the attacker×victim combination):
  1. `restartMatch()` (and `start()`) never reset the active animation timeline, hidden
     squares, queued/pending promotion, or bot state — a stale timeline could keep running
     on the reset board, and a queued promotion could fire into the fresh match.
  2. `detach()` (menu teardown) did not invalidate pending bot results — a search that
     completed after the user left could still commit a move on the detached screen and
     rewrite the autosave. `detach()` now bumps the generation counter.
  3. The per-frame pipeline (`Choreographer` callback), `MoveAnimator.build()` and the
     bot search/fallback ran with no last-resort recovery — any exception there killed the
     process with no diagnostic trace (indistinguishable from the reported intermittent
     crashes, and thread-dependent: the bot runs off the UI thread).
- `MoveAnimator` itself contains no crash class for any of the reported combinations: all
  sprite names resolve, tweens require positive durations and targets exist, and the
  event/particle/timeline machinery is exception-free for legal positions (now proven by
  the stress suite).

**Fixes shipped (smallest robust changes; no animation removed, nothing hidden).**
- `GameController.start()`: resets active timeline, hidden squares, queued/pending
  promotion, awaiting-promotion flag, last-move info and bot state; hides the promotion UI.
  Restarting or resuming a match can no longer inherit animation state.
- `GameController.detach()`: bumps the generation counter so in-flight bot results are
  discarded.
- `GameController.frame()`: the frame callback can no longer kill the process; on failure
  the timeline is dropped, the trace is persisted via `CrashReporter.recordRecovered`, and
  rendering continues. The chess state is always committed before animations run, so the
  game remains coherent.
- `GameController.commitMove()`: animation-build failure is caught — the move stands, the
  trace is persisted, the HUD refreshes, bot scheduling continues.
- `GameController.scheduleBotMove()`: bot search runs under `runCatching`; on failure the
  trace is persisted and a deterministic legal fallback move is played instead of killing
  the process; if a fallback is impossible the match ends normally.
- New `CrashReporter` (Application-level): any fatal exception on any thread is persisted
  to `chesscraft_crash.log` together with all thread stacks **before** delegating to the
  previous handler — the process still dies (nothing suppressed), but the full trace
  survives. Non-fatal recovered failures are appended to the same log.
- `MainActivity`: on next launch, if a trace exists it is shown in a dialog with
  COPY REPORT / CLEAR, so the user can share it without adb.

**Regression coverage added (`PipelineStressTest`, both colors, both modes' shared path).**
- 100-scenario attacker×victim capture matrix (every attacker type PAWN..KING × every
  victim type PAWN..QUEEN × White/Black), asserting legality, capture semantics, timeline
  completion, event well-formedness and that **every sprite the animation emits exists in
  the shipped atlas**.
- 80 combat-biased random legal games (72% capture preference, castling preferred when
  legal): every ply builds and completes its timeline; per-tick sprite sweep vs atlas;
  skip-vs-full-playback bit equality sampled every few plies; save/restore FEN fidelity at
  sampled plies and at game end. Castling, promotion, en passant exercised organically.
- 20 positions × 3 bot difficulties hammering the exact off-thread search path (asserts a
  legal move comes back); impact-burst particle-pool saturation test.
- Total suite now **29,387 assertions, 0 failures** (includes all prior suites).

**Honest status.** The reported on-device crashes remain **unproven by this sandbox** — no
adb/emulator is available here. What changed: (i) every statically reachable crash vector
is now either eliminated or survives-and-records; (ii) the exact animation paths the user
hits (all pieces, both colors, every capture kind, consecutive moves, both modes) are
exercised end-to-end in the regression suite with no failure; (iii) the next occurrence on
the Galaxy A55 will be captured in full by `CrashReporter` and shown in-app on next launch —
a "COPY REPORT" tap is all the user needs to share it. Physical-device acceptance of the
bishop/queen/knight reports is still owed and is listed under limitations.
