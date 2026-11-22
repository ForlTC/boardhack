package com.ugolki.assistant.voice

/**
 * Состояние «слепого» ввода тапами: две полноразмерные половины экрана,
 * цифра = количество тапов (1–8), ход = четыре цифры в пользовательской
 * рамке: строка-откуда (левая), столбец-откуда (правая), строка-куда
 * (левая), столбец-куда (правая).
 *
 * Правила группы тапов:
 *  - интервал < 450 мс на той же половине — тапы продолжают текущую цифру;
 *  - тап по другой половине — закрывает цифру и переходит к следующей фазе;
 *    этот же тап считается первым тапом новой цифры. Первый тап левой после
 *    «откуда» — сигнал «принято» и начало «куда»;
 *  - пауза ≥ 450 мс и тап по той же половине — цифра перезапускается заново
 *    (исправление ошибки счёта без длинного нажатия);
 *  - больше 8 тапов в группе — цифра сбрасывается, двойная вибрация;
 *  - ход применяется по тапу на другую половину из фазы «столбец-куда»,
 *    по кнопке «Принять ход» или после 1200 мс тишины (таймер в ViewModel).
 *
 * Все пороги времени в одном месте, чтобы легко подстраивать под устройство.
 */
object BlindInputConfig {
    /** Максимальный интервал между тапами внутри одной цифры, мс. */
    const val SAME_DIGIT_GAP_MAX_MS = 450L
    /** Тишина, после которой ход применён сам, мс (таймер в ViewModel). */
    const val COMMIT_SILENCE_MS = 1200L
    /** Максимальное количество тапов в одной цифре. */
    const val MAX_TAPS_PER_DIGIT = 8
}

enum class BlindPhase {
    FROM_ROW, FROM_COL, TO_ROW, TO_COL, COMMITTED, ERROR
}

/**
 * Чисто-JVM автомат: на вход — тап (левая/правая половина) и метка времени,
 * на выход — новое состояние. Не зависит от Android.
 */
