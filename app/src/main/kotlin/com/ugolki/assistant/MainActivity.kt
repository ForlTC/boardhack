package com.ugolki.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ugolki.assistant.data.GameRepository
import com.ugolki.assistant.i18n.AppLanguage
import com.ugolki.assistant.i18n.AppStrings
import com.ugolki.assistant.ui.GameScreen
import com.ugolki.assistant.ui.GameViewModel
import com.ugolki.assistant.ui.HelpScreen
import com.ugolki.assistant.ui.InputMode
import com.ugolki.assistant.ui.LocalStrings
import com.ugolki.assistant.ui.PositionEditor
import com.ugolki.assistant.ui.SettingsScreen
import com.ugolki.assistant.ui.theme.UgolkiTheme
import com.ugolki.assistant.voice.MediaButtonController
import com.ugolki.assistant.voice.MoveRecognizer
import com.ugolki.assistant.voice.SpeechOutput
import com.ugolki.assistant.voice.SpeechPhrases
import com.ugolki.assistant.voice.VoiceDefaults
import com.ugolki.assistant.voice.VoiceForegroundService
import com.ugolki.assistant.voice.VoiceServiceController
import com.ugolki.assistant.games.chess.CHESS_STANDARD_RULES_ID
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GameStartConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

enum class Screen {
    GAME, SETTINGS, EDITOR, HELP
}

class MainActivity : ComponentActivity() {

    /** Ссылка на ViewModel для обработки аппаратных кнопок. */
    private var gameViewModel: GameViewModel? = null

    /** MediaSession: кнопка play/pause гарнитуры в фоне и при погасшем экране. */
    private lateinit var mediaButtonController: MediaButtonController

    /** Вызывается после диалога разрешений: true — микрофон разрешён. */
    var onMicPermissionResult: ((Boolean) -> Unit)? = null

    private var isAppVisible = false

