package com.ugolki.assistant.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/** Бюджет времени по умолчанию для хода в приложении. */
const val DEFAULT_TIME_BUDGET_MS = 1_500L

data class SearchResult(
    val move: Move?,
    val score: Int,
    val depth: Int,
    val nodes: Long = 0L,
    val elapsedMs: Long = 0L,
    val ttHits: Long = 0L,
)

/**
 * Поиск лучшего хода: negamax, fail-soft, PVS, итеративное углубление,
 * транспозиционная таблица, killers/history и контроль времени.
 *
 * Доска и рабочие массивы принадлежат одному вызову [search], поэтому
 * движок можно переиспользовать последовательно. Транспозиционная таблица
 * общая для вызовов; она не потокобезопасна, как и сам движок.
 */
class UgolkiEngine(
    private val evaluator: Evaluator = Evaluator(),
    private val transpositionTable: TranspositionTable = TranspositionTable(),
) {
    val rules: GameRules get() = evaluator.rules

    suspend fun findBestMove(
        board: Board,
        sideToMove: Int,
        plyCount: Int,
        maxDepth: Int = MAX_PLY,
        timeBudgetMs: Long = DEFAULT_TIME_BUDGET_MS,
    ): Move? = search(board, sideToMove, plyCount, maxDepth, timeBudgetMs).move

    /**
     * Ищет ход на приватной копии доски. `timeBudgetMs = 0` включает
     * детерминированный поиск на фиксированную глубину (нужно тестам).
     */
    suspend fun search(
        board: Board,
        sideToMove: Int,
        plyCount: Int,
        maxDepth: Int = MAX_PLY,
        timeBudgetMs: Long = DEFAULT_TIME_BUDGET_MS,
    ): SearchResult = withContext(Dispatchers.Default) {
        val context = coroutineContext
        SearchSession(
            board = Board(board),
            sideToMove = sideToMove,
            rootPly = plyCount,
            maxDepth = maxDepth,
            timeBudgetMs = timeBudgetMs,
            evaluator = evaluator,
            transpositionTable = transpositionTable,
            isActive = { context.isActive },
        ).run()
    }
}

private const val TIME_CHECK_MASK = 2047L

private const val ORDER_TT = 1 shl 30
private const val ORDER_KILLER = 1 shl 20
private const val ORDER_GAIN = 16
private const val HISTORY_LIMIT = 1 shl 19

