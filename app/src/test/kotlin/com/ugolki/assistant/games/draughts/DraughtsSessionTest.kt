package com.ugolki.assistant.games.draughts

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.DRAW
import com.ugolki.assistant.engine.BLACK_WINS
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_WINS
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GamePosition
import com.ugolki.assistant.games.core.GameStartConfig
import com.ugolki.assistant.games.core.MoveInput
import com.ugolki.assistant.games.core.SavedGameState
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.SessionApplyResult
import com.ugolki.assistant.games.core.UiMove
import com.ugolki.assistant.games.core.VoiceMoveResolution
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraughtsSessionTest {

    private val api = FakeDraughtsApi()

    private fun newSession(seat: Seat = Seat.WHITE) =
        DraughtsSession(seat = seat, variant = "russian", api = api)

    private fun uciFromEngine(api: FakeDraughtsApi, vararg engineSquares: Int): String {
        val map = DraughtsSquareMap(api.russianSquares)
        val sep = if (engineSquares.size > 2) "x" else "-"
        return engineSquares.joinToString(sep) { map.engineToNumberOrThrow(it).toString() }
    }

    @Test
    fun testSquareMapMatchesSpike() {
        val map = DraughtsSquareMap(api.russianSquares)
        assertEquals(21, map.engineToNumberOrThrow(16)) // a3 → номер 21
        assertEquals(16, map.numberToEngine[21 - 1]) // обратный переход
    }

    @Test
    fun testInitialPositionAndEngineSquares() {
        api.legalByFen[api.initialFen] = listOf("22-18", "23-19")
        val session = newSession()
        val moves = session.legalMoves()
        assertEquals(2, moves.size)
        // 22 = c3 → клетка (3-1)*8+2 = 18; 18 = d4 → (4-1)*8+3 = 27.
        assertEquals(18 to 27, moves[0].from to moves[0].to)
        assertEquals(PieceType.MAN, moves[0].pieceType)
        assertEquals(WHITE, session.sideToMove)
        assertEquals(24, session.cells.count { it != null })
        assertNull(session.cornersRules)
    }

    @Test
    fun testApplyMoveUpdatesFenAndHistory() {
        api.legalByFen[api.initialFen] = listOf("22-18")
        val nextFen = "B:W18,23,24,25,26,27,28,29,30,31,32:B1,2,3,4,5,6,7,8,9,10,11,12"
        api.moves[Pair(api.initialFen, "22-18")] = nextFen
        val session = newSession()

        val result = session.apply(session.legalMoves().first())
        assertTrue(result is SessionApplyResult.Applied)
        assertEquals(1, session.plyCount)
        assertEquals(BLACK, session.sideToMove)
        assertEquals(PieceType.MAN, session.lastMove?.pieceType)
    }

    @Test
    fun testUndoRestoresFen() {
        api.legalByFen[api.initialFen] = listOf("22-18")
        val nextFen = "B:W18,23,24,25,26,27,28,29,30,31,32:B1,2,3,4,5,6,7,8,9,10,11,12"
        api.moves[Pair(api.initialFen, "22-18")] = nextFen
        val session = newSession()
        session.apply(UiMove(18, 27))

        assertTrue(session.undo())
        assertEquals(0, session.plyCount)
        assertEquals(WHITE, session.sideToMove)
        assertTrue(session.undo().not())
    }

    @Test
    fun testRouteAppliesWholeChain() {
        // Взятие с полным маршрутом: e3 → c5 → a7 (номера 23, 14, 5).
        api.legalByFen[api.initialFen] = listOf("23x14x5")
        val nextFen = "B:W25,26,27,28,29,30,31,32:B2,3,4,6,7,8,9,10,11,12"
        api.moves[Pair(api.initialFen, "23x14x5")] = nextFen
        val session = newSession()

        val result = session.resolveRoute(listOf(20, 34, 48)) // e3, c5, a7
        assertTrue(result is SessionApplyResult.Applied)
        val applied = (result as SessionApplyResult.Applied).move
        assertEquals(listOf(20, 34, 48), applied.path)
        assertEquals(1, session.plyCount)
    }

    @Test
    fun testNotYourPieceAndGameOver() {
        api.legalByFen[api.initialFen] = listOf("22-18")
        val session = newSession()
        // 45 — клетка чёрного ряда, у белых там пусто.
        assertTrue(session.apply(UiMove(45, 36)) is SessionApplyResult.NotYourPiece)

        api.gameOver = true
        api.result = "1-0"
        assertTrue(session.apply(UiMove(18, 27)) is SessionApplyResult.GameOver)
        assertEquals(WHITE_WINS, session.status)
    }

    @Test
    fun testStatusDrawAndBlackWin() {
        api.legalByFen[api.initialFen] = listOf("22-18")
        val session = newSession()

        api.gameOver = true
        api.result = "0-1"
        assertEquals(BLACK_WINS, session.status)
        api.result = "1/2-1/2"
        assertEquals(DRAW, session.status)
        api.gameOver = false
        api.result = "1/2-1/2"
        assertEquals(com.ugolki.assistant.engine.ONGOING, session.status)
    }

    @Test
    fun testSaveRestoreRoundTrip(): Unit = runBlocking {
        api.legalByFen[api.initialFen] = listOf("23x14x5")
        val nextFen = "B:W25,26,27,28,29,30,31,32:B2,3,4,6,7,8,9,10,11,12"
        api.moves[Pair(api.initialFen, "23x14x5")] = nextFen
        val session = newSession()
        session.resolveRoute(listOf(20, 34, 48))

        val saved = session.saveState()
        assertEquals("russian", saved.rulesId)
        assertEquals(listOf("23x14x5"), saved.movesDetailed?.split(";"))

        val restored = DraughtsSession.restore(saved, api)
        assertNotNull(restored)
        assertEquals(session.plyCount, restored!!.plyCount)
        assertEquals(session.cells, restored.cells)
        assertEquals(session.moves, restored.moves)
        assertEquals(BLACK, restored.sideToMove)
    }

    @Test
    fun testRestoreRejectsCorrupt(): Unit = runBlocking {
        val saved = com.ugolki.assistant.games.core.SavedGameState(
            seatBlack = false,
            boardFlipped = false,
            rulesId = "russian",
            startCells = null,
            moves = listOf(20 to 34),
            movesDetailed = "99x1", // нелегально — фейк бросит
        )
        assertNull(DraughtsSession.restore(saved, api))
        assertNull(DraughtsSession.restore(null, api))
    }

    @Test
    fun testVoiceChainAndDamkaFilter() {
        api.legalByFen[api.initialFen] = listOf("22-15", "23x14x5")
        val session = newSession()
        // «си три е пять» — совпадение по концам → два маршрута? В сценарии
        // 22-14 шаг и 23x14x5 цепочка: у цепочки концы e3-a7, у шага c3-e5.
        val step = session.resolveVoiceInput(listOf("си три е пять"))
        assertTrue(step is VoiceMoveResolution.Applied)
        assertEquals(18 to 36, (step as VoiceMoveResolution.Applied).move.from to step.move?.to)

        // Полная цепочка голосом — точное совпадение маршрута.
        val chain = session.resolveVoiceInput(listOf("е три цэ пять а семь"))
        assertTrue(chain is VoiceMoveResolution.Applied)
        assertEquals(listOf(20, 34, 48), (chain as VoiceMoveResolution.Applied).move.path)
    }

    @Test
    fun testPluginMetadataAndDialog(): Unit = runBlocking {
        val plugin = DraughtsPlugin(api)
        assertEquals(GameId.DRAUGHTS, plugin.id)
        assertEquals("Шашки", plugin.displayName)
        assertTrue(plugin.available)
        assertEquals("russian", plugin.defaultRulesId())
        assertTrue(plugin.presetOptions().isEmpty())

        val session = plugin.startSession(
            GameStartConfig(seat = Seat.BLACK, rulesId = "brazilian"),
        )
        assertEquals("brazilian", (session as DraughtsSession).variant)
        assertEquals(Seat.BLACK, session.seat)
    }

    @Test
    fun testPluginStartsFromCustomFen(): Unit = runBlocking {
        val plugin = DraughtsPlugin(api)
        val fen = "W:W21:B1"
        val session = plugin.startSession(
            GameStartConfig(seat = Seat.WHITE, rulesId = "russian", startFen = fen),
        )
        assertEquals(
            fen,
            (session.positionSnapshot() as GamePosition.Draughts).fen,
        )
    }

    @Test
    fun testPluginParseInputRoute() {
        val plugin = DraughtsPlugin(api)
        val parsed = plugin.parseInput("c3-e5-g7")
        assertTrue(parsed is MoveInput.Route)
        assertEquals(listOf(18, 36, 54), (parsed as MoveInput.Route).squares)
        assertTrue(plugin.parseInput("бред") is MoveInput.Failure)
    }

    @Test
    fun testMoveSpeechChainAndDamka() {
        val plugin = DraughtsPlugin(api)
        val seat = Seat.WHITE
        val step = UiMove(18, 27, path = listOf(18, 27), pieceType = PieceType.MAN)
        assertEquals("си три — ди четыре", plugin.moveSpeechText(step, seat))
        val chain = UiMove(20, 48, path = listOf(20, 34, 48), pieceType = PieceType.DAMKA)
        assertEquals("дамка и три — си пять — эй семь", plugin.moveSpeechText(chain, seat))
    }

    @Test
    fun testLevels() {
        assertEquals(1, DraughtsLevels.depthFor(1))
        assertEquals(4, DraughtsLevels.depthFor(4))
        assertEquals(6, DraughtsLevels.depthFor(5))
        assertEquals(1, DraughtsLevels.depthFor(0))
        assertEquals(5, DraughtsLevels.LEVEL_NAMES.size)
    }

    @Test
    fun testEnginePortUsesScriptedBestMove(): Unit = runBlocking {
        val fen = FakeDraughtsApi().initialFen
        val api = FakeDraughtsApi()
        api.legalByFen[fen] = listOf("22-18", "23-19")
        val port = DraughtsEnginePort(api)
        val result = port.search(
            com.ugolki.assistant.games.core.GamePosition.Draughts(fen, "russian"),
            sideToMove = WHITE,
            plyCount = 0,
            timeLimitMs = 1000L,
        )
        assertNotNull(result.move)
        assertEquals(18 to 27, result.move!!.from to result.move?.to)
        assertEquals(PieceType.MAN, result.move?.pieceType)
    }

    @Test
    fun testEnginePortParsesDepthSuffix(): Unit = runBlocking {
        val api = FakeDraughtsApi()
        val fen = api.initialFen
        api.legalByFen[fen] = listOf("22-18|7")
        val port = DraughtsEnginePort(api)

        val result = port.search(
            GamePosition.Draughts(fen, "russian"),
            sideToMove = WHITE,
            plyCount = 0,
            timeLimitMs = 1000L,
        )

        assertNotNull(result.move)
        assertEquals(18 to 27, result.move!!.from to result.move?.to)
        assertEquals(7, result.depth)
    }

    @Test
    fun testCustomStartFenIsKeptAndSaved(): Unit = runBlocking {
        val fen = "W:W21,22:B1,2"
        val session = DraughtsSession(Seat.WHITE, "russian", api, startFen = fen)

        assertEquals(0, session.plyCount)
        assertEquals(fen, (session.positionSnapshot() as GamePosition.Draughts).fen)
        assertEquals(fen, session.saveState().startFen)
    }

    @Test
    fun testRestoreZeroMoveCustomGame(): Unit = runBlocking {
        val fen = "W:W21,22:B1,2"
        val saved = SavedGameState(
            seatBlack = false,
            boardFlipped = false,
            rulesId = "russian",
            startCells = null,
            moves = emptyList(),
            movesDetailed = "",
            startFen = fen,
        )

        val session = DraughtsSession.restore(saved, api)

        assertNotNull(session)
        assertEquals(fen, (session!!.positionSnapshot() as GamePosition.Draughts).fen)
        assertEquals(0, session.plyCount)
    }

    @Test
    fun testRestoreZeroMoveStandardGame(): Unit = runBlocking {
        val saved = SavedGameState(
            seatBlack = false,
            boardFlipped = false,
            rulesId = "russian",
            startCells = null,
            moves = emptyList(),
        )

        val session = DraughtsSession.restore(saved, api)

        assertNotNull(session)
        assertEquals(
            api.initialFen,
            (session!!.positionSnapshot() as GamePosition.Draughts).fen,
        )
    }

    @Test
    fun testRestoreFallsBackToMovePairs(): Unit = runBlocking {
        api.legalByFen[api.initialFen] = listOf("21-17")
        api.moves[Pair(api.initialFen, "21-17")] = "B:W17,22:B1,2"
        val saved = SavedGameState(
            seatBlack = false,
            boardFlipped = false,
            rulesId = "russian",
            startCells = null,
            moves = listOf(16 to 25),
        )

        val session = DraughtsSession.restore(saved, api)

        assertNotNull(session)
        assertEquals(1, session!!.plyCount)
    }

    @Test
    fun testRestoreReplaysMovesFromCustomStart(): Unit = runBlocking {
        val fen = "W:W21,22:B1,2"
        api.moves[Pair(fen, "21-17")] = "B:W17,22:B1,2"
        val saved = SavedGameState(
            seatBlack = false,
            boardFlipped = false,
            rulesId = "russian",
            startCells = null,
            moves = listOf(16 to 25),
            movesDetailed = "21-17",
            startFen = fen,
        )

        val session = DraughtsSession.restore(saved, api)

        assertNotNull(session)
        assertEquals(1, session!!.plyCount)
        assertEquals(
            "B:W17,22:B1,2",
            (session.positionSnapshot() as GamePosition.Draughts).fen,
        )
    }

    @Test
    fun testVoiceColumnHVariants() {
        val expected = listOf(15, 31) // h2 -> h4
        for (phrase in listOf(
            "аш два аш четыре",
            "ха два ха четыре",
            "хэ два хэ четыре",
            "хе два хе четыре",
            "эйч два эйч четыре",
            "h2 h4",
            "аш2 аш4",
        )) {
            val route = DraughtsVoiceParser.parse(phrase) as DraughtsSpokenMove.Route
            assertEquals(phrase, expected, route.squares)
        }
    }
}
