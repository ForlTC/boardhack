package com.ugolki.assistant.engine

/**
 * Пресеты расстановок для M4.
 *
 * Каждый пресет задаёт дома сторон через [GameRules.fromHomes]. Цель каждой
 * стороны — дом противника. Количество шашек = размер меньшего дома.
 *
 * Координаты канонические: 0 = a1 (нижний левый), 63 = h8 (верхний правый),
 * row = sq / 8, col = sq % 8.
 */

object RulesPresets {

    /** Стандартные уголки: белые a1-c3, чёрные f6-h8, по 9 шашек. */
    fun standard(): GameRules = GameRules.STANDARD

    /**
     * 3×4: белые занимают 3 строки × 4 колонки (a1-d3), чёрные f6-h8 в 3 строки × 4 колонки (e6-h8),
     * по 12 шашек. Высота дома — 3 строки, ширина — 4 колонки.
     */
    fun threeByFour(): GameRules {
        val whiteHome = buildList {
            for (row in 0..2) {
                for (col in 0..3) add(row * 8 + col)
            }
        }.toIntArray()
        val blackHome = buildList {
            for (row in 5..7) {
                for (col in 4..7) add(row * 8 + col)
            }
        }.toIntArray()
        return GameRules.fromHomes(whiteHome, blackHome, id = "3x4")
    }

    /**
     * 4×4: белые a1-d4 (16 клеток), чёрные e5-h8 (16 клеток), по 16 шашек.
     */
    fun fourByFour(): GameRules {
        val whiteHome = buildList {
            for (row in 0..3) {
                for (col in 0..3) add(row * 8 + col)
            }
        }.toIntArray()
        val blackHome = buildList {
            for (row in 4..7) {
                for (col in 4..7) add(row * 8 + col)
            }
        }.toIntArray()
        return GameRules.fromHomes(whiteHome, blackHome, id = "4x4")
    }

    /**
     * Треугольник: белые в треугольнике a1-c3 (6 клеток), чёрные в f6-h8 (6 клеток).
     */
    fun triangle(): GameRules {
        val whiteHome = buildList {
            for (row in 0..2) {
                for (col in 0..row) add(row * 8 + col)
            }
        }.toIntArray()
        val blackHome = buildList {
            for (row in 5..7) {
                val offset = 7 - row
                for (col in 7 downTo 7 - offset) add(row * 8 + col)
            }
        }.toIntArray()
        return GameRules.fromHomes(whiteHome, blackHome, menPerSide = 6, id = "triangle")
    }

    /** Все доступные пресеты с названиями на языке интерфейса. */
    fun all(language: com.ugolki.assistant.i18n.AppLanguage = com.ugolki.assistant.i18n.AppLanguage.RU): List<Pair<String, GameRules>> =
        listOf(
            (if (language == com.ugolki.assistant.i18n.AppLanguage.EN) "3×3 (standard)" else "3×3 (стандарт)") to standard(),
            "3×4" to threeByFour(),
            "4×4" to fourByFour(),
            (if (language == com.ugolki.assistant.i18n.AppLanguage.EN) "Triangle" else "Треугольник") to triangle(),
        )
}
