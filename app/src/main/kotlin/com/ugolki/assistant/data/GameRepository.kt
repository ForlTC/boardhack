package com.ugolki.assistant.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ugolki.assistant.games.core.GameId
import com.ugolki.assistant.games.core.SavedGameState
import com.ugolki.assistant.i18n.AppLanguage
import com.ugolki.assistant.ui.InputMode
import com.ugolki.assistant.voice.SpeechPhrases
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ugolki_prefs")

const val PREF_LAST_GAME = "last_game"
const val PREF_SPEAK_WITHOUT_HEADSET = "speak_without_headset"
const val PREF_TTS_SPEECH_RATE = "tts_speech_rate"
const val PREF_TTS_VOLUME = "tts_volume"
const val PREF_INPUT_MODE = "input_mode"
const val PREF_VOICE_CANCEL_COMMAND = "voice_cancel_command"
const val PREF_VOICE_REPEAT_COMMAND = "voice_repeat_command"
const val PREF_PHRASES = "voice_phrases"
const val PREF_TIME_BUDGET_MS = "time_budget_ms"
const val PREF_EDITOR_DRAFT = "editor_draft"
const val PREF_LANGUAGE = "language"
const val PREF_UPDATE_CHECKS_ENABLED = "update_checks_enabled"
const val PREF_LAST_UPDATE_CHECK_AT = "last_update_check_at"
const val PREF_LAST_NOTIFIED_UPDATE_TAG = "last_notified_update_tag"

// Настройки общие, партия — своя у каждой игры: ключи "game_<id>_<поле>".
private const val GAME_KEY_PREFIX = "game_"

// Старые ключи партии уголков (до разделения по играм) — только для чтения
// при миграции; запись всегда идёт в ключи с префиксом игры.
private const val LEGACY_SEAT = "seat"
private const val LEGACY_BOARD_FLIPPED = "board_flipped"
private const val LEGACY_MOVES_HISTORY = "moves_history"
private const val LEGACY_RULES_ID = "rules_id"
private const val LEGACY_START_CELLS = "start_cells"

/**
 * Хранилище настроек и последних партий (Preferences DataStore). Настройки
 * (голос, TTS, слепой ввод, бюджет) общие, состояние партии — отдельно
 * для каждой игры.
 */
class GameRepository(private val context: Context) {

