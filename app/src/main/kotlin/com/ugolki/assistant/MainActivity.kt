package com.ugolki.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ugolki.assistant.data.GameRepository
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.game.UgolkiMoveEngine
import com.ugolki.assistant.ui.GameScreen
import com.ugolki.assistant.ui.GameViewModel
import com.ugolki.assistant.ui.PositionEditor
import com.ugolki.assistant.ui.SettingsScreen
import com.ugolki.assistant.ui.theme.UgolkiTheme
import com.ugolki.assistant.voice.MoveRecognizer
import com.ugolki.assistant.voice.SpeechOutput
import kotlinx.coroutines.launch

enum class Screen {
    GAME, SETTINGS, EDITOR
}

class MainActivity : ComponentActivity() {

    /** Вызывается после диалога разрешений: true — микрофон разрешён. */
    var onMicPermissionResult: ((Boolean) -> Unit)? = null

    private val requestPermissionLauncher = registerForActivityResult(
        RequestMultiplePermissions()
    ) { granted ->
        onMicPermissionResult?.invoke(granted[Manifest.permission.RECORD_AUDIO] == true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // За физической доской экран не должен гаснуть во время партии.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Голосовые зависимости: создаём один раз на активность.
        val speechOutput = SpeechOutput.create(this)
        val moveRecognizer = MoveRecognizer.create(this)
        val gameRepository = GameRepository(this)

        setContent {
            UgolkiTheme {
                val viewModel: GameViewModel = viewModel(
                    factory = GameViewModel.Factory(this, UgolkiMoveEngine())
                )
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
                val coroutineScope = rememberCoroutineScope()

                // Состояние настроек (загружается из DataStore)
                var settingsSeat by remember { mutableStateOf(Seat.WHITE) }
                var settingsTts by remember { mutableStateOf(true) }
                var settingsBudget by remember { mutableStateOf(1.5f) }

                LaunchedEffect(Unit) {
                    settingsSeat = gameRepository.loadSeat()
                    settingsTts = gameRepository.loadTtsEnabled()
                    settingsBudget = (gameRepository.loadTimeBudgetMs() / 1000.0).toFloat()
                    // Настройки влияют на текущую партию, а не только на новую.
                    viewModel.setTtsEnabled(settingsTts)
                    viewModel.setTimeBudgetMs((settingsBudget * 1000).toLong())
                }

                when (currentScreen) {
                    Screen.GAME -> {
                        GameScreen(
                            state = state,
                            onSquareTap = viewModel::onSquareTap,
                            onInputChange = viewModel::onInputChange,
                            onSubmitInput = viewModel::onSubmitInput,
                            onUndo = viewModel::onUndo,
                            onNewGame = viewModel::onNewGame,
                            onBlindTap = viewModel::onBlindTap,
                            onBlindCommit = viewModel::onBlindCommit,
                            onBlindReset = viewModel::onBlindReset,
                            onBlindClearHalf = viewModel::onBlindClearHalf,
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
                            seat = settingsSeat,
                            onSeatChanged = { newSeat ->
                                settingsSeat = newSeat
                                coroutineScope.launch {
                                    gameRepository.saveSeat(newSeat)
                                }
                            },
                            ttsEnabled = settingsTts,
                            onTtsChanged = { enabled ->
                                settingsTts = enabled
                                viewModel.setTtsEnabled(enabled)
                                coroutineScope.launch {
                                    gameRepository.saveTtsEnabled(enabled)
                                }
                            },
                            timeBudgetSeconds = settingsBudget,
                            onTimeBudgetChanged = { seconds ->
                                settingsBudget = seconds
                                viewModel.setTimeBudgetMs((seconds * 1000).toLong())
                                coroutineScope.launch {
                                    gameRepository.saveTimeBudgetMs((seconds * 1000).toLong())
                                }
                            },
                            onBack = { currentScreen = Screen.GAME },
                            onRulesSelected = { rules ->
                                currentScreen = Screen.GAME
                                viewModel.startNewGameWithRules(rules, settingsSeat)
                            },
                        )
                    }
                    Screen.EDITOR -> {
                        PositionEditor(
                            onBoardConfigured = { board, newRules ->
                                currentScreen = Screen.GAME
                                viewModel.startNewGameWithBoard(board, settingsSeat, newRules)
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
