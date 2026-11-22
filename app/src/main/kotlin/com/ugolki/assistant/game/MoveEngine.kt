package com.ugolki.assistant.game

import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.SearchResult
import com.ugolki.assistant.engine.UgolkiEngine

/** Тонкая граница между UI и движком: её удобно подменять в тестах. */
interface MoveEngine {
    suspend fun search(
        board: Board,
        sideToMove: Int,
        plyCount: Int,
        timeBudgetMs: Long,
    ): SearchResult
}

class UgolkiMoveEngine(
    private val engine: UgolkiEngine = UgolkiEngine(),
) : MoveEngine {
    override suspend fun search(
        board: Board,
        sideToMove: Int,
        plyCount: Int,
        timeBudgetMs: Long,
    ): SearchResult = engine.search(board, sideToMove, plyCount, timeBudgetMs = timeBudgetMs)
}
