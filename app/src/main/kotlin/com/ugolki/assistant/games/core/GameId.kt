package com.ugolki.assistant.games.core

import com.ugolki.assistant.i18n.AppLanguage

/**
 * Игры приложения. Единый интерфейс и инфраструктура (голос, TTS, слепой
 * ввод, настройки, редактор) общие; правила, фигуры и движок — у каждой
 * игры свои, через [GamePlugin].
 */
enum class GameId {
    CORNERS,
    CHESS,
    DRAUGHTS;

    /** Название игры на языке интерфейса. */
    fun displayName(language: AppLanguage = AppLanguage.RU): String = when (this) {
        CORNERS -> if (language == AppLanguage.EN) "Corners" else "Уголки"
        CHESS -> if (language == AppLanguage.EN) "Chess" else "Шахматы"
        DRAUGHTS -> if (language == AppLanguage.EN) "Draughts" else "Шашки"
    }

    companion object {
        /** Имя из сохранения; неизвестное имя → null. */
        fun fromName(name: String?): GameId? =
            name?.let { wanted -> entries.firstOrNull { it.name == wanted } }
    }
}

/**
 * Пункты выпадающего меню выбора игры в заголовке. Все три игры реализованы;
 * флаг available оставлен на случай будущих пунктов. Порядок задаёт и меню,
 * и вкладки редактора: первая игра (шахматы) открывается по умолчанию.
 */
object GameMenu {
    fun items(language: AppLanguage = AppLanguage.RU): List<GameMenuItem> = listOf(
        GameMenuItem(GameId.CHESS, GameId.CHESS.displayName(language), available = true),
        GameMenuItem(GameId.DRAUGHTS, GameId.DRAUGHTS.displayName(language), available = true),
        GameMenuItem(GameId.CORNERS, GameId.CORNERS.displayName(language), available = true),
    )

    /** Игра, выбранная при первом запуске: первая в списке. */
    val defaultGame: GameId get() = GameId.CHESS
}
