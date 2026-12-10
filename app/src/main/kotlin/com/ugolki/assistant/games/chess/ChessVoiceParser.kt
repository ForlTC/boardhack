package com.ugolki.assistant.games.chess

import com.ugolki.assistant.game.MoveParser
import com.ugolki.assistant.games.core.PieceType

/** Разобранная из речи шахматная фраза. */
sealed interface ChessSpokenMove {

    /** Ход по клеткам с необязательной фигурой и превращением. */
    data class Squares(
        val pieceType: PieceType?,
        val fromUser: Int,
        val toUser: Int,
        val promotion: PieceType?,
    ) : ChessSpokenMove

    /** Рокировка: короткая (король → g-файл) или длинная (→ c-файл). */
    data class Castling(val short: Boolean) : ChessSpokenMove

    data object Failure : ChessSpokenMove
}

/**
 * Разбор произнесённой шахматной фразы: «конь би один — фэ три», «е два е
 * четыре», «пешка на е пять берёт», «рокировка короткая», «е семь е восемь
 * ферзь». Слова фигур и «берёт/на» необязательны, паразиты игнорируются.
 */
object ChessVoiceParser {

    /** Русские слова фигур; значение — тип для озвучки и проверки. */
    private val PIECE_WORDS = mapOf(
        "пешка" to PieceType.PAWN, "пешкой" to PieceType.PAWN, "пешку" to PieceType.PAWN,
        "пешки" to PieceType.PAWN,
        "конь" to PieceType.KNIGHT, "конем" to PieceType.KNIGHT, "коня" to PieceType.KNIGHT,
        "конём" to PieceType.KNIGHT, "коню" to PieceType.KNIGHT,
        "слон" to PieceType.BISHOP, "слоном" to PieceType.BISHOP, "слона" to PieceType.BISHOP,
        "офицер" to PieceType.BISHOP, "офицера" to PieceType.BISHOP, "офицером" to PieceType.BISHOP,
        "ладья" to PieceType.ROOK, "ладьи" to PieceType.ROOK, "ладью" to PieceType.ROOK,
        "ладьей" to PieceType.ROOK, "тура" to PieceType.ROOK, "туру" to PieceType.ROOK,
        "ферзь" to PieceType.QUEEN, "ферзя" to PieceType.QUEEN, "ферзем" to PieceType.QUEEN,
        "королева" to PieceType.QUEEN, "королеву" to PieceType.QUEEN,
        "король" to PieceType.KING, "короля" to PieceType.KING, "королем" to PieceType.KING,
        "королём" to PieceType.KING, "царь" to PieceType.KING, "царя" to PieceType.KING,
        // Английские названия фигур.
        "pawn" to PieceType.PAWN, "knight" to PieceType.KNIGHT,
        "bishop" to PieceType.BISHOP, "rook" to PieceType.ROOK,
        "queen" to PieceType.QUEEN, "king" to PieceType.KING,
    )

    private val PROMOTION_WORDS = mapOf(
        "ферзь" to PieceType.QUEEN, "ферзем" to PieceType.QUEEN,
        "ладья" to PieceType.ROOK, "ладью" to PieceType.ROOK, "турой" to PieceType.ROOK,
        "слон" to PieceType.BISHOP, "слоном" to PieceType.BISHOP,
        "конь" to PieceType.KNIGHT, "конем" to PieceType.KNIGHT,
        "queen" to PieceType.QUEEN, "rook" to PieceType.ROOK,
        "bishop" to PieceType.BISHOP, "knight" to PieceType.KNIGHT,
    )

    private val FILLER_WORDS = setOf(
        "на", "в", "во", "с", "со", "и", "ходит", "ходитна", "играет", "берет", "берёт",
        "рубит", "ест", "кушает", "пошел", "пошёл", "идет", "идёт", "съедает", "забирает",
        "наа", "ну", "типа", "короче", "это", "туда", "сюда", "пожалуйста", "давай",
        "to", "from", "on", "the", "move", "moves", "takes", "captures", "please", "and",
    )

    /** Разбирает одну фразу; вторые и дальше квадраты игнорируются. */
    fun parse(text: String): ChessSpokenMove {
        val normalized = normalize(text)
        if (normalized.isEmpty()) return ChessSpokenMove.Failure

        // Рокировка — по ключевым словам, квадраты не нужны.
        val saysCastling = "рокировк" in normalized ||
            "кастлинг" in normalized ||
            "castl" in normalized
        if (saysCastling) {
            val short = when {
                "коротк" in normalized || "мал" in normalized ||
                    "short" in normalized || "kingside" in normalized -> true
                "длинн" in normalized || "больш" in normalized ||
                    "long" in normalized || "queenside" in normalized -> false
                else -> true
            }
            return ChessSpokenMove.Castling(short = short)
        }

        val tokens = normalized.split(" ").filter { it.isNotBlank() }
        var pieceType: PieceType? = null
        var promotion: PieceType? = null
        val squares = mutableListOf<Int>()
        var pendingFile = -1

        for (token in tokens) {
            if (token in FILLER_WORDS) continue

            // Превращение ищем только после обоих квадратов — иначе слово
            // «ферзь» было бы и фильтром фигуры, и типом превращения.
            if (squares.size >= 2) {
                PROMOTION_WORDS[token]?.let { if (promotion == null) promotion = it }
                continue
            }

            val square = squareFromToken(token)
            if (square != null) {
                squares.add(square)
                continue
            }

            // Буква и цифра могут идти отдельными словами («би», «два»).
            val rank = rankWord(token)
            if (pendingFile >= 0 && rank != null) {
                squares.add((rank - 1) * 8 + pendingFile)
                pendingFile = -1
                continue
            }
            val fileIndex = MoveParser.FILE_WORDS[token]
            if (fileIndex != null) {
                pendingFile = fileIndex
                continue
            }
            PIECE_WORDS[token]?.let { if (pieceType == null) pieceType = it }
        }

        if (squares.size >= 2) {
            return ChessSpokenMove.Squares(pieceType, squares[0], squares[1], promotion)
        }
        return ChessSpokenMove.Failure
    }

