package com.ugolki.assistant.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ugolki.assistant.engine.Board
import com.ugolki.assistant.engine.GameRules
import com.ugolki.assistant.engine.Move
import com.ugolki.assistant.engine.RulesPresets
import com.ugolki.assistant.game.ApplyResult
import com.ugolki.assistant.game.GameSession
import com.ugolki.assistant.game.Seat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ugolki_prefs")

const val PREF_SEAT = "seat"
const val PREF_TTS_ENABLED = "tts_enabled"
const val PREF_TIME_BUDGET_MS = "time_budget_ms"
const val PREF_MOVES_HISTORY = "moves_history"
const val PREF_RULES_ID = "rules_id"
const val PREF_START_CELLS = "start_cells"

/**
 * Хранилище настроек и последней партии (Preferences DataStore).
 */
class GameRepository(private val context: Context) {

    suspend fun saveSeat(seat: Seat) {
        context.dataStore.edit { preferences ->
            preferences[booleanPreferencesKey(PREF_SEAT)] = seat == Seat.BLACK
        }
    }

    suspend fun loadSeat(): Seat {
        val isBlack = context.dataStore.data.map { prefs ->
            prefs[booleanPreferencesKey(PREF_SEAT)] ?: false
        }.first()
        return if (isBlack) Seat.BLACK else Seat.WHITE
    }

    suspend fun saveTtsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[booleanPreferencesKey(PREF_TTS_ENABLED)] = enabled
        }
    }

    suspend fun loadTtsEnabled(): Boolean {
        return context.dataStore.data.map { prefs ->
            prefs[booleanPreferencesKey(PREF_TTS_ENABLED)] ?: true
        }.first()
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

    /** Сохраняет историю ходов партии как строку "from,to;from,to;..." */
    suspend fun saveMovesHistory(moves: List<Move>) {
        val serialized = moves.joinToString(";") { "${it.from},${it.to}" }
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(PREF_MOVES_HISTORY)] = serialized
        }
    }

    suspend fun loadMovesHistory(): List<Move> {
        return context.dataStore.data.map { prefs ->
            val history = prefs[stringPreferencesKey(PREF_MOVES_HISTORY)]
            if (history.isNullOrBlank()) emptyList() else
                history.split(";").mapNotNull { pair ->
                    val parts = pair.split(",")
                    if (parts.size < 2) return@mapNotNull null
                    val from = parts[0].toIntOrNull() ?: return@mapNotNull null
                    val to = parts[1].toIntOrNull() ?: return@mapNotNull null
                    Move(from, to)
                }
        }.first()
    }

    suspend fun saveRulesId(rulesId: String) {
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(PREF_RULES_ID)] = rulesId
        }
    }

    suspend fun loadRulesId(): String {
        return context.dataStore.data.map { prefs ->
            prefs[stringPreferencesKey(PREF_RULES_ID)] ?: "standard"
        }.first()
    }

    /** Стартовая позиция как строка из 64 чисел через запятую. */
    suspend fun saveStartCells(cells: IntArray) {
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(PREF_START_CELLS)] = cells.joinToString(",")
        }
    }

    suspend fun loadStartCells(): IntArray? {
        return context.dataStore.data.map { prefs ->
            val serialized = prefs[stringPreferencesKey(PREF_START_CELLS)]
            if (serialized.isNullOrBlank()) return@map null
            val cells = serialized.split(",").mapNotNull { it.trim().toIntOrNull() }
            if (cells.size != 64) null else cells.toIntArray()
        }.first()
    }

    /**
     * Сохраняет текущую партию: сторону, расстановку, стартовую позицию
     * и все применённые ходы. Позволяет восстановить положение после смерти
     * процесса — включая партии из пресетов и редактора позиции.
     */
    suspend fun saveGameState(session: GameSession) {
        saveSeat(session.seat)
        saveRulesId(session.rules.id)
        saveStartCells(session.startBoardCells())
        saveMovesHistory(session.moves)
    }

    /**
     * Восстанавливает партию из сохранённой истории. Если истории нет или
     * запись повреждена (ходы не легальны для сохранённой расстановки) — null.
     */
    suspend fun loadGameState(): GameSession? {
        val moves = loadMovesHistory()
        if (moves.isEmpty()) return null
        val seat = loadSeat()
        val rules = rulesById(loadRulesId()) ?: return null
        val startCells = loadStartCells()
        val session = if (startCells != null) {
            GameSession(rules = rules, seat = seat, initialBoard = boardFrom(startCells))
        } else {
            GameSession(rules = rules, seat = seat)
        }
        for (move in moves) {
            if (session.apply(move) !is ApplyResult.Applied) return null
        }
        return session
    }

    private fun rulesById(id: String): GameRules? =
        RulesPresets.all().firstOrNull { it.second.id == id }?.second
            ?: if (id == "standard") GameRules.STANDARD else null

    private fun boardFrom(cells: IntArray): Board = Board.empty().apply {
        for (sq in cells.indices) set(sq, cells[sq])
    }
}
