# AGENTS.md

## Project

Android assistant for the physical board game "Уголки" (Corners): Kotlin + Jetpack Compose, `minSdk 26`, `targetSdk`/`compileSdk 34`. It maintains an 8x8 position, enters the opponent's moves manually (tap or text), and plays the user's side automatically with the local engine; Russian speech and TTS come next. MVP scope is the standard 3x3 setup only; presets and the position editor are deliberately deferred.

The app is built from the command line; there is no Android Studio setup.

## Commands

- `./gradlew test` — all JVM unit tests (engine, game session, parser, ViewModel), debug and release variants.
- `./gradlew testDebugUnitTest --tests 'com.ugolki.assistant.engine.UgolkiEngineTest.testInitialMovesCount'` — a single test.
- `./gradlew assembleDebug` — APK at `app/build/outputs/apk/debug/app-debug.apk`.
- `./gradlew connectedDebugAndroidTest` — installs the app and test APK on the connected phone, runs `EngineBenchmarkTest`.
- `./android_sdk/platform-tools/adb logcat -d -s UgolkiBench:I` — benchmark lines from the instrumented test.
- `./android_sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk`
- `./android_sdk/platform-tools/adb devices -l` — the target is a Poco M3 Pro 5G (`M2103K19PG`), MIUI 14 on Android 12/13.
- `./android_sdk/platform-tools/adb logcat` — no Android Studio log window is available.

Toolchain quirks:

- `./gradlew` is a custom bash script that execs the vendored `gradle-dist/bin/gradle`; it does not use `gradle/wrapper/gradle-wrapper.jar` even though wrapper files exist.
- The Android SDK is vendored at `android_sdk/`; `local.properties` points there and is machine-specific.
- Kotlin 1.9.23, AGP 8.3.2, Compose compiler 1.5.11 are pinned; JVM target is 17 and Gradle runs on JDK 21. Bump Kotlin and the Compose compiler together.
- Git is initialized on `main`; `.gitignore` excludes `build/`, `.gradle/`, `android_sdk/`, `gradle-dist/`, `gradle_home/`, `tmp_home/`, and `local.properties`.
- MIUI blocks ADB installs while the phone is locked (`INSTALL_FAILED_USER_RESTRICTED`, even though the real cause is the keyguard); the phone must also be unlocked when the MIUI install confirmation appears. Keep "Install via USB" / "USB debugging (Security settings)" enabled before `connectedDebugAndroidTest`. UTP may leave both APKs uninstalled after the run; reinstall the app with `adb install -r -t app/build/outputs/apk/debug/app-debug.apk`. If UTP still refuses the test APK, install both APKs manually with `adb install -r -t` and run `adb shell am instrument -w -r com.ugolki.assistant.test/androidx.test.runner.AndroidJUnitRunner`.

## Engine (pure JVM code)

`app/src/main/kotlin/com/ugolki/assistant/engine/` must stay free of Android imports so it remains testable with `./gradlew test`.

Board indexing: `sq = row * 8 + col`, `0 = a1` (bottom-left), `63 = h8`; `row = sq / 8`, `col = sq % 8`. White's home is a1-c3, Black's is f6-h8. In user-facing coordinates the agreed rule is: row 1 is nearest the user, column 1 is the user's left; the user's home is rows 1-3 / columns 1-3 and the opponent's is 6-8 / 6-8. Keep engine coordinates canonical; seat/orientation transforms belong at the UI/voice boundary.

Create positions with `Board.empty()` or `Board.initial()`; `Board()` is empty. `Board` keeps its cells private: read with `get`/`snapshot`, mutate with `set` (which also updates the incremental Zobrist key and man counts), and use `key()` for transpositions. `Move.path` is the full chain including the origin: `[from, to]` for a step and `[from, ..., to]` for a jump chain.

Zones are config-driven through `GameRules`: `GameRules.STANDARD` is the 3x3 start, `GameRules.fromHomes(whiteHome, blackHome, menPerSide)` builds anything else, and `rules.initialBoard()` places the men. `Evaluator` and `GameStatus.checkStatus` take the rules object (the evaluator owns its rules; `UgolkiEngine` exposes them as `rules`). Do not reintroduce global target/corner tables.