private class SearchSession(
    private val board: Board,
    private val sideToMove: Int,
    private val rootPly: Int,
    maxDepth: Int,
    private val timeBudgetMs: Long,
    private val evaluator: Evaluator,
    private val transpositionTable: TranspositionTable,
    private val isActive: () -> Boolean,
) {
    private val rules: GameRules = evaluator.rules
    private val depthLimit: Int = maxDepth.coerceIn(1, MAX_PLY)
    private val deadline: Long =
        if (timeBudgetMs > 0) System.nanoTime() + timeBudgetMs * 1_000_000L else 0L

    private val packedGenerator = PackedMoveGenerator()
    private val moveBuffers = Array(MAX_PLY) { IntArray(MoveGenerator.MAX_MOVES) }
    private val orderScores = Array(MAX_PLY) { IntArray(MoveGenerator.MAX_MOVES) }
    private val killers = IntArray(MAX_PLY * 2)
    private val history = IntArray(1 shl 12)

    private var canAbort = false
    private var aborted = false
    private var nodes = 0L

    fun run(): SearchResult {
        val started = System.nanoTime()
        // Fixed-depth mode is deterministic: it must not inherit deeper
        // entries from an earlier search (gold comparisons rely on this).
        // Time-budgeted production searches keep the table warm.
        if (timeBudgetMs <= 0) transpositionTable.clear()
        transpositionTable.newGeneration()
        transpositionTable.resetStats()
        killers.fill(0)
        history.fill(0)

        val rootStatus = GameStatus.checkStatus(board, sideToMove, rootPly, rules)
        if (rootStatus != ONGOING) {
            return SearchResult(
                move = null,
                score = terminalScore(rootStatus, sideToMove, 0),
                depth = 0,
                nodes = 0,
                elapsedMs = elapsedSince(started),
                ttHits = transpositionTable.hits,
            )
        }

        val rootMoves = MoveGenerator.generateLegalMoves(board, sideToMove)
        if (rootMoves.isEmpty()) {
            return SearchResult(
                move = null,
                score = matedScore(0),
                depth = 0,
                nodes = 0,
                elapsedMs = elapsedSince(started),
                ttHits = transpositionTable.hits,
            )
        }

        val rootKey = transpositionTable.keyOf(board.key(), sideToMove, rootPly)
        val rootBase = transpositionTable.base(rootKey)
        val rootTtMove = if (transpositionTable.matches(rootBase, rootKey)) {
            transpositionTable.move(rootBase)
        } else {
            0
        }

        val orderedMoves = rootMoves.toMutableList()
        orderRoot(orderedMoves, rootTtMove)
        var bestMove = orderedMoves.first()
        var bestScore = -SEARCH_INF
        var completedDepth = 0
        // С одним легальным ходом незачем тратить весь бюджет.
        val iterations = if (timeBudgetMs > 0 && orderedMoves.size == 1) 1 else depthLimit

        for (depth in 1..iterations) {
            if (aborted || !isActive()) break
            canAbort = timeBudgetMs > 0 && depth > 1

            var alpha = -SEARCH_INF
            val beta = SEARCH_INF
            var iterationBestMove = orderedMoves.first()
            var iterationBestScore = -SEARCH_INF

            for (index in orderedMoves.indices) {
                val move = orderedMoves[index]
                make(move)

                val score = if (index == 0) {
                    -negamax(
                        opponentOf(sideToMove), depth - 1, 1, -beta, -alpha,
                    )
                } else {
                    var value = -negamax(
                        opponentOf(sideToMove), depth - 1, 1, -alpha - 1, -alpha,
                    )
                    if (!aborted && value > alpha && value < beta) {
                        value = -negamax(
                            opponentOf(sideToMove), depth - 1, 1, -beta, -alpha,
                        )
                    }
                    value
                }

                unmake(move)
                if (aborted) break

                if (score > iterationBestScore) {
                    iterationBestScore = score
                    iterationBestMove = move
                }
                if (score > alpha) alpha = score
            }

            if (aborted) break

            bestMove = iterationBestMove
            bestScore = iterationBestScore
            completedDepth = depth

            transpositionTable.store(
                rootBase,
                rootKey,
                depth,
                TT_EXACT,
                transpositionTable.scoreToTable(bestScore, 0),
                encodeMove(bestMove.from, bestMove.to),
            )

            // Лучший ход предыдущей итерации — первым на следующей.
            if (orderedMoves.first() != bestMove) {
                orderedMoves.remove(bestMove)
                orderedMoves.add(0, bestMove)
            }

            if (timeBudgetMs > 0 && elapsedSince(started) >= timeBudgetMs) break
        }

        return SearchResult(
            move = bestMove,
            score = bestScore,
            depth = completedDepth,
            nodes = nodes,
            elapsedMs = elapsedSince(started),
            ttHits = transpositionTable.hits,
        )
    }

    private fun negamax(
        side: Int,
        depth: Int,
        ply: Int,
        alpha: Int,
        beta: Int,
    ): Int {
        if (aborted) return 0
        nodes++
        if ((nodes and TIME_CHECK_MASK) == 0L) {
            if (!isActive()) {
                aborted = true
                return 0
            }
            if (canAbort && System.nanoTime() >= deadline) {
                aborted = true
                return 0
            }
        }

        val gamePly = rootPly + ply
        val status = GameStatus.checkStatus(board, side, gamePly, rules)
        if (status != ONGOING) return terminalScore(status, side, ply)

        if (depth <= 0 || ply >= MAX_PLY - 1) {
            return evaluator.evaluate(board, side)
        }

        val key = transpositionTable.keyOf(board.key(), side, gamePly)
        val base = transpositionTable.base(key)
        var ttMove = 0
        val ttHit = transpositionTable.matches(base, key)
        transpositionTable.recordProbe(ttHit)
        if (ttHit) {
            ttMove = transpositionTable.move(base)
            if (transpositionTable.depth(base) >= depth) {
                val stored = transpositionTable.score(base)
                val score = transpositionTable.scoreFromTable(stored, ply)
                when (transpositionTable.flag(base)) {
                    TT_EXACT -> return score
                    TT_LOWER -> if (score >= beta) return score
                    TT_UPPER -> if (score <= alpha) return score
                }
            }
        }

        val moves = moveBuffers[ply]
        val count = packedGenerator.generate(board, side, moves)
        if (count == 0) return matedScore(ply)

        orderMoves(moves, count, ply, side, ttMove)

        val originalAlpha = alpha
        var currentAlpha = alpha
        var best = -SEARCH_INF
        var bestMove = 0
        val scores = orderScores[ply]

        for (index in 0 until count) {
            pickMove(moves, scores, count, index)
            val move = moves[index]
            val from = decodeFrom(move)
            val to = decodeTo(move)
            val man = board.get(from)
            board.set(from, EMPTY)
            board.set(to, man)

            val score = if (index == 0) {
                -negamax(opponentOf(side), depth - 1, ply + 1, -beta, -currentAlpha)
            } else {
                var value = -negamax(
                    opponentOf(side), depth - 1, ply + 1, -currentAlpha - 1, -currentAlpha,
                )
                if (!aborted && value > currentAlpha && value < beta) {
                    value = -negamax(
                        opponentOf(side), depth - 1, ply + 1, -beta, -currentAlpha,
                    )
                }
                value
            }

            board.set(to, EMPTY)
            board.set(from, man)
            if (aborted) return 0

            if (score > best) {
                best = score
                bestMove = move
                if (score > currentAlpha) {
                    currentAlpha = score
                    if (currentAlpha >= beta) {
                        reward(ply, move, depth)
                        break
                    }
                }
            }
        }

        val flag = when {
            best <= originalAlpha -> TT_UPPER
            best >= beta -> TT_LOWER
            else -> TT_EXACT
        }
        transpositionTable.store(
            base,
            key,
            depth,
            flag,
            transpositionTable.scoreToTable(best, ply),
            bestMove,
        )
        return best
    }

    private fun orderRoot(moves: MutableList<Move>, ttMove: Int) {
        val killer0 = killers[0]
        val killer1 = killers[1]
        moves.sortWith(
            compareByDescending { move ->
                val packed = encodeMove(move.from, move.to)
                when (packed) {
                    ttMove -> ORDER_TT
                    killer0 -> ORDER_KILLER * 2
                    killer1 -> ORDER_KILLER
                    else -> evaluator.moveGain(sideToMove, move.from, move.to) *
                        ORDER_GAIN + history[packed]
                }
            }
        )
    }

    private fun orderMoves(
        moves: IntArray,
        count: Int,
        ply: Int,
        side: Int,
        ttMove: Int,
    ) {
        val scores = orderScores[ply]
        val killerBase = ply * 2
        val killer0 = killers[killerBase]
        val killer1 = killers[killerBase + 1]

        for (index in 0 until count) {
            val move = moves[index]
            scores[index] = when (move) {
                ttMove -> ORDER_TT
                killer0 -> ORDER_KILLER * 2
                killer1 -> ORDER_KILLER
                else -> {
                    val gain = evaluator.moveGain(
                        side, decodeFrom(move), decodeTo(move),
                    )
                    gain * ORDER_GAIN + history[move]
                }
            }
        }
    }

    private fun pickMove(
        moves: IntArray,
        scores: IntArray,
        count: Int,
        index: Int,
    ) {
        var bestIndex = index
        var bestScore = scores[index]
        for (j in index + 1 until count) {
            if (scores[j] > bestScore) {
                bestScore = scores[j]
                bestIndex = j
            }
        }
        if (bestIndex == index) return
        scores[bestIndex] = scores[index]
        scores[index] = bestScore
        val move = moves[index]
        moves[index] = moves[bestIndex]
        moves[bestIndex] = move
    }

    private fun reward(ply: Int, move: Int, depth: Int) {
        val killerBase = ply * 2
        if (move != killers[killerBase]) {
            killers[killerBase + 1] = killers[killerBase]
            killers[killerBase] = move
        }
        val value = history[move] + depth * depth
        history[move] = value
        if (value > HISTORY_LIMIT) {
            for (i in history.indices) history[i] = history[i] shr 1
        }
    }

    private fun make(move: Move) {
        val man = board.get(move.from)
        board.set(move.from, EMPTY)
        board.set(move.to, man)
    }

    private fun unmake(move: Move) {
        val man = board.get(move.to)
        board.set(move.to, EMPTY)
        board.set(move.from, man)
    }

    private fun terminalScore(status: Int, side: Int, ply: Int): Int {
        if (status == DRAW) return DRAW_SCORE
        val whiteWon = status == WHITE_WINS
        return if ((side == WHITE) == whiteWon) matingScore(ply) else matedScore(ply)
    }

    private fun elapsedSince(started: Long): Long =
        (System.nanoTime() - started) / 1_000_000L
}
