package com.ugolki.assistant.games.draughts

/**
 * Шашечный API — граница между Kotlin-сессией и правилами/движком
 * py-draughts. Production-реализация — [DraughtsPythonBridge] (Chaquopy,
 * SimpleEngine); JVM-тесты подставляют сценарный фейк.
 *
 * Все позиции — FEN в PDN-формате ("W:W31,32:K8,15", сторона первая),
 * ходы — UCI-строки нумерованных полей ("31-27" шаг, "4x27x38x15"
 * цепочка взятий с полным маршрутом), нумерация — своя у варианта
 * (см. [DraughtsRulesApi.squareNames]).
 *
 * Методы блокирующие и быстрые (миллисекунды); медленный поиск живёт
 * отдельно в [DraughtsEnginePort] на своём Python-потоке. GIL Python
 * сериализует вызовы из разных потоков — состояние не портится.
 */
interface DraughtsRulesApi {

    /** FEN начальной позиции варианта (пустая партия). */
    fun initialFen(variant: String): String

    /** Состояние позиции: game_over/result/side_to_move/moves_count. */
    fun status(fen: String, variant: String): DraughtsStatus

    /** Легальные ходы варианта в UCI-нотации. */
    fun legalMoves(fen: String?, variant: String): List<String>

    /** Применить ход; бросает исключение на нелегальном. */
    fun makeMove(fen: String, variant: String, uci: String): String

    /** Лучший ход движка ("uci" или "uci|depth"); "" если игра окончена. */
    fun bestMove(
        fen: String,
        variant: String,
        depth: Int,
        timeLimitSec: Double?,
        level: Int = 3,
    ): String

    /** Алгебраические имена нумерованных полей: индекс i ↔ UCI-номер i+1. */
    fun squareNames(variant: String): List<String>
}

/** Статус позиции шашек. */
data class DraughtsStatus(
    val gameOver: Boolean,
    val result: String,
    val sideToMove: String,
    val movesCount: Int,
)

/** Все 8 вариантов шашек (8×8 и 10×10), поддерживаемых py-draughts. */
object DraughtsVariants {
    val ALL = listOf(
        "russian",
        "brazilian",
        "english",
        "standard",
        "frisian",
        "antidraughts",
        "breakthrough",
        "frysk",
    )

    /** Имена вариантов для диалога новой игры и редактора. */
    val DISPLAY = mapOf(
        "russian" to "Русские (8×8)",
        "brazilian" to "Бразильские (8×8)",
        "english" to "Английские (8×8)",
        "standard" to "Международные (10×10)",
        "frisian" to "Фризские (10×10)",
        "antidraughts" to "Поддавки (10×10)",
        "breakthrough" to "Прорыв (10×10)",
        "frysk" to "Фриск! (10×10)",
    )

    private val DISPLAY_EN = mapOf(
        "russian" to "Russian (8×8)",
        "brazilian" to "Brazilian (8×8)",
        "english" to "English (8×8)",
        "standard" to "International (10×10)",
        "frisian" to "Frisian (10×10)",
        "antidraughts" to "Antidraughts (10×10)",
        "breakthrough" to "Breakthrough (10×10)",
        "frysk" to "Frysk! (10×10)",
    )

    /** Имя варианта на языке интерфейса. */
    fun displayName(id: String, language: com.ugolki.assistant.i18n.AppLanguage): String =
        if (language == com.ugolki.assistant.i18n.AppLanguage.EN) {
            DISPLAY_EN[id] ?: id
        } else {
            DISPLAY[id] ?: id
        }

    const val DEFAULT = "russian"

    /**
     * Варианты, доступные в UI: только 8×8. Остальные (10×10) остаются
     * в Python и могут быть включены позже, когда появится разметка доски.
     */
    val SUPPORTED_8X8 = listOf("russian", "brazilian", "english")

    /** Размер доски для варианта (8 или 10). */
    fun boardSizeFor(variant: String): Int = when (variant) {
        "standard", "frisian", "antidraughts", "breakthrough", "frysk" -> 10
        else -> 8
    }
}
