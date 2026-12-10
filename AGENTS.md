# AGENTS.md

## Project

Android assistant for physical board games: **Уголки** (Corners), **Шахматы**
(chess) and **Шашки** (8x8 draughts). Kotlin + Jetpack Compose, `minSdk 26`,
`targetSdk`/`compileSdk 34`. The app tracks a position, the user enters the
opponent's moves (tap, text, voice or blind taps), and the app plays the user's
side automatically with a local engine. Voice input, Russian TTS, blind input,
persistence, settings, presets and a position editor are implemented. All
user-facing text and speech are Russian.

The app is built from the command line; there is no Android Studio setup.

## Commands

- `./gradlew test` — all JVM unit tests (engine, sessions, parsers, drafts, ViewModel, voice), debug and release variants.
- `./gradlew testDebugUnitTest --tests 'com.ugolki.assistant.engine.UgolkiEngineTest.testInitialMovesCount'` — a single test.
- `./gradlew assembleDebug` — APK at `app/build/outputs/apk/debug/app-debug.apk` (~73 MB).
- `./gradlew :app:exportApk` — copies the debug APK to `apk/ugolki-debug.apk` (override with `-PapkExportDir=...`).
- `./gradlew connectedDebugAndroidTest` — installs both APKs on the connected phone and runs the instrumented tests (`EngineBenchmarkTest`, `StockfishBenchTest`, `DraughtsSessionBenchTest`, `DraughtsSpikeTest`, Compose `SettingsScreenTest` and `GameScreenTest`).
- `./android_sdk/platform-tools/adb logcat -d -s UgolkiBench:I` — benchmark lines from the corners test.
- `./android_sdk/platform-tools/adb install -r -t app/build/outputs/apk/debug/app-debug.apk` (the `-t` also allows test-only APKs).
- `./android_sdk/platform-tools/adb devices -l` — the target is a Poco M3 Pro 5G (`M2103K19PG`, `camellian_p_global`), MIUI 14 on Android 12/13.
- `./android_sdk/platform-tools/adb logcat` — no Android Studio log window is available.

Toolchain quirks:

- `./gradlew` is a custom bash script that execs the vendored `gradle-dist/bin/gradle`; it does not use `gradle/wrapper/gradle-wrapper.jar` even though wrapper files exist.
- The Android SDK is vendored at `android_sdk/`; `local.properties` points there and is machine-specific.
- Kotlin 1.9.23, AGP 8.3.2, Compose compiler 1.5.11 are pinned; JVM target is 17 and Gradle runs on JDK 21. Bump Kotlin and the Compose compiler together.
- Chaquopy 3.11 builds the Python environment. `local.properties` must contain `buildPython=<path to Python 3.11 with pip>`; otherwise Chaquopy falls back to a default and the build may fail. `numpy` and `loguru` are installed by pip for py-draughts.
- Only `arm64-v8a` is packaged (`abiFilters`): Stockfish and the Python environment are built for the phone, not the emulator. Add `x86_64` if an emulator is needed.
- Git is initialized on `main`; `.gitignore` excludes `build/`, `.gradle/`, `android_sdk/`, `gradle-dist/`, `gradle_home/`, `tmp_home/`, and `local.properties`.
- MIUI blocks ADB installs while the phone is locked (`INSTALL_FAILED_USER_RESTRICTED`, even though the real cause is the keyguard); the phone must also be unlocked when the MIUI install confirmation appears. Keep "Install via USB" / "USB debugging (Security settings)" enabled before `connectedDebugAndroidTest`. `android.injected.androidTest.leaveApksInstalledAfterRun=true` in `gradle.properties` keeps both APKs installed after the run. If an APK is missing, reinstall with `adb install -r -t app/build/outputs/apk/debug/app-debug.apk`. If UTP refuses the test APK, install both manually and run `adb shell am instrument -w -r com.ugolki.assistant.test/androidx.test.runner.AndroidJUnitRunner`.

## Package layout

```
engine/    Corners rules, move generation, evaluation, search — pure JVM
game/      Seat, coordinates, common GameSession, MoveParser, drafts — pure JVM
games/     core plugin interfaces + corners/, chess/, draughts/ implementations
ui/        Compose screens, GameViewModel, board, editor, settings, theme
voice/     SpeechRecognizer/TTS wrappers, blind-input state machine, phrases
data/      Preferences DataStore repository and saved-rules restore
python/    vendored py-draughts (app/src/main/python)
jniLibs/   libstockfish.so (arm64-v8a)
```

