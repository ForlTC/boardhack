package com.ugolki.assistant.game

import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.Evaluator
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.SearchResult
import com.ugolki.assistant.engine.UgolkiEngine

/**
 * Тонкая граница между UI и движком: её удобно подменять в тестах.
 *
 * [rules] — правила текущей партии (дома и цели). Без них поиск играл бы
 * по стандартным углам 3x3 даже в расстановке 3x4 или из редактора.
 */
interface MoveEngine {
    suspend fun search(
        board: Board,
        sideToMove: Int,
        plyCount: Int,
        timeBudgetMs: Long,
        rules: GameRules,
    ): SearchResult
}

class UgolkiMoveEngine : MoveEngine {

    // Оценщик строится под конкретные правила, поэтому под каждую расстановку
    // нужен свой движок. Пока правила партии не меняются, движок и его
    // таблица позиций переиспользуются от хода к ходу.
    private var engine: UgolkiEngine? = null

    override suspend fun search(
        board: Board,
        sideToMove: Int,
        plyCount: Int,
        timeBudgetMs: Long,
        rules: GameRules,
    ): SearchResult {
        val current = engine?.takeIf { it.rules === rules }
            ?: UgolkiEngine(Evaluator(rules = rules)).also { engine = it }
        return current.search(board, sideToMove, plyCount, timeBudgetMs = timeBudgetMs)
    }
}
