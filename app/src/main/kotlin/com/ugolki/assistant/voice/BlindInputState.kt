package com.ugolki.assistant.voice

import com.ugolki.assistant.games.core.PieceType

/**
 * Состояние «слепого» ввода: экран разделён на две половины, каждая — на
 * восемь кнопок (слева буквы a–h, справа цифры 1–8, снизу вверх).
 *
 * Ход = четыре группы: буква-откуда, цифра-откуда, буква-куда, цифра-куда.
 *
 * Правила:
 *  - половина, которая ждёт ввода, разбита на кнопки; нажатие кнопки
 *    выбирает букву/цифру (её же произносит приложение);
 *  - кнопку можно менять, пока половина не подтверждена;
 *  - тап по подтверждённой половине (или кнопка «Подтвердить») фиксирует
 *    выбранное и переводит ход дальше; пустую группу так перепрыгнуть
 *    нельзя;
 *  - после цифры «куда» ход применяется сразу;
 *  - зажатие на левой половине — отмена, на правой — повторить ход движка.
 *
 * Время в автомате не участвует: подтверждение всегда ручное.
 */
object BlindInputConfig {
    /** Максимальная координата: восемь кнопок в каждой половине. */
    const val MAX_DIGIT = 8
}

enum class BlindPhase {
    FROM_COL, FROM_ROW, TO_COL, TO_ROW, PROMOTION, COMMITTED, ERROR
}

/**
 * Чисто-JVM автомат: на вход — выбор кнопки или подтверждение, на выход —
 * новое состояние. Не зависит от Android.
 */
