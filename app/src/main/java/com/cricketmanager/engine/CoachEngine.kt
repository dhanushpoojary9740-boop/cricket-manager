package com.cricketmanager.engine

import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.model.CoachPhilosophy
import com.cricketmanager.model.CoachProfile
import com.cricketmanager.model.FranchiseBusinessState
import com.cricketmanager.model.GameState
import com.cricketmanager.model.JerseyKit
import com.cricketmanager.model.JobOffer
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.LiveAuctionState
import com.cricketmanager.model.MatchFormat
import com.cricketmanager.model.MentorProfile
import com.cricketmanager.model.Player
import com.cricketmanager.model.PlayerRankingRow
import com.cricketmanager.model.PlayerRole
import com.cricketmanager.model.PlayoffStage
import com.cricketmanager.model.RecordsBookState
import com.cricketmanager.model.SeasonFixture
import com.cricketmanager.model.SponsorDeal
import com.cricketmanager.model.StandingRow
import com.cricketmanager.model.TeamClub
import com.cricketmanager.model.TeamRankingRow
import com.cricketmanager.model.TeamTalkTone
import com.cricketmanager.model.TrainingFocus
import com.cricketmanager.model.YouthProspect
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure Head Coach / Team Manager Domain Engine.
 * Handles: Real Club Rosters (NO fake forced player), Playing XI Selection (max-4 OS IPL rule),
 * Batting Order (#1-#11), Captain & WK Assignment, Team Talks, Weekly Training Camps,
 * Board Confidence & Objectives, Job Market Offers, Press Conferences, Auctions, Business & Editor.
 */
object CoachEngine {

    fun createNewCareer(
        leagueId: LeagueId = LeagueId.IPL,
        teamId: String = "rcb",
        coachName: String = "Dhanu Poojary",
        philosophy: CoachPhilosophy = CoachPhilosophy.BALANCED_PRO
    ): GameState {
        val club = RealCricketDatabase.getTeamById(teamId)
        val initialCoach = CoachProfile(
            name = coachName,
            age = 34,
            nationality = "IND",
            philosophy = philosophy,
            reputation = 58,
            boardConfidence = 72,
            seasonObjective = objectiveForClub(club)
        )

        val defaultXi = pickBestStartingXI(club.squad, leagueId)
        val capId = defaultXi.firstOrNull { it.isCaptain }?.id ?: defaultXi.first().id
        val wkId = defaultXi.firstOrNull { it.role == PlayerRole.WICKET_KEEPER }?.id ?: defaultXi.first().id
        val leagueTeams = RealCricketDatabase.teamsForLeague(leagueId)
        val standings = leagueTeams.map {
            StandingRow(teamId = it.id, teamName = it.name, shortCode = it.shortCode)
        }
        val fixtures = generateSeasonFixtures(leagueId, club.id)
        val initMorale = club.squad.associate { it.id to Random.nextInt(68, 86) }

        val dummyHero = defaultXi.first() // Retained solely for legacy Gson/backup field compatibility

        val baseState = GameState(
            activeLeague = leagueId,
            selectedTeamId = club.id,
            seasonNumber = 1,
            purseCrores = 36.0,
            careerPlayer = dummyHero,
            customSquadOverrides = club.squad,
            auctionPool = RealCricketDatabase.superstarAuctionPool,
            standings = standings,
            fixtures = fixtures,
            seasonStats = emptyList(),
            liveAuction = LiveAuctionState(),
            selectedOversPerMatch = 5,
            selectedFormat = MatchFormat.T20_5,
            teamRankings = buildInitialTeamRankings(),
            business = defaultBusinessForTeam(club.id, 1),
            records = RecordsBookState(),
            playerAges = buildInitialAges(),
            coach = initialCoach,
            trainingFocus = TrainingFocus.BALANCED_NETS,
            squadMorale = initMorale,
            selectedXiIds = defaultXi.map { it.id },
            battingOrderIds = defaultXi.map { it.id },
            designatedCaptainId = capId,
            designatedKeeperId = wkId,
            coachTimelineLog = listOf("S1: Appointed Head Coach of ${club.name} (${leagueId.seasonLabel})")
        )

        val withOffers = baseState.copy(jobOffers = generateJobOffers(baseState))
        val firstFixture = fixtures.firstOrNull()
        val oppId = firstFixture?.let { if (it.homeTeamId == club.id) it.awayTeamId else it.homeTeamId }
        return withOffers.copy(
            activeMatch = MatchSimEngine.createFreshMatch(
                state = withOffers,
                forcedOpponentId = oppId,
                fixtureId = firstFixture?.id ?: "",
                stage = firstFixture?.stage ?: PlayoffStage.LEAGUE,
                userBatsFirst = true
            )
        )
    }

    fun objectiveForClub(club: TeamClub): String = when {
        club.titlesWon >= 3 -> "Win the Title"
        club.teamRating >= 82 -> "Reach the Final"
        else -> "Reach Playoffs (Top 4)"
    }

    /**
     * Full club roster (all 11–16 real players, including youth & auction signings, with Studio edits applied).
     */
    fun resolveSquad(state: GameState): List<Player> {
        val raw = if (state.customSquadOverrides.isNotEmpty()) {
            state.customSquadOverrides
        } else {
            RealCricketDatabase.getTeamById(state.selectedTeamId).squad
        }
        return raw.map { state.customPlayerEdits[it.id] ?: it }
    }

    /**
     * Smart auto-selector picking a balanced 11 (respects IPL max 4 overseas players).
     */
    fun pickBestStartingXI(squad: List<Player>, leagueId: LeagueId): List<Player> {
        if (squad.size <= 11) return squad
        val maxOs = if (leagueId == LeagueId.IPL) 4 else 11
        val chosen = mutableListOf<Player>()
        var osCount = 0

        fun tryAdd(p: Player): Boolean {
            if (chosen.any { it.id == p.id }) return false
            if (p.isOverseas && osCount >= maxOs) return false
            chosen.add(p)
            if (p.isOverseas) osCount++
            return true
        }

        // Priority 1: Captain + Best Wicket-Keeper
        squad.firstOrNull { it.isCaptain }?.let { tryAdd(it) }
        squad.filter { it.role == PlayerRole.WICKET_KEEPER }.sortedByDescending { it.overallRating }.firstOrNull()?.let { tryAdd(it) }
        // Priority 2: Best 3 batters
        squad.filter { it.role == PlayerRole.BATTER }.sortedByDescending { it.batting }.forEach {
            if (chosen.count { c -> c.role == PlayerRole.BATTER } < 4) tryAdd(it)
        }
        // Priority 3: Best 4 bowlers/all-rounders
        squad.filter { it.role == PlayerRole.PACE_BOWLER || it.role == PlayerRole.SPIN_BOWLER || it.role == PlayerRole.ALL_ROUNDER }
            .sortedByDescending { it.bowling }.forEach {
                if (chosen.size < 11) tryAdd(it)
            }
        // Fill remaining slots by OVR respecting OS cap
        squad.sortedByDescending { it.overallRating }.forEach {
            if (chosen.size < 11) tryAdd(it)
        }
        // Absolute fallback if team somehow has too many OS players
        squad.forEach { if (chosen.size < 11 && chosen.none { c -> c.id == it.id }) chosen.add(it) }

        return chosen.take(11)
    }

    /**
     * Exact ordered Playing XI chosen by the Head Coach (#1 to #11).
     */
    fun resolvePlayingXI(state: GameState): List<Player> {
        val squad = resolveSquad(state)
        val byId = squad.associateBy { it.id }
        val orderIds = if (state.battingOrderIds.isNotEmpty()) state.battingOrderIds else state.selectedXiIds
        val ordered = orderIds.mapNotNull { byId[it] }.distinctBy { it.id }.toMutableList()
        if (ordered.size < 11) {
            val best = pickBestStartingXI(squad, state.activeLeague)
            best.forEach { if (ordered.size < 11 && ordered.none { o -> o.id == it.id }) ordered.add(it) }
        }
        return ordered.take(11)
    }

    fun resolveBench(state: GameState): List<Player> {
        val xiIds = resolvePlayingXI(state).map { it.id }.toSet()
        return resolveSquad(state).filter { it.id !in xiIds }
    }

    fun resolveCaptain(state: GameState): Player {
        val xi = resolvePlayingXI(state)
        return xi.firstOrNull { it.id == state.designatedCaptainId }
            ?: xi.firstOrNull { it.isCaptain }
            ?: xi.first()
    }

    fun resolveKeeper(state: GameState): Player {
        val xi = resolvePlayingXI(state)
        return xi.firstOrNull { it.id == state.designatedKeeperId }
            ?: xi.firstOrNull { it.role == PlayerRole.WICKET_KEEPER }
            ?: xi.first()
    }

    /**
     * Swap a bench player into the Playing XI replacing a selected player. Enforces IPL max-4 overseas rule!
     */

    private fun syncPreMatchIfNotStarted(state: GameState): GameState {
        val m = state.activeMatch
        return if (m.inningsNumber == 1 && m.ballsBowled == 0 && !m.isFinished) {
            state.copy(
                activeMatch = MatchSimEngine.createFreshMatch(
                    state = state,
                    forcedOpponentId = m.awayTeamId,
                    fixtureId = m.fixtureId,
                    stage = m.stage,
                    userBatsFirst = m.userBattingFirst
                )
            )
        } else state
    }

    fun swapIntoPlayingXI(state: GameState, playerInId: String, playerOutId: String): Pair<GameState, String> {
        val squad = resolveSquad(state)
        val xi = resolvePlayingXI(state).toMutableList()
        val pIn = squad.firstOrNull { it.id == playerInId } ?: return state to "Player not found."
        val outIdx = xi.indexOfFirst { it.id == playerOutId }
        if (outIdx < 0) return state to "Select an active XI player to replace."
        val pOut = xi[outIdx]

        if (state.activeLeague == LeagueId.IPL && pIn.isOverseas && !pOut.isOverseas) {
            val osCount = xi.count { it.isOverseas }
            if (osCount >= 4) {
                return state to "IPL Rule: Max 4 Overseas players in Playing XI! Swap out an overseas player instead."
            }
        }
        xi[outIdx] = pIn
        val nextOrder = xi.map { it.id }
        val nextMorale = state.squadMorale.toMutableMap()
        nextMorale[pIn.id] = ((nextMorale[pIn.id] ?: 72) + 4).coerceAtMost(100)
        nextMorale[pOut.id] = ((nextMorale[pOut.id] ?: 72) - 5).coerceAtLeast(30)

        val nextCap = if (state.designatedCaptainId == pOut.id) pIn.id else state.designatedCaptainId
        val nextWk = if (state.designatedKeeperId == pOut.id) {
            xi.firstOrNull { it.role == PlayerRole.WICKET_KEEPER }?.id ?: pIn.id
        } else state.designatedKeeperId

        val updated = state.copy(
            selectedXiIds = nextOrder,
            battingOrderIds = nextOrder,
            designatedCaptainId = nextCap,
            designatedKeeperId = nextWk,
            squadMorale = nextMorale
        )
        return syncPreMatchIfNotStarted(updated) to "Swapped ${pIn.name} IN for ${pOut.name}."
    }

    /**
     * Reorder batting position (#1..#11) UP (-1) or DOWN (+1).
     */
    fun moveBatterInOrder(state: GameState, playerId: String, delta: Int): GameState {
        val xi = resolvePlayingXI(state).map { it.id }.toMutableList()
        val idx = xi.indexOf(playerId)
        if (idx < 0) return state
        val target = (idx + delta).coerceIn(0, xi.lastIndex)
        if (target == idx) return state
        val tmp = xi[target]
        xi[target] = xi[idx]
        xi[idx] = tmp
        return syncPreMatchIfNotStarted(state.copy(selectedXiIds = xi, battingOrderIds = xi))
    }

    fun autoPickBestXI(state: GameState): GameState {
        val best = pickBestStartingXI(resolveSquad(state), state.activeLeague)
        val ids = best.map { it.id }
        return syncPreMatchIfNotStarted(
            state.copy(
                selectedXiIds = ids,
                battingOrderIds = ids,
                designatedCaptainId = best.firstOrNull { it.isCaptain }?.id ?: ids.first(),
                designatedKeeperId = best.firstOrNull { it.role == PlayerRole.WICKET_KEEPER }?.id ?: ids.first()
            )
        )
    }

    fun assignCaptain(state: GameState, playerId: String): GameState {
        val xi = resolvePlayingXI(state)
        val p = xi.firstOrNull { it.id == playerId } ?: return state
        val morale = state.squadMorale.toMutableMap()
        morale[playerId] = ((morale[playerId] ?: 72) + 8).coerceAtMost(100)
        return state.copy(
            designatedCaptainId = playerId,
            squadMorale = morale,
            coachTimelineLog = (listOf("Appointed ${p.name} as Team Captain (C)") + state.coachTimelineLog).take(20),
            activeMatch = state.activeMatch.copy(captainId = playerId)
        )
    }

    fun assignKeeper(state: GameState, playerId: String): GameState {
        return state.copy(designatedKeeperId = playerId, activeMatch = state.activeMatch.copy(wicketKeeperId = playerId))
    }

    // ==================== TRAINING, COACH PROFILE & JOB MARKET ====================

    fun updateCoachIdentity(state: GameState, newName: String, philosophy: CoachPhilosophy): GameState {
        val clean = newName.trim().ifEmpty { state.coach.name }
        return state.copy(
            coach = state.coach.copy(name = clean, philosophy = philosophy)
        )
    }

    fun setTrainingFocus(state: GameState, focus: TrainingFocus): GameState {
        return state.copy(trainingFocus = focus)
    }

    fun runWeeklyTrainingCamp(state: GameState): Pair<GameState, String> {
        val cost = 1.5
        if (state.purseCrores < cost) return state to "Need ₹1.5 Cr to run a team training camp."
        if (state.coach.trainingCampsUsedThisSeason >= 8) return state to "Max 8 intensive camps per season reached!"

        val focus = state.trainingFocus
        val squad = resolveSquad(state)
        val edits = state.customPlayerEdits.toMutableMap()
        val morale = state.squadMorale.toMutableMap()
        val stamina = state.activeMatch.playerStamina.toMutableMap()
        val youthBonus = state.coach.philosophy.youthGrowthBonus

        squad.forEach { pl ->
            val age = state.playerAges[pl.id] ?: pl.age
            val isYoung = age <= 24
            val spinBonus = if (focus == TrainingFocus.SPIN_ACADEMY && pl.role == PlayerRole.SPIN_BOWLER) 1 else 0
            val youthAdd = if (isYoung && youthBonus > 0) 1 else 0
            val updated = pl.copy(
                batting = (pl.batting + focus.batGain + if (focus.batGain > 0) youthAdd else 0).coerceIn(18, 99),
                bowling = (pl.bowling + focus.bwlGain + spinBonus + if (focus.bwlGain > 0) youthAdd else 0).coerceIn(18, 99),
                fielding = (pl.fielding + focus.fldGain).coerceIn(18, 99)
            )
            edits[pl.id] = updated
            morale[pl.id] = ((morale[pl.id] ?: 72) + focus.moraleDelta).coerceIn(30, 100)
            stamina[pl.id] = ((stamina[pl.id] ?: 92) + focus.staminaDelta).coerceIn(45, 100)
        }

        val nextCoach = state.coach.copy(
            trainingCampsUsedThisSeason = state.coach.trainingCampsUsedThisSeason + 1,
            youthDev = (state.coach.youthDev + if (youthBonus > 0) 1 else 0).coerceAtMost(99),
            tacticalIQ = (state.coach.tacticalIQ + if (focus == TrainingFocus.BALANCED_NETS) 1 else 0).coerceAtMost(99)
        )
        val next = state.copy(
            purseCrores = ((state.purseCrores - cost) * 100).roundToInt() / 100.0,
            customPlayerEdits = edits,
            squadMorale = morale,
            coach = nextCoach,
            activeMatch = state.activeMatch.copy(playerStamina = stamina),
            coachTimelineLog = (listOf("Camp: ${focus.label} completed (-₹1.5Cr)") + state.coachTimelineLog).take(20)
        )
        return next to "${focus.label} complete! ${focus.desc}."
    }

    fun answerPressQuestion(state: GameState, optionIdx: Int): GameState {
        val q = state.activeMatch.pendingPressQuestion ?: return state
        val opt = q.options.getOrNull(optionIdx) ?: return state
        val nextMorale = state.squadMorale.mapValues { (_, m) -> (m + opt.moraleDelta).coerceIn(25, 100) }
        val nextCoach = state.coach.copy(
            boardConfidence = (state.coach.boardConfidence + opt.boardDelta).coerceIn(5, 100),
            mediaHandling = (state.coach.mediaHandling + opt.mediaDelta).coerceIn(20, 99),
            reputation = (state.coach.reputation + if (opt.boardDelta > 0) 1 else 0).coerceIn(10, 100)
        )
        return state.copy(
            fanBase = (state.fanBase + opt.fansDelta).coerceAtLeast(10000),
            squadMorale = nextMorale,
            coach = nextCoach,
            activeMatch = state.activeMatch.copy(
                pendingPressQuestion = null,
                teamTalkResult = "Press: \"${opt.label}\" (Board ${if (opt.boardDelta >= 0) "+" else ""}${opt.boardDelta}%, Morale ${if (opt.moraleDelta >= 0) "+" else ""}${opt.moraleDelta})"
            ),
            coachTimelineLog = (listOf("Press [${opt.toneTag}]: ${opt.label}") + state.coachTimelineLog).take(20)
        )
    }

    fun generateJobOffers(state: GameState): List<JobOffer> {
        val rep = state.coach.reputation
        val others = RealCricketDatabase.allTeams.filter { it.id != state.selectedTeamId }.shuffled()
        return others.take(5).mapIndexed { idx, team ->
            val reqRep = when {
                team.leagueId == LeagueId.LEGENDS -> 78
                team.titlesWon >= 3 -> 68
                team.leagueId == LeagueId.ICC -> 62
                else -> 42
            }
            JobOffer(
                id = "job_${state.seasonNumber}_${idx}_${team.id}",
                teamId = team.id,
                leagueId = team.leagueId,
                teamName = team.name,
                shortCode = team.shortCode,
                objective = objectiveForClub(team),
                budgetCr = 28.0 + (team.titlesWon * 2.5) + Random.nextInt(0, 10),
                requiredReputation = if (idx == 0) (rep - 10).coerceAtLeast(30) else reqRep
            )
        }
    }

    fun acceptJobOffer(state: GameState, offer: JobOffer): GameState {
        if (state.coach.reputation < offer.requiredReputation) return state
        val club = RealCricketDatabase.getTeamById(offer.teamId)
        val bestXi = pickBestStartingXI(club.squad, offer.leagueId)
        val ids = bestXi.map { it.id }
        val standings = RealCricketDatabase.teamsForLeague(offer.leagueId).map {
            StandingRow(teamId = it.id, teamName = it.name, shortCode = it.shortCode)
        }
        val fixtures = generateSeasonFixtures(offer.leagueId, club.id)
        val morale = club.squad.associate { it.id to Random.nextInt(68, 86) }

        val moved = state.copy(
            activeLeague = offer.leagueId,
            selectedTeamId = club.id,
            seasonNumber = state.seasonNumber + 1,
            purseCrores = offer.budgetCr,
            customSquadOverrides = club.squad,
            customPlayerEdits = emptyMap(),
            selectedXiIds = ids,
            battingOrderIds = ids,
            designatedCaptainId = bestXi.firstOrNull { it.isCaptain }?.id ?: ids.first(),
            designatedKeeperId = bestXi.firstOrNull { it.role == PlayerRole.WICKET_KEEPER }?.id ?: ids.first(),
            squadMorale = morale,
            standings = standings,
            fixtures = fixtures,
            seasonStats = emptyList(),
            liveAuction = LiveAuctionState(),
            business = defaultBusinessForTeam(club.id, state.seasonNumber + 1),
            lastChampionBanner = "",
            coach = state.coach.copy(
                teamsManaged = state.coach.teamsManaged + 1,
                boardConfidence = 75,
                seasonObjective = offer.objective,
                trainingCampsUsedThisSeason = 0
            ),
            coachTimelineLog = (listOf("Accepted Head Coach job at ${club.name} (${offer.leagueId.seasonLabel})") + state.coachTimelineLog).take(20)
        )
        val refreshedOffers = moved.copy(jobOffers = generateJobOffers(moved))
        val first = fixtures.firstOrNull()
        val oppId = first?.let { if (it.homeTeamId == club.id) it.awayTeamId else it.homeTeamId }
        return refreshedOffers.copy(
            activeMatch = MatchSimEngine.createFreshMatch(
                state = refreshedOffers,
                forcedOpponentId = oppId,
                fixtureId = first?.id ?: "",
                stage = first?.stage ?: PlayoffStage.LEAGUE,
                userBatsFirst = true
            )
        )
    }

    // ==================== SEASON, LEAGUES & FIXTURES ====================

    fun generateSeasonFixtures(leagueId: LeagueId, userTeamId: String): List<SeasonFixture> {
        val teams = RealCricketDatabase.teamsForLeague(leagueId)
        val rivals = teams.filter { it.id != userTeamId }.shuffled()
        val rounds = 6
        return (1..rounds).map { r ->
            val opp = rivals[(r - 1) % rivals.size]
            val userIsHome = r % 2 == 1
            SeasonFixture(
                id = "${leagueId.name}_R${r}_${opp.id}",
                roundNumber = r,
                stage = PlayoffStage.LEAGUE,
                homeTeamId = if (userIsHome) userTeamId else opp.id,
                awayTeamId = if (userIsHome) opp.id else userTeamId
            )
        }
    }

    fun startNextSeason(current: GameState): GameState {
        val leagueTeams = RealCricketDatabase.teamsForLeague(current.activeLeague)
        val standings = leagueTeams.map {
            StandingRow(teamId = it.id, teamName = it.name, shortCode = it.shortCode)
        }
        val nextSeasonNum = current.seasonNumber + 1
        val fixtures = generateSeasonFixtures(current.activeLeague, current.selectedTeamId)

        // Multi-season player aging, growth peaks & retirements (>= 40)
        val nextAges = current.playerAges.toMutableMap()
        val retiredLog = current.retiredPlayersLog.toMutableList()
        val progressedEdits = current.customPlayerEdits.toMutableMap()
        val currentSquad = resolveSquad(current)
        val nextSquad = mutableListOf<Player>()
        val youthBonus = current.coach.philosophy.youthGrowthBonus

        currentSquad.forEach { pl ->
            val oldAge = nextAges[pl.id] ?: pl.age
            val newAge = oldAge + 1
            nextAges[pl.id] = newAge
            if (newAge >= 40 && currentSquad.size > 11) {
                retiredLog.add(0, "S${current.seasonNumber}: ${pl.name} retired (age $newAge)")
            } else {
                val batDelta = when {
                    newAge <= 24 -> Random.nextInt(1, 3) + youthBonus
                    newAge <= 31 -> Random.nextInt(0, 2)
                    newAge >= 35 -> -Random.nextInt(1, 3)
                    else -> 0
                }
                val bwlDelta = when {
                    newAge <= 24 -> Random.nextInt(1, 3) + youthBonus
                    newAge <= 31 -> Random.nextInt(0, 2)
                    newAge >= 35 -> -Random.nextInt(1, 3)
                    else -> 0
                }
                val updated = pl.copy(
                    age = newAge,
                    batting = (pl.batting + batDelta).coerceIn(18, 99),
                    bowling = (pl.bowling + bwlDelta).coerceIn(18, 99)
                )
                progressedEdits[pl.id] = updated
                nextSquad.add(updated)
            }
        }

        val finalSquad = if (nextSquad.size >= 11) nextSquad else currentSquad
        val bestXi = pickBestStartingXI(finalSquad, current.activeLeague).map { it.id }

        val next = current.copy(
            seasonNumber = nextSeasonNum,
            customSquadOverrides = finalSquad,
            customPlayerEdits = progressedEdits,
            selectedXiIds = bestXi,
            battingOrderIds = bestXi,
            playerAges = nextAges,
            retiredPlayersLog = retiredLog.take(12),
            business = current.business.copy(
                injuredPlayerDays = emptyMap(),
                youthPool = RealCricketDatabase.generateYouthProspects(nextSeasonNum),
                financeLog = (listOf("S$nextSeasonNum: Central Pool Grant +₹12.0 Cr") + current.business.financeLog).take(12)
            ),
            standings = standings,
            fixtures = fixtures,
            seasonStats = emptyList(),
            purseCrores = ((current.purseCrores + 12.0) * 100).roundToInt() / 100.0,
            liveAuction = current.liveAuction.copy(rtmCardsLeft = 2, soldBanner = ""),
            coach = current.coach.copy(
                age = current.coach.age + 1,
                trainingCampsUsedThisSeason = 0,
                boardConfidence = (current.coach.boardConfidence + 6).coerceIn(30, 95)
            ),
            lastChampionBanner = "",
            coachTimelineLog = (listOf("Started Season $nextSeasonNum (${current.activeLeague.seasonLabel})") + current.coachTimelineLog).take(20)
        )
        val withOffers = next.copy(jobOffers = generateJobOffers(next))
        val first = fixtures.firstOrNull()
        val oppId = first?.let { if (it.homeTeamId == next.selectedTeamId) it.awayTeamId else it.homeTeamId }
        return withOffers.copy(
            activeMatch = MatchSimEngine.createFreshMatch(
                state = withOffers,
                forcedOpponentId = oppId,
                fixtureId = first?.id ?: "",
                stage = first?.stage ?: PlayoffStage.LEAGUE,
                userBatsFirst = true
            )
        )
    }

    fun switchLeagueOrTeam(
        current: GameState,
        leagueId: LeagueId,
        teamId: String,
        oversPerMatch: Int = current.selectedOversPerMatch,
        matchFormat: MatchFormat = MatchFormat.fromOvers(oversPerMatch)
    ): GameState {
        val club = RealCricketDatabase.getTeamById(teamId)
        val isSameClub = club.id == current.selectedTeamId && leagueId == current.activeLeague
        val standings = RealCricketDatabase.teamsForLeague(leagueId).map {
            StandingRow(teamId = it.id, teamName = it.name, shortCode = it.shortCode)
        }
        val fixtures = generateSeasonFixtures(leagueId, club.id)
        val squad = if (isSameClub) resolveSquad(current) else club.squad
        val bestXi = if (isSameClub) resolvePlayingXI(current) else pickBestStartingXI(squad, leagueId)
        val ids = bestXi.map { it.id }

        val next = current.copy(
            activeLeague = leagueId,
            selectedTeamId = club.id,
            customSquadOverrides = squad,
            selectedXiIds = ids,
            battingOrderIds = ids,
            designatedCaptainId = bestXi.firstOrNull { it.isCaptain }?.id ?: ids.first(),
            designatedKeeperId = bestXi.firstOrNull { it.role == PlayerRole.WICKET_KEEPER }?.id ?: ids.first(),
            squadMorale = if (isSameClub) current.squadMorale else squad.associate { it.id to Random.nextInt(68, 86) },
            standings = standings,
            fixtures = fixtures,
            seasonStats = emptyList(),
            selectedOversPerMatch = matchFormat.overs,
            selectedFormat = matchFormat,
            liveAuction = LiveAuctionState(),
            business = if (isSameClub) current.business else defaultBusinessForTeam(club.id, current.seasonNumber),
            coach = if (isSameClub) current.coach else current.coach.copy(seasonObjective = objectiveForClub(club)),
            lastChampionBanner = ""
        )
        val first = fixtures.firstOrNull()
        val oppId = first?.let { if (it.homeTeamId == club.id) it.awayTeamId else it.homeTeamId }
        return next.copy(
            activeMatch = MatchSimEngine.createFreshMatch(
                state = next,
                forcedOpponentId = oppId,
                fixtureId = first?.id ?: "",
                stage = first?.stage ?: PlayoffStage.LEAGUE,
                userBatsFirst = true
            )
        )
    }

    // ==================== BUSINESS, MENTORS, COACHES, YOUTH & LIVE AUCTION ====================

    fun defaultBusinessForTeam(teamId: String, seasonNumber: Int): FranchiseBusinessState {
        val mentor = RealCricketDatabase.mentorsCatalog.firstOrNull { it.defaultTeamId == teamId }
        return FranchiseBusinessState(
            activeMentorId = mentor?.id ?: "",
            activeMentorName = mentor?.name ?: "",
            mentorBatBoost = mentor?.batBoost ?: 0,
            mentorBwlBoost = mentor?.bwlBoost ?: 0,
            youthPool = RealCricketDatabase.generateYouthProspects(seasonNumber)
        )
    }

    fun buildInitialAges(): Map<String, Int> =
        RealCricketDatabase.allTeams.flatMap { it.squad }.associate { it.id to it.age }

    fun signSponsorDeal(state: GameState, deal: SponsorDeal): GameState {
        if (state.business.sponsorId == deal.id) return state
        return state.copy(
            purseCrores = ((state.purseCrores + deal.signingFeeCr) * 100).roundToInt() / 100.0,
            business = state.business.copy(
                sponsorId = deal.id,
                sponsorName = deal.name,
                sponsorWinBonusCr = deal.bonusPerWinCr,
                financeLog = (listOf("Sponsor: Signed ${deal.name} (+₹${formatCr(deal.signingFeeCr)}Cr)") + state.business.financeLog).take(12)
            )
        )
    }

    fun upgradeStadium(state: GameState): GameState {
        val cost = state.business.stadiumLevel * 5.5
        if (state.purseCrores < cost || state.business.stadiumLevel >= 5) return state
        return state.copy(
            purseCrores = ((state.purseCrores - cost) * 100).roundToInt() / 100.0,
            fanBase = state.fanBase + 45000,
            business = state.business.copy(
                stadiumLevel = state.business.stadiumLevel + 1,
                financeLog = (listOf("Stadium upgraded to Lv.${state.business.stadiumLevel + 1} (-₹${formatCr(cost)}Cr)") + state.business.financeLog).take(12)
            )
        )
    }

    fun upgradePitchFacility(state: GameState): GameState {
        val cost = state.business.pitchLevel * 4.0
        if (state.purseCrores < cost || state.business.pitchLevel >= 5) return state
        return state.copy(
            purseCrores = ((state.purseCrores - cost) * 100).roundToInt() / 100.0,
            business = state.business.copy(
                pitchLevel = state.business.pitchLevel + 1,
                financeLog = (listOf("Pitch & Analytics upgraded to Lv.${state.business.pitchLevel + 1} (-₹${formatCr(cost)}Cr)") + state.business.financeLog).take(12)
            )
        )
    }

    fun hireMentor(state: GameState, mentor: MentorProfile): GameState {
        if (state.business.activeMentorId == mentor.id || state.purseCrores < mentor.costCr) return state
        return state.copy(
            purseCrores = ((state.purseCrores - mentor.costCr) * 100).roundToInt() / 100.0,
            business = state.business.copy(
                activeMentorId = mentor.id,
                activeMentorName = mentor.name,
                mentorBatBoost = mentor.batBoost,
                mentorBwlBoost = mentor.bwlBoost,
                financeLog = (listOf("Mentor hired: ${mentor.name} (-₹${formatCr(mentor.costCr)}Cr)") + state.business.financeLog).take(12)
            ),
            coach = state.coach.copy(manManagement = (state.coach.manManagement + 2).coerceAtMost(99))
        )
    }

    fun upgradeCoach(state: GameState, isBatting: Boolean): GameState {
        val curLv = if (isBatting) state.business.battingCoachLevel else state.business.bowlingCoachLevel
        val cost = curLv * 3.0
        if (curLv >= 5 || state.purseCrores < cost) return state
        return state.copy(
            purseCrores = ((state.purseCrores - cost) * 100).roundToInt() / 100.0,
            business = if (isBatting) {
                state.business.copy(battingCoachLevel = curLv + 1, financeLog = (listOf("Batting Coach Lv.${curLv + 1} (-₹${formatCr(cost)}Cr)") + state.business.financeLog).take(12))
            } else {
                state.business.copy(bowlingCoachLevel = curLv + 1, financeLog = (listOf("Bowling Coach Lv.${curLv + 1} (-₹${formatCr(cost)}Cr)") + state.business.financeLog).take(12))
            }
        )
    }

    fun signYouthProspect(state: GameState, prospect: YouthProspect): GameState {
        if (state.purseCrores < prospect.costCr) return state
        val newPlayer = Player(
            id = prospect.id,
            name = prospect.name,
            country = prospect.country,
            role = prospect.role,
            jerseyNumber = Random.nextInt(1, 99),
            age = prospect.age,
            batting = prospect.batting,
            bowling = prospect.bowling,
            fielding = prospect.fielding,
            priceCrores = prospect.costCr,
            isOverseas = prospect.country != "IND"
        )
        return state.copy(
            purseCrores = ((state.purseCrores - prospect.costCr) * 100).roundToInt() / 100.0,
            customSquadOverrides = resolveSquad(state) + newPlayer,
            squadMorale = state.squadMorale + (newPlayer.id to 85),
            coach = state.coach.copy(youthDev = (state.coach.youthDev + 2).coerceAtMost(99)),
            business = state.business.copy(
                youthPool = state.business.youthPool.filterNot { it.id == prospect.id },
                financeLog = (listOf("Youth Regen signed: ${prospect.name} (-₹${formatCr(prospect.costCr)}Cr)") + state.business.financeLog).take(12)
            ),
            coachTimelineLog = (listOf("Signed youth prospect ${prospect.name} (POT ${prospect.potential})") + state.coachTimelineLog).take(20)
        )
    }

    fun startAuctionLot(state: GameState, player: Player): GameState {
        val basePrice = (player.priceCrores * 0.65).coerceAtLeast(2.0).let { (it * 2).roundToInt() / 2.0 }
        val rivals = RealCricketDatabase.teamsForLeague(state.activeLeague).filter { it.id != state.selectedTeamId }
        val openerRival = rivals.randomOrNull() ?: RealCricketDatabase.allTeams.first { it.id != state.selectedTeamId }
        return state.copy(
            liveAuction = state.liveAuction.copy(
                isActive = true,
                currentPlayer = player,
                currentBidCrores = basePrice,
                highestBidderTeamId = openerRival.id,
                highestBidderCode = openerRival.shortCode,
                countdownSec = 6,
                awaitRtmDecision = false,
                gavelStatus = "${openerRival.shortCode} opens the bidding at ₹${formatCr(basePrice)} Cr!",
                bidLog = listOf("${openerRival.shortCode} raises paddle -> ₹${formatCr(basePrice)} Cr"),
                soldBanner = ""
            )
        )
    }

    fun userRaiseBid(state: GameState): GameState {
        val auc = state.liveAuction
        auc.currentPlayer ?: return state
        if (!auc.isActive || auc.awaitRtmDecision || auc.highestBidderTeamId == state.selectedTeamId) return state
        val increment = if (auc.currentBidCrores >= 10.0) 1.0 else 0.5
        val nextBid = ((auc.currentBidCrores + increment) * 10).roundToInt() / 10.0
        if (state.purseCrores < nextBid) return state
        val userClub = RealCricketDatabase.getTeamById(state.selectedTeamId)
        val entry = "${userClub.shortCode} (YOU) bids ₹${formatCr(nextBid)} Cr!"
        return state.copy(
            liveAuction = auc.copy(
                currentBidCrores = nextBid,
                highestBidderTeamId = userClub.id,
                highestBidderCode = userClub.shortCode,
                countdownSec = 5,
                gavelStatus = "You lead at ₹${formatCr(nextBid)} Cr — waiting for rival paddles...",
                bidLog = (listOf(entry) + auc.bidLog).take(8)
            )
        )
    }

    fun tickAuctionSecond(state: GameState): GameState {
        val auc = state.liveAuction
        val player = auc.currentPlayer ?: return state
        if (!auc.isActive || auc.awaitRtmDecision) return state
        val maxAiWillingness = (player.priceCrores * (0.95 + Random.nextDouble(0.0, 0.35))).coerceAtMost(28.0)

        if (auc.highestBidderTeamId == state.selectedTeamId && auc.countdownSec in 2..4 && auc.currentBidCrores < maxAiWillingness) {
            if (Random.nextDouble() < 0.58) {
                val rivals = RealCricketDatabase.teamsForLeague(state.activeLeague).filter { it.id != state.selectedTeamId }
                val rival = rivals.randomOrNull() ?: RealCricketDatabase.allTeams.first { it.id != state.selectedTeamId }
                val inc = if (auc.currentBidCrores >= 10.0) 1.0 else 0.5
                val rivalBid = ((auc.currentBidCrores + inc) * 10).roundToInt() / 10.0
                return state.copy(
                    liveAuction = auc.copy(
                        currentBidCrores = rivalBid,
                        highestBidderTeamId = rival.id,
                        highestBidderCode = rival.shortCode,
                        countdownSec = 5,
                        gavelStatus = "${rival.shortCode} counter-bids! Raise paddle or let gavel fall.",
                        bidLog = (listOf("${rival.shortCode} counter-bids ₹${formatCr(rivalBid)} Cr!") + auc.bidLog).take(8)
                    )
                )
            }
        }

        val nextSec = auc.countdownSec - 1
        if (nextSec > 0) {
            val gavelCall = when (nextSec) {
                2 -> "Going once at ₹${formatCr(auc.currentBidCrores)} Cr (${auc.highestBidderCode})..."
                1 -> "Going twice! Final call for ${player.name}!"
                else -> auc.gavelStatus
            }
            return state.copy(liveAuction = auc.copy(countdownSec = nextSec, gavelStatus = gavelCall))
        }

        return if (auc.highestBidderTeamId == state.selectedTeamId) {
            completeUserSigning(state, player, auc.currentBidCrores, false)
        } else if (!auc.isMiniAuctionNoRtm && auc.rtmCardsLeft > 0 && state.purseCrores >= auc.currentBidCrores) {
            state.copy(
                liveAuction = auc.copy(
                    countdownSec = 0,
                    awaitRtmDecision = true,
                    gavelStatus = "${auc.highestBidderCode} won at ₹${formatCr(auc.currentBidCrores)} Cr — Use RTM Card to match?"
                )
            )
        } else {
            finalizeSoldToRival(state, player, auc.highestBidderCode, auc.currentBidCrores)
        }
    }

    fun passOrDeclineRtm(state: GameState): GameState {
        val auc = state.liveAuction
        val player = auc.currentPlayer ?: return state
        return finalizeSoldToRival(state, player, auc.highestBidderCode.ifEmpty { "RIVAL" }, auc.currentBidCrores)
    }

    fun exerciseRtmCard(state: GameState): GameState {
        val auc = state.liveAuction
        val player = auc.currentPlayer ?: return state
        if (!auc.awaitRtmDecision || auc.rtmCardsLeft <= 0 || state.purseCrores < auc.currentBidCrores) return state
        return completeUserSigning(state, player, auc.currentBidCrores, true)
    }

    fun toggleMiniAuctionMode(state: GameState, miniNoRtm: Boolean): GameState =
        state.copy(liveAuction = state.liveAuction.copy(isMiniAuctionNoRtm = miniNoRtm))

    private fun completeUserSigning(state: GameState, player: Player, finalPrice: Double, usedRtm: Boolean): GameState {
        val club = RealCricketDatabase.getTeamById(state.selectedTeamId)
        val isCappedOverseas = state.activeLeague == LeagueId.IPL && player.isOverseas && finalPrice > 18.0
        val actualSalary = if (isCappedOverseas) 18.0 else finalPrice
        val welfareAdd = if (isCappedOverseas) ((finalPrice - 18.0) * 100).roundToInt() / 100.0 else 0.0
        val signedPlayer = player.copy(priceCrores = actualSalary)
        val nextSquad = listOf(signedPlayer) + resolveSquad(state).filterNot { it.name == player.name }
        val nextPool = state.auctionPool.filterNot { it.id == player.id }
        val tag = if (usedRtm) "RTM MATCHED! " else "SOLD! "
        val welfareNote = if (welfareAdd > 0.0) " (Salary ₹18.0Cr • ₹${formatCr(welfareAdd)}Cr -> Welfare Fund)" else ""
        return state.copy(
            purseCrores = ((state.purseCrores - finalPrice) * 100).roundToInt() / 100.0,
            customSquadOverrides = nextSquad,
            auctionPool = nextPool,
            fanBase = state.fanBase + 32000,
            squadMorale = state.squadMorale + (signedPlayer.id to 86),
            coach = state.coach.copy(auctionSavvy = (state.coach.auctionSavvy + 1).coerceAtMost(99)),
            business = state.business.copy(
                welfareFundCr = ((state.business.welfareFundCr + welfareAdd) * 100).roundToInt() / 100.0,
                financeLog = (listOf("Auction: ${player.name} ₹${formatCr(finalPrice)}Cr") + state.business.financeLog).take(12)
            ),
            liveAuction = state.liveAuction.copy(
                isActive = false,
                currentPlayer = null,
                awaitRtmDecision = false,
                rtmCardsLeft = (state.liveAuction.rtmCardsLeft - if (usedRtm) 1 else 0).coerceAtLeast(0),
                gavelStatus = "${tag}${player.name} joins ${club.shortCode} for ₹${formatCr(finalPrice)}Cr$welfareNote",
                soldBanner = "${tag}${player.name} -> ${club.shortCode} (₹${formatCr(finalPrice)}Cr)$welfareNote",
                lastWelfareContributionCr = welfareAdd,
                lastPlayerActualSalaryCr = actualSalary
            ),
            coachTimelineLog = (listOf("Signed ${player.name} for ₹${formatCr(finalPrice)}Cr") + state.coachTimelineLog).take(20)
        )
    }

    private fun finalizeSoldToRival(state: GameState, player: Player, rivalCode: String, finalPrice: Double): GameState {
        return state.copy(
            auctionPool = state.auctionPool.filterNot { it.id == player.id },
            liveAuction = state.liveAuction.copy(
                isActive = false,
                currentPlayer = null,
                awaitRtmDecision = false,
                gavelStatus = "SOLD to $rivalCode for ₹${formatCr(finalPrice)} Cr. Pick the next marquee lot!",
                soldBanner = "SOLD: ${player.name} -> $rivalCode (₹${formatCr(finalPrice)} Cr)"
            )
        )
    }

    // ==================== STUDIO KIT / PLAYER EDITOR & RANKINGS ====================

    fun resolveTeamKit(state: GameState, teamId: String): JerseyKit =
        state.customKits[teamId] ?: RealCricketDatabase.getTeamById(teamId).jersey

    fun saveCustomKit(state: GameState, teamId: String, kit: JerseyKit): GameState =
        state.copy(customKits = state.customKits + (teamId to kit))

    fun resetCustomKit(state: GameState, teamId: String): GameState =
        state.copy(customKits = state.customKits - teamId)

    fun saveEditedPlayer(state: GameState, edited: Player): GameState {
        val nextSquad = resolveSquad(state).map { if (it.id == edited.id) edited else it }
        return state.copy(
            customSquadOverrides = nextSquad,
            customPlayerEdits = state.customPlayerEdits + (edited.id to edited)
        )
    }

    fun buildInitialTeamRankings(): List<TeamRankingRow> =
        RealCricketDatabase.allTeams.map { team ->
            TeamRankingRow(
                teamId = team.id,
                teamName = team.name,
                shortCode = team.shortCode,
                ratingPoints = (team.teamRating * 1.45).roundToInt() + team.titlesWon * 6,
                winsCount = team.titlesWon
            )
        }.sortedByDescending { it.ratingPoints }

    fun effectiveTeamRankings(state: GameState): List<TeamRankingRow> =
        if (state.teamRankings.isEmpty()) buildInitialTeamRankings()
        else state.teamRankings.sortedByDescending { it.ratingPoints }

    fun updateTeamRankings(
        current: List<TeamRankingRow>,
        homeId: String,
        awayId: String,
        homeWon: Boolean
    ): List<TeamRankingRow> {
        val base = if (current.isEmpty()) buildInitialTeamRankings() else current
        return base.map { row ->
            when (row.teamId) {
                homeId -> row.copy(
                    ratingPoints = (row.ratingPoints + if (homeWon) 8 else -4).coerceIn(50, 260),
                    winsCount = row.winsCount + if (homeWon) 1 else 0
                )
                awayId -> row.copy(
                    ratingPoints = (row.ratingPoints + if (homeWon) -4 else 8).coerceIn(50, 260),
                    winsCount = row.winsCount + if (homeWon) 0 else 1
                )
                else -> row
            }
        }.sortedByDescending { it.ratingPoints }
    }

    fun topPlayerRankings(state: GameState): Triple<List<PlayerRankingRow>, List<PlayerRankingRow>, List<PlayerRankingRow>> {
        val seasonMap = state.seasonStats.associateBy { it.playerId }
        val pool = RealCricketDatabase.allTeams.flatMap { t ->
            t.squad.map { p -> (state.customPlayerEdits[p.id] ?: p) to t.shortCode }
        }.distinctBy { it.first.id }

        val batters = pool.map { (p, code) ->
            PlayerRankingRow(p.id, p.name, code, p.role.badge, p.batting * 9 + (seasonMap[p.id]?.runs ?: 0) * 2)
        }.sortedByDescending { it.ratingPoints }.take(8)

        val bowlers = pool.map { (p, code) ->
            PlayerRankingRow(p.id, p.name, code, p.role.badge, p.bowling * 9 + (seasonMap[p.id]?.wickets ?: 0) * 28)
        }.sortedByDescending { it.ratingPoints }.take(8)

        val allRounders = pool.filter { it.first.role == PlayerRole.ALL_ROUNDER }.map { (p, code) ->
            val st = seasonMap[p.id]
            PlayerRankingRow(p.id, p.name, code, p.role.badge, ((p.batting + p.bowling) * 4) + (st?.runs ?: 0) + (st?.wickets ?: 0) * 18)
        }.sortedByDescending { it.ratingPoints }.take(8)

        return Triple(batters, bowlers, allRounders)
    }

    private fun formatCr(v: Double): String = String.format(Locale.US, "%.1f", v)
}
