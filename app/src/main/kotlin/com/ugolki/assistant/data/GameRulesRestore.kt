package com.ugolki.assistant.data

import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.RulesPresets

/**
 * Восстанавливает правила сохранённой партии по ID.
 *
 * Для партии из редактора правила выводятся из стартовой доски: дом стороны —
 * её шашки, цель — зеркало этого дома. Пресеты восстанавливаются по ID.
 */
internal fun rulesForSavedGame(rulesId: String, startBoard: Board?): GameRules? {
    if (rulesId == GameRules.CUSTOM_ID) {
        val board = startBoard ?: return null
        return runCatching { GameRules.customFromBoard(board) }.getOrNull()
    }
    return RulesPresets.all().firstOrNull { it.second.id == rulesId }?.second
        ?: if (rulesId == "standard") GameRules.STANDARD else null
}