`engine/`, `game/`, `games/core/` and the pure parts of `voice/` must stay free
of Android imports so `./gradlew test` can run them on the JVM.

## Corners engine (pure JVM)

Board indexing: `sq = row * 8 + col`, `0 = a1` (bottom-left), `63 = h8`;
`row = sq / 8`, `col = sq % 8`. White's home is a1-c3, Black's is f6-h8. In
user-facing coordinates the agreed rule is: row 1 is nearest the user, column 1
is the user's left; the user's home is rows 1-3 / columns 1-3 and the
opponent's is 6-8 / 6-8. Keep engine coordinates canonical; seat/orientation
transforms belong at the UI/voice boundary.

Create positions with `Board.empty()` or `Board.initial()`; `Board()` is empty.
`Board` keeps its cells private: read with `get`/`snapshot`, mutate with `set`
(which also updates the incremental Zobrist key and man counts), and use
`key()` for transpositions. `Move.path` is the full chain including the origin:
`[from, to]` for a step and `[from, ..., to]` for a jump chain.

Zones are config-driven through `GameRules`: `GameRules.STANDARD` is the 3x3
start, `GameRules.fromHomes(whiteHome, blackHome, menPerSide)` builds anything
else, and `rules.initialBoard()` places the men. `RulesPresets` exposes 3x3
(standard), 3x4, 4x4 and triangle; the editor creates `GameRules.CUSTOM_ID`
rules from an arbitrary board. `Evaluator` and `GameStatus.checkStatus` take the
rules object (the evaluator owns its rules; `UgolkiEngine` exposes them as
`rules`). Do not reintroduce global target/corner tables.

Search (`UgolkiEngine`) is negamax + PVS + iterative deepening, with a
transposition table, killers/history, cost-gain ordering, and `timeBudgetMs`.
The production default is `DEFAULT_TIME_BUDGET_MS = 1500`; pass
`timeBudgetMs = 0` for a deterministic fixed-depth search (tests do this).
Fixed-depth mode clears the TT first so a deeper earlier search cannot leak its
scores into a gold comparison; time-budgeted searches keep the table warm.
`SearchResult` carries `nodes`, `elapsedMs`, and `ttHits`. Cancellation and the
deadline are checked every 2048 nodes inside the tree, not only between
iterations. `PackedMoveGenerator` is the allocation-free move path used by
search; `MoveGenerator.generateLegalMoves` is for tests/UI and keeps full paths.

Poco M3 Pro 5G baseline (Android 13, MIUI 14): perft depth 4 is 53,824 nodes in
~170 ms; fixed depth 4 and 5 take ~1,000 and ~6,700 nodes (70-210 ms) and
reproduce scores 5 / 395; a 1500 ms budget reaches depth 8-9 with ~1.2M nodes
(sometimes depth 9, sometimes only 8), and 3000 ms reaches depth 9 with ~2M
nodes. Treat these as ballpark numbers: MIUI background load moves the depth
reached at a fixed budget.

Authoritative reference: `antonmedv/damka`, specifically **`src/corners/`**
(mailbox board, movegen, eval, search, TT, status). Do not port `src/engine/` —
that is Russian checkers, a different game. Clone to `/tmp/opencode/damka` when
needed; the corners sources run under Node 22 with `--experimental-strip-types`
without `npm install`.

Rules to match (confirmed against the reference):

- 8x8 board, all 64 squares; 9 men per side in a 3x3 corner.
- A step is to any of the four orthogonal empty neighbours; backward steps are legal.
- A jump goes over an adjacent man of either colour onto the empty square directly beyond; chains are allowed, and the player may stop at any landing square.
- White (bottom-left) moves first. If White fills its target, Black gets one answer; if Black also fills, it is a draw.
- From ply 80 (40 moves each), a man left in its own home loses; if both sides still have a man at home at that point, it is a draw. From ply 160 the count in the targets decides. A side with no legal move loses.
- No captures, no kings, no repetition rule.

Perft from the initial position (movegen only, no terminal cutoff): **12, 144,
2784, 53824, 1135552** at depths 1-5. The exact 12 opening moves and other gold
positions are in the reference tests; use them as fixtures. Reference search
with TT cleared and budget 0: depth 4 -> `b2-d2`, score 5; depth 5 -> `c2-c4`,
score 395. Best-move ties may differ; compare scores at fixed depth.

## Game layer, plugins and UI