    /** Квадрат из одного токена: «б2», «e4», «61», «шестьдесятодин»? — нет. */
    private fun squareFromToken(token: String): Int? {
        // Буквенно-цифровая форма: файл (латиница/кириллица-близнец) + цифра.
        if (token.length == 2) {
            val file = fileFromChar(token[0])
            val rank = token[1] - '1'
            if (file != null && rank in 0..7) return rank * 8 + file
        }
        // Числовая форма: 61 → 6-й столбец? В пользовательской записи
        // «столбец строка»: 61 = столбец 6, строка 1 (как в MoveParser).
        if (token.length == 2 && token.all { it.isDigit() }) {
            val col = token[0] - '0'
            val row = token[1] - '0'
            if (col in 1..8 && row in 1..8) return (row - 1) * 8 + (col - 1)
        }
        // Слитная запись «аш2», «хэ4», «эйч7» — слово-столбец плюс ряд.
        return MoveParser.gluedSquare(token)
    }

    /** Латинская буква файла или кириллический близнец (а-з → a-h). */
    private fun fileFromChar(c: Char): Int? = when (c.lowercaseChar()) {
        'a', 'а' -> 0
        'b', 'б' -> 1
        'c', 'ц' -> 2
        'd', 'д' -> 3
        'e', 'е' -> 4
        'f', 'ф' -> 5
        'g', 'г' -> 6
        'h', 'и', 'х' -> 7
        else -> null
    }

    /** Русское слово-число 1..8 для отдельного токена. */
    private fun rankWord(token: String): Int? = when (token) {
        "один", "одна", "первое", "первая" -> 1
        "два", "две", "второе", "вторая" -> 2
        "три", "третье", "третья" -> 3
        "четыре", "четвертое" -> 4
        "пять", "пятое" -> 5
        "шесть", "шестое" -> 6
        "семь", "седьмое" -> 7
        "восемь", "восьмое" -> 8
        "one", "first" -> 1
        "two", "second" -> 2
        "three", "third" -> 3
        "four", "fourth" -> 4
        "five", "fifth" -> 5
        "six", "sixth" -> 6
        "seven", "seventh" -> 7
        "eight", "eighth" -> 8
        else -> null
    }

    private fun normalize(text: String): String =
        text.lowercase()
            .replace('ё', 'е')
            .replace('_', ' ')
            .replace(Regex("[^a-zа-я\\d ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}

/**
 * Сопоставление разобранных фраз с легальными ходами шахмат — аналог
 * MoveCandidates в уголках, с фильтром по фигуре и превращению.
 */
object ChessVoiceResolver {

    fun resolve(session: ChessSession, recognized: List<String>): com.ugolki.assistant.games.core.VoiceMoveResolution {
        val legal = session.legalMoves()
        if (legal.isEmpty()) {
            return com.ugolki.assistant.games.core.VoiceMoveResolution.NotUnderstood
        }

        val found = mutableSetOf<com.ugolki.assistant.games.core.UiMove>()
        for (text in recognized) {
            when (val spoken = ChessVoiceParser.parse(text)) {
                is ChessSpokenMove.Squares -> {
                    val fromEngine = session.seat.toEngine(spoken.fromUser)
                    val toEngine = session.seat.toEngine(spoken.toUser)
                    var matches = legal.filter { it.from == fromEngine && it.to == toEngine }
                    spoken.pieceType?.let { wanted ->
                        val byPiece = matches.filter { it.pieceType == wanted }
                        if (byPiece.isNotEmpty()) matches = byPiece
                    }
                    spoken.promotion?.let { wanted ->
                        val byPromotion = matches.filter { it.promotion == wanted }
                        if (byPromotion.isNotEmpty()) matches = byPromotion
                    }
                    matches.forEach { found += it }
                }
                is ChessSpokenMove.Castling -> {
                    // Рокировка: ход королём на два файла из начальной клетки.
                    val matches = legal.filter { move ->
                        move.pieceType == com.ugolki.assistant.games.core.PieceType.KING &&
                            kotlin.math.abs(move.from % 8 - move.to % 8) == 2 &&
                            move.from / 8 == move.to / 8
                    }
                    val wanted = if (spoken.short) 6 else 2
                    matches.filter { it.to % 8 == wanted }.forEach { found += it }
                }
                is ChessSpokenMove.Failure -> { /* пропускаем */ }
            }
        }

        return when {
            found.size == 1 ->
                com.ugolki.assistant.games.core.VoiceMoveResolution.Applied(found.first())
            found.size >= 2 ->
                com.ugolki.assistant.games.core.VoiceMoveResolution.Ambiguous(found.toList())
            else -> com.ugolki.assistant.games.core.VoiceMoveResolution.NotUnderstood
        }
    }
}
