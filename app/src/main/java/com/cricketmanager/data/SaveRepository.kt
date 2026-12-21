package com.cricketmanager.data

import android.content.Context
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.model.GameState
import com.google.gson.Gson

class SaveRepository(context: Context) {
    private val prefs = context.getSharedPreferences("cricket_manager_save", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val keyState = "game_state_pro_v3"

    fun load(): GameState {
        val raw = prefs.getString(keyState, null) ?: return MatchEngine.createNewGame()
        return runCatching {
            val loaded = gson.fromJson(raw, GameState::class.java)
            if (loaded == null || loaded.careerPlayer == null || loaded.activeMatch == null || loaded.fixtures == null) {
                MatchEngine.createNewGame()
            } else {
                loaded
            }
        }.getOrElse { MatchEngine.createNewGame() }
    }

    fun save(state: GameState) {
        prefs.edit().putString(keyState, gson.toJson(state)).apply()
    }

    fun reset(): GameState {
        val fresh = MatchEngine.createNewGame()
        save(fresh)
        return fresh
    }
}