`game/` is pure JVM: `Seat` maps the user frame to engine squares (for Black
`engineSq = 63 - userSq`, for White they coincide); `GameSession` owns a corners
position; `MoveParser` accepts `b2 b4`, `b2-b4`, `b2 → b4`, Cyrillic files,
`6 1 6 2`, `61 62`, Russian number words and filler words, with typed errors.
`ChessPositionDraft` and `DraughtsPositionDraft` build and validate editor FENs;
`PositionDraft` does the same for corners.

`games/core/` defines the seam between the shared UI and each game:
`GamePlugin` (session start/restore, engine, parser, notation, speech, target
cells, presets, level), `GameSessionPort`, `EnginePort`, `GamePosition`,
`UiMove`, `PieceView`, `GameId`, `SavedGameState`. `GameMenu.items()` lists all
three games; all are `available = true`.

`ui/GameViewModel` owns the current plugin/session, settings, cancellable
search, `positionVersion` to drop stale results, voice/TTS state and blind
input. Auto-play is the product decision: whenever it is the user's turn, the
ViewModel searches with the current budget and applies the result. There is no
hint button. Undo removes the engine move together with the preceding opponent
move and returns the turn to the opponent. While the engine searches, text
input is disabled; tapping the board can still play a manual move and cancel
the search.

The header is the game selector: the game name plus a **thin chevron** (not a
filled icon) opens a near-black dropdown (`0xFF0E0E0E`) with a yellow
`MaterialTheme.colorScheme.primary` dot before each game name. The screen keeps
the move as `b2 → d4`; TTS says `бэ два — дэ четыре`.

`ui/PositionEditor` switches between Уголки / Шахматы / Шашки. The corners tab
edits a board and derives custom rules; the chess tab edits pieces, user side,
first move and castling rights and emits FEN; the draughts tab edits men/kings
on dark squares and emits py-draughts FEN (`W:W...:B...`). Chess castling is
written to FEN only when the king and rook actually stand on their home
squares.

## Games

### Шахматы

Rules and FEN/PGN are handled by chesslib (`com.github.bhlangonijr:chesslib`);
search is Stockfish, executed as a separate process from
`nativeLibraryDir/libstockfish.so` over UCI. The binary is packaged with
`useLegacyPackaging = true` because Android must extract it to an executable
file. One process per service, guarded by a `Mutex`; a dead process is restarted
on the next search. `ChessLevels` maps levels 1-5 to a single monotone ladder:
Skill Level 0/5/10/15/20 plus a search depth cap of 1/2/4/unlimited/unlimited.
`UCI_LimitStrength` is always `false` and `UCI_Elo` is not used (it overrode
Skill and broke the ladder). There are no random moves or budget multipliers;
the user's time budget is passed to Stockfish unchanged, and the engine's move
is applied as-is. `ChessSession` persists `startFen` and replays UCI moves. The
editor's FEN is passed through `GameStartConfig.startFen`.

### Шашки

Rules and search are py-draughts (GPL-3.0, vendored under
`app/src/main/python/draughts`) through Chaquopy. The UI exposes only 8x8
variants: `russian` (default), `brazilian`, `english`
(`DraughtsVariants.SUPPORTED_8X8`). The Python package still contains 10x10
variants; they are not reachable from the UI. `DraughtsSession` keeps a FEN,
supports chains/captures and `startFen`; `DraughtsEnginePort` passes `level` to
Python, splits the `"uci|completed_depth"` reply and runs Python calls on a
dedicated single thread. `DraughtsLevels` caps depth at 1/2/3/4/6 for levels
1-5; the shared time budget still applies.

## Voice, TTS and blind input

- Speech recognition: system `SpeechRecognizer`, `ru-RU` or `en-US` by the
  selected language, offline preferred,
  up to 5 results. The mic button and the headset play/pause button toggle
  continuous listening; after a result or an error the ViewModel restarts the
  recognizer. Android error codes are mapped to typed `VoiceError` values in
  `MoveRecognizer`, so the recovery policy is pure JVM: `BUSY` retries after
  1 s, `CLIENT` recreates the recognizer, permission loss stops voice input,
  and transient audio/network errors back off exponentially up to 5 s. The user
  says only the opponent's move, always in the user's frame. Candidates are
  validated against the session; customizable cancel/repeat commands are
  checked first. The same "contains" matching works for per-letter and
  per-digit voice commands: `VoiceCommandExpander` rewrites the recognized
  phrase (canonical file `эй, би, си, ди, и, эф, джи, аш` and rank `один`…`восемь`)
  before `resolveVoiceInput`, so the fields typed in settings work for corners,
  chess and draughts alike (multi-word commands, declensions and punctuation
  included).
