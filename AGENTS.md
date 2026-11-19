# AGENTS.md

## Project

Android assistant for the physical board game "Уголки" (Corners): Kotlin + Jetpack Compose, `minSdk 26`, `targetSdk`/`compileSdk 34`. It will listen to Russian speech, maintain an 8x8 position, compute the user's best reply locally, and speak it through TTS. MVP scope is the standard 3x3 setup only; presets and the position editor are deliberately deferred.

The app is built from the command line; there is no Android Studio setup.

## Commands

- `./gradlew test` — all JVM unit tests (fast; engine only).
- `./gradlew testDebugUnitTest --tests 'com.ugolki.assistant.engine.UgolkiEngineTest.testInitialMovesCount'` — a single test.
- `./gradlew assembleDebug` — APK at `app/build/outputs/apk/debug/app-debug.apk`.
- `./android_sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk`
- `./android_sdk/platform-tools/adb devices -l` — the target is a Poco M3 Pro 5G (`M2103K19PG`), MIUI 14 on Android 12/13.
- `./android_sdk/platform-tools/adb logcat` — no Android Studio log window is available.

Toolchain quirks:

- `./gradlew` is a custom bash script that execs the vendored `gradle-dist/bin/gradle`; it does not use `gradle/wrapper/gradle-wrapper.jar` even though wrapper files exist.
- The Android SDK is vendored at `android_sdk/`; `local.properties` points there and is machine-specific.
- Kotlin 1.9.23, AGP 8.3.2, Compose compiler 1.5.11 are pinned; JVM target is 17 and Gradle runs on JDK 21. Bump Kotlin and the Compose compiler together.
- Git is initialized on `main`; `.gitignore` excludes `build/`, `.gradle/`, `android_sdk/`, `gradle-dist/`, `gradle_home/`, `tmp_home/`, and `local.properties`.

## Engine (pure JVM code)

`app/src/main/kotlin/com/ugolki/assistant/engine/` must stay free of Android imports so it remains testable with `./gradlew test`.

Board indexing: `sq = row * 8 + col`, `0 = a1` (bottom-left), `63 = h8`; `row = sq / 8`, `col = sq % 8`. White's home is a1-c3, Black's is f6-h8. In user-facing coordinates the agreed rule is: row 1 is nearest the user, column 1 is the user's left; the user's home is rows 1-3 / columns 1-3 and the opponent's is 6-8 / 6-8. Keep engine coordinates canonical; seat/orientation transforms belong at the UI/voice boundary.

Create positions with `Board.empty()` or `Board.initial()`; `Board()` is empty now, and passing an `IntArray(64)` no longer auto-fills the standard setup. `Move.path` is the full chain including the origin: `[from, to]` for a step and `[from, ..., to]` for a jump chain.

Authoritative reference: `antonmedv/damka`, specifically **`src/corners/`** (mailbox board, movegen, eval, search, TT, status). Do not port `src/engine/` — that is Russian checkers, a different game. Clone to `/tmp/opencode/damka` when needed; the corners sources run under Node 22 with `--experimental-strip-types` without `npm install`.

Rules to match (confirmed against the reference):

- 8x8 board, all 64 squares; 9 men per side in a 3x3 corner.
- A step is to any of the four orthogonal empty neighbours; backward steps are legal.
- A jump goes over an adjacent man of either colour onto the empty square directly beyond; chains are allowed, and the player may stop at any landing square.
- White (bottom-left) moves first. If White fills its target, Black gets one answer; if Black also fills, it is a draw.
- From ply 80 (40 moves each), a man left in its own home loses; if both sides still have a man at home at that point, it is a draw. From ply 160 the count in the targets decides. A side with no legal move loses.
- No captures, no kings, no repetition rule.

Perft from the initial position (movegen only, no terminal cutoff): **12, 144, 2784, 53824, 1135552** at depths 1-5. The exact 12 opening moves and other gold positions are in the reference tests; use them as fixtures. Reference search with TT cleared and budget 0: depth 4 -> `b2-d2`, score 5; depth 5 -> `c2-c4`, score 395. Best-move ties may differ; compare scores at fixed depth.

## Known gaps (next stages)

- The engine still assumes fixed 3x3 homes (`WHITE_HOME` / `BLACK_HOME`, `resetStandard`, target-distance tables). Make zones and counts config-driven before adding 3x4, 4x4, triangle, or the position editor.
- `UgolkiEngine` already searches on a private copy of the board, but still has no time budget, deep cancellation, TT, PVS, killers, or history. These belong to the next engine stage.
- Cancellation is checked only between iterative-deepening iterations, not inside a deep negamax subtree.
- `Board.resetStandard()` remains a fixed 3x3 setup; there is no zone model yet.
- No voice/parser/FGS code exists yet. The manifest declares permissions but no service.

## Product and voice constraints (agreed, not visible in code)

- All user-facing text and TTS phrases are Russian.
- Speech uses row then column, each 1-8. Accept both `6 1 6 2` and two-digit tokens such as `61 62` (split into digits), and validate candidate interpretations against legal moves.
- V1 listens to the user only. The user says both their own move and the opponent's move, always in the user's coordinate frame. No speaker diarization and no opponent-perspective inversion.
- Primary input is push-to-talk (screen button and/or headset media button); continuous listening is an optional mode, not the default. Android `SpeechRecognizer` stops on silence and needs restarts.
- Recognition: system `SpeechRecognizer` with Russian, offline language pack preferred; network fallback is allowed. The engine itself is always offline.
- TTS goes to the earbud only. Without a headset use silent mode (screen + vibration); never speak the suggested move through the speaker in the opponent's presence. Half-duplex: stop the recognizer while TTS speaks.
- Android 12+/14: starting a microphone foreground service is restricted. The service will need `android:foregroundServiceType="microphone"` plus `FOREGROUND_SERVICE_MICROPHONE`, and must be started while the app is visible. MIUI battery/autostart behaviour is a known risk; test on the Poco early.
- The app must track the physical board, not the engine's intention: a suggested move and the move the user actually played are separate states.

## Repo state

- `MainActivity` is still a placeholder; there are no Compose screens yet.
- Engine JVM tests cover the opening move list, four-direction steps, jump chains, perft, evaluator gold scores, status rules, search scores, and board immutability; keep them green.
- `testInstrumentationRunner` is set, but there are no `androidTest` dependencies.
- `app/proguard-rules.pro` exists but is effectively empty; release minification is disabled.
- `material-icons-extended` accounts for much of the ~26 MB debug APK.
