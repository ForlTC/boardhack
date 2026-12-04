package com.ugolki.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.content.ComponentName
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ugolki.assistant.data.GameRepository
import com.ugolki.assistant.ui.GameScreen
import com.ugolki.assistant.ui.GameViewModel
import com.ugolki.assistant.ui.InputMode
import com.ugolki.assistant.ui.PositionEditor
import com.ugolki.assistant.ui.SettingsScreen
import com.ugolki.assistant.ui.theme.UgolkiTheme
import com.ugolki.assistant.voice.MoveRecognizer
import com.ugolki.assistant.voice.SpeechOutput
import com.ugolki.assistant.games.chess.CHESS_STANDARD_RULES_ID
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GameStartConfig
import kotlinx.coroutines.launch

enum class Screen {
    GAME, SETTINGS, EDITOR
}

class MainActivity : ComponentActivity() {

    /** Ссылка на ViewModel для обработки аппаратных кнопок. */
    private var gameViewModel: GameViewModel? = null

    /** Вызывается после диалога разрешений: true — микрофон разрешён. */
    var onMicPermissionResult: ((Boolean) -> Unit)? = null

    private val requestPermissionLauncher = registerForActivityResult(
        RequestMultiplePermissions()
    ) { granted ->
        onMicPermissionResult?.invoke(granted[Manifest.permission.RECORD_AUDIO] == true)
    }