data class BlindInputState(
    val phase: BlindPhase = BlindPhase.FROM_ROW,
    val fromRow: Int? = null,
    val fromCol: Int? = null,
    val toRow: Int? = null,
    val toCol: Int? = null,
    val currentDigit: Int = 0,
    val lastTapTime: Long = 0,
    val error: String? = null,
    /** Сколько цифр закрыто всего — по приращению ViewModel включает вибро. */
    val digitsSaved: Int = 0,
) {

    /** Если все четыре цифры собраны — ход в пользовательских клетках (0-based). */
    val committedMove: Pair<Int, Int>? get() {
        if (phase != BlindPhase.COMMITTED) return null
        val from = fromRow ?: return null
        val fromColumn = fromCol ?: return null
        val to = toRow ?: return null
        val toColumn = toCol ?: return null
        return (from - 1) * 8 + (fromColumn - 1) to (to - 1) * 8 + (toColumn - 1)
    }

    val isActive: Boolean get() = phase !in listOf(BlindPhase.COMMITTED, BlindPhase.ERROR)

    /**
     * Регистрирует тап на левой (isLeft=true) или правой половине.
     * Правила — в документации класса.
     */
    fun tap(isLeft: Boolean, now: Long): BlindInputState {
        if (!isActive) return this

        val expectedLeft = phase == BlindPhase.FROM_ROW || phase == BlindPhase.TO_ROW
        val gap = if (lastTapTime == 0L) Long.MAX_VALUE else now - lastTapTime
        val continues = lastTapTime > 0 &&
            gap < BlindInputConfig.SAME_DIGIT_GAP_MAX_MS &&
            isLeft == expectedLeft

        if (continues) {
            val newCount = currentDigit + 1
            if (newCount > BlindInputConfig.MAX_TAPS_PER_DIGIT) {
                // Группа длиннее восьми — сбрасываем цифру той же фазы.
                return copy(
                    currentDigit = 0,
                    lastTapTime = now,
                    error = "Больше восьми тапов — цифра сброшена, считайте заново.",
                )
            }
            return setDigit(newCount, now)
        }

        // Новая группа: закрываем предыдущую цифру.
        var state = this
        if (currentDigit > 0) state = state.saveCurrentDigit()

        return if (isLeft != expectedLeft) {
            // Тап по другой половине — переход к следующей фазе (из TO_COL —
            // коммит); этот же тап — первый тап новой цифры.
            val advanced = state.advancePhase()
            if (advanced.isActive) advanced.setDigit(1, now) else advanced
        } else {
            // Та же половина после паузы — цифра перезапускается (исправление).
            state.setDigit(1, now)
        }
    }

    /** Закрывает текущую цифру и, если ход полный, переводит в фазу COMMITTED. */
    fun commit(now: Long): BlindInputState {
        if (!isActive) return this
        var state = this
        if (state.currentDigit > 0) state = state.saveCurrentDigit()
        val complete = state.fromRow != null && state.fromCol != null &&
            state.toRow != null && state.toCol != null
        return if (complete) {
            state.copy(phase = BlindPhase.COMMITTED, currentDigit = 0, lastTapTime = 0)
        } else {
            state.copy(
                phase = BlindPhase.ERROR,
                error = "Неполный ход. Долго нажмите на половину, чтобы начать заново.",
            )
        }
    }

    /** Длинное нажатие на половину: очищает сохранённую цифру этой половины. */
    fun clearHalf(isLeft: Boolean): BlindInputState {
        if (!isActive) return this
        val currentHalfIsLeft = phase == BlindPhase.FROM_ROW || phase == BlindPhase.TO_ROW
        var state = when (phase) {
            BlindPhase.FROM_ROW, BlindPhase.FROM_COL ->
                if (isLeft) copy(fromRow = null) else copy(fromCol = null)
            BlindPhase.TO_ROW, BlindPhase.TO_COL ->
                if (isLeft) copy(toRow = null) else copy(toCol = null)
            else -> this
        }
        if (isLeft == currentHalfIsLeft) {
            state = state.copy(currentDigit = 0, lastTapTime = 0)
        }
        return state.copy(error = null)
    }

    /** Полный сброс состояния. */
    fun reset(): BlindInputState = BlindInputState()

    private fun saveCurrentDigit(): BlindInputState = when (phase) {
        BlindPhase.FROM_ROW -> copy(fromRow = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        BlindPhase.FROM_COL -> copy(fromCol = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        BlindPhase.TO_ROW -> copy(toRow = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        BlindPhase.TO_COL -> copy(toCol = currentDigit, currentDigit = 0, digitsSaved = digitsSaved + 1)
        else -> this
    }

    private fun advancePhase(): BlindInputState = when (phase) {
        BlindPhase.FROM_ROW -> copy(phase = BlindPhase.FROM_COL, currentDigit = 0)
        BlindPhase.FROM_COL -> copy(phase = BlindPhase.TO_ROW, currentDigit = 0)
        BlindPhase.TO_ROW -> copy(phase = BlindPhase.TO_COL, currentDigit = 0)
        BlindPhase.TO_COL -> copy(
            phase = if (fromRow != null && fromCol != null && toRow != null && toCol != null) {
                BlindPhase.COMMITTED
            } else {
                BlindPhase.ERROR
            },
            currentDigit = 0,
            lastTapTime = 0,
            error = if (fromRow != null && fromCol != null && toRow != null && toCol != null) {
                null
            } else {
                "Неполный ход. Долго нажмите на половину, чтобы начать заново."
            },
        )
        else -> this
    }

    private fun setDigit(count: Int, now: Long): BlindInputState = when (phase) {
        BlindPhase.FROM_ROW -> copy(fromRow = count, currentDigit = count, lastTapTime = now, error = null)
        BlindPhase.FROM_COL -> copy(fromCol = count, currentDigit = count, lastTapTime = now, error = null)
        BlindPhase.TO_ROW -> copy(toRow = count, currentDigit = count, lastTapTime = now, error = null)
        BlindPhase.TO_COL -> copy(toCol = count, currentDigit = count, lastTapTime = now, error = null)
        else -> this
    }
}
