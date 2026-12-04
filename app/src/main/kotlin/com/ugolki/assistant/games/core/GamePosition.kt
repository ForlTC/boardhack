package com.ugolki.assistant.games.core

import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.GameRules

/**
 * Позиция партии в терминах конкретной игры — opaque-значение для
 * [GameSessionPort] и [EnginePort]: ViewModel передаёт его как есть,
 * не зная внутреннего устройства.
 */
sealed interface GamePosition {

    /** Позиция уголков: каноническая доска + правила расстановки. */
    data class Corners(
        val board: Board,
        val rules: GameRules,
    ) : GamePosition

    /**
     * Позиция шахмат: FEN стартовой позиции и применённые ходы в UCI —
     * этого достаточно для Stockfish (history важна для рокировок и
     * взятия на проходе).
     */
    data class Chess(
        val startFen: String,
        val movesUci: List<String>,
    ) : GamePosition

    /**
     * Позиция шашек: FEN текущей позиции (PDN-формат py-draughts) и
     * название варианта ("russian"/"brazilian"/"english").
     */
    data class Draughts(
        val fen: String,
        val variant: String,
    ) : GamePosition
}
