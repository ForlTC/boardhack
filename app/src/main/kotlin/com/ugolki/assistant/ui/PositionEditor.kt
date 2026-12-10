package com.ugolki.assistant.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.BLACK_MAN
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_MAN
import com.ugolki.assistant.game.ChessPositionDraft
import com.ugolki.assistant.game.DraughtsPositionDraft
import com.ugolki.assistant.game.PositionDraft
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.corners.cornerPieceToView
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GameMenu
import com.ugolki.assistant.games.core.PieceType
import com.ugolki.assistant.games.core.PieceView
import com.ugolki.assistant.games.draughts.DraughtsVariants

/**
 * Редактор произвольной стартовой позиции для всех трёх игр.
 *
 * Уголки работают в пользовательской рамке (как раньше), шахматы и шашки —
 * в канонических клетках движка, но доска всегда рисуется снизу от
 * выбранной стороны пользователя. Сторона первого хода выбирается
 * отдельно: в произвольной позиции «вы играете белыми» не значит, что
 * белые начинают.
 */
@Composable
fun PositionEditor(
    currentGame: GameId,
    onCornersConfigured: (Board, Seat, GameRules, GameId) -> Unit,
    onChessConfigured: (String, Seat, GameId) -> Unit,
    onDraughtsConfigured: (String, String, Seat, GameId) -> Unit,
    onDraftChanged: (GameId, String) -> Unit,
    onLoadDraft: suspend (GameId) -> String?,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var game by remember { mutableStateOf(currentGame) }
    val s = LocalStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        ScreenHeader(title = s.t("Редактор позиции", "Position editor"), onBack = onBack)

        Spacer(modifier = Modifier.height(16.dp))

        EditorSectionTitle(s.t("Игра", "Game"))
        GameSwitchRow(
            items = GameMenu.items(s.language),
            selected = game,
            onSelect = { game = it },
        )

        Spacer(modifier = Modifier.height(12.dp))
        EditorDivider()

        when (game) {
            GameId.CORNERS -> CornersEditor(onCornersConfigured, game, onDraftChanged, onLoadDraft)
            GameId.CHESS -> ChessEditor(onChessConfigured, game, onDraftChanged, onLoadDraft)
            GameId.DRAUGHTS -> DraughtsEditor(onDraughtsConfigured, game, onDraftChanged, onLoadDraft)
        }
    }
}

// ── Уголки ──────────────────────────────────────────────────────

