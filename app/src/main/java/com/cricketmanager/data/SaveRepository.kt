package com.cricketmanager.data

import android.content.Context
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.model.BallEvent
import com.cricketmanager.model.BatterMatchStats
import com.cricketmanager.model.BowlerMatchStats
import com.cricketmanager.model.BowlingLength
import com.cricketmanager.model.BowlingLine
import com.cricketmanager.model.BatterOrder
import com.cricketmanager.model.BowlingPlan
import com.cricketmanager.model.CoachPhilosophy
import com.cricketmanager.model.CoachProfile
import com.cricketmanager.model.ControlMode
import com.cricketmanager.model.KeyMomentAlert
import com.cricketmanager.model.PressOption
import com.cricketmanager.model.PressQuestion
import com.cricketmanager.model.TeamTempo
import com.cricketmanager.model.TrainingFocus
import com.cricketmanager.model.DrsPendingReview
import com.cricketmanager.model.ExtrasBreakdown
import com.cricketmanager.model.FallOfWicket
import com.cricketmanager.model.FieldPreset
import com.cricketmanager.model.FormState
import com.cricketmanager.model.FranchiseBusinessState
import com.cricketmanager.model.GameState
import com.cricketmanager.model.HallOfFameEntry
import com.cricketmanager.model.HawkEyeDelivery
import com.cricketmanager.model.HeadToHeadRow
import com.cricketmanager.model.InningsArchive
import com.cricketmanager.model.InningsMode
import com.cricketmanager.model.JerseyKit
import com.cricketmanager.model.JerseyPattern
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.LiveAuctionState
import com.cricketmanager.model.MatchFormat
import com.cricketmanager.model.MatchHistoryEntry
import com.cricketmanager.model.MatchState
import com.cricketmanager.model.OverSummary
import com.cricketmanager.model.PitchType
import com.cricketmanager.model.Player
import com.cricketmanager.model.PlayerRole
import com.cricketmanager.model.PlayoffStage
import com.cricketmanager.model.RecordsBookState
import com.cricketmanager.model.SeasonFixture
import com.cricketmanager.model.SeasonPlayerStat
import com.cricketmanager.model.StandingRow
import com.cricketmanager.model.TacticalState
import com.cricketmanager.model.TeamRankingRow
import com.cricketmanager.model.TestInningsSummary
import com.cricketmanager.model.WagonShot
import com.cricketmanager.model.WeatherCondition
import com.cricketmanager.model.YouthProspect
import com.google.gson.Gson

class SaveRepository(context: Context) {
    private val prefs = context.getSharedPreferences("cricket_manager_save", Context.MODE_PRIVATE)
    private val db = CareerDatabase(context.applicationContext)
    private val gson = Gson()
    private val slotActive = "active_coach_v9"
    private val slotLegacyActive = "active"
    private val slotBackup = "backup"
    private val keyState = "game_state_pro_v6_r2"
    private val keyLegacyV6 = "game_state_pro_v6"
    private val keyLegacyV5 = "game_state_pro_v5"
    private val keyLegacyV4 = "game_state_pro_v4"
    private val keyBackup = "game_state_pro_v6_backup"

    fun load(): GameState {
        return runCatching {
            val sqlRaw = db.readSnapshot(slotActive)
            val legacySql = if (sqlRaw == null) db.readSnapshot(slotLegacyActive) else null
            val raw = sqlRaw
                ?: legacySql
                ?: prefs.getString(keyState, null)
                ?: prefs.getString(keyLegacyV6, null)
                ?: prefs.getString(keyLegacyV5, null)
                ?: prefs.getString(keyLegacyV4, null)
                ?: return MatchEngine.createNewGame()
            val parsed = parseSafe(raw)
            if (parsed != null) {
                // Auto-migrate legacy SharedPreferences save into SQLite on first launch
                if (sqlRaw == null) {
                    save(parsed)
                }
                parsed
            } else {
                MatchEngine.createNewGame()
            }
        }.getOrElse {
            MatchEngine.createNewGame()
        }
    }

    fun save(state: GameState) {
        runCatching {
            val json = gson.toJson(state)
            db.writeSnapshot(slotActive, json, state.seasonNumber)
        }
    }