    /**
     * Кнопки:
     *  - «звук вниз» — только в слепом режиме: повторно назвать ход движка;
     *    в голосовом режиме громкость работает как обычно;
     *  - кнопка СТОП (play/pause) на проводных и Bluetooth-наушниках —
     *    в голосовом режиме включает/выключает микрофон.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val viewModel = gameViewModel
        if (viewModel != null) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_HEADSETHOOK,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_MEDIA_PLAY,
                KeyEvent.KEYCODE_MEDIA_PAUSE,
                -> {
                    if (viewModel.state.value.inputMode == InputMode.VOICE &&
                        !viewModel.state.value.isBlindMode &&
                        event.action == KeyEvent.ACTION_DOWN &&
                        event.repeatCount == 0
                    ) {
                        viewModel.toggleVoiceInput()
                    }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // За физической доской экран не должен гаснуть во время партии.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Python для шашек (py-draughts) инициализируется до первого моста.
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(this))
        }
        // MIUI-принудительное затемнение отключается атрибутом
        // android:forceDarkAllowed=false в теме Theme.Ugolki.
        // Голосовые зависимости: создаём один раз на активность.
        val speechOutput = SpeechOutput.create(this)
        val moveRecognizer = MoveRecognizer.create(this)
        val gameRepository = GameRepository(this)

        setContent {
            UgolkiTheme {
                val viewModel: GameViewModel = viewModel(
                    factory = GameViewModel.Factory(this)
                )
                gameViewModel = viewModel
                viewModel.speechSynthesizer = speechOutput
                viewModel.voiceRecognizer = moveRecognizer

                // Колбэки распознавания речи.
                moveRecognizer.setResultsCallback { results ->
                    viewModel.onVoiceResults(results)
                }
                moveRecognizer.setErrorCallback { error ->
                    viewModel.onVoiceError(error)
                }

                // Микрофон не разрешён — голосовой ввод выключаем сразу.
                onMicPermissionResult = { micGranted ->
                    if (!micGranted) viewModel.setVoiceEnabled(false)
                }

                val state by viewModel.state.collectAsState()
                var currentScreen by remember { mutableStateOf(Screen.GAME) }

                LaunchedEffect(Unit) {
                    // Настройки применяются к текущей партии, а не только к новой.
                    viewModel.applyLoadedSettings(
                        inputMode = gameRepository.loadInputMode(),
                        speakWithoutHeadset = gameRepository.loadSpeakWithoutHeadset(),
                        ttsSpeechRate = gameRepository.loadTtsSpeechRate(),
                        ttsVolume = gameRepository.loadTtsVolume(),
                        voiceCancelCommand = gameRepository.loadVoiceCancelCommand(),
                        voiceRepeatCommand = gameRepository.loadVoiceRepeatCommand(),
                        phrases = gameRepository.loadVoicePhrases(),
                    )
                }

                when (currentScreen) {
                    Screen.GAME -> {
                        GameScreen(
                            state = state,
                            onSquareTap = viewModel::onSquareTap,
                            onUndo = viewModel::onUndo,
                            onNewGame = { seat, rules -> viewModel.onNewGame(seat, rules) },
                            onNewGameForCurrent = { seat, rulesId, startFen ->
                                viewModel.onNewGameForCurrentGame(seat, rulesId, startFen)
                            },
                            onSetLevel = viewModel::setLevel,
                            onSwitchGame = viewModel::switchGame,
                            onBlindSelect = viewModel::onBlindSelect,
                            onBlindConfirm = { viewModel.confirmBlindInput() },
                            onBlindCancel = { viewModel.cancelMove() },
                            onRepeatEngineMove = { viewModel.repeatLastEngineMove() },
                            onToggleBlindMode = viewModel::toggleBlindMode,
                            onToggleVoice = viewModel::toggleVoiceInput,
                            onToggleTts = viewModel::toggleTts,
                            hasVoiceRecognizer = moveRecognizer.isAvailable,
                            onOpenSettings = { currentScreen = Screen.SETTINGS },
                            onOpenEditor = { currentScreen = Screen.EDITOR },
                        )
                    }
                    Screen.SETTINGS -> {
                        SettingsScreen(
                            inputMode = state.inputMode,
                            onInputModeChanged = viewModel::setInputMode,
                            speakWithoutHeadset = state.speakWithoutHeadset,
                            onSpeakWithoutHeadsetChanged = viewModel::setSpeakWithoutHeadset,
                            ttsSpeechRate = state.ttsSpeechRate,
                            onTtsSpeechRateChanged = viewModel::setTtsSpeechRate,
                            ttsVolume = state.ttsVolume,
                            onTtsVolumeChanged = viewModel::setTtsVolume,
                            voiceCancelCommand = state.voiceCancelCommand,
                            onVoiceCancelCommandChanged = viewModel::setVoiceCancelCommand,
                            voiceRepeatCommand = state.voiceRepeatCommand,
                            onVoiceRepeatCommandChanged = viewModel::setVoiceRepeatCommand,
                            phrases = state.phrases,
                            onPhrasesChanged = viewModel::setPhrases,
                            onResetSettings = viewModel::resetSettingsToDefaults,
                            timeBudgetSeconds = state.timeBudgetSeconds,
                            onTimeBudgetChanged = { seconds ->
                                viewModel.setTimeBudgetMs((seconds * 1000).toLong())
                            },
                            currentGame = state.currentGame,
                            level = state.level,
                            onLevelChanged = viewModel::setLevel,
                            onBack = { currentScreen = Screen.GAME },
                        )
                    }
                    Screen.EDITOR -> {
                        PositionEditor(
                            currentGame = state.currentGame,
                            onCornersConfigured = { board, seat, newRules, gameId ->
                                currentScreen = Screen.GAME
                                viewModel.startEditorGame(
                                    gameId,
                                    GameStartConfig(
                                        seat = seat,
                                        rulesId = newRules.id,
                                        startCells = board.snapshot().toList(),
                                    ),
                                )
                            },
                            onChessConfigured = { fen, seat, gameId ->
                                currentScreen = Screen.GAME
                                viewModel.startEditorGame(
                                    gameId,
                                    GameStartConfig(
                                        seat = seat,
                                        rulesId = CHESS_STANDARD_RULES_ID,
                                        startFen = fen,
                                    ),
                                )
                            },
                            onDraughtsConfigured = { variant, fen, seat, gameId ->
                                currentScreen = Screen.GAME
                                viewModel.startEditorGame(
                                    gameId,
                                    GameStartConfig(
                                        seat = seat,
                                        rulesId = variant,
                                        startFen = fen,
                                    ),
                                )
                            },
                            onDraftChanged = { gameId, data ->
                                viewModel.saveEditorDraft(gameId, data)
                            },
                            onLoadDraft = { gameId ->
                                viewModel.loadEditorDraft(gameId)
                            },
                            onBack = { currentScreen = Screen.GAME },
                        )
                    }
                }
            }
        }

        // Запрашиваем разрешение на микрофон ( голосовой ввод ).
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(arrayOf(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.BLUETOOTH_CONNECT,
            ))
        }
    }
}
