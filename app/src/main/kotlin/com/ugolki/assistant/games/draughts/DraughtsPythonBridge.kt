package com.ugolki.assistant.games.draughts

import com.chaquo.python.PyObject
import com.chaquo.python.Python

/**
 * Production-реализация [DraughtsRulesApi] поверх Chaquopy: все вызовы
 * stateless, см. app/src/main/python/ugolki_draughts.py. Методы быстрые
 * (миллисекунды); долгий поиск SimpleEngine идёт через [DraughtsEnginePort]
 * на выделенном Python-потоке. Перед первым вызовом нужен
 * `Python.start(AndroidPlatform(context))` — делается в MainActivity.
 */
class DraughtsPythonBridge(
    private val module: PyObject = Python.getInstance().getModule("ugolki_draughts"),
) : DraughtsRulesApi {

    /** Пустая строка означает «новая партия» — Python ждёт None. */
    private fun fenArg(fen: String): PyObject? =
        fen.takeIf { it.isNotBlank() }?.let { PyObject.fromJava(it) }

    override fun initialFen(variant: String): String =
        module.callAttr("initial_fen", variant).toString()

    override fun legalMoves(fen: String?, variant: String): List<String> =
        module.callAttr("legal_moves", fen.takeIf { !it.isNullOrBlank() }, variant)
            .asList().map { it.toString() }

    override fun makeMove(fen: String, variant: String, uci: String): String =
        module.callAttr("make_move", fenArg(fen), variant, uci).toString()

    override fun status(fen: String, variant: String): DraughtsStatus {
        // Python возвращает [game_over, result, side_to_move, moves_count]
        val list = module.callAttr("status", fenArg(fen), variant).asList()
        return DraughtsStatus(
            gameOver = list[0].toJava(Boolean::class.java),
            result = list[1].toString(),
            sideToMove = list[2].toString(),
            movesCount = list[3].toJava(Int::class.java),
        )
    }

    override fun bestMove(
        fen: String,
        variant: String,
        depth: Int,
        timeLimitSec: Double?,
        level: Int,
    ): String =
        module.callAttr("best_move", fenArg(fen), variant, depth, timeLimitSec, level).toString()

    /** Алгебраические имена тёмных полей: индекс i ↔ UCI-номер i+1. */
    override fun squareNames(variant: String): List<String> =
        module.callAttr("square_names", variant).asList().map { it.toString() }
}