    /** Разрешить озвучку динамиком телефона без наушников (настройка). */
    suspend fun saveSpeakWithoutHeadset(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[booleanPreferencesKey(PREF_SPEAK_WITHOUT_HEADSET)] = enabled
        }
    }

    suspend fun loadSpeakWithoutHeadset(): Boolean {
        return context.dataStore.data.map { prefs ->
            prefs[booleanPreferencesKey(PREF_SPEAK_WITHOUT_HEADSET)] ?: false
        }.first()
    }

    suspend fun saveTtsSpeechRate(rate: Float) {
        context.dataStore.edit { preferences ->
            preferences[longPreferencesKey(PREF_TTS_SPEECH_RATE)] = (rate * 1000f).toLong()
        }
    }

    suspend fun loadTtsSpeechRate(): Float {
        return context.dataStore.data.map { prefs ->
            val stored = prefs[longPreferencesKey(PREF_TTS_SPEECH_RATE)] ?: 1000L
            stored / 1000.0f
        }.first()
    }

    suspend fun saveTtsVolume(volume: Float) {
        context.dataStore.edit { preferences ->
            preferences[longPreferencesKey(PREF_TTS_VOLUME)] = (volume * 1000f).toLong()
        }
    }

    suspend fun loadTtsVolume(): Float {
        return context.dataStore.data.map { prefs ->
            val stored = prefs[longPreferencesKey(PREF_TTS_VOLUME)] ?: 700L
            stored / 1000.0f
        }.first()
    }

    suspend fun saveInputMode(mode: InputMode) {
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(PREF_INPUT_MODE)] = mode.name
        }
    }

    suspend fun loadInputMode(): InputMode {
        return context.dataStore.data.map { prefs ->
            val name = prefs[stringPreferencesKey(PREF_INPUT_MODE)] ?: InputMode.VOICE.name
            runCatching { InputMode.valueOf(name) }.getOrDefault(InputMode.VOICE)
        }.first()
    }

    /** Язык интерфейса и голоса; null — пользователь ещё не выбирал. */
    suspend fun saveLanguage(language: AppLanguage) {
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(PREF_LANGUAGE)] = language.name
        }
    }

    suspend fun loadLanguage(): AppLanguage? {
        return context.dataStore.data.map { prefs ->
            AppLanguage.fromStorage(prefs[stringPreferencesKey(PREF_LANGUAGE)])
        }.first()
    }

    /** Проверять новые релизы при запуске (по умолчанию включено). */
    suspend fun loadUpdateChecksEnabled(): Boolean {
        return context.dataStore.data.map { prefs ->
            prefs[booleanPreferencesKey(PREF_UPDATE_CHECKS_ENABLED)] ?: true
        }.first()
    }

    suspend fun saveUpdateChecksEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[booleanPreferencesKey(PREF_UPDATE_CHECKS_ENABLED)] = enabled
        }
    }

    suspend fun loadLastUpdateCheckAt(): Long {
        return context.dataStore.data.map { prefs ->
            prefs[longPreferencesKey(PREF_LAST_UPDATE_CHECK_AT)] ?: 0L
        }.first()
    }

    suspend fun saveLastUpdateCheckAt(atMs: Long) {
        context.dataStore.edit { preferences ->
            preferences[longPreferencesKey(PREF_LAST_UPDATE_CHECK_AT)] = atMs
        }
    }

    suspend fun loadLastNotifiedUpdateTag(): String? {
        return context.dataStore.data.map { prefs ->
            prefs[stringPreferencesKey(PREF_LAST_NOTIFIED_UPDATE_TAG)]?.takeIf { it.isNotBlank() }
        }.first()
    }

    suspend fun saveLastNotifiedUpdateTag(tag: String) {
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(PREF_LAST_NOTIFIED_UPDATE_TAG)] = tag
        }
    }

    /** Есть ли сейчас сеть с доступом в интернет (для проверки обновлений). */
    fun isInternetAvailable(): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }


    suspend fun saveVoiceCancelCommand(command: String) {
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(PREF_VOICE_CANCEL_COMMAND)] = command
        }
    }

    suspend fun loadVoiceCancelCommand(default: String = "нет стоп"): String {
        return context.dataStore.data.map { prefs ->
            prefs[stringPreferencesKey(PREF_VOICE_CANCEL_COMMAND)] ?: default
        }.first()
    }

    suspend fun saveVoiceRepeatCommand(command: String) {
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(PREF_VOICE_REPEAT_COMMAND)] = command
        }
    }

    suspend fun loadVoiceRepeatCommand(default: String = "ещё раз"): String {
        return context.dataStore.data.map { prefs ->
            prefs[stringPreferencesKey(PREF_VOICE_REPEAT_COMMAND)] ?: default
        }.first()
    }

    /** Реплики хранятся одной строкой «ключ=значение», разделённой \n. */
    suspend fun saveVoicePhrases(phrases: SpeechPhrases) {
        val fields = listOf(
            "askFrom" to phrases.askFrom,
            "askTo" to phrases.askTo,
            "moveApplied" to phrases.moveApplied,
            "moveCancelled" to phrases.moveCancelled,
            "askApply" to phrases.askApply,
            "moveImpossible" to phrases.moveImpossible,
            "inputInterrupted" to phrases.inputInterrupted,
            "gameOver" to phrases.gameOver,
            "nothingToCancel" to phrases.nothingToCancel,
            "noMoveToRepeat" to phrases.noMoveToRepeat,
            "letterCommands" to phrases.letterCommands.entries.joinToString(";") { entry -> "${entry.key}=${entry.value}" },
            "digitCommands" to phrases.digitCommands.entries.joinToString(";") { entry -> "${entry.key}=${entry.value}" },
        )
        val serialized = fields.joinToString("\n") { (key, value) ->
            "$key\u0001${value.replace("\n", " ")}"
        }
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(PREF_PHRASES)] = serialized
        }
    }

    suspend fun loadVoicePhrases(defaults: SpeechPhrases = SpeechPhrases()): SpeechPhrases {
        val raw = context.dataStore.data.map { prefs ->
            prefs[stringPreferencesKey(PREF_PHRASES)] ?: ""
        }.first()
        if (raw.isBlank()) return defaults
        val values = raw.split("\n").mapNotNull { line ->
            val idx = line.indexOf('\u0001')
            if (idx <= 0) return@mapNotNull null
            line.take(idx) to line.substring(idx + 1)
        }.toMap()
        fun field(key: String, default: String) = values[key]?.takeIf { it.isNotBlank() } ?: default
        return SpeechPhrases(
            askFrom = field("askFrom", defaults.askFrom),
            askTo = field("askTo", defaults.askTo),
            moveApplied = field("moveApplied", defaults.moveApplied),
            moveCancelled = field("moveCancelled", defaults.moveCancelled),
            askApply = field("askApply", defaults.askApply),
            moveImpossible = field("moveImpossible", defaults.moveImpossible),
            inputInterrupted = field("inputInterrupted", defaults.inputInterrupted),
            gameOver = field("gameOver", defaults.gameOver),
            nothingToCancel = field("nothingToCancel", defaults.nothingToCancel),
            noMoveToRepeat = field("noMoveToRepeat", defaults.noMoveToRepeat),
            letterCommands = parseCommands(field("letterCommands", "")),
            digitCommands = parseCommands(field("digitCommands", "")),
        )
    }

    private fun parseCommands(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split(";").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null else pair.take(idx) to pair.substring(idx + 1)
        }.toMap()
    }

    suspend fun saveTimeBudgetMs(ms: Long) {
        context.dataStore.edit { preferences ->
            preferences[longPreferencesKey(PREF_TIME_BUDGET_MS)] = ms
        }
    }

    suspend fun loadTimeBudgetMs(): Long {
        return context.dataStore.data.map { prefs ->
            prefs[longPreferencesKey(PREF_TIME_BUDGET_MS)] ?: 1500L
        }.first()
    }

    // ── Партии: отдельное состояние на каждую игру ───────────────

    /**
     * Сохраняет текущую партию игры: сторону, правила/стартовую позицию
     * и все применённые ходы. Позволяет восстановить положение после смерти
     * процесса. Формат полей задаёт плагин игры (см. [SavedGameState]).
     */
    suspend fun saveGameState(gameId: GameId, state: SavedGameState) {
        context.dataStore.edit { preferences ->
            preferences[booleanPreferencesKey(gameKey(gameId, "seat_black"))] = state.seatBlack
            preferences[booleanPreferencesKey(gameKey(gameId, "board_flipped"))] = state.boardFlipped
            preferences[stringPreferencesKey(gameKey(gameId, "rules_id"))] = state.rulesId
            preferences[stringPreferencesKey(gameKey(gameId, "start_cells"))] =
                state.startCells?.joinToString(",") ?: ""
            preferences[stringPreferencesKey(gameKey(gameId, "moves_history"))] =
                state.moves.joinToString(";") { (from, to) -> "$from,$to" }
            preferences[stringPreferencesKey(gameKey(gameId, "moves_detailed"))] =
                state.movesDetailed ?: ""
            preferences[stringPreferencesKey(gameKey(gameId, "start_fen"))] =
                state.startFen ?: ""
            preferences[booleanPreferencesKey(gameKey(gameId, "from_editor"))] =
                state.fromEditor
        }
    }

    /**
     * Читает сохранённую партию игры; null — сохранения нет или история
     * пуста. Для уголков при первом запуске читает старые ключи без
     * префикса (миграция до разделения по играм).
     */
    suspend fun loadGameState(gameId: GameId): SavedGameState? {
        val state = context.dataStore.data.map { prefs ->
            val seatBlack = prefs[booleanPreferencesKey(gameKey(gameId, "seat_black"))]
            val flipped = prefs[booleanPreferencesKey(gameKey(gameId, "board_flipped"))] ?: false
            val rulesId = prefs[stringPreferencesKey(gameKey(gameId, "rules_id"))]
            val movesHistory = prefs[stringPreferencesKey(gameKey(gameId, "moves_history"))]
            val movesDetailed = prefs[stringPreferencesKey(gameKey(gameId, "moves_detailed"))]
                ?.takeIf { it.isNotBlank() }
            val startFen = prefs[stringPreferencesKey(gameKey(gameId, "start_fen"))]
                ?.takeIf { it.isNotBlank() }
            val fromEditor = prefs[booleanPreferencesKey(gameKey(gameId, "from_editor"))] ?: false
            val moves = movesHistory?.let(::parseMoves)
            // Return SavedGameState if ANY key has a saved value (fixes losing variant/seat before first move)
            if (seatBlack == null && rulesId == null && movesHistory == null &&
                movesDetailed == null && startFen == null) return@map null
            val startCells = prefs[stringPreferencesKey(gameKey(gameId, "start_cells"))]
                ?.takeIf { it.isNotBlank() }
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
            SavedGameState(
                seatBlack = seatBlack ?: false,
                boardFlipped = flipped,
                rulesId = rulesId ?: "",
                startCells = startCells,
                moves = moves ?: emptyList(),
                movesDetailed = movesDetailed,
                startFen = startFen,
                fromEditor = fromEditor,
            )
        }.first()
        if (state != null) return state
        return if (gameId == GameId.CORNERS) loadLegacyCornersState() else null
    }

    /** Последняя открытая игра; null — ещё не сохранялось. */
    suspend fun saveLastGame(gameId: GameId) {
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(PREF_LAST_GAME)] = gameId.name
        }
    }

    suspend fun loadLastGame(): GameId? {
        return context.dataStore.data.map { prefs ->
            GameId.fromName(prefs[stringPreferencesKey(PREF_LAST_GAME)])
        }.first()
    }

    /** Уровень сложности игры (1..5); ключ отдельный на игру. */
    suspend fun saveGameLevel(gameId: GameId, level: Int) {
        context.dataStore.edit { preferences ->
            preferences[longPreferencesKey(gameKey(gameId, "level"))] = level.toLong()
        }
    }

    suspend fun loadGameLevel(gameId: GameId): Int {
        return context.dataStore.data.map { prefs ->
            (prefs[longPreferencesKey(gameKey(gameId, "level"))] ?: 3L).toInt()
        }.first()
    }

    /** Бюджет времени поиска для конкретной игры; fallback к глобальному ключу, затем 1500 мс. */
    suspend fun saveGameTimeBudgetMs(gameId: GameId, ms: Long) {
        context.dataStore.edit { preferences ->
            preferences[longPreferencesKey(gameKey(gameId, "time_budget_ms"))] = ms
        }
    }

    suspend fun loadGameTimeBudgetMs(gameId: GameId): Long {
        return context.dataStore.data.map { prefs ->
            prefs[longPreferencesKey(gameKey(gameId, "time_budget_ms"))]
                ?: prefs[longPreferencesKey(PREF_TIME_BUDGET_MS)]
                ?: 1500L
        }.first()
    }

    /** Черновик редактора позиции для конкретной игры; null — ещё не сохранялось. */
    suspend fun saveEditorDraft(gameId: GameId, data: String) {
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(gameKey(gameId, PREF_EDITOR_DRAFT))] = data
        }
    }

    suspend fun loadEditorDraft(gameId: GameId): String? {
        return context.dataStore.data.map { prefs ->
            prefs[stringPreferencesKey(gameKey(gameId, PREF_EDITOR_DRAFT))]
                ?.takeIf { it.isNotBlank() }
        }.first()
    }

    /** Партия уголков из старых ключей без префикса игры. */
    private suspend fun loadLegacyCornersState(): SavedGameState? {
        return context.dataStore.data.map { prefs ->
            val moves = prefs[stringPreferencesKey(LEGACY_MOVES_HISTORY)]?.let(::parseMoves)
            if (moves.isNullOrEmpty()) return@map null
            val seatBlack = prefs[booleanPreferencesKey(LEGACY_SEAT)] ?: false
            val flipped = prefs[booleanPreferencesKey(LEGACY_BOARD_FLIPPED)] ?: false
            val rulesId = prefs[stringPreferencesKey(LEGACY_RULES_ID)] ?: "standard"
            val startCells = prefs[stringPreferencesKey(LEGACY_START_CELLS)]
                ?.takeIf { it.isNotBlank() }
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
            SavedGameState(seatBlack, flipped, rulesId, startCells, moves)
        }.first()
    }

    private fun gameKey(gameId: GameId, field: String): String = "$GAME_KEY_PREFIX${gameId.name.lowercase()}_$field"

    /** Строка "from,to;from,to;..." → пары канонических клеток. */
    private fun parseMoves(serialized: String): List<Pair<Int, Int>>? {
        if (serialized.isBlank()) return null
        return serialized.split(";").mapNotNull { pair ->
            val parts = pair.split(",")
            if (parts.size < 2) return@mapNotNull null
            val from = parts[0].trim().toIntOrNull() ?: return@mapNotNull null
            val to = parts[1].trim().toIntOrNull() ?: return@mapNotNull null
            from to to
        }.takeIf { it.isNotEmpty() }
    }
}
