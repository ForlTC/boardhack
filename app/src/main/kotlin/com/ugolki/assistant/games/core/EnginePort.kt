package com.ugolki.assistant.games.core

/**
 * Поисковый движок игры — граница между UI и поиском. Реализации:
 * уголки — обёртка UgolkiMoveEngine, шахматы — Stockfish (UCI), шашки —
 * SimpleEngine из py-draughts.
 *
 * Вызовы не должны идти параллельно (движки не потокобезопасны, как и
 * TranspositionTable уголков).
 */
interface EnginePort {

    /**
     * Ищет лучший ход за [sideToMove]. [timeBudgetMs] — бюджет времени;
     * результат [EngineSearchResult.move] равен null, если ходов нет.
     */
    suspend fun search(
        position: GamePosition,
        sideToMove: Int,
        plyCount: Int,
        timeBudgetMs: Long,
    ): EngineSearchResult

    /** Освобождает ресурсы (например, закрывает процесс Stockfish). */
    fun shutdown() {}
}

/** Результат поиска: ход и достигнутая глубина (для строки «глубина N»). */
data class EngineSearchResult(
    val move: UiMove?,
    val depth: Int,
)