- TTS: `TextToSpeech`, phrases are configurable in settings. The speech
  language follows the selected interface language (`ru-RU` / `en-US`).
  Speech goes to a headset only unless "speak through the phone speaker" is enabled;
  the speaker button mutes for the session. A queue keeps phrases from cutting
  each other off; `speakNow()` interrupts it. Every phrase has a unique
  utterance id, its own callback and a watchdog (10-30 s by text length), so a
  missing `onDone` cannot freeze the queue. Half-duplex: the recognizer is not
  started while TTS speaks or while phrases are queued, and resumes after the
  last phrase. `SpeechRecognizer` may only be called from the main thread (its
  `checkIsCalledFromMainThread` throws otherwise), while TTS callbacks arrive
  on a binder thread — `SpeechOutput` re-posts them to the main looper and
  `MoveRecognizer` marshals every call to the main thread. After a phrase the
  ViewModel also arms a short retry and a 20 s "no callback" watchdog so a lost
  start cannot leave the mic off forever.
- Foreground service: `VoiceForegroundService` (type `microphone`) runs while
  voice input is active, holds a `PARTIAL_WAKE_LOCK` and shows a low-importance,
  silent notification with a "Выключить" action. The notification is not
  `ongoing`, so it can be swiped away; the service and microphone keep running
  (MIUI behavior must be verified on the Poco). Game logic and recognition stay
  in `GameViewModel`; the ViewModel talks to the service only through the pure
  `VoiceServiceController` interface, and `MainActivity` starts it only when
  the activity is visible or the service is already running (Android 14
  forbids starting a microphone FGS from the background). Permissions
  (`RECORD_AUDIO`, `BLUETOOTH_CONNECT`, `POST_NOTIFICATIONS`) are requested
  together at startup. Settings has a "Фоновая работа" section with a
  battery-optimization radio and a MIUI autostart hint.
- Headset media button: `MediaButtonController` owns a platform `MediaSession`
  (handles media buttons) that is active while voice mode is selected, not only
  while the mic listens — otherwise the first press would turn the mic off and
  the next one would go to the music player. When the activity is not focused
  (screen off, app in background), the system routes play/pause/headset-hook/
  stop keys to the session instead of `dispatchKeyEvent`; Bluetooth AVRCP
  play/pause/stop commands are handled by `onPlay`/`onPause`/`onStop`. Both
  paths go through one `toggle()` with a 500 ms de-duplication window. The
  `UgolkiMedia` log tag prints every received key/command for diagnosing a
  specific headset.
- Blind input: two full-screen halves split into eight buttons each (left
  `a…h`, right `1…8`, bottom-up). A button press picks the letter/digit and
  speaks it; the choice can be changed until the half is confirmed. A tap on
  the confirmed half (or the "Подтвердить" button, or the headset key)
  commits the current group and moves on; after the "to" rank the move is
  applied at once. Long-press on the left half cancels the input, on the
  right half repeats the last engine move. Confirmation is manual only — the
  former silence timer and `BlindApplyMode.AUTO/CONFIRM` are gone.

## Localization

- `i18n/AppLanguage` (RU/EN) and `i18n/AppStrings` with `t(ru, en)`: the English
  text lives next to the Russian at each call site. `ui/LocalStrings` is the
  Compose composition local with the current strings.
- The language is part of `GameUiState.language` and is persisted in DataStore
  (`language`). The default is English, switching to Russian only when the
  system language is Russian; Settings has a language radio. The startup
  language is read synchronously in `MainActivity.onCreate` before the first
  frame, so the loading screen never flashes Russian. `copyGeneralSettingsFrom`
  keeps the language when the game changes.
- Switching updates the UI, the TTS/recognition locale (`ru-RU` / `en-US`),
  default phrases and commands (only untouched values are replaced, custom ones
  are kept) and the active plugin immediately.
- Voice grammars accept both languages: `MoveParser` knows English number words
  and Latin files, `ChessVoiceParser`/`DraughtsVoiceParser` know English piece
  and rank words, and `VoiceCommandExpander` uses language-specific canonical
  words.
- `GameMenu.items()` order is chess, draughts, corners; the first one (chess) is
  the default game and the default editor tab.

## Persistence and settings

`data/GameRepository` uses Preferences DataStore (`ugolki_prefs`). Global
settings: input mode, TTS on/off per session, speak-without-headset, speech rate
and volume, blind confirm/timeout/apply modes, voice commands, phrases, time
budget. Per-game data (keys `game_<id>_...`): saved position (`seat`,
`boardFlipped`, `rulesId`, `startCells`, `moves`, `movesDetailed`, `startFen`),
level and time budget. The last selected game is persisted. Old corners keys
without the game prefix are migrated on read. Games with zero moves (editor
positions) restore from `startFen`; old draughts saves without `movesDetailed`
fall back to `from/to` pairs, and old chess saves that stored FEN in `rulesId`
are still accepted.