@Composable
private fun CornersEditor(
    onConfigured: (Board, Seat, GameRules, GameId) -> Unit,
    gameId: GameId,
    onDraftChanged: (GameId, String) -> Unit,
    onLoadDraft: suspend (GameId) -> String?,
) {
    var draft by remember { mutableStateOf(PositionDraft()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var hintMessage by remember { mutableStateOf<String?>(null) }
    var touched by remember { mutableStateOf(false) }
    val s = LocalStrings.current

    // Любое изменение сразу уходит в сохранение: черновик не должен теряться
    // при закрытии редактора, смене игры или начале партии.
    val applyDraft: (PositionDraft) -> Unit = { next ->
        draft = next
        touched = true
        onDraftChanged(gameId, next.serialize())
    }

    LaunchedEffect(gameId) {
        val data = onLoadDraft(gameId)
        if (data != null && !touched) {
            draft = PositionDraft.deserialize(data)
        }
    }

    val userPiece = draft.userPiece
    val whiteEnabled = !(draft.mirrorEnabled && userPiece == BLACK_MAN)
    val blackEnabled = !(draft.mirrorEnabled && userPiece == WHITE_MAN)

    EditorSectionTitle(s.t("Ставить шашку:", "Place piece:"))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = draft.placingPiece == WHITE_MAN,
            enabled = whiteEnabled,
            onClick = { applyDraft(draft.setPlacingPiece(WHITE_MAN)) },
        )
        Text(text = s.t("Белые", "White"), color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.width(24.dp))
        RadioButton(
            selected = draft.placingPiece == BLACK_MAN,
            enabled = blackEnabled,
            onClick = { applyDraft(draft.setPlacingPiece(BLACK_MAN)) },
        )
        Text(text = s.t("Чёрные", "Black"), color = MaterialTheme.colorScheme.onSurface)
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = when (userPiece) {
            WHITE_MAN -> s.t("Вы играете белыми", "You play white")
            BLACK_MAN -> s.t("Вы играете чёрными", "You play black")
            else -> s.t(
                "Первая шашка в нижней половине определит ваш цвет",
                "The first piece in the bottom half sets your color",
            )
        },
        style = MaterialTheme.typography.bodyMedium,
        color = if (userPiece != null) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    )

    Spacer(modifier = Modifier.height(16.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = draft.mirrorEnabled,
            onCheckedChange = { applyDraft(draft.setMirrorEnabled(it)) },
        )
        Text(
            text = s.t("Зеркальная расстановка", "Mirrored setup"),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = if (draft.mirrorEnabled) s.t("вкл.", "on") else s.t("выкл.", "off"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = if (draft.mirrorEnabled) {
            s.t(
                "Свои шашки ставьте в нижней половине — соперник " +
                    "расставится зеркально. Подсвечена ваша цель.",
                "Place your pieces in the bottom half; the opponent is set up " +
                    "mirrored. Your target is highlighted.",
            )
        } else {
            s.t(
                "Свои шашки — в нижней половине, соперника — в верхней. " +
                    "Подсвечены клетки, куда должны прийти ваши шашки.",
                "Your pieces go in the bottom half, the opponent's in the top. " +
                    "Squares your pieces should reach are highlighted.",
            )
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    BoardView(
        cells = draft.cells.map { cornerPieceToView(it) },
        seat = Seat.WHITE,
        ownSide = if (draft.userPiece == BLACK_MAN) BLACK else WHITE,
        selectedSq = null,
        legalTargets = emptySet(),
        lastMove = null,
        engineMove = null,
        enabled = true,
        onSquareClick = { userSq ->
            val next = draft.toggleSquare(userSq)
            if (next == draft) {
                hintMessage = s.t(
                    "Свою шашку ставьте в нижнюю половину, " +
                        "соперника — в верхнюю. Цвет задаёт первая шашка внизу.",
                    "Place your piece in the bottom half, the opponent's in the " +
                        "top. The first piece at the bottom sets the color.",
                )
            } else {
                hintMessage = null
                applyDraft(next)
            }
        },
        whiteTargetCells = draft.whiteTargetCells,
        blackTargetCells = draft.blackTargetCells,
    )

    Spacer(modifier = Modifier.height(16.dp))

    EditorActions(
        onReset = {
            errorMessage = null
            hintMessage = null
            applyDraft(draft.clearPieces())
        },
        onStart = {
            val seat = draft.userSeat
            if (seat == null || !draft.canStart()) {
                errorMessage = s.t(
                    "Поставьте хотя бы по одной шашке каждой стороны",
                    "Place at least one piece for each side",
                )
            } else {
                errorMessage = null
                applyDraft(draft)
                val board = draft.toBoard(seat)
                onConfigured(board, seat, GameRules.customFromBoard(board), gameId)
            }
        },
    )

    EditorMessages(errorMessage, hintMessage)
}

// ── Шахматы ─────────────────────────────────────────────────────

@Composable
private fun ChessEditor(
    onConfigured: (String, Seat, GameId) -> Unit,
    gameId: GameId,
    onDraftChanged: (GameId, String) -> Unit,
    onLoadDraft: suspend (GameId) -> String?,
) {
    var draft by remember { mutableStateOf(ChessPositionDraft()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var touched by remember { mutableStateOf(false) }
    val s = LocalStrings.current

    val applyDraft: (ChessPositionDraft) -> Unit = { next ->
        draft = next
        touched = true
        onDraftChanged(gameId, next.serialize())
    }

    LaunchedEffect(gameId) {
        val data = onLoadDraft(gameId)
        if (data != null && !touched) {
            draft = ChessPositionDraft.deserialize(data)
        }
    }

    EditorSectionTitle(s.t("Фигура", "Piece"))
    ChessPiecePalette(
        selected = draft.placing,
        onSelect = { applyDraft(draft.setPlacing(it)) },
    )

    Spacer(modifier = Modifier.height(16.dp))

    EditorSectionTitle(s.t("Вы играете за", "You play"))
    SideChoice(
        side = draft.userSide,
        onSelect = { applyDraft(draft.setUserSide(it)) },
    )

    Spacer(modifier = Modifier.height(12.dp))

    EditorSectionTitle(s.t("Первый ход", "First move"))
    SideChoice(
        side = draft.sideToMove,
        onSelect = { applyDraft(draft.setSideToMove(it)) },
    )

    Spacer(modifier = Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = draft.mirrorEnabled,
            onCheckedChange = { applyDraft(draft.setMirrorEnabled(it)) },
        )
        Text(
            text = s.t("Зеркальная расстановка", "Mirrored setup"),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = if (draft.mirrorEnabled) s.t("вкл.", "on") else s.t("выкл.", "off"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = s.t(
            "Нажмите на клетку, чтобы поставить выбранную фигуру; " +
                "повторное нажатие убирает её. Нужно ровно по одному королю.",
            "Tap a square to place the selected piece; tap again to remove it. " +
                "Exactly one king per side is required.",
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    BoardView(
        cells = draft.cells,
        seat = draft.seat,
        ownSide = draft.userSide,
        selectedSq = null,
        legalTargets = emptySet(),
        lastMove = null,
        engineMove = null,
        enabled = true,
        onSquareClick = { userSq -> applyDraft(draft.place(userSq)) },
    )

    Spacer(modifier = Modifier.height(16.dp))

    EditorSectionTitle(s.t("Права рокировки", "Castling rights"))
    CastlingRow(
        whiteKingSide = draft.whiteKingSide,
        whiteQueenSide = draft.whiteQueenSide,
        blackKingSide = draft.blackKingSide,
        blackQueenSide = draft.blackQueenSide,
        onWhiteKingSide = { applyDraft(draft.copy(whiteKingSide = it)) },
        onWhiteQueenSide = { applyDraft(draft.copy(whiteQueenSide = it)) },
        onBlackKingSide = { applyDraft(draft.copy(blackKingSide = it)) },
        onBlackQueenSide = { applyDraft(draft.copy(blackQueenSide = it)) },
    )

    Spacer(modifier = Modifier.height(16.dp))

    EditorActions(
        onReset = {
            errorMessage = null
            applyDraft(draft.clearPieces())
        },
        onStart = {
            val error = draft.validationError(s.language)
            if (error != null) {
                errorMessage = error
            } else {
                errorMessage = null
                applyDraft(draft)
                onConfigured(draft.toFen(), draft.seat, gameId)
            }
        },
    )

    EditorMessages(errorMessage, null)
}

@Composable
private fun ChessPiecePalette(
    selected: PieceView,
    onSelect: (PieceView) -> Unit,
) {
    val types = listOf(
        PieceType.PAWN,
        PieceType.KNIGHT,
        PieceType.BISHOP,
        PieceType.ROOK,
        PieceType.QUEEN,
        PieceType.KING,
    )
    for (side in listOf(WHITE, BLACK)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            types.forEach { type ->
                val piece = PieceView(type, side)
                val isSelected = selected == piece
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = CircleShape,
                        )
                        .clickable { onSelect(piece) }
                        .padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ChessPieceIcon(
                        pieceType = type,
                        side = side,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun CastlingRow(
    whiteKingSide: Boolean,
    whiteQueenSide: Boolean,
    blackKingSide: Boolean,
    blackQueenSide: Boolean,
    onWhiteKingSide: (Boolean) -> Unit,
    onWhiteQueenSide: (Boolean) -> Unit,
    onBlackKingSide: (Boolean) -> Unit,
    onBlackQueenSide: (Boolean) -> Unit,
) {
    val s = LocalStrings.current
    CheckRow(s.t("Белые: короткая", "White: kingside"), whiteKingSide, onWhiteKingSide)
    CheckRow(s.t("Белые: длинная", "White: queenside"), whiteQueenSide, onWhiteQueenSide)
    CheckRow(s.t("Чёрные: короткая", "Black: kingside"), blackKingSide, onBlackKingSide)
    CheckRow(s.t("Чёрные: длинная", "Black: queenside"), blackQueenSide, onBlackQueenSide)
}

// ── Шашки ───────────────────────────────────────────────────────

@Composable
private fun DraughtsEditor(
    onConfigured: (String, String, Seat, GameId) -> Unit,
    gameId: GameId,
    onDraftChanged: (GameId, String) -> Unit,
    onLoadDraft: suspend (GameId) -> String?,
) {
    var draft by remember { mutableStateOf(DraughtsPositionDraft()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var touched by remember { mutableStateOf(false) }
    val s = LocalStrings.current

    val applyDraft: (DraughtsPositionDraft) -> Unit = { next ->
        draft = next
        touched = true
        onDraftChanged(gameId, next.serialize())
    }

    LaunchedEffect(gameId) {
        val data = onLoadDraft(gameId)
        if (data != null && !touched) {
            draft = DraughtsPositionDraft.deserialize(data)
        }
    }

    EditorSectionTitle(s.t("Разновидность", "Variant"))
    DraughtsVariants.SUPPORTED_8X8.forEach { id ->
        RadioLine(
            label = DraughtsVariants.displayName(id, s.language),
            selected = draft.variant == id,
            onClick = { applyDraft(draft.setVariant(id)) },
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

    EditorSectionTitle(s.t("Ставить фигуру", "Place piece"))
    DraughtsPieceChoice(
        selected = draft.placing,
        onSelect = { applyDraft(draft.setPlacing(it)) },
    )

    Spacer(modifier = Modifier.height(12.dp))

    EditorSectionTitle(s.t("Вы играете за", "You play"))
    SideChoice(
        side = draft.userSide,
        onSelect = { applyDraft(draft.setUserSide(it)) },
    )

    Spacer(modifier = Modifier.height(12.dp))

    EditorSectionTitle(s.t("Первый ход", "First move"))
    SideChoice(
        side = draft.sideToMove,
        onSelect = { applyDraft(draft.setSideToMove(it)) },
    )

    Spacer(modifier = Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = draft.mirrorEnabled,
            onCheckedChange = { applyDraft(draft.setMirrorEnabled(it)) },
        )
        Text(
            text = s.t("Зеркальная расстановка", "Mirrored setup"),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = if (draft.mirrorEnabled) s.t("вкл.", "on") else s.t("выкл.", "off"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = s.t(
            "Шашки ставятся только на тёмные клетки. На последней " +
                "линии шашка должна быть дамкой.",
            "Draughts go on dark squares only. On the last rank a piece " +
                "must be a king.",
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    BoardView(
        cells = draft.cells,
        seat = draft.seat,
        ownSide = draft.userSide,
        selectedSq = null,
        legalTargets = emptySet(),
        lastMove = null,
        engineMove = null,
        enabled = true,
        onSquareClick = { userSq -> applyDraft(draft.place(userSq)) },
    )

    Spacer(modifier = Modifier.height(16.dp))

    EditorActions(
        onReset = {
            errorMessage = null
            applyDraft(draft.clearPieces())
        },
        onStart = {
            val error = draft.validationError(s.language)
            if (error != null) {
                errorMessage = error
            } else {
                errorMessage = null
                applyDraft(draft)
                onConfigured(draft.variant, draft.toFen(), draft.seat, gameId)
            }
        },
    )

    EditorMessages(errorMessage, null)
}

@Composable
private fun DraughtsPieceChoice(
    selected: PieceView,
    onSelect: (PieceView) -> Unit,
) {
    val s = LocalStrings.current
    val options = listOf(
        PieceView(PieceType.MAN, WHITE) to s.t("Белая шашка", "White man"),
        PieceView(PieceType.DAMKA, WHITE) to s.t("Белая дамка", "White king"),
        PieceView(PieceType.MAN, BLACK) to s.t("Чёрная шашка", "Black man"),
        PieceView(PieceType.DAMKA, BLACK) to s.t("Чёрная дамка", "Black king"),
    )
    options.forEach { (piece, label) ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = selected == piece,
                onClick = { onSelect(piece) },
            )
            PieceDot(piece)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = label, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun PieceDot(piece: PieceView) {
    val fill = if (piece.side == WHITE) Color(0xFFFAF7EE) else Color(0xFF292724)
    val border = if (piece.side == WHITE) Color(0xFF4A4036) else Color(0xFFD8D0C0)
    Box(
        modifier = Modifier
            .size(22.dp)
            .border(2.dp, border, CircleShape)
            .background(fill, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (piece.type == PieceType.DAMKA) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(border, CircleShape),
            )
        }
    }
}

// ── Общие элементы ──────────────────────────────────────────────

@Composable
private fun SideChoice(side: Int, onSelect: (Int) -> Unit) {
    val s = LocalStrings.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = side == WHITE, onClick = { onSelect(WHITE) })
        Text(text = s.t("Белые", "White"), color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.width(24.dp))
        RadioButton(selected = side == BLACK, onClick = { onSelect(BLACK) })
        Text(text = s.t("Чёрные", "Black"), color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun RadioLine(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(text = label, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(text = label, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun EditorActions(onReset: () -> Unit, onStart: () -> Unit) {
    val s = LocalStrings.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f)) {
            Text(s.t("Сбросить", "Reset"))
        }
        Button(onClick = onStart, modifier = Modifier.weight(1f)) {
            Text(s.t("Начать игру", "Start game"))
        }
    }
}

@Composable
private fun EditorMessages(errorMessage: String?, hintMessage: String?) {
    if (errorMessage != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
    if (hintMessage != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = hintMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EditorSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun EditorDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
    Spacer(modifier = Modifier.height(16.dp))
}
