package com.ugolki.assistant.ui

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.MoveGenerator
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.EnginePort
import com.ugolki.assistant.games.core.EngineSearchResult
import com.ugolki.assistant.games.core.GamePosition
import com.ugolki.assistant.games.corners.toUiMove
import com.ugolki.assistant.voice.SpeechSynthesizer
import com.ugolki.assistant.voice.VoiceError
import com.ugolki.assistant.voice.VoiceRecognition
import com.ugolki.assistant.voice.VoiceRecognizer
import com.ugolki.assistant.voice.VoiceServiceController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Проверяет восстановление голосового ввода без Android: подменные
 * распознаватель, TTS и контроллер foreground-сервиса.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VoiceFlowTest {

    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)

    private class FirstLegalMoveEngine : EnginePort {
        override suspend fun search(
            position: GamePosition,
            sideToMove: Int,
            plyCount: Int,
            timeBudgetMs: Long,
        ): EngineSearchResult {
            val corners = position as GamePosition.Corners
            val move = MoveGenerator.generateLegalMoves(corners.board, sideToMove).firstOrNull()
            return EngineSearchResult(move = move?.toUiMove(), depth = 5)
        }
    }

    private class FakeRecognizer : VoiceRecognizer {
        var starts = 0
            private set
        var stops = 0
            private set
        var cancels = 0
            private set
        var recreates = 0
            private set
        var destroys = 0
            private set

        override val isAvailable: Boolean = true

        override fun startListening() {
            starts++
        }

        override fun stopListening() {
            stops++
        }

        override fun cancel() {
            cancels++
        }

        override fun recreate() {
            recreates++
        }

        override fun destroy() {
            destroys++
        }
    }

    private class FakeService : VoiceServiceController {
        var starts = 0
            private set
        var stops = 0
            private set

        override fun start() {
            starts++
        }

        override fun stop() {
            stops++
        }
    }

    private class FakeSynth : SpeechSynthesizer {
        private val pending = mutableListOf<() -> Unit>()

        val spoken = mutableListOf<String>()

        override fun speak(text: String, onDone: (() -> Unit)?) {
            spoken += text
            if (onDone != null) pending += onDone
        }

        /** Завершает последнюю фразу, как это сделал бы TextToSpeech. */
        fun completeLast() {
            pending.removeLastOrNull()?.invoke()
        }

        override val isHeadsetConnected: Boolean = false
        override var isEnabled: Boolean = true
        override var speakWithoutHeadset: Boolean = false
        override var speechRate: Float = 1.0f
        override var volume: Float = 0.7f
        override fun vibrateShort() {}
        override fun vibrateDouble() {}
        override fun shutdown() {}
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun advance(millis: Long = 0) {
        if (millis > 0) scheduler.advanceTimeBy(millis) else scheduler.runCurrent()
    }

    /** ViewModel, у которого движок уже сделал первый ход за пользователя. */
    private fun newViewModel(): Triple<GameViewModel, FakeRecognizer, FakeService> {
        val viewModel = GameViewModel(FirstLegalMoveEngine())
        val recognizer = FakeRecognizer()
        val service = FakeService()
        viewModel.voiceRecognizer = recognizer
        viewModel.voiceService = service
        advance(1_000)
        // Движок отдал очередь сопернику.
        assertEquals(Seat.WHITE, viewModel.state.value.seat)
        assertEquals(BLACK, viewModel.state.value.sideToMove)
        return Triple(viewModel, recognizer, service)
    }

    @Test
    fun testVoiceEnabledStartsServiceAndRecognizer() {
        val (viewModel, recognizer, service) = newViewModel()

        viewModel.setVoiceEnabled(true)

        assertEquals(1, service.starts)
        assertEquals(1, recognizer.starts)
        assertTrue(viewModel.state.value.isListening)
    }

    @Test
    fun testVoiceDisabledStopsServiceAndRecognizer() {
        val (viewModel, recognizer, service) = newViewModel()
        viewModel.setVoiceEnabled(true)
        val recognizerStopsBefore = recognizer.stops
        val serviceStopsBefore = service.stops

        viewModel.setVoiceEnabled(false)

        assertEquals(serviceStopsBefore + 1, service.stops)
        assertEquals(recognizerStopsBefore + 1, recognizer.stops)
        assertFalse(viewModel.state.value.isListening)
    }

    @Test
    fun testPermissionErrorDisablesVoiceForGood() {
        val (viewModel, recognizer, service) = newViewModel()
        viewModel.setVoiceEnabled(true)
        val startsBefore = recognizer.starts
        val serviceStopsBefore = service.stops

        viewModel.onVoiceError(VoiceError.PERMISSION)
        advance(30_000)

        assertFalse(viewModel.state.value.voiceEnabled)
        assertEquals(startsBefore, recognizer.starts)
        assertEquals(serviceStopsBefore + 1, service.stops)
    }

    @Test
    fun testBusyErrorRetriesListening() {
        val (viewModel, recognizer, _) = newViewModel()
        viewModel.setVoiceEnabled(true)
        val startsBefore = recognizer.starts

        viewModel.onVoiceError(VoiceError.BUSY)
        assertFalse(viewModel.state.value.isListening)

        // До истечения паузы микрофон не включается.
        scheduler.advanceTimeBy(500)
        assertEquals(startsBefore, recognizer.starts)

        advance(600)
        assertEquals(startsBefore + 1, recognizer.starts)
        assertTrue(viewModel.state.value.isListening)
    }

    @Test
    fun testClientErrorRecreatesRecognizer() {
        val (viewModel, recognizer, _) = newViewModel()
        viewModel.setVoiceEnabled(true)

        viewModel.onVoiceError(VoiceError.CLIENT)
        advance(1_100)

        assertEquals(1, recognizer.recreates)
        assertEquals(2, recognizer.starts)
    }

    @Test
    fun testSpeechBlocksListeningUntilDone() {
        val (viewModel, recognizer, _) = newViewModel()
        val synth = FakeSynth()
        viewModel.speechSynthesizer = synth
        viewModel.setSpeakWithoutHeadset(true)
        viewModel.setTtsEnabled(true)
        viewModel.setVoiceEnabled(true)
        val startsBefore = recognizer.starts

        viewModel.onNewGame(Seat.WHITE)
        advance(1_000)

        // Движок ответил, фраза ещё не договорена — микрофон молчит.
        assertTrue(synth.spoken.isNotEmpty())
        viewModel.onAppForegrounded()
        assertEquals(startsBefore, recognizer.starts)

        synth.completeLast()
        assertEquals(startsBefore + 1, recognizer.starts)
        assertTrue(viewModel.state.value.isListening)
    }

    @Test
    fun testSpeechWatchdogRestoresListening() {
        val (viewModel, recognizer, _) = newViewModel()
        val synth = FakeSynth()
        viewModel.speechSynthesizer = synth
        viewModel.setSpeakWithoutHeadset(true)
        viewModel.setTtsEnabled(true)
        viewModel.setVoiceEnabled(true)
        val startsBefore = recognizer.starts

        viewModel.onNewGame(Seat.WHITE)
        advance(1_000)
        assertEquals(startsBefore, recognizer.starts)

        // TTS не прислал колбэк: watchdog завершает фразу сам.
        advance(31_000)

        // Микрофон вернулся; сторож может перезапустить его ещё раз,
        // поэтому проверяем «хотя бы один запуск», а не точное число.
        assertTrue(recognizer.starts >= startsBefore + 1)
        assertTrue(viewModel.state.value.isListening)
    }

    @Test
    fun testInterruptedSpeechStillRestoresListening() {
        val (viewModel, recognizer, _) = newViewModel()
        val synth = FakeSynth()
        viewModel.speechSynthesizer = synth
        viewModel.setSpeakWithoutHeadset(true)
        viewModel.setTtsEnabled(true)
        viewModel.setVoiceEnabled(true)
        val startsBefore = recognizer.starts

        // Движок ответил — в очереди фраза хода с колбэком ensureListening.
        viewModel.onNewGame(Seat.WHITE)
        advance(1_000)
        assertTrue(synth.spoken.isNotEmpty())

        // Команда «ещё раз» прерывает очередь своей фразой.
        viewModel.repeatLastEngineMove()
        advance(100)

        // Даже прерванная очередь не должна оставить микрофон выключенным.
        synth.completeLast()
        advance(500)

        assertTrue(recognizer.starts > startsBefore)
        assertTrue(viewModel.state.value.isListening)
    }

    @Test
    fun testBlindModeStopsService() {
        val (viewModel, _, service) = newViewModel()
        viewModel.setVoiceEnabled(true)
        val stopsBefore = service.stops

        viewModel.setInputMode(InputMode.BLIND)

        assertEquals(stopsBefore + 1, service.stops)
    }
}