    fun reset(): GameState {
        val fresh = MatchEngine.createNewGame()
        runCatching {
            db.clearAll()
            prefs.edit()
                .remove(keyState)
                .remove(keyLegacyV6)
                .remove(keyLegacyV5)
                .remove(keyLegacyV4)
                .remove(keyBackup)
                .apply()
            save(fresh)
        }
        return fresh
    }

    fun exportJson(state: GameState): String = gson.toJson(state)

    fun importJson(rawJson: String): GameState? {
        val parsed = parseSafe(rawJson) ?: return null
        save(parsed)
        return parsed
    }

    fun saveBackupSlot(state: GameState) {
        runCatching {
            db.writeSnapshot(slotBackup, gson.toJson(state), state.seasonNumber)
        }
    }

    fun hasBackupSlot(): Boolean {
        return db.readSnapshot(slotBackup) != null || !prefs.getString(keyBackup, null).isNullOrBlank()
    }

    fun loadBackupSlot(): GameState? {
        val raw = db.readSnapshot(slotBackup) ?: prefs.getString(keyBackup, null) ?: return null
        val restored = parseSafe(raw) ?: return null
        save(restored)
        return restored
    }

    fun recordMatchCompleted(state: GameState) {
        val m = state.activeMatch
        if (!m.isFinished) return
        val homeCode = RealCricketDatabase.getTeamById(m.homeTeamId).shortCode
        val awayCode = RealCricketDatabase.getTeamById(m.awayTeamId).shortCode
        val userBattingSecond = m.inningsMode == InningsMode.BATTING
        val uRuns = if (userBattingSecond) m.runs else m.firstInningsRuns
        val uWkts = if (userBattingSecond) m.wickets else m.firstInningsWickets
        val oRuns = if (userBattingSecond) m.firstInningsRuns else m.runs
        val oWkts = if (userBattingSecond) m.firstInningsWickets else m.wickets
        db.recordMatchHistory(
            MatchHistoryEntry(
                seasonNumber = state.seasonNumber,
                leagueLabel = state.activeLeague.seasonLabel,
                formatLabel = m.matchFormat.label,
                homeCode = homeCode,
                awayCode = awayCode,
                resultText = m.resultText,
                userRuns = uRuns,
                userWickets = uWkts,
                oppRuns = oRuns,
                oppWickets = oWkts,
                manOfTheMatch = m.manOfTheMatch,
                won = m.wonMatch
            )
        )
    }

    fun recordBallLogged(matchRef: String, ev: BallEvent) {
        db.recordBallEvent(
            matchRef = matchRef,
            overText = ev.overText,
            batter = ev.batterName,
            bowler = ev.bowlerName,
            runs = ev.runsScored,
            isWicket = ev.isWicket,
            speedKmh = ev.speedKmh,
            carryMeters = ev.carryMeters
        )
    }

    fun recentHistory(limit: Int = 10): List<MatchHistoryEntry> = db.recentMatchHistory(limit)

    fun archivedMatchCount(): Int = db.countMatchesArchived()

    fun loggedBallCount(): Int = db.countBallsLogged()

    // Gson uses Unsafe.allocateInstance(), bypassing Kotlin non-null defaults when reading older saves.
    // These helpers guarantee zero null values sneak into non-nullable Kotlin fields.
    private fun nnStr(v: String?, fallback: String = ""): String = v ?: fallback
    private fun <T : Any> nn(v: T?, fallback: T): T = v ?: fallback
    private fun <T : Any> nnList(list: List<T?>?): List<T> = list?.filterNotNull() ?: emptyList()

    @Suppress("UNCHECKED_CAST")
    private fun <K : Any, V : Any> nnMap(map: Map<K, V>?): Map<K, V> {
        if (map == null) return emptyMap()
        val out = LinkedHashMap<K, V>()
        for (entry in (map as Map<*, *>).entries) {
            val k = entry.key
            val v = entry.value
            if (k != null && v != null) {
                out[k as K] = v as V
            }
        }
        return out
    }

    private fun sanitizePlayer(p: Player?): Player? {
        if (p == null) return null
        val safeId = nnStr(p.id)
        val safeName = nnStr(p.name)
        if (safeId.isBlank() || safeName.isBlank()) return null
        return p.copy(
            id = safeId,
            name = safeName,
            country = nnStr(p.country, "IND"),
            role = nn(p.role, PlayerRole.BATTER)
        )
    }

