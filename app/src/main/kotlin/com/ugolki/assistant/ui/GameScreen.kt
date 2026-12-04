package com.ugolki.assistant.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ugolki.assistant.engine.BLACK
import com.ugolki.assistant.engine.BLACK_WINS
import com.ugolki.assistant.engine.DRAW
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.RulesPresets
import com.ugolki.assistant.engine.WHITE
import com.ugolki.assistant.engine.WHITE_WINS
import com.ugolki.assistant.game.Seat
import com.ugolki.assistant.games.chess.ChessLevels
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.GameStartConfig
import com.ugolki.assistant.games.core.toUserNotation
import com.ugolki.assistant.voice.BlindInputState
import com.ugolki.assistant.voice.BlindPhase

@Composable
fun GameScreen(
    state: GameUiState,
    onSquareTap: (Int) -> Unit,
    onUndo: () -> Unit,
    onNewGame: (Seat, GameRules) -> Unit,
    onNewGameForCurrent: (Seat, String?, String?) -> Unit,
    onSetLevel: (Int) -> Unit,
    onSwitchGame: (GameId) -> Unit,
    onBlindSelect: (Int) -> Unit,
    onBlindConfirm: () -> Unit,
    onBlindCancel: () -> Unit,
    onRepeatEngineMove: () -> Unit,
    onToggleBlindMode: () -> Unit,
    onToggleVoice: () -> Unit,
    onToggleTts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEditor: () -> Unit,
    hasVoiceRecognizer: Boolean = false,
) {
    var showNewGame by remember { mutableStateOf(false) }

    if (state.isRestoring) {
        // Партия читается из сохранения: показываем загрузку, а не стартовую
        // позицию, чтобы прошлая партия появлялась сразу и без «вспышки» 3x3.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .systemBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Загрузка партии…",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        return
    }

    if (state.isBlindMode) {
        BlindInputScreen(
            state = state,
            onSelect = onBlindSelect,
            onConfirm = onBlindConfirm,
            onCancel = onBlindCancel,
            onRepeatEngineMove = onRepeatEngineMove,
            onExit = onToggleBlindMode,
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Header(state, onSwitchGame)

        Spacer(Modifier.height(8.dp))
        StatusCard(state)
        Spacer(Modifier.height(12.dp))

        BoardView(
            cells = state.cells,
            seat = state.seat,
            boardSize = state.boardSize,
            ownSide = state.seat.engineSide,
            selectedSq = state.selectedSq,
            legalTargets = state.legalTargets,
            lastMove = state.lastMove,
            engineMove = state.engineMove,
            enabled = !state.isGameOver,
            onSquareClick = onSquareTap,
            whiteTargetCells = state.cornersRules
                ?.target(com.ugolki.assistant.engine.WHITE)
                ?.toSet()
                ?: emptySet(),
            blackTargetCells = state.cornersRules
                ?.target(com.ugolki.assistant.engine.BLACK)
                ?.toSet()
                ?: emptySet(),
        )

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onUndo,
                enabled = state.canUndo,
                modifier = Modifier.weight(1f),
            ) {
                Text("Отменить")
            }
            OutlinedButton(
                onClick = { showNewGame = true },
                modifier = Modifier.weight(1f),
            ) {
                Text("Новая игра")
            }
        }
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.inputMode == InputMode.VOICE) {
                if (hasVoiceRecognizer) {
                    MicIcon(
                        listening = state.isListening,
                        enabled = state.voiceEnabled,
                        onClick = { onToggleVoice() },
                    )
                    Spacer(modifier = Modifier.width(24.dp))
                }
            } else {
                BlindInputIcon(onClick = onToggleBlindMode)
                Spacer(modifier = Modifier.width(24.dp))
            }
            SpeakerIcon(
                enabled = state.ttsEnabled,
                onClick = { onToggleTts() },
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.weight(1f),
            ) {
                Text("Настройки")
            }
            OutlinedButton(
                onClick = onOpenEditor,
                modifier = Modifier.weight(1f),
            ) {
                Text("Редактор позиции")
            }
        }
    }

    if (showNewGame) {
        when (state.currentGame) {
            GameId.CHESS -> ChessNewGameDialog(
                currentSeat = state.seat,
                currentLevel = state.level,
                editorConfig = state.editorStartConfig,
                onDismiss = { showNewGame = false },
                onStart = { seat, startFen, level ->
                    showNewGame = false
                    onSetLevel(level)
                    onNewGameForCurrent(seat, null, startFen)
                },
            )
            GameId.DRAUGHTS -> DraughtsNewGameDialog(
                currentSeat = state.seat,
                currentLevel = state.level,
                currentVariant = state.draughtsVariant,
                editorConfig = state.editorStartConfig,
                onDismiss = { showNewGame = false },
                onStart = { seat, variant, startFen, level ->
                    showNewGame = false
                    onSetLevel(level)
                    onNewGameForCurrent(seat, variant, startFen)
                },
            )
            else -> NewGameDialog(
                currentSeat = state.seat,
                currentRules = state.cornersRules,
                onDismiss = { showNewGame = false },
                onStart = { seat, rules ->
                    showNewGame = false
                    onNewGame(seat, rules)
                },
            )
        }
    }
}

