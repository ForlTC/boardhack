package com.ugolki.assistant.games.draughts

/**
 * Сценарный фейк [DraughtsRulesApi] для JVM-тестов: реализует только
 * «трубопровод» сессии (перевод номеров, историю, отмену), правила
 * целиком остаются в py-draughts и проверяются на устройстве.
 */
class FakeDraughtsApi : DraughtsRulesApi {

    /** Настоящая карта полей русского варианта (зафиксирована спайком). */
    val russianSquares = listOf(
        "b8", "d8", "f8", "h8",
        "a7", "c7", "e7", "g7",
        "b6", "d6", "f6", "h6",
        "a5", "c5", "e5", "g5",
        "b4", "d4", "f4", "h4",
        "a3", "c3", "e3", "g3",
        "b2", "d2", "f2", "h2",
        "a1", "c1", "e1", "g1",
    )

    /** Начальная позиция русских шашек. */
    val initialFen = "W:W21,22,23,24,25,26,27,28,29,30,31,32:B1,2,3,4,5,6,7,8,9,10,11,12"

    /** Легальные ходы по FEN; пусто — не задано сценарием. */
    val legalByFen = mutableMapOf<String, List<String>>()

    /** Переходы makeMove: (fen, uci) → новый FEN. */
    val moves = mutableMapOf<Pair<String, String>, String>()

    var gameOver = false
    var result = "1/2-1/2"

    override fun initialFen(variant: String): String = initialFen

    override fun status(fen: String, variant: String): DraughtsStatus {
        val side = fen.trim().split(":").firstOrNull()?.uppercase() ?: "W"
        return DraughtsStatus(
            gameOver = gameOver,
            result = result,
            sideToMove = side,
            movesCount = legalByFen[fen]?.size ?: 0,
        )
    }

    override fun legalMoves(fen: String?, variant: String): List<String> =
        legalByFen[fen ?: ""] ?: emptyList()

    override fun makeMove(fen: String, variant: String, uci: String): String {
        val next = moves[Pair(fen, uci)]
            ?: throw IllegalArgumentException("нет сценария для $fen + $uci")
        return next
    }

    override fun bestMove(
        fen: String,
        variant: String,
        depth: Int,
        timeLimitSec: Double?,
        level: Int,
    ): String = legalByFen[fen]?.firstOrNull() ?: ""

    override fun squareNames(variant: String): List<String> = russianSquares
}