Search (`UgolkiEngine`) is negamax + PVS + iterative deepening, with a transposition table, killers/history, cost-gain ordering, and `timeBudgetMs`. The production default is `DEFAULT_TIME_BUDGET_MS = 1500`; pass `timeBudgetMs = 0` for a deterministic fixed-depth search (tests do this). Fixed-depth mode clears the TT first so a deeper earlier search cannot leak its scores into a gold comparison; time-budgeted searches keep the table warm. `SearchResult` carries `nodes`, `elapsedMs`, and `ttHits`. Cancellation and the deadline are checked every 2048 nodes inside the tree, not only between iterations. `PackedMoveGenerator` is the allocation-free move path used by search; `MoveGenerator.generateLegalMoves` is for tests/UI and keeps full paths.

Poco M3 Pro 5G baseline (Android 13, MIUI 14): perft depth 4 is 53,824 nodes in ~170 ms; fixed depth 4 and 5 take ~1,000 and ~6,700 nodes (70-210 ms) and reproduce scores 5 / 395; a 1500 ms budget reaches depth 8-9 with ~1.2M nodes (sometimes depth 9, sometimes only 8), and 3000 ms reaches depth 9 with ~2M nodes. Treat these as ballpark numbers: MIUI background load moves the depth reached at a fixed budget.

Authoritative reference: `antonmedv/damka`, specifically **`src/corners/`** (mailbox board, movegen, eval, search, TT, status). Do not port `src/engine/` — that is Russian checkers, a different game. Clone to `/tmp/opencode/damka` when needed; the corners sources run under Node 22 with `--experimental-strip-types` without `npm install`.

Rules to match (confirmed against the reference):

- 8x8 board, all 64 squares; 9 men per side in a 3x3 corner.
- A step is to any of the four orthogonal empty neighbours; backward steps are legal.
- A jump goes over an adjacent man of either colour onto the empty square directly beyond; chains are allowed, and the player may stop at any landing square.
- White (bottom-left) moves first. If White fills its target, Black gets one answer; if Black also fills, it is a draw.
- From ply 80 (40 moves each), a man left in its own home loses; if both sides still have a man at home at that point, it is a draw. From ply 160 the count in the targets decides. A side with no legal move loses.
- No captures, no kings, no repetition rule.

Perft from the initial position (movegen only, no terminal cutoff): **12, 144, 2784, 53824, 1135552** at depths 1-5. The exact 12 opening moves and other gold positions are in the reference tests; use them as fixtures. Reference search with TT cleared and budget 0: depth 4 -> `b2-d2`, score 5; depth 5 -> `c2-c4`, score 395. Best-move ties may differ; compare scores at fixed depth.

## Game layer and UI (M2)

`app/src/main/kotlin/com/ugolki/assistant/game/` is pure JVM (no Android imports):

- `Seat` maps the user frame to engine squares: rows 1-8 near-to-far, columns a-h left-to-right, the user's home is rows 1-3 / columns 1-3. For Black, `engineSq = turned(userSq) = 63 - userSq`; for White the frames coincide. User notation is `a1`...`h8` in that frame; `Move.toUserNotation(seat)` prints `b2 → d4`.
- `GameSession` owns the tracked position: `legalMoves`, `apply`, `resolveUserMove`, `undo`, `snapshot`, `status`. It derives `sideToMove` from `plyCount` and reports a loss when the side to move has no legal moves, because `GameStatus` deliberately does not generate moves.
- `MoveParser` accepts `b2 b4`, `b2-b4`, `b2 → b4`, Cyrillic files, `6 1 6 2`, `61 62`, Russian number words and filler words, and returns typed errors. It never checks legality; the session does.
- `MoveEngine`/`UgolkiMoveEngine` is the one seam between the UI and search.

`app/src/main/kotlin/com/ugolki/assistant/ui/` holds Compose state: `GameViewModel` (session + parser + cancellable search, `positionVersion` guards stale results), `GameScreen`, `BoardView`, `GameUiState`.