@Composable
private fun Header(state: GameUiState, onSwitchGame: (GameId) -> Unit) {
    val badge = when {
        state.isGameOver -> "КОНЕЦ"
        state.isThinking -> "ДУМАЮ…"
        state.isUserTurn -> "ХОД ЗА ВАС"
        else -> "ХОД СОПЕРНИКА"
    }
    var menuOpen by remember { mutableStateOf(false) }

    Column {
        // Шапка: заголовок со стрелкой слева, плашка хода справа. Плашка
        // прибита к верху строки — при выезде кнопок игр она не уезжает.
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                // Заголовок со стрелкой — одна кнопка выбора игры.
                Row(
                    modifier = Modifier.clickable(
                        onClickLabel = "Выбрать игру",
                    ) { menuOpen = !menuOpen },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.currentGame.displayName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(6.dp))
                    ThinChevron(open = menuOpen)
                }

                Text(
                    text = if (state.seat == Seat.WHITE) {
                        "Вы играете белыми"
                    } else {
                        "Вы играете чёрными"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
            ) {
                Text(
                    text = badge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // Кнопки игр — одной строкой под шапкой, тем же видом, что в
        // редакторе позиции.
        AnimatedVisibility(
            visible = menuOpen,
            enter = expandVertically(animationSpec = tween(200)) + fadeIn(),
            exit = fadeOut() + shrinkVertically(animationSpec = tween(200)),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(8.dp))
                GameSwitchRow(
                    items = state.games,
                    selected = state.currentGame,
                    onSelect = { id ->
                        menuOpen = false
                        onSwitchGame(id)
                    },
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun StatusCard(state: GameUiState) {
    // Высота карточки постоянна: строки под ход, глубину и сообщение
    // занимают место всегда, а полоска загрузки живёт в отдельной полосе.
    // Поэтому доска и кнопки под ней не сдвигаются, пока движок думает.
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 2.dp,
    ) {
        Column {
            // Полоска загрузки сверху, как было изначально.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
            ) {
                if (state.isThinking) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxSize())
                }
            }

            Column(Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.height(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = statusText(state),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "полуход ${state.plyCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                Spacer(Modifier.height(6.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val engineMove = state.engineMove
                    if (engineMove != null) {
                        Text(
                            text = "Сыграно за вас: ${engineMove.toUserNotation(state.seat)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = state.lastMove
                                ?.let { "Последний ход: ${it.toUserNotation(state.seat)}" }
                                ?: "Партия начата",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.engineDepth > 0) {
                        Text(
                            text = "глубина ${state.engineDepth}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    state.message?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Буквы столбцов на экране слепого ввода. */
private val BlindFileLetters = listOf("a", "b", "c", "d", "e", "f", "g", "h")

/**
 * Полноэкранный слепой ввод: левая половина — буквы a…h, правая — цифры
 * 1…8; кнопки идут снизу вверх. Половина, которая ждёт ввода, разбита на
 * кнопки; подтверждённая показывает крупное значение и кнопок не имеет.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BlindInputScreen(
    state: GameUiState,
    onSelect: (Int) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onRepeatEngineMove: () -> Unit,
    onExit: () -> Unit,
) {
    BackHandler(onBack = onExit)

    val bs = state.blindState
    val header = when (bs.phase) {
        BlindPhase.FROM_COL, BlindPhase.FROM_ROW -> "откуда"
        BlindPhase.TO_COL, BlindPhase.TO_ROW -> "куда"
        else -> ""
    }
    val canConfirm = bs.isActive && bs.currentDigit > 0

    val viewConfiguration = LocalViewConfiguration.current
    CompositionLocalProvider(
        LocalViewConfiguration provides object : ViewConfiguration {
            override val longPressTimeoutMillis: Long = 2000L
            override val doubleTapTimeoutMillis: Long =
                viewConfiguration.doubleTapTimeoutMillis
            override val doubleTapMinTimeMillis: Long =
                viewConfiguration.doubleTapMinTimeMillis
            override val touchSlop: Float = viewConfiguration.touchSlop
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .systemBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = header,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BlindHalf(
                    label = "Буква",
                    active = bs.sideActive(isLeft = true),
                    selectedValue = bs.valueOnSide(isLeft = true) ?: 0,
                    savedValue = bs.valueOnSide(isLeft = true),
                    // Кнопки снизу вверх: последний элемент в списке — внизу.
                    keys = BlindFileLetters.reversed(),
                    onSelect = onSelect,
                    onConfirm = onConfirm,
                    onLongClick = onCancel,
                    hint = "долгое — отмена",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                BlindHalf(
                    label = "Цифра",
                    active = bs.sideActive(isLeft = false),
                    selectedValue = bs.valueOnSide(isLeft = false) ?: 0,
                    savedValue = bs.valueOnSide(isLeft = false),
                    keys = (1..8).map { it.toString() }.reversed(),
                    onSelect = onSelect,
                    onConfirm = onConfirm,
                    onLongClick = { onRepeatEngineMove() },
                    hint = "долгое — повторить ход движка",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            Text(
                text = bs.error ?: if (state.isThinking) "Движок думает…" else "",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel) { Text("Отменить") }
                TextButton(onClick = onConfirm, enabled = canConfirm) {
                    Text("Подтвердить")
                }
                TextButton(onClick = onExit) { Text("Выйти") }
            }

            Text(
                text = "Нажимайте кнопки на активной половине — можно менять " +
                    "выбор. Тап по подтверждённой половине (или «Подтвердить») " +
                    "закрепляет выбор. Долгое нажатие: слева — отмена, " +
                    "справа — повторить ход движка.",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Половина экрана слепого ввода. Активную половину занимают кнопки
 * ([keys], снизу вверх); подтверждённая показывает крупное значение.
 * Зажатие на любой кнопке — действие половины (отмена / повтор хода).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BlindHalf(
    label: String,
    active: Boolean,
    /** Выбранное сейчас на активной половине (1..8) либо 0. */
    selectedValue: Int,
    /** Значение подтверждённой половины (1..8) либо null, если она активна. */
    savedValue: Int?,
    keys: List<String>,
    onSelect: (Int) -> Unit,
    onConfirm: () -> Unit,
    onLongClick: () -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(
                color = if (active) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                },
                shape = RoundedCornerShape(20.dp),
            )
            .border(
                width = if (active) 3.dp else 1.dp,
                color = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(20.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (active) {
            // Активная половина: столбик кнопок снизу вверх.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                keys.forEachIndexed { index, key ->
                    // Номер кнопки: список задан сверху вниз, поэтому индекс
                    // считается от конца.
                    val value = keys.size - index
                    val selected = selectedValue == value
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                                } else {
                                    Color.Transparent
                                },
                            )
                            .combinedClickable(
                                onClick = { onSelect(value) },
                                onLongClick = onLongClick,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = key,
                            style = if (selected) {
                                MaterialTheme.typography.titleLarge
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        } else {
            // Подтверждённая половина: крупное значение и подсказка.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .combinedClickable(
                        onClick = onConfirm,
                        onLongClick = onLongClick,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (savedValue != null && savedValue > 0) {
                        val letter = BlindFileLetters.getOrElse(savedValue - 1) { "—" }
                        if (label == "Буква") "$letter ✓" else "$savedValue ✓"
                    } else {
                        "—"
                    },
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Диалог новой партии шашек: вариант, сторона, поворот доски, уровень. */
@Composable
private fun DraughtsNewGameDialog(
    currentSeat: Seat,
    currentLevel: Int,
    currentVariant: String,
    editorConfig: GameStartConfig?,
    onDismiss: () -> Unit,
    onStart: (Seat, String, String?, Int) -> Unit,
) {
    var selectedSeat by remember { mutableStateOf(currentSeat) }
    var flipped by remember { mutableStateOf(currentSeat.flipped) }
    var level by remember { mutableStateOf(currentLevel) }
    var variant by remember {
        mutableStateOf(
            currentVariant.takeIf {
                it in com.ugolki.assistant.games.draughts.DraughtsVariants.SUPPORTED_8X8
            } ?: com.ugolki.assistant.games.draughts.DraughtsVariants.DEFAULT,
        )
    }
    var useEditor by remember { mutableStateOf(editorConfig != null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая игра") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Разновидность",
                    style = MaterialTheme.typography.titleSmall,
                )
                com.ugolki.assistant.games.draughts.DraughtsVariants.SUPPORTED_8X8.forEach { id ->
                    RadioRow(
                        label = com.ugolki.assistant.games.draughts.DraughtsVariants.DISPLAY[id]
                            ?: id,
                        selected = variant == id,
                        onClick = { variant = id },
                    )
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Вы играете за",
                    style = MaterialTheme.typography.titleSmall,
                )
                RadioRow(
                    label = "Белые",
                    selected = selectedSeat.engineSide == com.ugolki.assistant.engine.WHITE,
                    onClick = { selectedSeat = Seat.of(Seat.WHITE, flipped) },
                )
                RadioRow(
                    label = "Чёрные",
                    selected = selectedSeat.engineSide == com.ugolki.assistant.engine.BLACK,
                    onClick = { selectedSeat = Seat.of(Seat.BLACK, flipped) },
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Доска повёрнута координатами",
                    style = MaterialTheme.typography.titleSmall,
                )
                RadioRow(
                    label = "К вам",
                    selected = !flipped,
                    onClick = { flipped = false; selectedSeat = Seat.of(selectedSeat, false) },
                )
                RadioRow(
                    label = "К сопернику",
                    selected = flipped,
                    onClick = { flipped = true; selectedSeat = Seat.of(selectedSeat, true) },
                )

                Spacer(Modifier.height(16.dp))

                if (editorConfig != null) {
                    Text(
                        text = "Расстановка",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    RadioRow(
                        label = "Стандартная",
                        selected = !useEditor,
                        onClick = { useEditor = false },
                    )
                    RadioRow(
                        label = "Как сейчас (из редактора)",
                        selected = useEditor,
                        onClick = { useEditor = true },
                    )

                    Spacer(Modifier.height(16.dp))
                }

                Text(
                    text = "Уровень движка",
                    style = MaterialTheme.typography.titleSmall,
                )
                ChessLevels.LEVEL_NAMES.forEachIndexed { index, name ->
                    RadioRow(
                        label = "${index + 1} — $name",
                        selected = level == index + 1,
                        onClick = { level = index + 1 },
                    )
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Текущая партия будет сброшена.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val startFen = if (useEditor) editorConfig?.startFen else null
                onStart(Seat.of(selectedSeat, flipped), variant, startFen, level)
            }) {
                Text("Начать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}

/** Диалог новой шахматной партии: сторона, поворот доски, уровень соперника. */
@Composable
private fun ChessNewGameDialog(
    currentSeat: Seat,
    currentLevel: Int,
    editorConfig: GameStartConfig?,
    onDismiss: () -> Unit,
    onStart: (Seat, String?, Int) -> Unit,
) {
    var selectedSeat by remember { mutableStateOf(currentSeat) }
    var flipped by remember { mutableStateOf(currentSeat.flipped) }
    var level by remember { mutableStateOf(currentLevel) }
    var useEditor by remember { mutableStateOf(editorConfig != null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая игра") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Вы играете за",
                    style = MaterialTheme.typography.titleSmall,
                )
                RadioRow(
                    label = "Белые",
                    selected = selectedSeat.engineSide == com.ugolki.assistant.engine.WHITE,
                    onClick = { selectedSeat = Seat.of(Seat.WHITE, flipped) },
                )
                RadioRow(
                    label = "Чёрные",
                    selected = selectedSeat.engineSide == com.ugolki.assistant.engine.BLACK,
                    onClick = { selectedSeat = Seat.of(Seat.BLACK, flipped) },
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Доска повёрнута координатами",
                    style = MaterialTheme.typography.titleSmall,
                )
                RadioRow(
                    label = "К вам",
                    selected = !flipped,
                    onClick = { flipped = false; selectedSeat = Seat.of(selectedSeat, false) },
                )
                RadioRow(
                    label = "К сопернику",
                    selected = flipped,
                    onClick = { flipped = true; selectedSeat = Seat.of(selectedSeat, true) },
                )

                Spacer(Modifier.height(16.dp))

                if (editorConfig != null) {
                    Text(
                        text = "Расстановка",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    RadioRow(
                        label = "Стандартная",
                        selected = !useEditor,
                        onClick = { useEditor = false },
                    )
                    RadioRow(
                        label = "Как сейчас (из редактора)",
                        selected = useEditor,
                        onClick = { useEditor = true },
                    )

                    Spacer(Modifier.height(16.dp))
                }

                Text(
                    text = "Уровень движка",
                    style = MaterialTheme.typography.titleSmall,
                )
                ChessLevels.LEVEL_NAMES.forEachIndexed { index, name ->
                    RadioRow(
                        label = "${index + 1} — $name",
                        selected = level == index + 1,
                        onClick = { level = index + 1 },
                    )
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Текущая партия будет сброшена.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val startFen = if (useEditor) editorConfig?.startFen else null
                onStart(Seat.of(selectedSeat, flipped), startFen, level)
            }) {
                Text("Начать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}

@Composable
private fun NewGameDialog(
    currentSeat: Seat,
    currentRules: GameRules?,
    onDismiss: () -> Unit,
    onStart: (Seat, GameRules) -> Unit,
) {
    var selectedSeat by remember { mutableStateOf(currentSeat) }
    var flipped by remember { mutableStateOf(currentSeat.flipped) }
    val options = remember(currentRules) {
        buildList {
            if (currentRules != null && currentRules.id == GameRules.CUSTOM_ID) {
                add("Как сейчас (из редактора)" to currentRules)
            }
            addAll(RulesPresets.all())
        }
    }
    var selectedRulesId by remember {
        mutableStateOf(
            options.firstOrNull { it.second.id == currentRules?.id }?.second?.id
                ?: GameRules.STANDARD.id,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая игра") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Вы играете за",
                    style = MaterialTheme.typography.titleSmall,
                )
                RadioRow(
                    label = "Белые",
                    selected = selectedSeat.engineSide == com.ugolki.assistant.engine.WHITE,
                    onClick = { selectedSeat = Seat.of(Seat.WHITE, flipped) },
                )
                RadioRow(
                    label = "Чёрные",
                    selected = selectedSeat.engineSide == com.ugolki.assistant.engine.BLACK,
                    onClick = { selectedSeat = Seat.of(Seat.BLACK, flipped) },
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Расстановка",
                    style = MaterialTheme.typography.titleSmall,
                )
                options.forEach { (name, rules) ->
                    RadioRow(
                        label = name,
                        selected = selectedRulesId == rules.id,
                        onClick = { selectedRulesId = rules.id },
                    )
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Доска повёрнута координатами",
                    style = MaterialTheme.typography.titleSmall,
                )
                RadioRow(
                    label = "К вам",
                    selected = !flipped,
                    onClick = { flipped = false; selectedSeat = Seat.of(selectedSeat, false) },
                )
                RadioRow(
                    label = "К сопернику",
                    selected = flipped,
                    onClick = { flipped = true; selectedSeat = Seat.of(selectedSeat, true) },
                )

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Текущая партия будет сброшена.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val rules = options.first { it.second.id == selectedRulesId }.second
                    onStart(Seat.of(selectedSeat, flipped), rules)
                },
            ) {
                Text("Начать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}

@Composable
private fun RadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun statusText(state: GameUiState): String = when {
    state.status == WHITE_WINS ->
        if (state.seat.engineSide == WHITE) "Вы победили" else "Победил соперник"
    state.status == BLACK_WINS ->
        if (state.seat.engineSide == BLACK) "Вы победили" else "Победил соперник"
    state.status == DRAW -> "Ничья"
    state.isThinking -> "Движок думает"
    state.isUserTurn -> "Ход за вас"
    else -> "Ход соперника"
}