    private val voiceServiceController = object : VoiceServiceController {
        override fun start() {
            // Android 14 запрещает создавать microphone-FGS из фона. Если сервис
            // уже работает, повторный запуск безопасен и лишь обновит его.
            if (isAppVisible || VoiceForegroundService.isRunning) {
                VoiceForegroundService.start(this@MainActivity)
            }
        }

        override fun stop() {
            VoiceForegroundService.stop(this@MainActivity)
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        RequestMultiplePermissions()
    ) { granted ->
        onMicPermissionResult?.invoke(granted[Manifest.permission.RECORD_AUDIO] == true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            granted.containsKey(Manifest.permission.POST_NOTIFICATIONS) &&
            granted[Manifest.permission.POST_NOTIFICATIONS] != true
        ) {
            val language = gameViewModel?.state?.value?.language
                ?: AppLanguage.fromSystemTag(Locale.getDefault().language)
            Toast.makeText(
                this,
                AppStrings(language).t(
                    "Без уведомлений индикатор фонового прослушивания будет скрыт",
                    "Without notifications the background listening indicator is hidden",
                ),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    /**
     * Кнопки:
     *  - «звук вниз» — только в слепом режиме: повторно назвать ход движка;
     *    в голосовом режиме громкость работает как обычно;
     *  - кнопка СТОП (play/pause) на проводных и Bluetooth-наушниках —
     *    в голосовом режиме включает/выключает микрофон. Когда окно не в
     *    фокусе, те же клавиши приходят через MediaSession.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_STOP,
            -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    mediaButtonController.toggle()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /** Переключает микрофон только в голосовом режиме и вне слепого экрана. */
    private fun toggleVoiceFromButton() {
        val viewModel = gameViewModel ?: return
        val state = viewModel.state.value
        if (state.inputMode == InputMode.VOICE && !state.isBlindMode) {
            viewModel.toggleVoiceInput()
        }
    }

    override fun onStart() {
        super.onStart()
        isAppVisible = true
        gameViewModel?.onAppForegrounded()
    }

    override fun onResume() {
        super.onResume()
        // В т.ч. возврат из паузы без onStart: проверка ограничена 24 часами внутри.
        gameViewModel?.maybeCheckForUpdates()
    }

    override fun onStop() {
        isAppVisible = false
        // Сервис и игровая сессия продолжают работать в фоне.
        super.onStop()
    }

    override fun onDestroy() {
        if (::mediaButtonController.isInitialized) mediaButtonController.release()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mediaButtonController = MediaButtonController(this) { toggleVoiceFromButton() }
        // За физической доской экран не должен гаснуть во время партии.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Python для шашек (py-draughts) инициализируется до первого моста.
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(this))
        }
        // MIUI-принудительное затемнение отключается атрибутом
        // android:forceDarkAllowed=false в теме Theme.Ugolki.
        // Голосовые зависимости переживают пересоздание активности вместе с
        // ViewModel: создаём их только если их ещё нет.
        val gameRepository = GameRepository(this)
        // Язык нужен до первого кадра: иначе экран «Загрузка партии…»
        // на секунду показывается на русском, даже если выбран английский.
        val startupLanguage = runBlocking(Dispatchers.IO) {
            withTimeoutOrNull(500) { gameRepository.loadLanguage() }
        } ?: AppLanguage.fromSystemTag(Locale.getDefault().language)

        setContent {
            UgolkiTheme {
                val viewModel: GameViewModel = viewModel(
                    factory = GameViewModel.Factory(this, startupLanguage)
                )
                gameViewModel = viewModel
                val speechOutput = remember(viewModel) {
                    viewModel.speechSynthesizer
                        ?: SpeechOutput.create(this).also { viewModel.speechSynthesizer = it }
                }
                val moveRecognizer = remember(viewModel) {
                    (viewModel.voiceRecognizer as? MoveRecognizer)
                        ?: MoveRecognizer.create(this).also { viewModel.voiceRecognizer = it }
                }
                viewModel.voiceService = voiceServiceController
                viewModel.updateContext = this@MainActivity

                // Колбэки распознавания речи.
                LaunchedEffect(moveRecognizer, viewModel) {
                    moveRecognizer.setResultsCallback { results ->
                        viewModel.onVoiceResults(results)
                    }
                    moveRecognizer.setErrorCallback { error ->
                        viewModel.onVoiceError(error)
                    }
                }

                // Микрофон не разрешён — голосовой ввод выключаем сразу.
                onMicPermissionResult = { micGranted ->
                    if (!micGranted) viewModel.setVoiceEnabled(false)
                }

                val state by viewModel.state.collectAsState()
                var currentScreen by remember { mutableStateOf(Screen.GAME) }

                // Сессия media-кнопок активна всё время, пока открыт голосовой
                // режим, а не только пока микрофон слушает: иначе кнопкой
                // гарнитуры микрофон можно было бы выключить, но не включить.
                LaunchedEffect(
                    state.inputMode,
                    state.isBlindMode,
                    state.isListening,
                ) {
                    mediaButtonController.setActive(
                        state.inputMode == InputMode.VOICE && !state.isBlindMode,
                    )
                    mediaButtonController.setListening(state.isListening)
                }

                // Уведомление сервиса говорит на выбранном языке.
                LaunchedEffect(state.language) {
                    VoiceForegroundService.language = state.language
                }

                LaunchedEffect(Unit) {
                    // Настройки применяются к текущей партии, а не только к новой.
                    // Язык уже прочитан до первого кадра (startupLanguage).
                    viewModel.applyLoadedSettings(
                        inputMode = gameRepository.loadInputMode(),
                        speakWithoutHeadset = gameRepository.loadSpeakWithoutHeadset(),
                        ttsSpeechRate = gameRepository.loadTtsSpeechRate(),
                        ttsVolume = gameRepository.loadTtsVolume(),
                        voiceCancelCommand = gameRepository.loadVoiceCancelCommand(
                            VoiceDefaults.cancelCommand(startupLanguage),
                        ),
                        voiceRepeatCommand = gameRepository.loadVoiceRepeatCommand(
                            VoiceDefaults.repeatCommand(startupLanguage),
                        ),
                        phrases = gameRepository.loadVoicePhrases(
                            SpeechPhrases.defaults(startupLanguage),
                        ),
                        language = startupLanguage,
                        updateChecksEnabled = gameRepository.loadUpdateChecksEnabled(),
                    )
                    // Первая композиция может случиться после onStart/onResume:
                    // проверяем обновления ещё и здесь (внутри — лимит 24 часа).
                    viewModel.maybeCheckForUpdates()
                }

                CompositionLocalProvider(
                    LocalStrings provides AppStrings(state.language),
                ) {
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
                            onDismissUpdate = viewModel::dismissPendingUpdate,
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
                            language = state.language,
                            onLanguageChanged = viewModel::setLanguage,
                            updateChecksEnabled = state.updateChecksEnabled,
                            onUpdateChecksEnabledChanged = viewModel::setUpdateChecksEnabled,
                            onOpenHelp = { currentScreen = Screen.HELP },
                            onBack = { currentScreen = Screen.GAME },
                        )
                    }
                    Screen.HELP -> {
                        HelpScreen(onBack = { currentScreen = Screen.SETTINGS })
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
                } // CompositionLocalProvider
            }
        }

        requestMissingPermissions()
    }

    /**
     * Просит сразу все разрешения, без которых фоновый голос работает плохо:
     * микрофон, Bluetooth-гарнитуру (Android 12+) и уведомление сервиса
     * (Android 13+). Уже выданные разрешения повторно не запрашиваются.
     */
    private fun requestMissingPermissions() {
        val missing = buildList {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (missing.isNotEmpty()) {
            requestPermissionLauncher.launch(missing.toTypedArray())
        }
    }
}
