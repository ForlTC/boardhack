package com.ugolki.assistant.voice

/**
 * Состояние «слепого» ввода тапами: две полноразмерные половины экрана.
 *
 * Левая половина — буква (столбец a–h), правая — цифра (ряд 1–8).
 * Ход = четыре группы: буква-откуда, цифра-откуда, буква-куда, цифра-куда.
 *
 * Правила:
 *  - тап по ожидаемой половине увеличивает счётчик текущей группы;
 *  - тап по другой половине фиксирует текущую группу и сразу начинает
 *    новую (этот же тап считается её первым тапом), если группа не пуста;
 *  - пустую группу нельзя «перепрыгнуть» тапом по чужой половине;
 *  - `confirmDigit()` фиксирует текущую группу без нового тапа — так
 *    работают кнопка громкости вниз и таймер;
 *  - после цифры «куда» ход подтверждается вручную и сразу
 *    применяется;
 *  - больше 8 тапов — группа сбрасывается;
 *  - сброс всего ввода — `reset()`.
 *
 * Время в автомате не участвует: подтверждение всегда ручное.
 */
object BlindInputConfig {
    /** Максимальное количество тапов в одной группе. */
    const val MAX_TAPS_PER_DIGIT = 8
}

enum class BlindPhase {
    FROM_COL, FROM_ROW, TO_COL, TO_ROW, COMMITTED, ERROR
}

/**
 * Чисто-JVM автомат: на вход — тап (левая/правая половина), на выход —
 * новое состояние. Не зависит от Android.
 */
data class BlindInputState(
    val phase: BlindPhase = BlindPhase.FROM_COL,
    val fromCol: Int? = null,
    val fromRow: Int? = null,
    val toCol: Int? = null,
    val toRow: Int? = null,
    val currentDigit: Int = 0,
    val error: String? = null,
    /** Сколько групп закрыто всего — по приращению ViewModel включает вибро. */
    val digitsSaved: Int = 0,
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

    /** На какой стороне ожидается следующий тап для текущей фазы. */
    val expectsLeft: Boolean
        get() = when (phase) {
            BlindPhase.FROM_COL, BlindPhase.TO_COL -> true
            BlindPhase.FROM_ROW, BlindPhase.TO_ROW -> false
            else -> false
        }

    /**
     * Регистрирует тап на левой (isLeft=true) или правой половине.
     * Тап по той же половине увеличивает счётчик текущей цифры;
     * тап по другой половине фиксирует цифру и переходит к следующей группе.
     * Пустую группу нельзя «перепрыгнуть».
     */
    fun tap(
        isLeft: Boolean,
    ): BlindInputState {
        if (!isActive) return this

        if (isLeft == expectsLeft) {
            val newCount = currentDigit + 1
            if (newCount > BlindInputConfig.MAX_TAPS_PER_DIGIT) {
                return copy(
                    currentDigit = 0,
                    error = "Больше восьми тапов — цифра сброшена, считайте заново.",
                )
            }
            return setDigit(newCount)
        }

        // Тап по другой половине: пустую группу пропустить нельзя.
        if (currentDigit == 0) return this

        return saveCurrentDigit().advancePhase().setDigit(1)
    }

    /** Полный сброс состояния. */
    fun reset(): BlindInputState = BlindInputState()

    private fun saveCurrentDigit(): BlindInputState = when (phase) {
        BlindPhase.FROM_COL -> copy(fromCol = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        BlindPhase.FROM_ROW -> copy(fromRow = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        BlindPhase.TO_COL -> copy(toCol = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        BlindPhase.TO_ROW -> copy(toRow = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        else -> this
    }

    private fun advancePhase(): BlindInputState = when (phase) {
        BlindPhase.FROM_COL -> copy(phase = BlindPhase.FROM_ROW, error = null)
        BlindPhase.FROM_ROW -> if (fromCol != null && fromRow != null) {
            copy(phase = BlindPhase.TO_COL, error = null)
        } else {
            copy(phase = BlindPhase.ERROR, error = "Неполный ход. Начните заново.")
        }
        BlindPhase.TO_COL -> copy(phase = BlindPhase.TO_ROW, error = null)
        BlindPhase.TO_ROW -> if (toCol != null && toRow != null) {
            copy(phase = BlindPhase.COMMITTED, error = null)
        } else {
            copy(phase = BlindPhase.ERROR, error = "Неполный ход. Начните заново.")
        }
        else -> this
    }

    private fun setDigit(count: Int): BlindInputState = when (phase) {
        BlindPhase.FROM_COL -> copy(fromCol = count, currentDigit = count, error = null)
        BlindPhase.FROM_ROW -> copy(fromRow = count, currentDigit = count, error = null)
        BlindPhase.TO_COL -> copy(toCol = count, currentDigit = count, error = null)
        BlindPhase.TO_ROW -> copy(toRow = count, currentDigit = count, error = null)
        else -> this
    }
}