`SettingsScreen` has sections in this order: input mode, TTS, voice commands
(cancel, repeat, then letter and digit commands in two columns, half a screen
each), phrases, difficulty (chess/draughts only; corners uses the time budget),
time budget (1-10 s, per game) and "Фоновая работа" (battery-optimization
radio showing "Разрешено/Не разрешено", where tapping opens the system screen,
plus a MIUI autostart hint), plus reset-to-defaults. There is no
separate "Команды для голоса" heading: letters and digits follow the repeat
command directly. There is no piece-set choice: only the SVG Cburnett set is
used. Difficulty is applied immediately with `setLevel` and saved per game.
A "Как пользоваться" button under the header opens `HelpScreen` with
expandable sections (basics, voice input, blind input, settings and phrases).

## Tests and repo state

- `./gradlew test` — **273 JVM tests, 0 failures**. Groups: `UgolkiEngineTest`
  (22), `GameSessionTest` (10), `MoveParserTest` (16), `SeatTest` (10),
  `MoveCandidatesTest` (10), `PositionDraftTest` (14), `ChessPositionDraftTest`
  (8), `DraughtsPositionDraftTest` (7), `GameRulesCustomTest` (6),
  `NonStandardRulesTest` (13), `GameRulesRestoreTest` (5), `ChesslibSpikeTest`
  (8), `ChessPluginTest` (10), `ChessSessionTest` (17), `CornersPluginTest`
  (10), `DraughtsSessionTest` (22), `GameViewModelTest` (18), `VoiceFlowTest`
  (9), `BlindInputStateTest` (10), `SpeechTextTest` (4), `MoveEngineTest` (2),
  `ChessLevelsTest` (4), `LocalizationTest` (11).
- Instrumented: `EngineBenchmarkTest` (corners budgets/perft),
  `StockfishBenchTest` (budgets plus the 1→5 level ladder),
  `DraughtsSessionBenchTest`, `DraughtsSpikeTest`, and Compose smoke tests
  `SettingsScreenTest` (section order) and `GameScreenTest` (base screen).
- Current stage: M4 is implemented and the multi-game work (chess, draughts,
  editor, voice, persistence) is in the tree. Recent commits: `edface9`,
  `80108cd`, `537eaea`, `49a7de2`, `4d77c6f`; the working tree still has
  uncommitted changes.
- The debug APK is ~73 MB; `material-icons-extended`, Stockfish and the Python
  runtime account for most of it. Release minification is disabled.

## Known gaps

- The corners engine is single-threaded and its `TranspositionTable` is not
  synchronized; do not share one `UgolkiEngine` between concurrent searches.
- Evaluation is exactly the reference `eval.ts` (man costs + straggler +
  tempo), clamped to `EVAL_MAX = 20_000`. Earlier target-fill bonuses pushed
  the score into the mate band on large custom zones and flipped the sign in
  asymmetric positions; removing them measurably helped — self-play from the
  initial position at fixed depth 6 finishes in 84 plies where the bonus
  version sat at 12/18 men in goal after 200.
- No aspiration window, quiescence search (no captures in corners), opening
  book or endgame tables; depth comes only from the time budget.
- `PackedMoveGenerator` and `MoveGenerator` intentionally duplicate the walk
  logic; a test compares them.
- Chess and draughts depend on native/Python components and are arm64-only.
  There is no x86_64 build for an emulator.
- The foreground service keeps the process alive while the screen is off, but
  MIUI may still kill it; the app only asks for exemption from battery
  optimization. Continuous listening restarts after every recognition and is
  subject to Android/MIUI background limits.
- If the user plays a different move on the physical board than the one the app
  auto-played, the tracked position diverges; only "Новая игра" resets it.
- Draughts 10x10 variants exist in Python but are deliberately not exposed in
  the UI; `GameUiState.boardSize` still carries the generic field for future
  board sizes.
- UI appearance and the full on-device voice/engine flow are verified manually
  on the Poco; the Compose smoke tests only cover the base game screen and the
  settings order, and JVM tests do not execute Stockfish/py-draughts.

## Взаимодействие с пользователем

Все уточняющие вопросы задавать через инструмент `question` с таблицей вариантов
ответов, чтобы пользователь мог выбрать нужный вариант из списка, а не вводить
текст вручную.