    private fun sanitizeKit(k: JerseyKit?): JerseyKit? {
        if (k == null) return null
        return k.copy(
            pattern = nn(k.pattern, JerseyPattern.CLASSIC_BAND),
            sponsorTag = nnStr(k.sponsorTag)
        )
    }

    private fun sanitizeDrs(d: DrsPendingReview?): DrsPendingReview? {
        if (d == null) return null
        return d.copy(
            batterName = nnStr(d.batterName),
            bowlerName = nnStr(d.bowlerName),
            deliveryLabel = nnStr(d.deliveryLabel, "Good Len"),
            pitchingLabel = nnStr(d.pitchingLabel, "IN LINE"),
            impactLabel = nnStr(d.impactLabel, "IN LINE"),
            wicketsLabel = nnStr(d.wicketsLabel, "HITTING")
        )
    }

    private fun sanitizeTactics(t: TacticalState?): TacticalState {
        if (t == null) return TacticalState()
        return t.copy(
            fieldPreset = nn(t.fieldPreset, FieldPreset.POWERPLAY_RING),
            bowlingLine = nn(t.bowlingLine, BowlingLine.OFF_STUMP),
            bowlingLength = nn(t.bowlingLength, BowlingLength.GOOD),
            weather = nn(t.weather, WeatherCondition.SUNNY),
            controlMode = nn(t.controlMode, ControlMode.CLUTCH),
            pendingDrs = sanitizeDrs(t.pendingDrs),
            lastDrsVerdict = nnStr(t.lastDrsVerdict),
            testDay = if (t.testDay <= 0) 1 else t.testDay,
            testSession = if (t.testSession <= 0) 1 else t.testSession
        )
    }

    private fun sanitizeBallEvent(ev: BallEvent?): BallEvent? {
        if (ev == null) return null
        return ev.copy(
            overText = nnStr(ev.overText, "0.1"),
            batterName = nnStr(ev.batterName, "Batter"),
            bowlerName = nnStr(ev.bowlerName, "Bowler"),
            commentary = nnStr(ev.commentary),
            deliveryLabel = nnStr(ev.deliveryLabel, "Good Len"),
            timingLabel = nnStr(ev.timingLabel, "Timed"),
            extraTag = nnStr(ev.extraTag)
        )
    }

    private fun sanitizeBatterStat(b: BatterMatchStats?): BatterMatchStats? {
        if (b == null) return null
        return b.copy(
            playerId = nnStr(b.playerId),
            playerName = nnStr(b.playerName, "Batter"),
            howOut = nnStr(b.howOut)
        )
    }

    private fun sanitizeBowlerStat(b: BowlerMatchStats?): BowlerMatchStats? {
        if (b == null) return null
        return b.copy(
            playerId = nnStr(b.playerId),
            playerName = nnStr(b.playerName, "Bowler")
        )
    }

    private fun sanitizeHawkEye(h: HawkEyeDelivery?): HawkEyeDelivery? {
        if (h == null) return null
        return h.copy(
            deliveryLabel = nnStr(h.deliveryLabel, "Good Len"),
            impactNote = nnStr(h.impactNote)
        )
    }

    private fun sanitizeFow(f: FallOfWicket?): FallOfWicket? {
        if (f == null) return null
        return f.copy(
            overText = nnStr(f.overText, "0.0"),
            batterName = nnStr(f.batterName, "Batter")
        )
    }

    private fun sanitizeArchive(a: InningsArchive?): InningsArchive? {
        if (a == null) return null
        return a.copy(
            battingTeamCode = nnStr(a.battingTeamCode, "TM"),
            bowlingTeamCode = nnStr(a.bowlingTeamCode, "OP"),
            oversText = nnStr(a.oversText, "0.0"),
            extras = nn(a.extras, ExtrasBreakdown()),
            battingCard = nnList(a.battingCard).mapNotNull { sanitizeBatterStat(it) },
            bowlingCard = nnList(a.bowlingCard).mapNotNull { sanitizeBowlerStat(it) },
            fallOfWickets = nnList(a.fallOfWickets).mapNotNull { sanitizeFow(it) }
        )
    }

