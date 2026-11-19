package com.ugolki.assistant.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val SEARCH_INF = 1_000_000
private const val MATE_SCORE = 100_000

data class SearchResult(
    val move: Move?,
    val score: Int,
    val depth: Int
)

class UgolkiEngine(
    private val evaluator: Evaluator = Evaluator()
) {
    suspend fun findBestMove(
        board: Board,
        sideToMove: Int,
        plyCount: Int,
        maxDepth: Int = 4
    ): Move? = search(board, sideToMove, plyCount, maxDepth).move

    /**
     * Поиск лучшего хода. Исходная доска не изменяется: поиск работает
     * на собственной копии. Отмена корутины проверяется между итерациями.
     * TT, PVS и контроль времени появятся на следующем этапе.
     */
    suspend fun search(
        board: Board,
        sideToMove: Int,
        plyCount: Int,
        maxDepth: Int = 4
    ): SearchResult = withContext(Dispatchers.Default) {
        val work = Board(board)

        val rootStatus = GameStatus.checkStatus(work, sideToMove, plyCount)
        if (rootStatus != ONGOING) {
            return@withContext SearchResult(
                move = null,
                score = terminalScore(rootStatus, sideToMove, plyCount),
                depth = 0
            )
        }

        val legalMoves = MoveGenerator.generateLegalMoves(work, sideToMove)
        if (legalMoves.isEmpty()) {
            return@withContext SearchResult(
                move = null,
                score = -MATE_SCORE + plyCount,
                depth = 0
            )
        }

        // Сначала длинные прыжки: они обычно сильнее и лучше отсекают.
        var orderedMoves = legalMoves.sortedByDescending { it.path.size }
        var bestMove = orderedMoves.first()
        var bestScore = -SEARCH_INF
        var completedDepth = 0
        val depthLimit = maxDepth.coerceAtLeast(1)

        for (depth in 1..depthLimit) {
            currentCoroutineContext().ensureActive()

            var alpha = -SEARCH_INF
            val beta = SEARCH_INF
            var iterationBestMove = orderedMoves.first()
            var iterationBestScore = -SEARCH_INF

            for (move in orderedMoves) {
                val myMan = work.get(move.from)
                work.set(move.from, EMPTY)
                work.set(move.to, myMan)

                val score = -negamax(
                    board = work,
                    depth = depth - 1,
                    alpha = -beta,
                    beta = -alpha,
                    sideToMove = opponentOf(sideToMove),
                    plyCount = plyCount + 1
                )

                work.set(move.to, EMPTY)
                work.set(move.from, myMan)

                if (score > iterationBestScore) {
                    iterationBestScore = score
                    iterationBestMove = move
                }
                if (score > alpha) {
                    alpha = score
                }
            }

            bestMove = iterationBestMove
            bestScore = iterationBestScore
            completedDepth = depth

            // Лучший ход предыдущей итерации — первым на следующей.
            orderedMoves = listOf(iterationBestMove) + orderedMoves.filter { it != iterationBestMove }
        }

        SearchResult(bestMove, bestScore, completedDepth)
    }

    private fun negamax(
        board: Board,
        depth: Int,
        alpha: Int,
        beta: Int,
        sideToMove: Int,
        plyCount: Int
    ): Int {
        val status = GameStatus.checkStatus(board, sideToMove, plyCount)
        if (status != ONGOING) {
            return terminalScore(status, sideToMove, plyCount)
        }

        if (depth <= 0) {
            return evaluator.evaluate(board, sideToMove)
        }

        val moves = MoveGenerator.generateLegalMoves(board, sideToMove)
        if (moves.isEmpty()) {
            return -MATE_SCORE + plyCount
        }

        var currentAlpha = alpha
        val myMan = manOf(sideToMove)

        for (move in moves) {
            board.set(move.from, EMPTY)
            board.set(move.to, myMan)

            val score = -negamax(
                board = board,
                depth = depth - 1,
                alpha = -beta,
                beta = -currentAlpha,
                sideToMove = opponentOf(sideToMove),
                plyCount = plyCount + 1
            )

            board.set(move.to, EMPTY)
            board.set(move.from, myMan)

            if (score > currentAlpha) {
                currentAlpha = score
            }
            if (currentAlpha >= beta) {
                break
            }
        }

        return currentAlpha
    }

    private fun terminalScore(status: Int, sideToMove: Int, plyCount: Int): Int {
        if (status == DRAW) return 0
        val sideWon = (status == WHITE_WINS && sideToMove == WHITE) ||
            (status == BLACK_WINS && sideToMove == BLACK)
        return if (sideWon) MATE_SCORE - plyCount else -MATE_SCORE + plyCount
    }
}
