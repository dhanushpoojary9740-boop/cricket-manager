package com.cricketmanager.data

import android.content.Context
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.model.GameState
import com.cricketmanager.model.MatchFormat
import com.cricketmanager.model.TacticalState
import com.google.gson.Gson

class SaveRepository(context: Context) {
    private val prefs = context.getSharedPreferences("cricket_manager_save", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val keyState = "game_state_pro_v4"
    private val keyBackup = "game_state_pro_v4_backup"

    fun load(): GameState {
        val raw = prefs.getString(keyState, null) ?: return MatchEngine.createNewGame()
        return parseSafe(raw) ?: MatchEngine.createNewGame()
    }

    fun save(state: GameState) {
        prefs.edit().putString(keyState, gson.toJson(state)).apply()
    }

    fun reset(): GameState {
        val fresh = MatchEngine.createNewGame()
        save(fresh)
        return fresh
    }

    fun exportJson(state: GameState): String = gson.toJson(state)

    fun importJson(rawJson: String): GameState? {
        val parsed = parseSafe(rawJson) ?: return null
        save(parsed)
        return parsed
    }

    fun saveBackupSlot(state: GameState) {
        prefs.edit().putString(keyBackup, gson.toJson(state)).apply()
    }

    fun hasBackupSlot(): Boolean = !prefs.getString(keyBackup, null).isNullOrBlank()

    fun loadBackupSlot(): GameState? {
        val raw = prefs.getString(keyBackup, null) ?: return null
        val restored = parseSafe(raw) ?: return null
        save(restored)
        return restored
    }

    private fun parseSafe(raw: String): GameState? {
        return runCatching {
            val loaded = gson.fromJson(raw, GameState::class.java) ?: return@runCatching null
            if (loaded.careerPlayer == null || loaded.activeMatch == null || loaded.fixtures == null) {
                return@runCatching null
            }
            val safeMatch = if (loaded.activeMatch.tactics == null) {
                loaded.activeMatch.copy(tactics = TacticalState())
            } else {
                loaded.activeMatch
            }
            val safeFormat = loaded.selectedFormat ?: MatchFormat.fromOvers(loaded.selectedOversPerMatch)
            loaded.copy(
                activeMatch = safeMatch.copy(
                    matchFormat = safeMatch.matchFormat ?: safeFormat,
                    playerStamina = safeMatch.playerStamina ?: emptyMap(),
                    playerForm = safeMatch.playerForm ?: emptyMap()
                ),
                selectedFormat = safeFormat,
                customKits = loaded.customKits ?: emptyMap(),
                customPlayerEdits = loaded.customPlayerEdits ?: emptyMap(),
                teamRankings = loaded.teamRankings ?: emptyList()
            )
        }.getOrNull()
    }
}