    private fun sanitizeTestSummary(s: TestInningsSummary?): TestInningsSummary? {
        if (s == null) return null
        return s.copy(
            battingCode = nnStr(s.battingCode, "TM"),
            oversText = nnStr(s.oversText, "0.0")
        )
    }

    private fun sanitizeStanding(r: StandingRow?): StandingRow? {
        if (r == null) return null
        return r.copy(
            teamId = nnStr(r.teamId),
            teamName = nnStr(r.teamName),
            shortCode = nnStr(r.shortCode, "TM")
        )
    }

    private fun sanitizeFixture(f: SeasonFixture?): SeasonFixture? {
        if (f == null) return null
        val h = nnStr(f.homeTeamId)
        val a = nnStr(f.awayTeamId)
        if (h.isBlank() || a.isBlank()) return null
        return f.copy(
            id = nnStr(f.id, "${h}_vs_${a}"),
            stage = nn(f.stage, PlayoffStage.LEAGUE),
            homeTeamId = h,
            awayTeamId = a,
            summary = nnStr(f.summary),
            winnerTeamId = nnStr(f.winnerTeamId)
        )
    }

    private fun sanitizeSeasonStat(s: SeasonPlayerStat?): SeasonPlayerStat? {
        if (s == null) return null
        return s.copy(
            playerId = nnStr(s.playerId),
            playerName = nnStr(s.playerName, "Player"),
            teamShortCode = nnStr(s.teamShortCode, "TM")
        )
    }

    private fun sanitizeYouth(y: YouthProspect?): YouthProspect? {
        if (y == null) return null
        return y.copy(
            id = nnStr(y.id),
            name = nnStr(y.name, "Youth Star"),
            country = nnStr(y.country, "IND"),
            role = nn(y.role, PlayerRole.BATTER)
        )
    }

    private fun sanitizeH2H(h: HeadToHeadRow?): HeadToHeadRow? {
        if (h == null) return null
        return h.copy(
            opponentId = nnStr(h.opponentId),
            opponentCode = nnStr(h.opponentCode, "OP")
        )
    }

    private fun sanitizeHof(h: HallOfFameEntry?): HallOfFameEntry? {
        if (h == null) return null
        return h.copy(
            leagueLabel = nnStr(h.leagueLabel),
            championName = nnStr(h.championName),
            orangeCap = nnStr(h.orangeCap, "—"),
            purpleCap = nnStr(h.purpleCap, "—")
        )
    }

    private fun sanitizeTeamRank(r: TeamRankingRow?): TeamRankingRow? {
        if (r == null) return null
        return r.copy(
            teamId = nnStr(r.teamId),
            teamName = nnStr(r.teamName),
            shortCode = nnStr(r.shortCode, "TM")
        )
    }

    private fun sanitizeAuction(a: LiveAuctionState?): LiveAuctionState {
        if (a == null) return LiveAuctionState()
        return a.copy(
            currentPlayer = sanitizePlayer(a.currentPlayer),
            highestBidderTeamId = nnStr(a.highestBidderTeamId),
            highestBidderCode = nnStr(a.highestBidderCode),
            gavelStatus = nnStr(a.gavelStatus, "Select a marquee star to begin live bidding"),
            bidLog = nnList(a.bidLog),
            soldBanner = nnStr(a.soldBanner)
        )
    }

    private fun sanitizeBusiness(b: FranchiseBusinessState?, seasonNum: Int): FranchiseBusinessState {
        val src = b ?: FranchiseBusinessState()
        val safeYouth = nnList(src.youthPool).mapNotNull { sanitizeYouth(it) }
        return src.copy(
            stadiumLevel = if (src.stadiumLevel <= 0) 1 else src.stadiumLevel,
            pitchLevel = if (src.pitchLevel <= 0) 1 else src.pitchLevel,
            sponsorId = nnStr(src.sponsorId, "sp_starter"),
            sponsorName = nnStr(src.sponsorName, "Regional Telecom"),
            activeMentorId = nnStr(src.activeMentorId),
            activeMentorName = nnStr(src.activeMentorName),
            battingCoachLevel = if (src.battingCoachLevel <= 0) 1 else src.battingCoachLevel,
            bowlingCoachLevel = if (src.bowlingCoachLevel <= 0) 1 else src.bowlingCoachLevel,
            injuredPlayerDays = nnMap(src.injuredPlayerDays),
            youthPool = if (safeYouth.isEmpty()) RealCricketDatabase.generateYouthProspects(seasonNum) else safeYouth,
            financeLog = nnList(src.financeLog)
        )
    }

