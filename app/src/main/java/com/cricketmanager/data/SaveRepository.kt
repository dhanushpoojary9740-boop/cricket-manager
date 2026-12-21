package com.cricketmanager.data

import android.content.Context
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.model.ExtrasBreakdown
import com.cricketmanager.model.FranchiseBusinessState
import com.cricketmanager.model.GameState
import com.cricketmanager.model.MatchFormat
import com.cricketmanager.model.RecordsBookState
import com.cricketmanager.model.TacticalState
import com.google.gson.Gson

class SaveRepository(context: Context) {
    private val prefs = context.getSharedPreferences("cricket_manager_save", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val keyState = "game_state_pro_v6"
    private val keyLegacyV5 = "game_state_pro_v5"
    private val keyLegacyV4 = "game_state_pro_v4"
    private val keyBackup = "game_state_pro_v6_backup"

    fun load(): GameState {
        val raw = prefs.getString(keyState, null)
            ?: prefs.getString(keyLegacyV5, null)
            ?: prefs.getString(keyLegacyV4, null)
            ?: return MatchEngine.createNewGame()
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
            val safeTactics = loaded.activeMatch.tactics ?: TacticalState()
            val safeFormat = loaded.selectedFormat ?: MatchFormat.fromOvers(loaded.selectedOversPerMatch)
            val safeBusiness = (loaded.business ?: FranchiseBusinessState()).let { b ->
                b.copy(
                    injuredPlayerDays = b.injuredPlayerDays ?: emptyMap(),
                    youthPool = if (b.youthPool.isNullOrEmpty()) RealCricketDatabase.generateYouthProspects(loaded.seasonNumber) else b.youthPool,
                    financeLog = b.financeLog ?: emptyList()
                )
            }
            val safeRecords = (loaded.records ?: RecordsBookState()).let { r ->
                r.copy(
                    headToHead = r.headToHead ?: emptyList(),
                    hallOfFame = r.hallOfFame ?: emptyList()
                )
            }
            val safeMatch = loaded.activeMatch.copy(
                tactics = safeTactics,
                matchFormat = loaded.activeMatch.matchFormat ?: safeFormat,
                playerStamina = loaded.activeMatch.playerStamina ?: emptyMap(),
                playerForm = loaded.activeMatch.playerForm ?: emptyMap(),
                testInningsHistory = loaded.activeMatch.testInningsHistory ?: emptyList(),
                overHistoryInn1 = loaded.activeMatch.overHistoryInn1 ?: emptyList(),
                overHistoryInn2 = loaded.activeMatch.overHistoryInn2 ?: emptyList(),
                fallOfWickets = loaded.activeMatch.fallOfWickets ?: emptyList(),
                extras = loaded.activeMatch.extras ?: ExtrasBreakdown(),
                selectedPlayingXiIds = loaded.activeMatch.selectedPlayingXiIds ?: emptyList(),
                inningsArchives = loaded.activeMatch.inningsArchives ?: emptyList(),
                originalOvers = if (loaded.activeMatch.originalOvers <= 0) loaded.activeMatch.maxOvers else loaded.activeMatch.originalOvers
            )
            loaded.copy(
                activeMatch = safeMatch,
                selectedFormat = safeFormat,
                customKits = loaded.customKits ?: emptyMap(),
                customPlayerEdits = loaded.customPlayerEdits ?: emptyMap(),
                teamRankings = loaded.teamRankings ?: emptyList(),
                business = safeBusiness,
                records = safeRecords,
                playerAges = loaded.playerAges ?: emptyMap(),
                retiredPlayersLog = loaded.retiredPlayersLog ?: emptyList()
            )
        }.getOrNull()
    }
}
