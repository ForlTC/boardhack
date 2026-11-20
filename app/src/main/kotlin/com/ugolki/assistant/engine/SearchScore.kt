package com.ugolki.assistant.engine

/**
 * Полосы оценок, общие для поиска и транспозиционной таблицы.
 *
 * Оценка позиции не превышает нескольких тысяч, поэтому всё, что по модулю
 * не меньше [MATE_BOUND], — матовая оценка. Победа на меньшем полуходе
 * выгоднее, поэтому матовая оценка зависит от глубины.
 */
const val MAX_PLY = 64
const val MATE = 30_000
const val SEARCH_INF = 32_000
const val MATE_BOUND = MATE - MAX_PLY
const val DRAW_SCORE = 0

/** Оценка стороны, которая получила мат на полуходе [ply]. */
fun matedScore(ply: Int): Int = -(MATE - ply)

/** Оценка стороны, которая выиграла на полуходе [ply]. */
fun matingScore(ply: Int): Int = MATE - ply

fun isMateScore(score: Int): Boolean =
    score >= MATE_BOUND || score <= -MATE_BOUND