    private fun sanitizeRecords(r: RecordsBookState?): RecordsBookState {
        val src = r ?: RecordsBookState()
        return src.copy(
            highestTotalTeam = nnStr(src.highestTotalTeam, "—"),
            highestTotalSeason = nnStr(src.highestTotalSeason, "—"),
            fastestFiftyBalls = if (src.fastestFiftyBalls <= 0) 999 else src.fastestFiftyBalls,
            fastestFiftyHolder = nnStr(src.fastestFiftyHolder, "—"),
            bestBowlingRuns = if (src.bestBowlingRuns <= 0 && src.bestBowlingWkts == 0) 999 else src.bestBowlingRuns,
            bestBowlingHolder = nnStr(src.bestBowlingHolder, "—"),
            headToHead = nnList(src.headToHead).mapNotNull { sanitizeH2H(it) },
            hallOfFame = nnList(src.hallOfFame).mapNotNull { sanitizeHof(it) }
        )
    }

    private fun sanitizeMatch(m: MatchState, fallbackFormat: MatchFormat, fallbackLeague: LeagueId, fallbackTeamId: String): MatchState {
        val safeMaxOvers = if (m.maxOvers <= 0) fallbackFormat.overs else m.maxOvers
        return m.copy(
            leagueId = nn(m.leagueId, fallbackLeague),
            homeTeamId = nnStr(m.homeTeamId, fallbackTeamId),
            awayTeamId = nnStr(m.awayTeamId, if (fallbackTeamId == "mi") "rcb" else "mi"),
            stadiumName = nnStr(m.stadiumName, "M. Chinnaswamy Stadium, Bengaluru"),
            pitch = nn(m.pitch, PitchType.BALANCED),
            matchFormat = nn(m.matchFormat, fallbackFormat),
            maxOvers = safeMaxOvers,
            originalOvers = if (m.originalOvers <= 0) safeMaxOvers else m.originalOvers,
            inningsNumber = if (m.inningsNumber <= 0) 1 else m.inningsNumber,
            inningsMode = nn(m.inningsMode, InningsMode.BATTING),
            firstInningsOvers = nnStr(m.firstInningsOvers, "0.0"),
            strikerIndex = m.strikerIndex.coerceAtLeast(0),
            nonStrikerIndex = m.nonStrikerIndex.coerceAtLeast(0),
            nextBatterIndex = m.nextBatterIndex.coerceAtLeast(0),
            currentBowlerIndex = m.currentBowlerIndex.coerceAtLeast(0),
            selectedUserBowlerId = nnStr(m.selectedUserBowlerId),
            batterScorecard = nnList(m.batterScorecard).mapNotNull { sanitizeBatterStat(it) },
            bowlerScorecard = nnList(m.bowlerScorecard).mapNotNull { sanitizeBowlerStat(it) },
            firstInningsBatting = nnList(m.firstInningsBatting).mapNotNull { sanitizeBatterStat(it) },
            firstInningsBowling = nnList(m.firstInningsBowling).mapNotNull { sanitizeBowlerStat(it) },
            wagonShots = nnList(m.wagonShots),
            hawkEyeHistory = nnList(m.hawkEyeHistory).mapNotNull { sanitizeHawkEye(it) },
            tactics = sanitizeTactics(m.tactics),
            playerStamina = nnMap(m.playerStamina),
            playerForm = nnMap(m.playerForm),
            lastEvent = sanitizeBallEvent(m.lastEvent),
            resultText = nnStr(m.resultText),
            manOfTheMatch = nnStr(m.manOfTheMatch),
            manOfTheMatchSummary = nnStr(m.manOfTheMatchSummary),
            fixtureId = nnStr(m.fixtureId),
            stage = nn(m.stage, PlayoffStage.LEAGUE),
            designatedBatterId = nnStr(m.designatedBatterId),
            designatedFielderId = nnStr(m.designatedFielderId),
            batFlipCall = nnStr(m.batFlipCall, "Hills"),
            rainSummary = nnStr(m.rainSummary),
            testInningsHistory = nnList(m.testInningsHistory).mapNotNull { sanitizeTestSummary(it) },
            overHistoryInn1 = nnList(m.overHistoryInn1),
            overHistoryInn2 = nnList(m.overHistoryInn2),
            fallOfWickets = nnList(m.fallOfWickets).mapNotNull { sanitizeFow(it) },
            extras = nn(m.extras, ExtrasBreakdown()),
            lastOverBowlerId = nnStr(m.lastOverBowlerId),
            odiSelectedBallType = nnStr(m.odiSelectedBallType),
            nominatedConcussionSubId = nnStr(m.nominatedConcussionSubId),
            tossResultText = nnStr(m.tossResultText),
            selectedPlayingXiIds = nnList(m.selectedPlayingXiIds),
            inningsArchives = nnList(m.inningsArchives).mapNotNull { sanitizeArchive(it) },
            teamTempo = nn(m.teamTempo, TeamTempo.BUILD),
            strikerOrder = nn(m.strikerOrder, BatterOrder.NORMAL),
            nonStrikerOrder = nn(m.nonStrikerOrder, BatterOrder.ROTATE),
            bowlingPlan = nn(m.bowlingPlan, BowlingPlan.ATTACK_STUMPS),
            pressureIndex = if (m.pressureIndex <= 0) 28 else m.pressureIndex.coerceIn(10, 100),
            playerMorale = nnMap(m.playerMorale),
            captainId = nnStr(m.captainId),
            wicketKeeperId = nnStr(m.wicketKeeperId),
            lastKeyMoment = nn(m.lastKeyMoment, KeyMomentAlert.NONE),
            keyMomentBanner = nnStr(m.keyMomentBanner),
            teamTalkResult = nnStr(m.teamTalkResult),
            pendingPressQuestion = m.pendingPressQuestion?.let { q ->
                q.copy(
                    headline = nnStr(q.headline, "PRESS CONFERENCE"),
                    prompt = nnStr(q.prompt),
                    options = nnList(q.options).map { o ->
                        o.copy(label = nnStr(o.label), toneTag = nnStr(o.toneTag))
                    }
                )
            },
            promotedNextBatterId = nnStr(m.promotedNextBatterId),
            oppCoachLastMove = nnStr(m.oppCoachLastMove),
            log = nnList(m.log).mapNotNull { sanitizeBallEvent(it) }
        )
    }

