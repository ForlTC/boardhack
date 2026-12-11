package com.ugolki.assistant.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Справка «Как пользоваться»: разворачивающиеся карточки-разделы.
 * Текст описывает только то, что реально есть в интерфейсе, простыми словами.
 */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        ScreenHeader(title = s.t("Как пользоваться", "How to use"), onBack = onBack)

        Spacer(Modifier.height(16.dp))

        HelpSection(s.t("Основы партии", "Game basics")) {
            HelpBullet(
                s.t(
                    "Вы играете на настоящей доске, а приложение ведёт позицию и " +
                        "играет за вас.",
                    "You play on a real board while the app tracks the position " +
                        "and plays your side.",
                ),
            )
            HelpBullet(
                s.t(
                    "Ход соперника вводите в приложение: голосом, нажатиями по " +
                        "клеткам доски или в невидимом режиме.",
                    "Enter the opponent's move into the app: by voice, by tapping " +
                        "squares on the board, or in invisible mode.",
                ),
            )
            HelpBullet(
                s.t(
                    "После этого приложение само выбирает и делает ответный ход.",
                    "The app then picks and plays its reply on its own.",
                ),
            )
            HelpBullet(
                s.t(
                    "Кнопка «Отменить» убирает и ответ приложения, и ход соперника " +
                        "перед ним.",
                    "«Undo» removes the app's reply together with the opponent's " +
                        "move before it.",
                ),
            )
            HelpBullet(
                s.t(
                    "Если на доске сыграно не то, что в приложении, позиция " +
                        "разойдётся. «Новая игра» начинает заново.",
                    "If the board and the app disagree, the tracked position " +
                        "gets out of sync. «New game» starts over.",
                ),
            )
        }

        Spacer(Modifier.height(8.dp))

        HelpSection(s.t("Голосовой ввод", "Voice input")) {
            HelpBullet(
                s.t(
                    "Нажмите микрофон и назовите ход соперника: «б2 - б4» " +
                        "или «61 62».",
                    "Tap the microphone and say the opponent's move: «b2 - b4» " +
                        "or «61 62».",
                ),
            )
            HelpBullet(
                s.t(
                    "Говорите в своей системе координат — так, как вы видите доску " +
                        "перед собой.",
                    "Speak in your own coordinate system, as you see the board " +
                        "in front of you.",
                ),
            )
            HelpBullet(
                s.t(
                    "После ответа приложение озвучит ход и снова включит микрофон.",
                    "After replying, the app speaks the move and turns the " +
                        "microphone back on.",
                ),
            )
            HelpBullet(
                s.t(
                    "Кнопка play/pause на гарнитуре тоже включает и выключает микрофон.",
                    "The play/pause button on a headset also turns the " +
                        "microphone on and off.",
                ),
            )
            HelpBullet(
                s.t(
                    "Команда «нет стоп» отменяет последний ход, а «ещё раз» повторяет " +
                        "последний ход приложения — тот, который вам нужно сделать на " +
                        "доске. Обе команды можно поменять в настройках.",
                    "«cancel» undoes the last move, and «repeat» replays the app's " +
                        "last move — the one you need to play on the board. Both " +
                        "commands can be changed in settings.",
                ),
            )
        }

        Spacer(Modifier.height(8.dp))

        HelpSection(s.t("Невидимый ввод", "Invisible input")) {
            HelpBullet(
                s.t(
                    "Если смотреть на экран неудобно, включите невидимый ввод: экран " +
                        "делится на две половины.",
                    "If watching the screen is inconvenient, turn on invisible " +
                        "input: the screen splits into two halves.",
                ),
            )
            HelpBullet(
                s.t(
                    "Слева кнопки столбцов a–h, справа кнопки рядов 1–8, снизу вверх.",
                    "Letters a–h are on the left, ranks 1–8 on the right, " +
                        "bottom-up.",
                ),
            )
            HelpBullet(
                s.t(
                    "Сначала вводится клетка «откуда»: выберите букву на левой " +
                        "половине, затем цифру на правой.",
                    "First comes the «from» square: pick a letter on the left " +
                        "half, then a digit on the right.",
                ),
            )
            HelpBullet(
                s.t(
                    "Нажмите левую половину ещё раз, чтобы подтвердить клетку " +
                        "и перейти к «куда».",
                    "Tap the left half again to confirm the square and move on " +
                        "to «to».",
                ),
            )
            HelpBullet(
                s.t(
                    "Для «куда» повторите: буква слева, цифра справа и снова нажатие " +
                        "по левой половине. После этого ход делается сразу.",
                    "For «to» repeat: letter on the left, digit on the right, " +
                        "then tap the left half again. The move is played right away.",
                ),
            )
            HelpBullet(
                s.t(
                    "В шахматах при превращении пешки после клетки «куда» появятся " +
                        "четыре кнопки фигур: выберите ферзя, ладью, слона или коня " +
                        "и подтвердите. Без выбора применится ферзь.",
                    "In chess, a pawn promotion shows four piece buttons after " +
                        "the «to» square: choose queen, rook, bishop or knight " +
                        "and confirm. With no choice, the queen is used.",
                ),
            )
            HelpBullet(
                s.t(
                    "Выбранное значение можно менять, пока клетка не подтверждена.",
                    "You can change a value until the square is confirmed.",
                ),
            )
            HelpBullet(
                s.t(
                    "Долгое нажатие слева отменяет ввод, справа повторяет последний " +
                        "ход приложения.",
                    "Long press on the left cancels input; on the right it " +
                        "repeats the app's last move.",
                ),
            )
        }

        Spacer(Modifier.height(8.dp))

        HelpSection(s.t("Настройки и реплики", "Settings and phrases")) {
            HelpBullet(
                s.t(
                    "«Реплики» — это фразы, которые произносит приложение. Их можно " +
                        "менять; пустая фраза не звучит.",
                    "«Phrases» are what the app says. Each one can be changed; " +
                        "an empty phrase is not spoken.",
                ),
            )
            HelpBullet(
                s.t(
                    "{ход} в тексте реплики заменяется названием хода.",
                    "{move} in a phrase is replaced with the move name.",
                ),
            )
            HelpBullet(
                s.t(
                    "Слова для букв и цифр настройте под свой голос: приложение " +
                        "поймёт их в команде.",
                    "Adjust the words for letters and digits to your voice: the app " +
                        "recognizes them in a command.",
                ),
            )
            HelpBullet(
                s.t(
                    "Скорость и громкость речи, озвучка без наушников, время на ход " +
                        "и уровень сложности сохраняются для каждой игры отдельно.",
                    "Speech rate and volume, speaking without headphones, move " +
                        "time and difficulty are stored per game.",
                ),
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

/** Карточка-раздел: заголовок с шевроном, содержимое раскрывается по тапу. */
@Composable
private fun HelpSection(
    title: String,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                ThinChevron(open = expanded)
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = tween(200)) + fadeIn(tween(200)),
                exit = fadeOut(tween(200)) + shrinkVertically(animationSpec = tween(200)),
            ) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun HelpBullet(text: String) {
    Row {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(8.dp))
}
