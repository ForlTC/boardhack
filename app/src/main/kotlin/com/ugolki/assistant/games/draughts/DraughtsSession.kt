package com.ugolki.assistant.games.draughts

import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.DRAW
import com.ugolki.assistant.engine.BLACK_WINS
import com.ugolki.assistant.engine.ONGOING
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_WINS
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.core.GamePosition
import com.ugolki.assistant.games.core.GameSessionPort
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.PieceView
import com.ugolki.assistant.games.core.SavedGameState
import com.ugolki.assistant.games.core.SessionApplyResult
import com.ugolki.assistant.games.core.UiMove
import com.ugolki.assistant.games.core.VoiceMoveResolution

/**
 * Сессия шашек поверх stateless-API py-draughts. Правила и поиск живут в
 * Python; сессия хранит FEN, историю ходов (в клетках движка) и стек
 * позиций для отмены.
 */
class DraughtsSession(
    override val seat: Seat,
    val variant: String,
    private val api: DraughtsRulesApi,
    startFen: String? = null,
) : GameSessionPort {

    /** Стартовый FEN: из редактора или стандартный для варианта. */
    private val initialFen: String =
        startFen?.takeIf { it.isNotBlank() } ?: api.initialFen(variant)
    private var fen: String = initialFen
    private val history = mutableListOf<UiMove>()
    private val fenStack = mutableListOf<String>() // FEN до каждого хода

    /** Нумерация полей варианта; лениво — один вызов api.squareNames. */
    private var squares: DraughtsSquareMap? = null

    private fun squareMap(): DraughtsSquareMap {
        squares?.let { return it }
        return DraughtsSquareMap(api.squareNames(variant)).also { squares = it }
    }

    private fun fenInfo(): DraughtsFenInfo? = parseDraughtsFen(fen, squareMap())

    override val boardSize: Int get() = 8
    override val cornersRules: Nothing? get() = null

    override val sideToMove: Int
        get() = fenInfo()?.sideToMove ?: WHITE

    override val plyCount: Int get() = history.size

    override val lastMove: UiMove? get() = history.lastOrNull()

    override val moves: List<UiMove> get() = history.toList()

    override val isUserTurn: Boolean get() = sideToMove == seat.engineSide

    override val status: Int
        get() {
            val st = runCatching { api.status(fen, variant) }.getOrNull() ?: return ONGOING
            if (!st.gameOver) return ONGOING
            return when (st.result) {
                "1-0" -> WHITE_WINS
                "0-1" -> BLACK_WINS
                else -> DRAW
            }
        }

    override val cells: List<PieceView?>
        get() {
            val info = runCatching { fenInfo() }.getOrNull() ?: return List(64) { null }
            val result: MutableList<PieceView?> = MutableList(64) { null }
            for ((sq, isKing) in info.whitePieces) result[sq] = pieceView(WHITE, isKing)
            for ((sq, isKing) in info.blackPieces) result[sq] = pieceView(BLACK, isKing)
            return result
        }

    override fun positionSnapshot(): GamePosition = GamePosition.Draughts(fen, variant)

    override fun legalMoves(): List<UiMove> {
        val info = fenInfo() ?: return emptyList()
        return api.legalMoves(fen, variant).mapNotNull {
            draughtsMoveFromUci(it, squareMap(), info)
        }
    }

    override fun apply(move: UiMove): SessionApplyResult {
        val st = api.status(fen, variant)
        if (st.gameOver) return SessionApplyResult.GameOver

        val info = fenInfo() ?: return SessionApplyResult.Illegal
        val own = if (st.sideToMove == "W") info.whitePieces else info.blackPieces
        val isKing = own[move.from] ?: return SessionApplyResult.NotYourPiece

        val uci = matchingUci(move) ?: return SessionApplyResult.Illegal
        val newFen = try {
            api.makeMove(fen, variant, uci)
        } catch (_: Exception) {
            return SessionApplyResult.Illegal
        }

        fenStack.add(fen)
        fen = newFen
        history += UiMove(
            from = move.from,
            to = move.to,
            path = move.path,
            promotion = null,
            pieceType = if (isKing) PieceType.DAMKA else PieceType.MAN,
        )
        return SessionApplyResult.Applied(history.last())
    }

    override fun resolveUserMove(fromUser: Int, toUser: Int): SessionApplyResult {
        if (fromUser !in 0 until 64 || toUser !in 0 until 64) return SessionApplyResult.Illegal
        return apply(UiMove(seat.toEngine(fromUser), seat.toEngine(toUser)))
    }

    /** Маршрут целиком: цепочка взятий применяется только по полному пути. */
    override fun resolveRoute(route: List<Int>): SessionApplyResult {
        if (route.size < 2) return SessionApplyResult.Illegal
        val engineRoute = route.map { seat.toEngine(it) }
        if (engineRoute.any { it !in 0 until 64 }) return SessionApplyResult.Illegal
        return apply(UiMove(engineRoute.first(), engineRoute.last(), path = engineRoute))
    }

    override fun undo(): Boolean {
        if (history.isEmpty()) return false
        history.removeAt(history.lastIndex)
        fen = fenStack.removeAt(fenStack.lastIndex)
        return true
    }

    override fun resolveVoiceInput(recognized: List<String>): VoiceMoveResolution =
        DraughtsVoiceResolver.resolve(this, recognized)

    override fun saveState(): SavedGameState {
        val map = squareMap()
        return SavedGameState(
            seatBlack = seat.engineSide == BLACK,
            boardFlipped = seat.flipped,
            rulesId = variant,
            startCells = null,
            moves = history.map { it.from to it.to },
            movesDetailed = history.joinToString(";") { it.toDraughtsUci(map) },
            startFen = initialFen,
        )
    }

    /** Ищет UCI легального хода, совпадающего с [move] по маршруту. */
    private fun matchingUci(move: UiMove): String? {
        val map = squareMap()
        val legal = api.legalMoves(fen, variant)
        if (move.path.size > 2) {
            // Полная цепочка: совпадение по всему маршруту.
            val wanted = move.toDraughtsUci(map)
            return legal.firstOrNull { it == wanted }
        }
        val fromNumber = map.engineToNumberOrThrow(move.from)
        val toNumber = map.engineToNumberOrThrow(move.to)
        return legal.filter { uci ->
            val numbers = uciToNumbers(uci) ?: return@filter false
            numbers.first() == fromNumber && numbers.last() == toNumber
        }.firstOrNull()
    }

    companion object {
        /**
         * Восстановление из сохранения. Партия без ходов тоже валидна:
         * редакторская позиция задаётся [SavedGameState.startFen].
         */
        suspend fun restore(saved: SavedGameState?, api: DraughtsRulesApi): DraughtsSession? {
            saved ?: return null
            val variant = saved.rulesId.takeIf { it in DraughtsVariants.SUPPORTED_8X8 }
                ?: DraughtsVariants.DEFAULT
            val session = DraughtsSession(
                seat = saved.seat,
                variant = variant,
                api = api,
                startFen = saved.startFen,
            )
            val map = session.squareMap()
            if (parseDraughtsFen(session.fen, map) == null) return null
            val uciList = saved.movesDetailed
                ?.split(";")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                .orEmpty()
            // Старые сохранения без movesDetailed: только пары from/to.
            if (uciList.isEmpty() && saved.moves.isNotEmpty()) {
                for ((from, to) in saved.moves) {
                    if (session.apply(UiMove(from, to)) !is SessionApplyResult.Applied) {
                        return null
                    }
                }
                return session
            }
            for (uci in uciList) {
                val info = parseDraughtsFen(session.fen, map) ?: return null
                val move = draughtsMoveFromUci(uci, map, info) ?: return null
                val newFen = try {
                    api.makeMove(session.fen, variant, uci)
                } catch (_: Exception) {
                    return null
                }
                session.fenStack.add(session.fen)
                session.fen = newFen
                session.history += move
            }
            return session
        }
    }
}

private fun pieceView(side: Int, isKing: Boolean): PieceView = PieceView(
    type = if (isKing) PieceType.DAMKA else PieceType.MAN,
    side = side,
)