    private fun parseSafe(raw: String): GameState? {
        return runCatching {
            val loaded = gson.fromJson(raw, GameState::class.java) ?: return@runCatching null
            val safeHero = sanitizePlayer(loaded.careerPlayer) ?: return@runCatching null
            val loadedMatch = loaded.activeMatch ?: return@runCatching null

            val safeLeague = nn(loaded.activeLeague, LeagueId.IPL)
            val safeTeamId = nnStr(loaded.selectedTeamId, "rcb")
            val safeSeason = if (loaded.seasonNumber <= 0) 1 else loaded.seasonNumber
            val safeOvers = if (loaded.selectedOversPerMatch <= 0) 5 else loaded.selectedOversPerMatch
            val safeFormat = nn(loaded.selectedFormat, MatchFormat.fromOvers(safeOvers))

            val safeKits = LinkedHashMap<String, JerseyKit>()
            for ((tid, kit) in nnMap(loaded.customKits).entries) {
                sanitizeKit(kit)?.let { safeKits[tid] = it }
            }

            val safePlayerEdits = LinkedHashMap<String, Player>()
            for ((pid, pl) in nnMap(loaded.customPlayerEdits).entries) {
                sanitizePlayer(pl)?.let { safePlayerEdits[pid] = it }
            }

            val safeSquad = nnList(loaded.customSquadOverrides).mapNotNull { sanitizePlayer(it) }
            val safePool = nnList(loaded.auctionPool).mapNotNull { sanitizePlayer(it) }
            val safeFixtures = nnList(loaded.fixtures).mapNotNull { sanitizeFixture(it) }
            val safeStandings = nnList(loaded.standings).mapNotNull { sanitizeStanding(it) }
            val safeStats = nnList(loaded.seasonStats).mapNotNull { sanitizeSeasonStat(it) }
            val safeRankings = nnList(loaded.teamRankings).mapNotNull { sanitizeTeamRank(it) }

            loaded.copy(
                activeLeague = safeLeague,
                selectedTeamId = safeTeamId,
                seasonNumber = safeSeason,
                careerPlayer = safeHero,
                customSquadOverrides = if (safeSquad.isNotEmpty()) safeSquad else RealCricketDatabase.getTeamById(safeTeamId).squad,
                auctionPool = if (safePool.isNotEmpty()) safePool else RealCricketDatabase.superstarAuctionPool,
                standings = if (safeStandings.isNotEmpty()) safeStandings else RealCricketDatabase.teamsForLeague(safeLeague).map { StandingRow(it.id, it.name, it.shortCode) },
                fixtures = if (safeFixtures.isNotEmpty()) safeFixtures else MatchEngine.generateSeasonFixtures(safeLeague, safeTeamId),
                seasonStats = safeStats,
                liveAuction = sanitizeAuction(loaded.liveAuction),
                selectedOversPerMatch = safeOvers,
                selectedFormat = safeFormat,
                lastChampionBanner = nnStr(loaded.lastChampionBanner),
                customKits = safeKits,
                customPlayerEdits = safePlayerEdits,
                teamRankings = if (safeRankings.isNotEmpty()) safeRankings else MatchEngine.buildInitialTeamRankings(),
                business = sanitizeBusiness(loaded.business, safeSeason),
                records = sanitizeRecords(loaded.records),
                playerAges = nnMap(loaded.playerAges),
                retiredPlayersLog = nnList(loaded.retiredPlayersLog),
                latestAiResults = nnList(loaded.latestAiResults),
                coach = (loaded.coach ?: CoachProfile()).let { c ->
                    c.copy(
                        name = nnStr(c.name, "Head Coach"),
                        nationality = nnStr(c.nationality, "IND"),
                        philosophy = nn(c.philosophy, CoachPhilosophy.BALANCED_PRO),
                        reputation = if (c.reputation <= 0) 58 else c.reputation.coerceIn(10, 100),
                        boardConfidence = if (c.boardConfidence <= 0) 72 else c.boardConfidence.coerceIn(5, 100),
                        seasonObjective = nnStr(c.seasonObjective, "Reach Playoffs (Top 4)"),
                        tacticalIQ = if (c.tacticalIQ <= 0) 74 else c.tacticalIQ,
                        manManagement = if (c.manManagement <= 0) 72 else c.manManagement,
                        youthDev = if (c.youthDev <= 0) 68 else c.youthDev,
                        auctionSavvy = if (c.auctionSavvy <= 0) 70 else c.auctionSavvy,
                        mediaHandling = if (c.mediaHandling <= 0) 66 else c.mediaHandling,
                        teamsManaged = if (c.teamsManaged <= 0) 1 else c.teamsManaged
                    )
                },
                trainingFocus = nn(loaded.trainingFocus, TrainingFocus.BALANCED_NETS),
                squadMorale = nnMap(loaded.squadMorale),
                selectedXiIds = nnList(loaded.selectedXiIds),
                battingOrderIds = nnList(loaded.battingOrderIds),
                designatedCaptainId = nnStr(loaded.designatedCaptainId),
                designatedKeeperId = nnStr(loaded.designatedKeeperId),
                jobOffers = nnList(loaded.jobOffers).map { jo ->
                    jo.copy(
                        id = nnStr(jo.id), teamId = nnStr(jo.teamId),
                        leagueId = nn(jo.leagueId, LeagueId.IPL),
                        teamName = nnStr(jo.teamName), shortCode = nnStr(jo.shortCode),
                        objective = nnStr(jo.objective)
                    )
                },
                coachTimelineLog = nnList(loaded.coachTimelineLog),
                activeMatch = sanitizeMatch(loadedMatch, safeFormat, safeLeague, safeTeamId)
            )
        }.getOrNull()
    }
}
