package com.ugolki.assistant.games.core

/**
 * Игры приложения. Единый интерфейс и инфраструктура (голос, TTS, слепой
 * ввод, настройки, редактор) общие; правила, фигуры и движок — у каждой
 * игры свои, через [GamePlugin].
 */
enum class GameId(val displayName: String) {
    CORNERS("Уголки"),
    CHESS("Шахматы"),
    DRAUGHTS("Шашки");

    companion object {
        /** Имя из сохранения; неизвестное имя → null. */
        fun fromName(name: String?): GameId? =
            name?.let { wanted -> entries.firstOrNull { it.name == wanted } }
    }
}

/**
 * Пункты выпадающего меню выбора игры в заголовке. Все три игры реализованы;
 * флаг available оставлен на случай будущих пунктов.
 */
object GameMenu {
    fun items(): List<GameMenuItem> = listOf(
        GameMenuItem(GameId.CORNERS, GameId.CORNERS.displayName, available = true),
        GameMenuItem(GameId.CHESS, GameId.CHESS.displayName, available = true),
        GameMenuItem(GameId.DRAUGHTS, GameId.DRAUGHTS.displayName, available = true),
    )
}