data class BlindInputState(
    val phase: BlindPhase = BlindPhase.FROM_COL,
    val fromCol: Int? = null,
    val fromRow: Int? = null,
    val toCol: Int? = null,
    val toRow: Int? = null,
    val promotionOptions: List<PieceType> = emptyList(),
    val selectedPromotion: PieceType? = null,
    val currentDigit: Int = 0,
    val error: String? = null,
    /** Сколько групп закрыто всего — по приращению ViewModel включает вибро. */
    val digitsSaved: Int = 0,
    /** Язык сообщений об ошибке. */
    val language: com.ugolki.assistant.i18n.AppLanguage =
        com.ugolki.assistant.i18n.AppLanguage.RU,
) {

    /** Собранные координаты (0-based, в системе пользователя), если все есть. */
    val currentMove: Pair<Int, Int>? get() {
        val fromColumn = fromCol ?: return null
        val from = fromRow ?: return null
        val toColumn = toCol ?: return null
        val to = toRow ?: return null
        return (from - 1) * 8 + (fromColumn - 1) to (to - 1) * 8 + (toColumn - 1)
    }

    /** Ход готов к применению. */
    val committedMove: Pair<Int, Int>? get() = if (phase == BlindPhase.COMMITTED) currentMove else null

    val isActive: Boolean
        get() = phase !in listOf(
            BlindPhase.COMMITTED,
            BlindPhase.ERROR,
        )

    /** На какой стороне ожидается ввод в текущей фазе. */
    val expectsLeft: Boolean
        get() = when (phase) {
            BlindPhase.FROM_COL, BlindPhase.TO_COL, BlindPhase.PROMOTION -> true
            BlindPhase.FROM_ROW, BlindPhase.TO_ROW -> false
            else -> false
        }

    /**
     * Значение половины: выбранное сейчас на активной (0 — ещё ничего),
     * подтверждённое — у соседней. В фазе «откуда» соседняя пуста.
     */
    fun valueOnSide(isLeft: Boolean): Int? = when (phase) {
        BlindPhase.FROM_COL ->
            if (isLeft) currentDigit.takeIf { it > 0 } else null
        BlindPhase.FROM_ROW ->
            if (isLeft) fromCol else currentDigit.takeIf { it > 0 }
        BlindPhase.TO_COL ->
            if (isLeft) currentDigit.takeIf { it > 0 } else fromRow
        BlindPhase.TO_ROW ->
            if (isLeft) toCol else currentDigit.takeIf { it > 0 }
        BlindPhase.PROMOTION ->
            if (isLeft) currentDigit.takeIf { it > 0 } else toRow
        else -> null
    }

    /** Половина ждёт ввода: на ней кнопки букв или цифр. */
    fun sideActive(isLeft: Boolean): Boolean = isActive &&
        ((phase == BlindPhase.FROM_COL || phase == BlindPhase.TO_COL ||
            phase == BlindPhase.PROMOTION) == isLeft)

    /**
     * Нажатие кнопки на активной половине: выбирает букву или цифру.
     * Повторные нажатия меняют выбор, пока группа не закрыта.
     */
    fun select(value: Int): BlindInputState {
        if (!isActive) return this
        if (phase == BlindPhase.PROMOTION) {
            val option = promotionOptions.getOrNull(value - 1) ?: return this
            return copy(selectedPromotion = option, currentDigit = value, error = null)
        }
        if (value !in 1..BlindInputConfig.MAX_DIGIT) return this
        return setDigit(value)
    }

    /**
     * Перейти к выбору фигуры превращения для уже собранного хода.
     * По умолчанию выбран ферзь, если он есть среди вариантов.
     */
    fun enterPromotion(options: List<PieceType>): BlindInputState {
        if (options.isEmpty()) return this
        val selected = if (PieceType.QUEEN in options) PieceType.QUEEN else options.first()
        return copy(
            phase = BlindPhase.PROMOTION,
            promotionOptions = options,
            selectedPromotion = selected,
            currentDigit = options.indexOf(selected) + 1,
            error = null,
        )
    }

    /**
     * Подтверждение текущей группы: тап по другой половине, кнопка
     * «Подтвердить» или клавиша наушников. Пустую группу подтвердить
     * нельзя — ввод продолжаем с той же половины.
     */
    fun confirmDigit(): BlindInputState {
        if (!isActive) return this
        if (currentDigit == 0) return this
        return saveCurrentDigit().advancePhase()
    }

    /** Полный сброс состояния. */
    fun reset(): BlindInputState = BlindInputState(language = language)

    private fun saveCurrentDigit(): BlindInputState = when (phase) {
        BlindPhase.FROM_COL -> copy(fromCol = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        BlindPhase.FROM_ROW -> copy(fromRow = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        BlindPhase.TO_COL -> copy(toCol = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        BlindPhase.TO_ROW -> copy(toRow = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        BlindPhase.PROMOTION -> copy(digitsSaved = digitsSaved + 1)
        else -> this
    }

    private fun advancePhase(): BlindInputState = when (phase) {
        BlindPhase.FROM_COL -> copy(phase = BlindPhase.FROM_ROW, error = null)
        BlindPhase.FROM_ROW -> if (fromCol != null && fromRow != null) {
            copy(phase = BlindPhase.TO_COL, error = null)
        } else {
            copy(phase = BlindPhase.ERROR, error = incompleteMoveError())
        }
        BlindPhase.TO_COL -> copy(phase = BlindPhase.TO_ROW, error = null)
        BlindPhase.TO_ROW -> if (toCol != null && toRow != null) {
            copy(phase = BlindPhase.COMMITTED, error = null)
        } else {
            copy(phase = BlindPhase.ERROR, error = incompleteMoveError())
        }
        BlindPhase.PROMOTION -> copy(phase = BlindPhase.COMMITTED, error = null)
        else -> this
    }

    private fun incompleteMoveError(): String =
        if (language == com.ugolki.assistant.i18n.AppLanguage.EN) {
            "Incomplete move. Start over."
        } else {
            "Неполный ход. Начните заново."
        }

    private fun setDigit(value: Int): BlindInputState = when (phase) {
        BlindPhase.FROM_COL -> copy(fromCol = value, currentDigit = value, error = null)
        BlindPhase.FROM_ROW -> copy(fromRow = value, currentDigit = value, error = null)
        BlindPhase.TO_COL -> copy(toCol = value, currentDigit = value, error = null)
        BlindPhase.TO_ROW -> copy(toRow = value, currentDigit = value, error = null)
        BlindPhase.PROMOTION -> promotionOptions.getOrNull(value - 1)?.let { option ->
            copy(selectedPromotion = option, currentDigit = value, error = null)
        } ?: this
        else -> this
    }
}