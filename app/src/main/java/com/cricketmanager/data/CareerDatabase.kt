package com.cricketmanager.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.cricketmanager.model.MatchHistoryEntry

class CareerDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "cricket_career_pro.db"
        private const val DB_VERSION = 1

        private const val TABLE_SNAPSHOTS = "career_snapshots"
        private const val TABLE_HISTORY = "match_history"
        private const val TABLE_BALLS = "ball_events_log"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SNAPSHOTS (
                slot_id TEXT PRIMARY KEY,
                payload_json TEXT NOT NULL,
                season_num INTEGER NOT NULL DEFAULT 1,
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_HISTORY (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                season_num INTEGER NOT NULL,
                league_label TEXT NOT NULL,
                format_label TEXT NOT NULL,
                home_code TEXT NOT NULL,
                away_code TEXT NOT NULL,
                result_text TEXT NOT NULL,
                user_runs INTEGER NOT NULL,
                user_wkts INTEGER NOT NULL,
                opp_runs INTEGER NOT NULL,
                opp_wkts INTEGER NOT NULL,
                motm TEXT NOT NULL,
                won INTEGER NOT NULL,
                played_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_BALLS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                match_ref TEXT NOT NULL,
                over_text TEXT NOT NULL,
                batter TEXT NOT NULL,
                bowler TEXT NOT NULL,
                runs INTEGER NOT NULL,
                is_wicket INTEGER NOT NULL,
                speed_kmh REAL NOT NULL,
                carry_m REAL NOT NULL,
                created_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Non-destructive upgrade hook for future schema revisions
        onCreate(db)
    }

    fun writeSnapshot(slotId: String, json: String, seasonNum: Int) {
        runCatching {
            val cv = ContentValues().apply {
                put("slot_id", slotId)
                put("payload_json", json)
                put("season_num", seasonNum)
                put("updated_at_ms", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict(
                TABLE_SNAPSHOTS, null, cv, SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    fun readSnapshot(slotId: String): String? {
        return runCatching {
            readableDatabase.rawQuery(
                "SELECT payload_json FROM $TABLE_SNAPSHOTS WHERE slot_id = ? LIMIT 1",
                arrayOf(slotId)
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    fun deleteSlot(slotId: String) {
        runCatching {
            writableDatabase.delete(TABLE_SNAPSHOTS, "slot_id = ?", arrayOf(slotId))
        }
    }

    fun recordMatchHistory(entry: MatchHistoryEntry) {
        runCatching {
            val cv = ContentValues().apply {
                put("season_num", entry.seasonNumber)
                put("league_label", entry.leagueLabel)
                put("format_label", entry.formatLabel)
                put("home_code", entry.homeCode)
                put("away_code", entry.awayCode)
                put("result_text", entry.resultText)
                put("user_runs", entry.userRuns)
                put("user_wkts", entry.userWickets)
                put("opp_runs", entry.oppRuns)
                put("opp_wkts", entry.oppWickets)
                put("motm", entry.manOfTheMatch)
                put("won", if (entry.won) 1 else 0)
                put("played_at_ms", System.currentTimeMillis())
            }
            writableDatabase.insert(TABLE_HISTORY, null, cv)
        }
    }

    fun recentMatchHistory(limit: Int = 12): List<MatchHistoryEntry> {
        val out = ArrayList<MatchHistoryEntry>()
        runCatching {
            readableDatabase.rawQuery(
                """
                SELECT season_num, league_label, format_label, home_code, away_code,
                       result_text, user_runs, user_wkts, opp_runs, opp_wkts, motm, won
                FROM $TABLE_HISTORY
                ORDER BY id DESC
                LIMIT ?
                """.trimIndent(),
                arrayOf(limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        MatchHistoryEntry(
                            seasonNumber = c.getInt(0),
                            leagueLabel = c.getString(1) ?: "",
                            formatLabel = c.getString(2) ?: "",
                            homeCode = c.getString(3) ?: "",
                            awayCode = c.getString(4) ?: "",
                            resultText = c.getString(5) ?: "",
                            userRuns = c.getInt(6),
                            userWickets = c.getInt(7),
                            oppRuns = c.getInt(8),
                            oppWickets = c.getInt(9),
                            manOfTheMatch = c.getString(10) ?: "",
                            won = c.getInt(11) == 1
                        )
                    )
                }
            }
        }
        return out
    }

    fun countMatchesArchived(): Int {
        return runCatching {
            readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE_HISTORY", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
        }.getOrDefault(0)
    }

    fun recordBallEvent(
        matchRef: String,
        overText: String,
        batter: String,
        bowler: String,
        runs: Int,
        isWicket: Boolean,
        speedKmh: Float,
        carryMeters: Float
    ) {
        runCatching {
            val cv = ContentValues().apply {
                put("match_ref", matchRef)
                put("over_text", overText)
                put("batter", batter)
                put("bowler", bowler)
                put("runs", runs)
                put("is_wicket", if (isWicket) 1 else 0)
                put("speed_kmh", speedKmh)
                put("carry_m", carryMeters)
                put("created_at_ms", System.currentTimeMillis())
            }
            writableDatabase.insert(TABLE_BALLS, null, cv)
        }
    }

    fun countBallsLogged(): Int {
        return runCatching {
            readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE_BALLS", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
        }.getOrDefault(0)
    }

    fun clearAll() {
        runCatching {
            writableDatabase.delete(TABLE_SNAPSHOTS, null, null)
            writableDatabase.delete(TABLE_HISTORY, null, null)
            writableDatabase.delete(TABLE_BALLS, null, null)
        }
    }
}