Auto-play is the product decision from M2: there is no hint button. Whenever it is the user's turn, the ViewModel searches with the default 1500 ms budget and immediately applies the result; the opponent's move is what the user enters. Undo removes the engine move together with the preceding opponent move and returns the turn to the opponent, so a mistyped opponent move can be re-entered. While the engine searches, the input field is disabled; tapping the board can still play a manual move and cancel the search. `GameSession` never knows about the engine, so "suggested" and "played" remain distinct in code even though M2 auto-applies.

## Known gaps (next stages)

- The engine is single-threaded and the `TranspositionTable` is not synchronized; do not share one `UgolkiEngine` between concurrent searches.
- There is no aspiration window, no quiescence search (the game has no captures), and no opening book/endgame tables; depth comes only from the time budget.
- `PackedMoveGenerator` and `MoveGenerator` intentionally duplicate the walk logic. A test compares them; keep both or replace the list path with a conversion.
- No voice/TTS/FGS code exists yet: the engine and the game layer are wired to the UI, but the microphone service and speech are still to come.
- `GameRules` accepts arbitrary disjoint home zones, but the product MVP still exposes only the standard 3x3 setup; presets and the position editor are deferred.
- The tracked position is not persisted across process death (`seat` and the move list live only in the ViewModel).
- If the user plays a different move on the physical board than the one the engine auto-played, the tracked position diverges; only "Новая игра" resets it.

## Product and voice constraints (agreed, not visible in code)

- All user-facing text and TTS phrases are Russian.
- Speech uses row then column, each 1-8. Accept both `6 1 6 2` and two-digit tokens such as `61 62` (split into digits), and validate candidate interpretations against legal moves.
- V1 listens to the user only. With auto-play the user says only the opponent's move, always in the user's coordinate frame. No speaker diarization and no opponent-perspective inversion.
- Primary input is push-to-talk (screen button and/or headset media button); continuous listening is an optional mode, not the default. Android `SpeechRecognizer` stops on silence and needs restarts.
- Recognition: system `SpeechRecognizer` with Russian, offline language pack preferred; network fallback is allowed. The engine itself is always offline.
- TTS goes to the earbud only. Without a headset use silent mode (screen + vibration); never speak the suggested move through the speaker in the opponent's presence. Half-duplex: stop the recognizer while TTS speaks.
- Android 12+/14: starting a microphone foreground service is restricted. The service will need `android:foregroundServiceType="microphone"` plus `FOREGROUND_SERVICE_MICROPHONE`, and must be started while the app is visible. MIUI battery/autostart behaviour is a known risk; test on the Poco early.
- The app tracks the physical board. M2 auto-applies the engine's move for the user's side, so the assumption is that the user copies that move onto the board before entering the opponent's reply. A manual move (tap or text) overrides the engine while it is searching; after the engine has moved, only "Новая игра" re-syncs a divergent position.

## Repo state

- `MainActivity` hosts `GameScreen`; the app starts a game as White and the engine plays the user's side automatically. UI text is Russian.
- Engine JVM tests (22) cover the opening move list, four-direction steps, jump chains, packed/list move parity, perft, evaluator gold scores, status rules, custom `GameRules` zones, Zobrist/`snapshot`, TT storage, fixed-depth TT isolation, search gold scores, time budget, and board immutability; keep them green.
- JVM tests total 69: the 22 engine tests plus `SeatTest` (6), `MoveParserTest` (16), `GameSessionTest` (10), `GameViewModelTest` (15).
- `EngineBenchmarkTest` is the only instrumented test; it logs budgets, fixed depths, and perft under tag `UgolkiBench`.
- `gradle.properties` sets `android.injected.androidTest.leaveApksInstalledAfterRun=true`, so `connectedDebugAndroidTest` leaves both APKs installed.
- `docs/ROADMAP.md` records M0-M2 and the M3/M4 plans (voice, settings, presets, persistence).
- `app/proguard-rules.pro` exists but is effectively empty; release minification is disabled.
- `material-icons-extended` accounts for much of the ~26 MB debug APK.
