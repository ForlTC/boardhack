package com.ugolki.assistant.games.draughts

import com.ugolki.assistant.game.MoveParser
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.UiMove
import com.ugolki.assistant.games.core.VoiceMoveResolution

/** Разобранная из текста/речи шашечная фраза. */
sealed interface DraughtsSpokenMove {

    /** Маршрут из пользовательских клеток: 2 — шаг, 3+ — цепочка взятий. */
    data class Route(
        val squares: List<Int>,
        val damkaOnly: Boolean,
    ) : DraughtsSpokenMove

    data object Failure : DraughtsSpokenMove
}

/** Таблица слов-цифр 1..8 для отдельного токена (русские и английские). */
internal val RANK_WORDS = mapOf(
    "один" to 1, "одна" to 1, "первая" to 1,
    "два" to 2, "две" to 2, "вторая" to 2,
    "три" to 3, "третья" to 3,
    "четыре" to 4, "четвертая" to 4,
    "пять" to 5, "пятая" to 5,
    "шесть" to 6, "шестая" to 6,
    "семь" to 7, "седьмая" to 7,
    "восемь" to 8, "восьмая" to 8,
    "one" to 1, "first" to 1,
    "two" to 2, "second" to 2,
    "three" to 3, "third" to 3,
    "four" to 4, "fourth" to 4,
    "five" to 5, "fifth" to 5,
    "six" to 6, "sixth" to 6,
    "seven" to 7, "seventh" to 7,
    "eight" to 8, "eighth" to 8,
)

/** Файлы: латиница + кириллические близнецы (шашечная традиция а-з). */
internal fun draughtsFileIndex(c: Char): Int? = when (c.lowercaseChar()) {
    'a', 'а' -> 0
    'b', 'б' -> 1
    'c', 'в', 'с' -> 2
    'd', 'г' -> 3
    'e', 'д', 'е' -> 4
    'f', 'ф' -> 5
    'g', 'ж' -> 6
    'h', 'з', 'и', 'х' -> 7
    else -> null
}

/** Квадрат из токена "c3"/"с3"; null — не квадрат. */
internal fun draughtsSquareFromToken(token: String): Int? {
    if (token.length != 2) return null
    val file = draughtsFileIndex(token[0]) ?: return null
    val rank = token[1] - '1'
    if (rank !in 0..7) return null
    return rank * 8 + file
}

/**
 * Текстовый парсер шашек: "c3-d4", "c3 d4", "c3d4", цепочки
 * "c3-e5-g7", кириллица ("с3 е5"). Легальность проверяет сессия.
 */
object DraughtsTextParser {

    fun parse(text: String): DraughtsSpokenMove {
        val normalized = text.lowercase().replace('ё', 'е').trim()
        if (normalized.isBlank()) return DraughtsSpokenMove.Failure

        val tokens = normalized.split(Regex("[^a-zа-я\\d-]+")).filter { it.isNotBlank() }
        val squares = mutableListOf<Int>()
        for (token in tokens) {
            val compact = token.replace("-", "")
            // Связная запись "c3d4" / "c3e5g7": пары файл+цифра.
            if (compact.length >= 4 && compact.length % 2 == 0 &&
                compact.indices.chunked(2).all { (f, r) ->
                    draughtsFileIndex(compact[f]) != null && compact[r].isDigit() &&
                        (compact[r] - '1') in 0..7
                }
            ) {
                compact.indices.chunked(2).forEach { (f, r) ->
                    squares.add((compact[r] - '1') * 8 + draughtsFileIndex(compact[f])!!)
                }
                continue
            }
            draughtsSquareFromToken(compact)?.let {
                squares.add(it)
            }
        }

        if (squares.size < 2) return DraughtsSpokenMove.Failure
        return DraughtsSpokenMove.Route(squares, damkaOnly = false)
    }
}

/**
 * Разбор произнесённой шашечной фразы: «си три е пять же семь» (шаг или
 * цепочка), слово «дамка» — фильтр ходов дамкой.
 */
object DraughtsVoiceParser {

    private const val DAMKA_WORD = "дамка"
    private const val DAMKA_WORD_ALT = "дамку"
    private const val KING_WORD = "king"

    private val FILLER = setOf(
        "на", "в", "во", "и", "с", "ходит", "идет", "пошел", "берет", "рубит",
        "ест", "через", "ну", "типа", "короче", "это", "пожалуйста", "давай",
        "to", "from", "through", "on", "the", "and", "takes", "captures",
        "moves", "please",
    )

    fun parse(text: String): DraughtsSpokenMove {
        val normalized = text.lowercase().replace('ё', 'е').trim()
        if (normalized.isBlank()) return DraughtsSpokenMove.Failure

        val damkaOnly = DAMKA_WORD in normalized ||
            DAMKA_WORD_ALT in normalized ||
            KING_WORD in normalized
        val tokens = normalized.split(Regex("[^a-zа-я\\d]+")).filter { it.isNotBlank() }
        val squares = mutableListOf<Int>()
        var pendingFile = -1

        for (token in tokens) {
            if (token in FILLER || token == DAMKA_WORD ||
                token == DAMKA_WORD_ALT || token == KING_WORD
            ) {
                continue
            }

            // Слитная запись «h2», «аш2», «хэ4» (распознаватель часто не
            // разделяет столбец и ряд пробелом).
            val square = draughtsSquareFromToken(token) ?: MoveParser.gluedSquare(token)
            if (square != null) {
                squares.add(square)
                continue
            }
            // Буква и цифра отдельными словами («си», «три»).
            val rank = RANK_WORDS[token]
            if (pendingFile >= 0 && rank != null) {
                squares.add((rank - 1) * 8 + pendingFile)
                pendingFile = -1
                continue
            }
            val file = MoveParser.FILE_WORDS[token]
            if (file != null) {
                pendingFile = file
            }
        }

        if (squares.size < 2) return DraughtsSpokenMove.Failure
        return DraughtsSpokenMove.Route(squares, damkaOnly)
    }
}

/**
 * Сопоставление разобранных фраз с легальными ходами шашек. Голос с
 * полной цепочкой даёт точное совпадение маршрута; короткая фраза —
 * совпадение по концам (несколько маршрутов → уточните).
 */
object DraughtsVoiceResolver {

    fun resolve(session: DraughtsSession, recognized: List<String>): VoiceMoveResolution {
        val legal = session.legalMoves()
        if (legal.isEmpty()) return VoiceMoveResolution.NotUnderstood

        val found = mutableSetOf<UiMove>()
        for (text in recognized) {
            when (val spoken = DraughtsVoiceParser.parse(text)) {
                is DraughtsSpokenMove.Route -> {
                    val engineRoute = spoken.squares.map { session.seat.toEngine(it) }
                    var matches = if (engineRoute.size > 2) {
                        legal.filter { it.path == engineRoute }
                    } else {
                        legal.filter {
                            it.from == engineRoute.first() && it.to == engineRoute.last()
                        }
                    }
                    if (spoken.damkaOnly) {
                        val byDamka = matches.filter { it.pieceType == PieceType.DAMKA }
                        if (byDamka.isNotEmpty()) matches = byDamka
                    }
                    matches.forEach { found += it }
                }
                is DraughtsSpokenMove.Failure -> { /* пропускаем */ }
            }
        }

        return when {
            found.size == 1 -> VoiceMoveResolution.Applied(found.first())
            found.size >= 2 -> VoiceMoveResolution.Ambiguous(found.toList())
            else -> VoiceMoveResolution.NotUnderstood
        }
    }
}
