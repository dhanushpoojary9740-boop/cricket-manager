package com.cricketmanager.engine

import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.model.BallEvent
import com.cricketmanager.model.BatterMatchStats
import com.cricketmanager.model.BowlerMatchStats
import com.cricketmanager.model.BowlingLength
import com.cricketmanager.model.BowlingLine
import com.cricketmanager.model.ControlMode
import com.cricketmanager.model.DeliveryType
import com.cricketmanager.model.DrsPendingReview
import com.cricketmanager.model.FieldPreset
import com.cricketmanager.model.FormState
import com.cricketmanager.model.GameState
import com.cricketmanager.model.HawkEyeDelivery
import com.cricketmanager.model.InningsMode
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.LiveAuctionState
import com.cricketmanager.model.MatchFormat
import com.cricketmanager.model.MatchState
import com.cricketmanager.model.PitchType
import com.cricketmanager.model.Player
import com.cricketmanager.model.PlayerRole
import com.cricketmanager.model.PlayoffStage
import com.cricketmanager.model.SeasonFixture
import com.cricketmanager.model.SeasonPlayerStat
import com.cricketmanager.model.ShotAggression
import com.cricketmanager.model.ShotDirection
import com.cricketmanager.model.JerseyKit
import com.cricketmanager.model.PlayerRankingRow
import com.cricketmanager.model.StandingRow
import com.cricketmanager.model.TeamRankingRow
import com.cricketmanager.model.TacticalState
import com.cricketmanager.model.TeamClub
import com.cricketmanager.model.TimingGrade
import com.cricketmanager.model.FallOfWicket
import com.cricketmanager.model.FranchiseBusinessState
import com.cricketmanager.model.HallOfFameEntry
import com.cricketmanager.model.HeadToHeadRow
import com.cricketmanager.model.MentorProfile
import com.cricketmanager.model.OverSummary
import com.cricketmanager.model.RecordsBookState
import com.cricketmanager.model.SponsorDeal
import com.cricketmanager.model.TestInningsSummary
import com.cricketmanager.model.WagonShot
import com.cricketmanager.model.YouthProspect
import com.cricketmanager.model.WeatherCondition
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

object MatchEngine {

    fun createNewGame(
        leagueId: LeagueId = LeagueId.IPL,
        teamId: String = "rcb",
        playerName: String = "Dhanu Poojary",
        jerseyNumber: Int = 18
    ): GameState {
        val club = RealCricketDatabase.getTeamById(teamId)
        val careerPro = Player(
            id = "career_hero",
            name = playerName,
            country = "IND",
            role = PlayerRole.ALL_ROUNDER,
            jerseyNumber = jerseyNumber,
            age = 22,
            batting = 85,
            bowling = 87,
            fielding = 88,
            priceCrores = 14.0,
            isCaptain = false
        )

        val leagueTeams = RealCricketDatabase.teamsForLeague(leagueId)
        val standings = leagueTeams.map {
            StandingRow(teamId = it.id, teamName = it.name, shortCode = it.shortCode)
        }
        val fixtures = generateSeasonFixtures(leagueId, club.id)

        val baseState = GameState(
            activeLeague = leagueId,
            selectedTeamId = club.id,
            seasonNumber = 1,
            purseCrores = 36.0,
            careerPlayer = careerPro,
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
            playerAges = buildInitialAges()
        )
        val firstFixture = fixtures.firstOrNull()
        return baseState.copy(
            activeMatch = createFreshMatch(
                state = baseState,
                forcedOpponentId = firstFixture?.let { if (it.homeTeamId == club.id) it.awayTeamId else it.homeTeamId },
                fixtureId = firstFixture?.id ?: "",
                stage = firstFixture?.stage ?: PlayoffStage.LEAGUE,
                userBatsFirst = true
            )
        )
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
        val currentSquad = activeBattingOrder(current)
        val nextSquad = mutableListOf<Player>()

        currentSquad.forEach { pl ->
            val oldAge = nextAges[pl.id] ?: pl.age
            val newAge = oldAge + 1
            nextAges[pl.id] = newAge
            if (pl.id != current.careerPlayer.id && newAge >= 40 && currentSquad.size > 8) {
                retiredLog.add(0, "S${current.seasonNumber}: ${pl.name} retired (age $newAge)")
            } else {
                val batDelta = when {
                    newAge <= 24 -> Random.nextInt(1, 3)
                    newAge <= 31 -> Random.nextInt(0, 2)
                    newAge >= 35 -> -Random.nextInt(1, 3)
                    else -> 0
                }
                val bwlDelta = when {
                    newAge <= 24 -> Random.nextInt(1, 3)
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

        val updatedCareer = progressedEdits[current.careerPlayer.id] ?: current.careerPlayer.copy(
            age = (current.playerAges[current.careerPlayer.id] ?: current.careerPlayer.age) + 1
        )
        val nextBusiness = current.business.copy(
            injuredPlayerDays = emptyMap(),
            youthPool = RealCricketDatabase.generateYouthProspects(nextSeasonNum),
            financeLog = (listOf("S$nextSeasonNum: Central Pool Grant +₹12.0 Cr") + current.business.financeLog).take(12)
        )

        val next = current.copy(
            seasonNumber = nextSeasonNum,
            careerPlayer = updatedCareer,
            customSquadOverrides = if (nextSquad.size >= 8) nextSquad else current.customSquadOverrides,
            customPlayerEdits = progressedEdits,
            playerAges = nextAges,
            retiredPlayersLog = retiredLog.take(12),
            business = nextBusiness,
            standings = standings,
            fixtures = fixtures,
            seasonStats = emptyList(),
            purseCrores = ((current.purseCrores + 12.0) * 100).roundToInt() / 100.0,
            liveAuction = current.liveAuction.copy(rtmCardsLeft = 2, soldBanner = ""),
            lastChampionBanner = ""
        )
        val first = fixtures.firstOrNull()
        return next.copy(
            activeMatch = createFreshMatch(
                state = next,
                forcedOpponentId = first?.let { if (it.homeTeamId == next.selectedTeamId) it.awayTeamId else it.homeTeamId },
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
        val standings = RealCricketDatabase.teamsForLeague(leagueId).map {
            StandingRow(teamId = it.id, teamName = it.name, shortCode = it.shortCode)
        }
        val fixtures = generateSeasonFixtures(leagueId, club.id)
        val next = current.copy(
            activeLeague = leagueId,
            selectedTeamId = club.id,
            customSquadOverrides = club.squad,
            standings = standings,
            fixtures = fixtures,
            seasonStats = emptyList(),
            selectedOversPerMatch = matchFormat.overs,
            selectedFormat = matchFormat,
            liveAuction = LiveAuctionState(),
            business = if (current.business.activeMentorId.isEmpty()) defaultBusinessForTeam(club.id, current.seasonNumber) else current.business,
            lastChampionBanner = ""
        )
        val first = fixtures.firstOrNull()
        return next.copy(
            activeMatch = createFreshMatch(
                state = next,
                forcedOpponentId = first?.let { if (it.homeTeamId == club.id) it.awayTeamId else it.homeTeamId },
                fixtureId = first?.id ?: "",
                stage = first?.stage ?: PlayoffStage.LEAGUE,
                userBatsFirst = true
            )
        )
    }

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

    fun activeBattingOrder(state: GameState): List<Player> {
        val rawBase = if (state.customSquadOverrides.isNotEmpty()) {
            state.customSquadOverrides
        } else {
            RealCricketDatabase.getTeamById(state.selectedTeamId).squad
        }
        val base = rawBase.map { state.customPlayerEdits[it.id] ?: it }
        val withoutHero = base.filterNot { it.id == state.careerPlayer.id }
        val opener = withoutHero.firstOrNull()
        return buildList {
            if (opener != null) add(opener)
            add(state.careerPlayer)
            addAll(withoutHero.drop(1))
        }
    }

    fun activeUserBowlers(state: GameState): List<Player> {
        val squad = activeBattingOrder(state)
        val desBatId = state.activeMatch.designatedBatterId
        val desFldId = state.activeMatch.designatedFielderId
        val injured = state.business.injuredPlayerDays.keys
        val eligible = squad.filter { it.id != desBatId && it.id != desFldId && it.id !in injured }
        val pool = if (eligible.size >= 4) eligible else squad.filter { it.id != desBatId && it.id != desFldId }.ifEmpty { squad }
        val bowlers = pool.filter {
            it.role == PlayerRole.PACE_BOWLER || it.role == PlayerRole.SPIN_BOWLER || it.role == PlayerRole.ALL_ROUNDER
        }.sortedByDescending { it.bowling }
        return if (bowlers.size >= 4) bowlers else pool.sortedByDescending { it.bowling }.take(5)
    }

    fun getOpponentBowlers(opponent: TeamClub): List<Player> {
        val specialists = opponent.squad.filter {
            it.role == PlayerRole.PACE_BOWLER || it.role == PlayerRole.SPIN_BOWLER || it.role == PlayerRole.ALL_ROUNDER
        }.sortedByDescending { it.bowling }
        return if (specialists.isNotEmpty()) specialists else opponent.squad
    }

    fun getImpactSubCandidates(state: GameState): List<Player> {
        val activeNames = activeBattingOrder(state).map { it.name }.toSet()
        return RealCricketDatabase.superstarAuctionPool
            .filter { it.name !in activeNames }
            .take(5)
    }

    fun batterScoutTag(player: Player): String {
        val tags = listOf(
            "Weak vs Spin",
            "Strong vs Pace",
            "Weak vs Short Ball",
            "Death Finisher",
            "Powerplay Enforcer",
            "Anchor"
        )
        return tags[abs(player.id.hashCode()) % tags.size]
    }

    fun evaluateTiming(accuracyPos: Float): TimingGrade {
        val distanceFromCenter = abs(accuracyPos - 0.5f)
        return when {
            distanceFromCenter <= 0.085f -> TimingGrade.PERFECT
            distanceFromCenter <= 0.21f -> TimingGrade.GOOD
            distanceFromCenter <= 0.36f -> TimingGrade.EARLY_LATE
            else -> TimingGrade.EDGE
        }
    }

    fun computeProjectedScore(
        runs: Int,
        wickets: Int,
        ballsBowled: Int,
        maxOvers: Int,
        pitch: PitchType,
        weather: WeatherCondition
    ): Int {
        val parRate = when (pitch) {
            PitchType.BATTING_PARADISE -> 9.8
            PitchType.BALANCED -> 8.6
            PitchType.GREEN_SEAM -> 7.4
            PitchType.DUSTY_TURN -> 7.1
        } * (if (weather == WeatherCondition.OVERCAST) 0.92 else if (weather == WeatherCondition.HUMID_DEW) 1.05 else 1.0)
        if (ballsBowled == 0) return (parRate * maxOvers).roundToInt()
        val oversBowled = ballsBowled / 6.0
        val remOvers = (maxOvers - oversBowled).coerceAtLeast(0.0)
        val crr = runs / oversBowled
        val wicketDrag = (1.0 - (wickets * 0.045)).coerceIn(0.45, 1.05)
        val blendedRate = (crr * 0.62 + parRate * 0.38) * wicketDrag
        return (runs + remOvers * blendedRate).roundToInt().coerceAtLeast(runs)
    }

    fun createFreshMatch(
        state: GameState,
        forcedOpponentId: String? = null,
        fixtureId: String = "",
        stage: PlayoffStage = PlayoffStage.LEAGUE,
        userBatsFirst: Boolean = true
    ): MatchState {
        val leagueTeams = RealCricketDatabase.teamsForLeague(state.activeLeague)
        val home = RealCricketDatabase.getTeamById(state.selectedTeamId)
        val opponent = if (forcedOpponentId != null && forcedOpponentId != home.id) {
            RealCricketDatabase.getTeamById(forcedOpponentId)
        } else {
            leagueTeams.filter { it.id != home.id }.randomOrNull()
                ?: RealCricketDatabase.allTeams.first { it.id != home.id }
        }

        val format = state.selectedFormat
        val pitch = PitchType.entries.random()
        val weather = WeatherCondition.entries.random()
        val overs = format.overs
        val userLineup = activeBattingOrder(state)
        val userBowlers = activeUserBowlers(state)
        val oppLineup = opponent.squad
        val oppBowlers = getOpponentBowlers(opponent)

        val battingSquad = if (userBatsFirst) userLineup else oppLineup
        val bowlingSquad = if (userBatsFirst) oppBowlers else userBowlers

        val staminaInit = (userLineup + oppLineup).associate { it.id to Random.nextInt(88, 101) }
        val formInit = (userLineup + oppLineup).associate {
            val roll = Random.nextDouble()
            it.id to when {
                roll < 0.25 -> FormState.HOT
                roll < 0.80 -> FormState.STEADY
                else -> FormState.COLD
            }
        }

        val initialTactics = TacticalState(
            fieldPreset = if (format.isRedBall) FieldPreset.SLIP_CORDON else FieldPreset.POWERPLAY_RING,
            bowlingLine = BowlingLine.OFF_STUMP,
            bowlingLength = BowlingLength.GOOD,
            weather = weather,
            pitchWear = if (pitch == PitchType.DUSTY_TURN) 22 else 8,
            controlMode = state.activeMatch.tactics.controlMode,
            reviewsLeftUser = 2,
            reviewsLeftOpp = 2,
            impactSubUsedUser = false,
            pendingDrs = null,
            lastDrsVerdict = "",
            drsOverlayActive = false,
            testDay = 1,
            testSession = 1
        )

        return MatchState(
            leagueId = state.activeLeague,
            homeTeamId = home.id,
            awayTeamId = opponent.id,
            stadiumName = "${home.homeGround}, ${home.city}",
            pitch = pitch,
            matchFormat = format,
            maxOvers = overs,
            inningsNumber = 1,
            userBattingFirst = userBatsFirst,
            inningsMode = if (userBatsFirst) InningsMode.BATTING else InningsMode.BOWLING,
            target = 0,
            projectedScore = computeProjectedScore(0, 0, 0, overs, pitch, weather),
            strikerIndex = 0,
            nonStrikerIndex = 1.coerceAtMost(battingSquad.lastIndex),
            nextBatterIndex = 2.coerceAtMost(battingSquad.lastIndex),
            currentBowlerIndex = 0,
            selectedUserBowlerId = userBowlers.firstOrNull()?.id ?: "",
            batterScorecard = battingSquad.map { BatterMatchStats(it.id, it.name) },
            bowlerScorecard = bowlingSquad.map { BowlerMatchStats(it.id, it.name) },
            tactics = initialTactics,
            playerStamina = staminaInit,
            playerForm = formInit,
            originalOvers = overs,
            batFlipCall = if (state.activeLeague == LeagueId.BBL) (if (Random.nextBoolean()) "Hills" else "Flats") else "Heads",
            fixtureId = fixtureId,
            stage = stage
        )
    }

    // ==================== TACTICAL CAPTAINCY ACTIONS ====================

    fun setFieldPreset(state: GameState, preset: FieldPreset): GameState {
        return state.copy(activeMatch = state.activeMatch.copy(tactics = state.activeMatch.tactics.copy(fieldPreset = preset)))
    }

    fun setBowlingLine(state: GameState, line: BowlingLine): GameState {
        return state.copy(activeMatch = state.activeMatch.copy(tactics = state.activeMatch.tactics.copy(bowlingLine = line)))
    }

    fun setBowlingLength(state: GameState, length: BowlingLength): GameState {
        return state.copy(activeMatch = state.activeMatch.copy(tactics = state.activeMatch.tactics.copy(bowlingLength = length)))
    }

    fun setControlMode(state: GameState, mode: ControlMode): GameState {
        return state.copy(activeMatch = state.activeMatch.copy(tactics = state.activeMatch.tactics.copy(controlMode = mode)))
    }

    fun chooseTossDecision(state: GameState, batFirst: Boolean): GameState {
        val match = state.activeMatch
        if (match.ballsBowled > 0 || match.inningsNumber != 1) return state
        return state.copy(
            activeMatch = createFreshMatch(
                state = state,
                forcedOpponentId = match.awayTeamId,
                fixtureId = match.fixtureId,
                stage = match.stage,
                userBatsFirst = batFirst
            )
        )
    }

    fun selectUserBowler(state: GameState, bowlerId: String): GameState {
        val match = state.activeMatch
        if (match.inningsMode != InningsMode.BOWLING) return state
        return state.copy(activeMatch = match.copy(selectedUserBowlerId = bowlerId))
    }

    fun useImpactPlayer(state: GameState, subIn: Player): GameState {
        val match = state.activeMatch
        if (match.tactics.impactSubUsedUser || match.isFinished) return state
        val curSquad = activeBattingOrder(state)
        if (curSquad.any { it.id == subIn.id }) return state
        val replacedSquad = if (curSquad.size >= 11) {
            curSquad.dropLast(1) + subIn
        } else {
            curSquad + subIn
        }
        val updatedBatCard = if (match.inningsMode == InningsMode.BATTING) {
            match.batterScorecard + BatterMatchStats(subIn.id, "${subIn.name} (IMP)")
        } else match.batterScorecard

        val updatedBowlCard = if (match.inningsMode == InningsMode.BOWLING) {
            match.bowlerScorecard + BowlerMatchStats(subIn.id, "${subIn.name} (IMP)")
        } else match.bowlerScorecard

        return state.copy(
            customSquadOverrides = replacedSquad,
            activeMatch = match.copy(
                batterScorecard = updatedBatCard,
                bowlerScorecard = updatedBowlCard,
                playerStamina = match.playerStamina + (subIn.id to 100),
                playerForm = match.playerForm + (subIn.id to FormState.HOT),
                selectedUserBowlerId = if (match.inningsMode == InningsMode.BOWLING && subIn.bowling >= 70) subIn.id else match.selectedUserBowlerId,
                tactics = match.tactics.copy(
                    impactSubUsedUser = true,
                    lastDrsVerdict = "IMPACT SUB: ${subIn.name} entered the match!"
                )
            )
        )
    }

    fun declareTestInnings(state: GameState): GameState {
        val match = state.activeMatch
        if (!match.matchFormat.isRedBall || match.inningsMode != InningsMode.BATTING || match.inningsNumber !in listOf(1, 3)) return state
        if (match.ballsBowled < 12) return state
        val battingCode = RealCricketDatabase.getTeamById(match.homeTeamId).shortCode
        val hist = match.testInningsHistory + TestInningsSummary(match.inningsNumber, battingCode, match.runs, match.wickets, match.oversDisplay, declared = true)
        return state.copy(
            activeMatch = match.copy(
                inningsBreakPending = true,
                testInningsHistory = hist,
                testUserTotal = match.testUserTotal + match.runs,
                tactics = match.tactics.copy(
                    userDeclaredInnings = true,
                    lastDrsVerdict = "INNINGS DECLARED at ${match.runs}/${match.wickets}!"
                )
            )
        )
    }

    fun launchNextScheduledMatch(state: GameState): GameState {
        val nextFixture = state.fixtures.firstOrNull {
            !it.isCompleted && (it.homeTeamId == state.selectedTeamId || it.awayTeamId == state.selectedTeamId)
        }
        return if (nextFixture != null) {
            val oppId = if (nextFixture.homeTeamId == state.selectedTeamId) nextFixture.awayTeamId else nextFixture.homeTeamId
            state.copy(
                activeMatch = createFreshMatch(
                    state = state,
                    forcedOpponentId = oppId,
                    fixtureId = nextFixture.id,
                    stage = nextFixture.stage,
                    userBatsFirst = true
                )
            )
        } else {
            state.copy(activeMatch = createFreshMatch(state, userBatsFirst = true))
        }
    }

    // ==================== LIVE DRS REVIEW RESOLUTION ====================

    fun tickDrsCountdown(state: GameState): GameState {
        val drs = state.activeMatch.tactics.pendingDrs ?: return state
        if (!drs.isUserReviewing) return state
        val nextSec = drs.countdownSec - 1
        return if (nextSec <= 0) {
            resolveDrsReview(state, callReview = false)
        } else {
            state.copy(
                activeMatch = state.activeMatch.copy(
                    tactics = state.activeMatch.tactics.copy(pendingDrs = drs.copy(countdownSec = nextSec))
                )
            )
        }
    }

    fun resolveDrsReview(state: GameState, callReview: Boolean): GameState {
        val match = state.activeMatch
        val drs = match.tactics.pendingDrs ?: return state
        if (!callReview) {
            return state.copy(
                activeMatch = match.copy(
                    tactics = match.tactics.copy(
                        pendingDrs = null,
                        drsOverlayActive = false,
                        lastDrsVerdict = "On-field call upheld: ${if (drs.originalDecisionOut) "OUT" else "NOT OUT"}"
                    )
                )
            )
        }

        val overturned = drs.originalDecisionOut != drs.finalOut
        val nextReviews = if (!overturned && !drs.isUmpiresCall) {
            (match.tactics.reviewsLeftUser - 1).coerceAtLeast(0)
        } else {
            match.tactics.reviewsLeftUser
        }

        val verdict = when {
            overturned && !drs.finalOut -> "DRS OVERTURNED! ${drs.batterName} is NOT OUT! (Review retained)"
            overturned && drs.finalOut -> "DRS OVERTURNED! ${drs.batterName} given OUT!"
            drs.isUmpiresCall -> "UMPIRE'S CALL: ${if (drs.finalOut) "OUT" else "NOT OUT"} (Review retained)"
            else -> "DRS UPHELD: ${if (drs.finalOut) "OUT" else "NOT OUT"} (Review lost)"
        }

        // If OUT was overturned to NOT OUT -> roll back wicket from scorecard & score
        var nextRuns = match.runs
        var nextWickets = match.wickets
        var nextBatCard = match.batterScorecard
        var nextBowlCard = match.bowlerScorecard
        var nextStrikerIdx = match.strikerIndex
        var nextBatterIdx = match.nextBatterIndex

        if (drs.originalDecisionOut && !drs.finalOut) {
            nextWickets = (match.wickets - 1).coerceAtLeast(0)
            nextBatCard = match.batterScorecard.map {
                if (it.playerName == drs.batterName && it.isOut) it.copy(isOut = false) else it
            }
            nextBowlCard = match.bowlerScorecard.map {
                if (it.playerName == drs.bowlerName && it.wickets > 0) it.copy(wickets = it.wickets - 1) else it
            }
            val restoredIdx = nextBatCard.indexOfFirst { it.playerName == drs.batterName }
            if (restoredIdx >= 0) {
                nextStrikerIdx = restoredIdx
                nextBatterIdx = (match.nextBatterIndex - 1).coerceAtLeast(2)
            }
        } else if (!drs.originalDecisionOut && drs.finalOut) {
            nextWickets = match.wickets + 1
            nextBatCard = match.batterScorecard.map {
                if (it.playerName == drs.batterName) it.copy(isOut = true) else it
            }
            nextBowlCard = match.bowlerScorecard.map {
                if (it.playerName == drs.bowlerName) it.copy(wickets = it.wickets + 1) else it
            }
            val outIdx = nextBatCard.indexOfFirst { it.playerName == drs.batterName }
            if (outIdx == match.strikerIndex && match.nextBatterIndex <= nextBatCard.lastIndex) {
                nextStrikerIdx = match.nextBatterIndex
                nextBatterIdx = (match.nextBatterIndex + 1).coerceAtMost(nextBatCard.lastIndex)
            }
        }

        return state.copy(
            activeMatch = match.copy(
                runs = nextRuns,
                wickets = nextWickets,
                strikerIndex = nextStrikerIdx,
                nextBatterIndex = nextBatterIdx,
                batterScorecard = nextBatCard,
                bowlerScorecard = nextBowlCard,
                tactics = match.tactics.copy(
                    reviewsLeftUser = nextReviews,
                    pendingDrs = null,
                    drsOverlayActive = true,
                    lastDrsVerdict = verdict
                )
            )
        )
    }

    // ==================== BALL & HYBRID CAPTAIN SIM ====================

    fun playUserBattingBall(
        state: GameState,
        aggression: ShotAggression,
        direction: ShotDirection,
        timingAccuracy: Float
    ): GameState {
        val match = state.activeMatch
        if (match.isFinished || match.inningsBreakPending || match.inningsMode != InningsMode.BATTING) return state
        if (match.tactics.pendingDrs != null) return state

        val lineup = activeBattingOrder(state)
        val opponent = RealCricketDatabase.getTeamById(match.awayTeamId)
        val bowlers = getOpponentBowlers(opponent)
        val striker = lineup.getOrElse(match.strikerIndex) { state.careerPlayer }
        val bowler = bowlers[match.currentBowlerIndex % bowlers.size]
        val delivery = DeliveryType.entries.random()
        val timing = evaluateTiming(timingAccuracy)

        return resolveBall(
            state = state,
            battingLineup = lineup,
            bowlingLineup = bowlers,
            striker = striker,
            bowler = bowler,
            aggression = aggression,
            direction = direction,
            delivery = delivery,
            timingGrade = timing,
            isUserBatting = true
        )
    }

    fun playUserBowlingBall(
        state: GameState,
        delivery: DeliveryType,
        accuracyPos: Float
    ): GameState {
        val match = state.activeMatch
        if (match.isFinished || match.inningsBreakPending || match.inningsMode != InningsMode.BOWLING) return state
        if (match.tactics.pendingDrs != null) return state

        val opponent = RealCricketDatabase.getTeamById(match.awayTeamId)
        val oppLineup = opponent.squad
        val userBowlers = activeUserBowlers(state)
        val striker = oppLineup.getOrElse(match.strikerIndex) { oppLineup.first() }
        val bowler = userBowlers.firstOrNull { it.id == match.selectedUserBowlerId }
            ?: userBowlers[match.currentBowlerIndex % userBowlers.size]

        val timing = evaluateTiming(accuracyPos)
        val aiAggression = when {
            match.inningsNumber == 2 && match.requiredRunRate > 11.0 -> ShotAggression.ATTACKING
            match.wickets >= 5 -> ShotAggression.DEFENSIVE
            match.ballsBowled >= (match.maxOvers - 1) * 6 -> ShotAggression.ATTACKING
            else -> ShotAggression.BALANCED
        }
        val aiDirection = ShotDirection.entries.random()

        val invertedBatterTiming = when (timing) {
            TimingGrade.PERFECT -> TimingGrade.EDGE
            TimingGrade.GOOD -> TimingGrade.EARLY_LATE
            TimingGrade.EARLY_LATE -> TimingGrade.GOOD
            TimingGrade.EDGE -> TimingGrade.PERFECT
        }

        return resolveBall(
            state = state,
            battingLineup = oppLineup,
            bowlingLineup = userBowlers,
            striker = striker,
            bowler = bowler,
            aggression = aiAggression,
            direction = aiDirection,
            delivery = delivery,
            timingGrade = invertedBatterTiming,
            isUserBatting = false,
            displayTimingLabel = "Bowl: ${timing.label}"
        )
    }

    private fun resolveBall(
        state: GameState,
        battingLineup: List<Player>,
        bowlingLineup: List<Player>,
        striker: Player,
        bowler: Player,
        aggression: ShotAggression,
        direction: ShotDirection,
        delivery: DeliveryType,
        timingGrade: TimingGrade,
        isUserBatting: Boolean,
        displayTimingLabel: String = timingGrade.label
    ): GameState {
        val match = state.activeMatch
        val tactics = match.tactics
        val isPace = bowler.role != PlayerRole.SPIN_BOWLER
        val wearBonusSpin = (tactics.pitchWear / 100.0) * 10.0
        val pitchBowlerBonus = if (isPace) match.pitch.paceBonus else (match.pitch.spinBonus + wearBonusSpin.toInt())

        val batStamina = match.playerStamina[striker.id] ?: 92
        val bwlStamina = match.playerStamina[bowler.id] ?: 92
        val batForm = match.playerForm[striker.id] ?: FormState.STEADY
        val bwlForm = match.playerForm[bowler.id] ?: FormState.STEADY

        val fatiguePenaltyBwl = if (bwlStamina < 50) -7 else if (bwlStamina < 70) -3 else 0
        val fatiguePenaltyBat = if (batStamina < 45) -4 else 0

        // Batter Weakness Scout Matchup Effect
        val scout = batterScoutTag(striker)
        val matchupBonus = when {
            scout == "Weak vs Spin" && !isPace -> -6
            scout == "Weak vs Short Ball" && (delivery == DeliveryType.BOUNCER || tactics.bowlingLength == BowlingLength.SHORT) -> -7
            scout == "Strong vs Pace" && isPace -> +5
            scout == "Death Finisher" && match.ballsBowled >= (match.maxOvers - 2) * 6 -> +7
            else -> 0
        }

        val mentorBat = if (isUserBatting) state.business.mentorBatBoost + (state.business.battingCoachLevel - 1) * 2 else 0
        val mentorBwl = if (!isUserBatting) state.business.mentorBwlBoost + (state.business.bowlingCoachLevel - 1) * 2 else 0
        val pitchFacilityBonus = if (isUserBatting) (state.business.pitchLevel - 1) else 0
        val newBallBonus = if (match.secondNewBallTaken && isPace) 6 else 0
        val injuryBatPenalty = if ((state.business.injuredPlayerDays[striker.id] ?: 0) > 0) -6 else 0
        val batterSkill = (striker.batting + match.pitch.battingBonus + batForm.bonus + fatiguePenaltyBat + matchupBonus + mentorBat + pitchFacilityBonus + injuryBatPenalty).coerceIn(25, 99)
        val bowlerSkill = (bowler.bowling + pitchBowlerBonus + bwlForm.bonus + fatiguePenaltyBwl + mentorBwl + newBallBonus).coerceIn(25, 99)
        val skillGap = (batterSkill - bowlerSkill) / 100.0

        val fieldPreset = tactics.fieldPreset
        val tacticalLineEdge = if (!isUserBatting) tactics.bowlingLine.edgeBoost else 1.0
        val tacticalLengthWkt = if (!isUserBatting) tactics.bowlingLength.wicketBoost else 1.0
        val tacticalLengthBdy = if (!isUserBatting) tactics.bowlingLength.boundaryRisk else 1.0

        val dewSpinPenalty = if (tactics.weather == WeatherCondition.HUMID_DEW && !isPace && match.inningsNumber == 2) 1.18 else 1.0
        val overcastSwingBoost = if (tactics.weather == WeatherCondition.OVERCAST && isPace) 1.16 else 1.0

        val wicketChance = ((0.056 - skillGap * 0.042).coerceIn(0.015, 0.16)) *
            aggression.wicketRisk * timingGrade.wicketMultiplier * delivery.wicketBoost *
            fieldPreset.wicketBoost * tacticalLineEdge * tacticalLengthWkt * overcastSwingBoost
        val sixChance = ((0.068 + skillGap * 0.065).coerceIn(0.02, 0.24)) *
            aggression.boundaryBoost * timingGrade.boundaryMultiplier * delivery.boundaryRisk *
            tacticalLengthBdy * dewSpinPenalty
        val fourChance = (((0.135 + skillGap * 0.072).coerceIn(0.05, 0.30)) *
            aggression.boundaryBoost * timingGrade.boundaryMultiplier * delivery.boundaryRisk *
            tacticalLengthBdy * dewSpinPenalty) / fieldPreset.boundarySaveBoost
        val doubleChance = 0.14
        val singleChance = (0.34 * aggression.dotReduction * fieldPreset.singleLimit).coerceIn(0.18, 0.44)

        val roll = Random.nextDouble()
        val nextBallNum = match.ballsBowled + 1
        val overLabel = "${(nextBallNum - 1) / 6}.${(nextBallNum - 1) % 6 + 1}"

        val speedDrop = if (bwlStamina < 55) -5.5f else 0f
        val baseSpeed = if (isPace) 136.0f + Random.nextFloat() * 12.0f else 84.0f + Random.nextFloat() * 9.0f
        val speedKmh = (baseSpeed + delivery.speedDelta + speedDrop).coerceIn(70f, 155f)

        val pitchX = if (!isUserBatting) {
            (tactics.bowlingLine.xBias + (Random.nextFloat() * 0.28f - 0.14f)).coerceIn(-0.85f, 0.85f)
        } else {
            (Random.nextFloat() * 1.4f - 0.7f).coerceIn(-0.85f, 0.85f)
        }
        val baseLenY = if (!isUserBatting) tactics.bowlingLength.yRatio else delivery.pitchLengthRatio
        val pitchY = (baseLenY + (Random.nextFloat() * 0.12f - 0.06f)).coerceIn(0.28f, 0.93f)
        val swingBase = delivery.swingFactor + tactics.weather.swingDelta
        val swingOffset = (if (Random.nextBoolean()) 1f else -1f) * swingBase.coerceAtLeast(0.12f) * (0.18f + Random.nextFloat() * 0.22f)

        val angleDeg = (direction.angleMinDeg + Random.nextFloat() * (direction.angleMaxDeg - direction.angleMinDeg)) % 360f
        val angleRad = (angleDeg * PI / 180.0).toFloat()

        // Check visual fielder collision!
        val projectedX = cos(angleRad) * 0.65f
        val projectedY = sin(angleRad) * 0.65f
        val nearestFielderDist = fieldPreset.dots.minOfOrNull { hypot(it.x - projectedX, it.y - projectedY) } ?: 1f
        val stoppedByFielder = nearestFielderDist < 0.20f

        var runsAdded = 0
        var wicketFell = false
        val distanceRatio: Float
        val commentary: String

        when {
            roll < wicketChance -> {
                wicketFell = true
                distanceRatio = 0.20f
                val dismissals = listOf(
                    "TIMBER! ${bowler.name}'s ${delivery.label} crashes into off stump!",
                    "OUT! Hit straight to the fielder in ${fieldPreset.label} — sharp catch!",
                    "CAUGHT BEHIND! Feather edge off ${bowler.name} at ${String.format(Locale.US, "%.1f", speedKmh)} km/h!",
                    "LBW! ${striker.name} trapped dead in front by ${bowler.name}!"
                )
                commentary = dismissals.random()
            }
            roll < wicketChance + sixChance -> {
                runsAdded = 6
                distanceRatio = 1.0f
                commentary = "MASSIVE SIX! ${striker.name} launches ${bowler.name} over ${direction.label.lowercase()} — clears the ${fieldPreset.shortLabel}!"
            }
            roll < wicketChance + sixChance + fourChance -> {
                if (stoppedByFielder && Random.nextDouble() < 0.48) {
                    runsAdded = 1
                    distanceRatio = 0.46f
                    commentary = "SAVED! Diving stop by the ${fieldPreset.label} fielder cuts off a certain four — just 1!"
                } else {
                    runsAdded = 4
                    distanceRatio = 0.88f
                    commentary = "CRACKING FOUR! ${striker.name} pierces the ${fieldPreset.shortLabel} gap off ${bowler.name}!"
                }
            }
            roll < wicketChance + sixChance + fourChance + doubleChance -> {
                runsAdded = if (stoppedByFielder) 1 else 2
                distanceRatio = if (stoppedByFielder) 0.40f else 0.56f
                commentary = if (stoppedByFielder) "Sharp fielding keeps it to a single." else "Good running into the deep for two."
            }
            roll < wicketChance + sixChance + fourChance + doubleChance + singleChance -> {
                runsAdded = 1
                distanceRatio = 0.40f
                commentary = "Smart single rotated by ${striker.name} off ${bowler.name}."
            }
            else -> {
                distanceRatio = 0.20f
                commentary = "Dot ball! Tight ${delivery.label} from ${bowler.name} at ${String.format(Locale.US, "%.1f", speedKmh)} km/h."
            }
        }

        val impactNote = when {
            wicketFell -> "HITTING STUMPS (OUT)"
            abs(pitchX + swingOffset) < 0.25f -> "IN LINE WITH STUMPS"
            pitchX + swingOffset < 0f -> "MOVING OUTSIDE OFF"
            else -> "DRIFTING DOWN LEG"
        }

        // Trigger DRS Review prompt on close LBW/Edge wickets (user batting) or close appeals (user bowling)!
        var newPendingDrs: DrsPendingReview? = null
        if (wicketFell && isUserBatting && tactics.reviewsLeftUser > 0 && Random.nextDouble() < 0.42) {
            val overturnToNotOut = Random.nextDouble() < 0.34
            val umpCall = !overturnToNotOut && Random.nextDouble() < 0.28
            newPendingDrs = DrsPendingReview(
                id = match.animationSeq + 1L,
                batterName = striker.name,
                bowlerName = bowler.name,
                deliveryLabel = delivery.label,
                isUserReviewing = true,
                originalDecisionOut = true,
                pitchingLabel = if (overturnToNotOut) "OUTSIDE LEG" else "IN LINE",
                impactLabel = if (overturnToNotOut) "OUTSIDE OFF" else if (umpCall) "UMPIRE'S CALL" else "IN LINE",
                wicketsLabel = if (overturnToNotOut) "MISSING STUMPS" else if (umpCall) "CLIPPING (U.C.)" else "HITTING STUMPS",
                finalOut = !overturnToNotOut,
                isUmpiresCall = umpCall,
                countdownSec = 15,
                pitchXNorm = pitchX,
                pitchYNorm = pitchY,
                swingOffsetNorm = swingOffset,
                speedKmh = speedKmh
            )
        } else if (!wicketFell && !isUserBatting && tactics.reviewsLeftUser > 0 && runsAdded == 0 && abs(pitchX) < 0.28f && Random.nextDouble() < 0.14) {
            val overturnToOut = Random.nextDouble() < 0.38
            val umpCall = !overturnToOut && Random.nextDouble() < 0.25
            newPendingDrs = DrsPendingReview(
                id = match.animationSeq + 1L,
                batterName = striker.name,
                bowlerName = bowler.name,
                deliveryLabel = delivery.label,
                isUserReviewing = true,
                originalDecisionOut = false,
                pitchingLabel = "IN LINE",
                impactLabel = if (overturnToOut) "IN LINE" else "UMPIRE'S CALL",
                wicketsLabel = if (overturnToOut) "HITTING STUMPS" else if (umpCall) "CLIPPING (U.C.)" else "MISSING STUMPS",
                finalOut = overturnToOut,
                isUmpiresCall = umpCall,
                countdownSec = 15,
                pitchXNorm = pitchX,
                pitchYNorm = pitchY,
                swingOffsetNorm = swingOffset,
                speedKmh = speedKmh
            )
        }

        val event = BallEvent(
            id = match.animationSeq + 1L,
            overText = overLabel,
            batterName = striker.name,
            bowlerName = bowler.name,
            runsScored = runsAdded,
            isWicket = wicketFell,
            isPace = isPace,
            speedKmh = speedKmh,
            shotAngleDeg = angleDeg,
            shotDistance = distanceRatio,
            commentary = commentary,
            deliveryLabel = delivery.label,
            timingLabel = displayTimingLabel,
            pitchXNorm = pitchX,
            pitchYNorm = pitchY,
            swingOffsetNorm = swingOffset,
            isUserBatting = isUserBatting
        )

        val hawkDelivery = HawkEyeDelivery(
            pitchXNorm = pitchX,
            pitchYNorm = pitchY,
            swingOffsetNorm = swingOffset,
            isWicket = wicketFell,
            runs = runsAdded,
            deliveryLabel = delivery.label,
            speedKmh = speedKmh,
            impactNote = impactNote
        )

        val updatedBatCard = match.batterScorecard.map { row ->
            if (row.playerId == striker.id) {
                row.copy(
                    runs = row.runs + runsAdded,
                    balls = row.balls + 1,
                    fours = row.fours + if (runsAdded == 4) 1 else 0,
                    sixes = row.sixes + if (runsAdded == 6) 1 else 0,
                    isOut = wicketFell
                )
            } else row
        }

        val isOverEnd = nextBallNum % 6 == 0
        val overRunsTotal = match.currentOverRuns + runsAdded
        val maidenAwarded = isOverEnd && overRunsTotal == 0
        val bblPenaltyTriggered = state.activeLeague == LeagueId.BBL && !match.isSuperOver && match.maxOvers >= 5 && nextBallNum >= (match.maxOvers * 6 * 0.72).toInt() && !match.overRatePenaltyActive && Random.nextDouble() < 0.08
        val nextOverRatePenalty = match.overRatePenaltyActive || bblPenaltyTriggered
        val nextFieldPreset = if (nextOverRatePenalty) FieldPreset.POWERPLAY_RING else tactics.fieldPreset

        // Live rain interruption & DLS revised target (limited overs, not super over, max once per match)
        var nextMaxOvers = match.maxOvers
        var nextTarget = match.target
        var nextRain = match.rainInterrupted
        var nextRainSummary = match.rainSummary
        var nextDls = match.dlsApplied
        if (!match.matchFormat.isRedBall && !match.isSuperOver && !match.rainInterrupted && match.maxOvers >= 5 && match.inningsNumber == 2 && isOverEnd && Random.nextDouble() < 0.09) {
            val drop = if (match.maxOvers >= 20) 3 else 1
            val reducedOvers = (match.maxOvers - drop).coerceAtLeast((nextBallNum / 6) + 1)
            if (reducedOvers < match.maxOvers) {
                val resRatio = reducedOvers.toDouble() / match.originalOvers.coerceAtLeast(1)
                val wicketRes = (1.0 - (match.wickets * 0.03)).coerceIn(0.65, 1.0)
                val dlsTarget = ((match.firstInningsRuns * resRatio * wicketRes) + match.runs * 0.14 + 1).roundToInt().coerceAtLeast(match.runs + 2)
                nextMaxOvers = reducedOvers
                nextTarget = dlsTarget
                nextRain = true
                nextDls = true
                nextRainSummary = "RAIN DELAY! Reduced to ${reducedOvers} ov • DLS Target: $dlsTarget"
            }
        }

        // Update Partnership & Fall of Wickets
        val nextPartRuns = if (wicketFell) 0 else match.currentPartnershipRuns + runsAdded
        val nextPartBalls = if (wicketFell) 0 else match.currentPartnershipBalls + 1
        val updatedFow = if (wicketFell) {
            match.fallOfWickets + FallOfWicket(
                wicketNumber = match.wickets + 1,
                runs = match.runs + runsAdded,
                overText = overLabel,
                batterName = striker.name
            )
        } else match.fallOfWickets

        // Record OverSummary for Worm & Manhattan Graphs
        val prevOvers1 = match.overHistoryInn1
        val prevOvers2 = match.overHistoryInn2
        val currentOverNum = nextBallNum / 6
        val updatedWicketsInThisOver = (if (wicketFell) 1 else 0) + match.log.take((nextBallNum - 1) % 6).count { it.isWicket }
        val newOverObj = OverSummary(
            overNumber = currentOverNum,
            runsInOver = overRunsTotal,
            cumulativeRuns = match.runs + runsAdded,
            wicketsInOver = updatedWicketsInThisOver
        )
        val nextOvers1 = if (isOverEnd && match.inningsNumber == 1) prevOvers1 + newOverObj else prevOvers1
        val nextOvers2 = if (isOverEnd && match.inningsNumber == 2) prevOvers2 + newOverObj else prevOvers2

        val baseBowlCard = if (match.bowlerScorecard.any { it.playerId == bowler.id }) {
            match.bowlerScorecard
        } else {
            match.bowlerScorecard + BowlerMatchStats(bowler.id, bowler.name)
        }
        val updatedBowlCard = baseBowlCard.map { row ->
            if (row.playerId == bowler.id) {
                row.copy(
                    balls = row.balls + 1,
                    runsConceded = row.runsConceded + runsAdded,
                    wickets = row.wickets + if (wicketFell) 1 else 0,
                    maidens = row.maidens + if (maidenAwarded) 1 else 0
                )
            } else row
        }

        // Update Stamina & Pitch Wear
        val updatedStamina = match.playerStamina.toMutableMap()
        updatedStamina[striker.id] = ((updatedStamina[striker.id] ?: 92) - 1).coerceAtLeast(35)
        if (isOverEnd) {
            val drain = if (isPace) 12 else 7
            updatedStamina[bowler.id] = ((updatedStamina[bowler.id] ?: 92) - drain).coerceAtLeast(32)
            bowlingLineup.filter { it.id != bowler.id }.forEach { rested ->
                updatedStamina[rested.id] = ((updatedStamina[rested.id] ?: 90) + 4).coerceAtMost(100)
            }
        }
        val wearStep = if (isOverEnd) (if (match.matchFormat.isRedBall) 2 else 1) else 0
        val nextWear = (tactics.pitchWear + wearStep).coerceAtMost(100)
        val nextDay = if (match.matchFormat.isRedBall) (1 + (nextBallNum / 180)).coerceAtMost(5) else tactics.testDay
        val nextSession = if (match.matchFormat.isRedBall) (1 + ((nextBallNum / 60) % 3)) else tactics.testSession

        var nextStriker = match.strikerIndex
        var nextNonStriker = match.nonStrikerIndex
        var nextBatter = match.nextBatterIndex
        val updatedRuns = match.runs + runsAdded
        val updatedWickets = match.wickets + if (wicketFell) 1 else 0
        val maxWickets = (battingLineup.size - 1).coerceAtLeast(1)

        if (wicketFell) {
            if (nextBatter <= battingLineup.lastIndex) {
                nextStriker = nextBatter
                nextBatter += 1
            }
        } else if (runsAdded % 2 == 1) {
            val tmp = nextStriker
            nextStriker = nextNonStriker
            nextNonStriker = tmp
        }

        var nextBowlerIdx = match.currentBowlerIndex
        var nextSelectedUserBowler = match.selectedUserBowlerId
        if (isOverEnd) {
            val tmp = nextStriker
            nextStriker = nextNonStriker
            nextNonStriker = tmp
            nextBowlerIdx = (match.currentBowlerIndex + 1) % bowlingLineup.size
            if (!isUserBatting) {
                val nextBowler = bowlingLineup.firstOrNull { it.id != bowler.id } ?: bowlingLineup[nextBowlerIdx]
                nextSelectedUserBowler = nextBowler.id
            }
        }

        val homeTeam = RealCricketDatabase.getTeamById(match.homeTeamId)
        val awayTeam = RealCricketDatabase.getTeamById(match.awayTeamId)
        val battingTeamCode = if (isUserBatting) homeTeam.shortCode else awayTeam.shortCode
        val bowlingTeamCode = if (isUserBatting) awayTeam.shortCode else homeTeam.shortCode
        val updatedSeasonStats = updateSeasonStats(
            current = state.seasonStats,
            batter = striker,
            batterTeamCode = battingTeamCode,
            bowler = bowler,
            bowlerTeamCode = bowlingTeamCode,
            runs = runsAdded,
            isWicket = wicketFell
        )

        val heroBatRow = updatedBatCard.firstOrNull { it.playerId == state.careerPlayer.id }
        val updatedCareerPlayer = state.careerPlayer.copy(
            careerRuns = state.careerPlayer.careerRuns + if (isUserBatting && striker.id == state.careerPlayer.id) runsAdded else 0,
            careerBalls = state.careerPlayer.careerBalls + if (isUserBatting && striker.id == state.careerPlayer.id) 1 else 0,
            careerFours = state.careerPlayer.careerFours + if (isUserBatting && striker.id == state.careerPlayer.id && runsAdded == 4) 1 else 0,
            careerSixes = state.careerPlayer.careerSixes + if (isUserBatting && striker.id == state.careerPlayer.id && runsAdded == 6) 1 else 0,
            highScore = if (isUserBatting && heroBatRow != null) maxOf(state.careerPlayer.highScore, heroBatRow.runs) else state.careerPlayer.highScore,
            careerWickets = state.careerPlayer.careerWickets + if (!isUserBatting && bowler.id == state.careerPlayer.id && wicketFell) 1 else 0
        )

        // Update live Form Arrows on milestones
        val updatedForm = match.playerForm.toMutableMap()
        if ((heroBatRow?.runs ?: 0) >= 30) updatedForm[state.careerPlayer.id] = FormState.HOT
        if (wicketFell) updatedForm[bowler.id] = FormState.HOT

        val projected = computeProjectedScore(updatedRuns, updatedWickets, nextBallNum, match.maxOvers, match.pitch, tactics.weather)
        val updatedTactics = tactics.copy(
            fieldPreset = nextFieldPreset,
            pitchWear = nextWear,
            pendingDrs = newPendingDrs,
            drsOverlayActive = newPendingDrs != null,
            lastDrsVerdict = when {
                bblPenaltyTriggered -> "BBL OVER-RATE PENALTY! Max 2 outside circle!"
                nextDls && !match.dlsApplied -> nextRainSummary
                newPendingDrs != null -> "CLOSE CALL! Review available (${tactics.reviewsLeftUser} left)"
                else -> tactics.lastDrsVerdict
            },
            testDay = nextDay,
            testSession = nextSession
        )

        val maxWktsEffective = if (match.isSuperOver) 2 else maxWickets
        val allOut = updatedWickets >= maxWktsEffective
        val oversDone = nextBallNum >= nextMaxOvers * 6
        val finalChaseInn = (match.matchFormat.isRedBall && match.inningsNumber == 4) || (!match.matchFormat.isRedBall && match.inningsNumber == 2)
        val chasedTarget = finalChaseInn && nextTarget > 0 && updatedRuns >= nextTarget
        val inningsEnded = (allOut || oversDone || chasedTarget) && newPendingDrs == null

        val updatedWagon = (match.wagonShots + WagonShot(angleDeg, distanceRatio, runsAdded, wicketFell)).takeLast(36)
        val updatedHawk = (match.hawkEyeHistory + hawkDelivery).takeLast(18)

        val nextBaseMatch = match.copy(
            maxOvers = nextMaxOvers,
            target = nextTarget,
            runs = updatedRuns,
            wickets = updatedWickets,
            ballsBowled = nextBallNum,
            projectedScore = projected,
            currentOverRuns = if (isOverEnd) 0 else overRunsTotal,
            strikerIndex = nextStriker,
            nonStrikerIndex = nextNonStriker,
            nextBatterIndex = nextBatter,
            currentBowlerIndex = nextBowlerIdx,
            selectedUserBowlerId = nextSelectedUserBowler,
            batterScorecard = updatedBatCard,
            bowlerScorecard = updatedBowlCard,
            wagonShots = updatedWagon,
            hawkEyeHistory = updatedHawk,
            tactics = updatedTactics,
            playerStamina = updatedStamina,
            playerForm = updatedForm,
            overRatePenaltyActive = nextOverRatePenalty,
            rainInterrupted = nextRain,
            rainSummary = nextRainSummary,
            dlsApplied = nextDls,
            overHistoryInn1 = nextOvers1,
            overHistoryInn2 = nextOvers2,
            currentPartnershipRuns = nextPartRuns,
            currentPartnershipBalls = nextPartBalls,
            fallOfWickets = updatedFow,
            lastEvent = event,
            animationSeq = match.animationSeq + 1L,
            log = (listOf(event) + match.log).take(40)
        )

        // End of non-final innings (Limited Overs Inn 1, or Test Inn 1..3)
        val isIntermediateInnings = inningsEnded && (
            (!match.matchFormat.isRedBall && match.inningsNumber == 1) ||
            (match.matchFormat.isRedBall && match.inningsNumber in 1..3)
        )
        if (isIntermediateInnings) {
            val batTeamCode = if (isUserBatting) homeTeam.shortCode else awayTeam.shortCode
            val addUser = if (isUserBatting) updatedRuns else 0
            val addOpp = if (!isUserBatting) updatedRuns else 0
            val nextUserTot = match.testUserTotal + addUser
            val nextOppTot = match.testOppTotal + addOpp
            val nextTestHist = if (match.matchFormat.isRedBall) {
                match.testInningsHistory + TestInningsSummary(match.inningsNumber, batTeamCode, updatedRuns, updatedWickets, "${nextBallNum / 6}.${nextBallNum % 6}")
            } else match.testInningsHistory
            val canFollowOn = match.matchFormat.isRedBall && match.inningsNumber == 2 && (nextUserTot - nextOppTot >= 150) && !isUserBatting

            val nextRecords = updateRecordsOnInningsEnd(state.records, batTeamCode, updatedRuns, updatedBatCard, updatedBowlCard, "${state.activeLeague.seasonLabel} S${state.seasonNumber}")
            return state.copy(
                careerPlayer = updatedCareerPlayer,
                seasonStats = updatedSeasonStats,
                records = nextRecords,
                activeMatch = nextBaseMatch.copy(
                    inningsBreakPending = true,
                    testInningsHistory = nextTestHist,
                    testUserTotal = nextUserTot,
                    testOppTotal = nextOppTot,
                    followOnAvailable = canFollowOn
                )
            )
        }

        // End of final innings (Limited Overs Inn 2, Super Over Inn 2, or Test Inn 4)
        if (inningsEnded && finalChaseInn) {
            val batTeamCode = if (isUserBatting) homeTeam.shortCode else awayTeam.shortCode
            val isTie = !match.matchFormat.isRedBall && updatedRuns == nextTarget - 1
            val testDraw = match.matchFormat.isRedBall && oversDone && updatedRuns < nextTarget && !allOut
            val chasingTeamWon = updatedRuns >= nextTarget
            val userChasing = match.inningsMode == InningsMode.BATTING

            // Trigger PLAYABLE SUPER OVER on tie in limited overs!
            if (isTie) {
                val soMsg = if (match.isSuperOver) {
                    "SUPER OVER ROUND ${match.superOverRound} TIED! Sudden-Death Super Over!"
                } else {
                    "MATCH TIED! Get ready for the PLAYABLE SUPER OVER!"
                }
                return state.copy(
                    careerPlayer = updatedCareerPlayer,
                    seasonStats = updatedSeasonStats,
                    activeMatch = nextBaseMatch.copy(
                        superOverPending = true,
                        resultText = soMsg,
                        tactics = nextBaseMatch.tactics.copy(lastDrsVerdict = soMsg)
                    )
                )
            }

            val userWon = when {
                testDraw -> false
                userChasing -> chasingTeamWon
                else -> !chasingTeamWon
            }

            val resultText = when {
                testDraw -> "TEST MATCH DRAWN after 5 thrilling days!"
                match.isSuperOver && userWon -> "${homeTeam.shortCode} WON SUPER OVER (R${match.superOverRound})!"
                match.isSuperOver && !userWon -> "${awayTeam.shortCode} WON SUPER OVER (R${match.superOverRound})!"
                userChasing && userWon -> "${homeTeam.shortCode} WON BY ${maxWktsEffective - updatedWickets} WICKETS!" + (if (nextDls) " (DLS)" else "")
                userChasing && !userWon -> "${awayTeam.shortCode} WON BY ${nextTarget - 1 - updatedRuns} RUNS" + (if (nextDls) " (DLS)" else "")
                !userChasing && userWon -> "${homeTeam.shortCode} DEFENDED BY ${nextTarget - 1 - updatedRuns} RUNS!" + (if (nextDls) " (DLS)" else "")
                else -> "${awayTeam.shortCode} WON BY ${maxWktsEffective - updatedWickets} WICKETS" + (if (nextDls) " (DLS)" else "")
            }

            val allBatters = match.firstInningsBatting + updatedBatCard
            val allBowlers = match.firstInningsBowling + updatedBowlCard
            val (motmName, motmSummary) = pickManOfTheMatch(allBatters, allBowlers)
            val nextTestHist = if (match.matchFormat.isRedBall) {
                match.testInningsHistory + TestInningsSummary(match.inningsNumber, batTeamCode, updatedRuns, updatedWickets, "${nextBallNum / 6}.${nextBallNum % 6}")
            } else match.testInningsHistory
            val nextRecords = updateRecordsOnInningsEnd(state.records, batTeamCode, updatedRuns, updatedBatCard, updatedBowlCard, "${state.activeLeague.seasonLabel} S${state.seasonNumber}")

            val finishedMatch = nextBaseMatch.copy(
                currentOverRuns = 0,
                isFinished = true,
                wonMatch = userWon,
                matchDrawn = testDraw,
                resultText = resultText,
                testInningsHistory = nextTestHist,
                testUserTotal = match.testUserTotal + if (isUserBatting) updatedRuns else 0,
                testOppTotal = match.testOppTotal + if (!isUserBatting) updatedRuns else 0,
                manOfTheMatch = motmName,
                manOfTheMatchSummary = motmSummary
            )

            return finalizeMatchProgress(
                state = state.copy(
                    careerPlayer = updatedCareerPlayer,
                    seasonStats = updatedSeasonStats,
                    records = nextRecords,
                    activeMatch = finishedMatch
                ),
                userWon = userWon,
                userRuns = if (userChasing) updatedRuns else match.firstInningsRuns,
                oppRuns = if (userChasing) match.firstInningsRuns else updatedRuns,
                resultSummary = resultText
            )
        }

        return state.copy(
            careerPlayer = updatedCareerPlayer,
            seasonStats = updatedSeasonStats,
            activeMatch = nextBaseMatch
        )
    }

    fun startSecondInnings(state: GameState): GameState {
        val match = state.activeMatch
        if (!match.inningsBreakPending) return state

        val opponent = RealCricketDatabase.getTeamById(match.awayTeamId)
        val userLineup = activeBattingOrder(state)
        val userBowlers = activeUserBowlers(state)
        val oppLineup = opponent.squad
        val oppBowlers = getOpponentBowlers(opponent)

        val nextInnNum = match.inningsNumber + 1
        val enforcedFollow = match.followOnEnforced && nextInnNum == 3
        val nextMode = if (enforcedFollow) {
            match.inningsMode
        } else if (match.inningsMode == InningsMode.BATTING) InningsMode.BOWLING else InningsMode.BATTING
        val nextBatSquad = if (nextMode == InningsMode.BATTING) userLineup else oppLineup
        val nextBowlSquad = if (nextMode == InningsMode.BATTING) oppBowlers else userBowlers

        val calcTarget = when {
            !match.matchFormat.isRedBall -> match.runs + 1
            nextInnNum == 4 -> {
                val leadTeamTotal = if (nextMode == InningsMode.BATTING) match.testOppTotal else match.testUserTotal
                val chaseTeamTotal = if (nextMode == InningsMode.BATTING) match.testUserTotal else match.testOppTotal
                (leadTeamTotal - chaseTeamTotal + 1).coerceAtLeast(1)
            }
            else -> 0
        }

        val secondMatch = match.copy(
            inningsNumber = nextInnNum,
            inningsMode = nextMode,
            firstInningsRuns = match.runs,
            firstInningsWickets = match.wickets,
            firstInningsOvers = match.oversDisplay,
            firstInningsBatting = match.batterScorecard,
            firstInningsBowling = match.bowlerScorecard,
            target = calcTarget,
            currentPartnershipRuns = 0,
            currentPartnershipBalls = 0,
            fallOfWickets = emptyList(),
            followOnAvailable = false,
            runs = 0,
            wickets = 0,
            ballsBowled = 0,
            currentOverRuns = 0,
            strikerIndex = 0,
            nonStrikerIndex = 1.coerceAtMost(nextBatSquad.lastIndex),
            nextBatterIndex = 2.coerceAtMost(nextBatSquad.lastIndex),
            currentBowlerIndex = 0,
            selectedUserBowlerId = userBowlers.firstOrNull()?.id ?: "",
            batterScorecard = nextBatSquad.map { BatterMatchStats(it.id, it.name) },
            bowlerScorecard = nextBowlSquad.map { BowlerMatchStats(it.id, it.name) },
            wagonShots = emptyList(),
            hawkEyeHistory = emptyList(),
            tactics = match.tactics.copy(
                reviewsLeftUser = 2,
                reviewsLeftOpp = 2,
                pendingDrs = null,
                drsOverlayActive = false,
                lastDrsVerdict = "",
                testDay = if (match.matchFormat.isRedBall) (match.tactics.testDay + 1).coerceAtMost(5) else match.tactics.testDay
            ),
            inningsBreakPending = false,
            lastEvent = null
        )
        return state.copy(activeMatch = secondMatch)
    }

    fun simulateOver(
        state: GameState,
        aggression: ShotAggression,
        direction: ShotDirection,
        delivery: DeliveryType
    ): GameState {
        var cur = state
        val remaining = 6 - (cur.activeMatch.ballsBowled % 6)
        repeat(remaining) {
            val m = cur.activeMatch
            if (!m.isFinished && !m.inningsBreakPending && m.tactics.pendingDrs == null) {
                cur = if (m.inningsMode == InningsMode.BATTING) {
                    playUserBattingBall(cur, aggression, direction, 0.42f + Random.nextFloat() * 0.16f)
                } else {
                    playUserBowlingBall(cur, delivery, 0.42f + Random.nextFloat() * 0.16f)
                }
            }
        }
        return cur
    }

    fun simulateInnings(
        state: GameState,
        aggression: ShotAggression,
        direction: ShotDirection,
        delivery: DeliveryType
    ): GameState {
        var cur = state
        var guard = 0
        while (!cur.activeMatch.isFinished && !cur.activeMatch.inningsBreakPending && cur.activeMatch.tactics.pendingDrs == null && guard < 180) {
            cur = if (cur.activeMatch.inningsMode == InningsMode.BATTING) {
                playUserBattingBall(cur, aggression, direction, 0.40f + Random.nextFloat() * 0.20f)
            } else {
                playUserBowlingBall(cur, delivery, 0.40f + Random.nextFloat() * 0.20f)
            }
            guard++
        }
        return cur
    }

    private fun pickManOfTheMatch(
        batters: List<BatterMatchStats>,
        bowlers: List<BowlerMatchStats>
    ): Pair<String, String> {
        val topBat = batters.maxByOrNull { it.runs * 1.4 + it.sixes * 4 + it.fours * 2 }
        val topBowl = bowlers.maxByOrNull { it.wickets * 28.0 - it.runsConceded * 0.4 }
        val batScore = (topBat?.runs ?: 0) * 1.4 + (topBat?.sixes ?: 0) * 4
        val bowlScore = (topBowl?.wickets ?: 0) * 28.0

        return if (topBowl != null && bowlScore >= batScore && topBowl.wickets > 0) {
            topBowl.playerName to "${topBowl.wickets}/${topBowl.runsConceded} (${topBowl.oversText} ov)"
        } else if (topBat != null) {
            topBat.playerName to "${topBat.runs} (${topBat.balls}) • ${topBat.fours}x4, ${topBat.sixes}x6"
        } else {
            "Match Star" to "Match-winning performance"
        }
    }

    private fun updateSeasonStats(
        current: List<SeasonPlayerStat>,
        batter: Player,
        batterTeamCode: String,
        bowler: Player,
        bowlerTeamCode: String,
        runs: Int,
        isWicket: Boolean
    ): List<SeasonPlayerStat> {
        val map = current.associateBy { it.playerId }.toMutableMap()
        val prevBat = map[batter.id] ?: SeasonPlayerStat(batter.id, batter.name, batterTeamCode)
        map[batter.id] = prevBat.copy(runs = prevBat.runs + runs, balls = prevBat.balls + 1)
        val prevBowl = map[bowler.id] ?: SeasonPlayerStat(bowler.id, bowler.name, bowlerTeamCode)
        map[bowler.id] = prevBowl.copy(
            wickets = prevBowl.wickets + if (isWicket) 1 else 0,
            runsConceded = prevBowl.runsConceded + runs,
            ballsBowled = prevBowl.ballsBowled + 1
        )
        return map.values.toList()
    }

    private fun finalizeMatchProgress(
        state: GameState,
        userWon: Boolean,
        userRuns: Int,
        oppRuns: Int,
        resultSummary: String
    ): GameState {
        val match = state.activeMatch
        val winnerId = if (userWon) match.homeTeamId else match.awayTeamId

        var updatedStandings = state.standings
        if (match.stage == PlayoffStage.LEAGUE) {
            updatedStandings = applyMatchToStandings(updatedStandings, match.homeTeamId, match.awayTeamId, userWon, userRuns, oppRuns, match.maxOvers)
            val otherTeams = updatedStandings.map { it.teamId }
                .filter { it != match.homeTeamId && it != match.awayTeamId }
                .shuffled()
            var i = 0
            while (i + 1 < otherTeams.size) {
                val tA = otherTeams[i]
                val tB = otherTeams[i + 1]
                val rA = Random.nextInt(match.maxOvers * 7, match.maxOvers * 11)
                val rB = Random.nextInt(match.maxOvers * 7, match.maxOvers * 11)
                updatedStandings = applyMatchToStandings(updatedStandings, tA, tB, rA >= rB, rA, rB, match.maxOvers)
                i += 2
            }
        }

        var updatedFixtures = state.fixtures.map { fx ->
            if (fx.id == match.fixtureId) fx.copy(isCompleted = true, summary = resultSummary, winnerTeamId = winnerId) else fx
        }

        var trophies = state.trophiesWon
        var championBanner = state.lastChampionBanner
        val allLeagueDone = updatedFixtures.filter { it.stage == PlayoffStage.LEAGUE }.all { it.isCompleted }
        val hasPlayoffs = updatedFixtures.any { it.stage != PlayoffStage.LEAGUE }

        if (allLeagueDone && !hasPlayoffs && updatedStandings.size >= 4) {
            val top4 = updatedStandings.take(4)
            val q1Home = if (top4.any { it.teamId == state.selectedTeamId }) state.selectedTeamId else top4[0].teamId
            val q1Away = top4.first { it.teamId != q1Home }.teamId
            val elimHome = top4.first { it.teamId != q1Home && it.teamId != q1Away }.teamId
            val elimAway = top4.last { it.teamId != q1Home && it.teamId != q1Away }.teamId
            updatedFixtures = updatedFixtures + listOf(
                SeasonFixture("PO_Q1", 7, PlayoffStage.QUALIFIER_1, q1Home, q1Away),
                SeasonFixture("PO_ELIM", 7, PlayoffStage.ELIMINATOR, elimHome, elimAway, isCompleted = true, winnerTeamId = elimHome, summary = "${RealCricketDatabase.getTeamById(elimHome).shortCode} won Eliminator")
            )
        } else if (match.stage == PlayoffStage.QUALIFIER_1) {
            val elimWinner = updatedFixtures.firstOrNull { it.stage == PlayoffStage.ELIMINATOR }?.winnerTeamId
                ?: updatedStandings.getOrNull(2)?.teamId ?: match.awayTeamId
            if (userWon) {
                val loserQ1 = match.awayTeamId
                val finalistOpp = if (Random.nextBoolean()) loserQ1 else elimWinner
                updatedFixtures = updatedFixtures + listOf(
                    SeasonFixture("PO_Q2", 8, PlayoffStage.QUALIFIER_2, loserQ1, elimWinner, isCompleted = true, winnerTeamId = finalistOpp, summary = "${RealCricketDatabase.getTeamById(finalistOpp).shortCode} won Qualifier 2"),
                    SeasonFixture("PO_FINAL", 9, PlayoffStage.FINAL, state.selectedTeamId, finalistOpp)
                )
            } else {
                updatedFixtures = updatedFixtures + SeasonFixture("PO_Q2", 8, PlayoffStage.QUALIFIER_2, state.selectedTeamId, elimWinner)
            }
        } else if (match.stage == PlayoffStage.QUALIFIER_2) {
            val q1Winner = updatedFixtures.firstOrNull { it.stage == PlayoffStage.QUALIFIER_1 }?.winnerTeamId ?: updatedStandings.first().teamId
            if (userWon) {
                updatedFixtures = updatedFixtures + SeasonFixture("PO_FINAL", 9, PlayoffStage.FINAL, state.selectedTeamId, q1Winner)
            } else {
                championBanner = "Season ${state.seasonNumber} ended in Qualifier 2 — Start Next Season!"
            }
        } else if (match.stage == PlayoffStage.FINAL) {
            val userClub = RealCricketDatabase.getTeamById(state.selectedTeamId)
            val oppClub = RealCricketDatabase.getTeamById(match.awayTeamId)
            if (userWon) {
                trophies += 1
                championBanner = "CHAMPIONS! ${userClub.name} lifted the ${state.activeLeague.seasonLabel} Trophy!"
            } else {
                championBanner = "${oppClub.name} won the ${state.activeLeague.seasonLabel} Final. Come back stronger!"
            }
        }

        val ticketRev = (0.6 + state.business.stadiumLevel * 0.55)
        val sponsorBonus = if (userWon) state.business.sponsorWinBonusCr else 0.0
        val prizePurse = when {
            match.stage == PlayoffStage.FINAL && userWon -> 15.0
            userWon -> 2.8
            else -> 1.0
        }
        val totalPurseIn = ((ticketRev + sponsorBonus + prizePurse) * 100).roundToInt() / 100.0
        val fanDelta = when {
            match.stage == PlayoffStage.FINAL && userWon -> 125000
            userWon -> 22000
            else -> 3000
        }

        // Heal existing injuries by 1 match; check workload injury if bowler stamina < 45
        val nextInjuries = state.business.injuredPlayerDays
            .mapValues { it.value - 1 }
            .filterValues { it > 0 }
            .toMutableMap()
        match.playerStamina.entries.firstOrNull { it.value < 45 }?.let { (pid, _) ->
            if (pid != state.careerPlayer.id && pid !in nextInjuries && Random.nextDouble() < 0.35) {
                nextInjuries[pid] = Random.nextInt(1, 3)
            }
        }
        val finEntry = "M${state.matchesPlayed + 1}: Ticket ₹${formatCr(ticketRev)}Cr + Sponsor ₹${formatCr(sponsorBonus)}Cr + Prize ₹${formatCr(prizePurse)}Cr"
        val nextBusiness = state.business.copy(
            totalTicketRevenueCr = ((state.business.totalTicketRevenueCr + ticketRev) * 100).roundToInt() / 100.0,
            injuredPlayerDays = nextInjuries,
            financeLog = (listOf(finEntry) + state.business.financeLog).take(12)
        )

        // Update Head-to-Head + Hall of Fame on Final
        val oppClubObj = RealCricketDatabase.getTeamById(match.awayTeamId)
        val h2hList = state.records.headToHead.toMutableList()
        val existingH2H = h2hList.indexOfFirst { it.opponentId == match.awayTeamId }
        if (existingH2H >= 0) {
            val r = h2hList[existingH2H]
            h2hList[existingH2H] = r.copy(played = r.played + 1, won = r.won + if (userWon) 1 else 0, lost = r.lost + if (userWon) 0 else 1)
        } else {
            h2hList.add(HeadToHeadRow(match.awayTeamId, oppClubObj.shortCode, 1, if (userWon) 1 else 0, if (userWon) 0 else 1))
        }
        val nextHof = state.records.hallOfFame.toMutableList()
        if (match.stage == PlayoffStage.FINAL) {
            val champ = if (userWon) RealCricketDatabase.getTeamById(match.homeTeamId).name else oppClubObj.name
            val orange = state.seasonStats.maxByOrNull { it.runs }?.let { "${it.playerName} (${it.runs})" } ?: "—"
            val purple = state.seasonStats.maxByOrNull { it.wickets }?.let { "${it.playerName} (${it.wickets})" } ?: "—"
            nextHof.add(0, HallOfFameEntry(state.seasonNumber, state.activeLeague.seasonLabel, champ, orange, purple))
        }

        return state.copy(
            matchesPlayed = state.matchesPlayed + 1,
            wins = state.wins + if (userWon) 1 else 0,
            trophiesWon = trophies,
            purseCrores = ((state.purseCrores + totalPurseIn) * 100).roundToInt() / 100.0,
            fanBase = state.fanBase + fanDelta,
            business = nextBusiness,
            records = state.records.copy(headToHead = h2hList, hallOfFame = nextHof.take(15)),
            standings = updatedStandings,
            fixtures = updatedFixtures,
            teamRankings = updateTeamRankings(state.teamRankings, match.homeTeamId, match.awayTeamId, userWon),
            lastChampionBanner = championBanner
        )
    }

    private fun applyMatchToStandings(
        current: List<StandingRow>,
        teamA: String,
        teamB: String,
        teamAWon: Boolean,
        runsA: Int,
        runsB: Int,
        overs: Int
    ): List<StandingRow> {
        val marginNrr = ((runsA - runsB).toDouble() / overs.coerceAtLeast(1)) * 0.42
        return current.map { row ->
            when (row.teamId) {
                teamA -> row.copy(
                    played = row.played + 1,
                    won = row.won + if (teamAWon) 1 else 0,
                    lost = row.lost + if (teamAWon) 0 else 1,
                    points = row.points + if (teamAWon) 2 else 0,
                    netRunRate = ((row.netRunRate + marginNrr) * 100).roundToInt() / 100.0
                )
                teamB -> row.copy(
                    played = row.played + 1,
                    won = row.won + if (teamAWon) 0 else 1,
                    lost = row.lost + if (teamAWon) 1 else 0,
                    points = row.points + if (teamAWon) 0 else 2,
                    netRunRate = ((row.netRunRate - marginNrr) * 100).roundToInt() / 100.0
                )
                else -> row
            }
        }.sortedWith(compareByDescending<StandingRow> { it.points }.thenByDescending { it.netRunRate })
    }

    // ==================== LIVE AUCTION (COMPATIBLE WITH V3) ====================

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
        val player = auc.currentPlayer ?: return state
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
        } else if (auc.rtmCardsLeft > 0 && state.purseCrores >= auc.currentBidCrores) {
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

    private fun completeUserSigning(state: GameState, player: Player, finalPrice: Double, usedRtm: Boolean): GameState {
        val club = RealCricketDatabase.getTeamById(state.selectedTeamId)
        // Real IPL ₹18 Cr Overseas Salary Cap Rule: full bid deducted from purse; surplus > ₹18 Cr goes to Player Welfare Fund!
        val isCappedOverseas = state.activeLeague == LeagueId.IPL && player.isOverseas && finalPrice > 18.0
        val actualSalary = if (isCappedOverseas) 18.0 else finalPrice
        val welfareAdd = if (isCappedOverseas) ((finalPrice - 18.0) * 100).roundToInt() / 100.0 else 0.0

        val signedPlayer = player.copy(priceCrores = actualSalary)
        val nextSquad = listOf(signedPlayer) + state.customSquadOverrides.filterNot { it.name == player.name }
        val nextPool = state.auctionPool.filterNot { it.id == player.id }
        val tag = if (usedRtm) "RTM MATCHED! " else "SOLD! "
        val welfareNote = if (welfareAdd > 0.0) " (Salary ₹18.0Cr • ₹${formatCr(welfareAdd)}Cr -> Welfare Fund)" else ""
        val finNote = if (welfareAdd > 0.0) {
            "Auction: ${player.name} ₹${formatCr(finalPrice)}Cr (₹${formatCr(welfareAdd)}Cr -> Welfare Fund)"
        } else {
            "Auction: ${player.name} signed for ₹${formatCr(finalPrice)}Cr"
        }
        return state.copy(
            purseCrores = ((state.purseCrores - finalPrice) * 100).roundToInt() / 100.0,
            customSquadOverrides = nextSquad,
            auctionPool = nextPool,
            fanBase = state.fanBase + 32000,
            business = state.business.copy(
                welfareFundCr = ((state.business.welfareFundCr + welfareAdd) * 100).roundToInt() / 100.0,
                financeLog = (listOf(finNote) + state.business.financeLog).take(12)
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
            )
        )
    }

    private fun finalizeSoldToRival(state: GameState, player: Player, rivalCode: String, finalPrice: Double): GameState {
        val nextPool = state.auctionPool.filterNot { it.id == player.id }
        return state.copy(
            auctionPool = nextPool,
            liveAuction = state.liveAuction.copy(
                isActive = false,
                currentPlayer = null,
                awaitRtmDecision = false,
                gavelStatus = "SOLD to $rivalCode for ₹${formatCr(finalPrice)} Cr. Pick the next marquee lot!",
                soldBanner = "SOLD: ${player.name} -> $rivalCode (₹${formatCr(finalPrice)} Cr)"
            )
        )
    }

    // ==================== CAREER & SETTINGS ====================

    fun trainCareerSkill(state: GameState, statType: String): GameState {
        val cost = 2.0
        if (state.purseCrores < cost) return state
        val p = state.careerPlayer
        val nextPlayer = when (statType) {
            "BAT" -> p.copy(batting = (p.batting + 2).coerceAtMost(99))
            "BWL" -> p.copy(bowling = (p.bowling + 2).coerceAtMost(99))
            else -> p.copy(fielding = (p.fielding + 2).coerceAtMost(99))
        }
        return state.copy(
            careerPlayer = nextPlayer,
            purseCrores = ((state.purseCrores - cost) * 100).roundToInt() / 100.0
        )
    }

    fun updateCareerIdentity(state: GameState, newName: String, newNumber: Int): GameState {
        val cleanName = newName.trim().ifEmpty { state.careerPlayer.name }
        val cleanNum = newNumber.coerceIn(1, 99)
        return state.copy(careerPlayer = state.careerPlayer.copy(name = cleanName, jerseyNumber = cleanNum))
    }

    // ==================== STUDIO EDITOR, CUSTOM KITS & ICC RANKINGS ====================

    fun resolveTeamKit(state: GameState, teamId: String): JerseyKit {
        return state.customKits[teamId] ?: RealCricketDatabase.getTeamById(teamId).jersey
    }

    fun saveCustomKit(state: GameState, teamId: String, kit: JerseyKit): GameState {
        return state.copy(customKits = state.customKits + (teamId to kit))
    }

    fun resetCustomKit(state: GameState, teamId: String): GameState {
        return state.copy(customKits = state.customKits - teamId)
    }

    fun saveEditedPlayer(state: GameState, edited: Player): GameState {
        val nextEdits = state.customPlayerEdits + (edited.id to edited)
        val nextCareer = if (edited.id == state.careerPlayer.id) edited else state.careerPlayer
        val nextSquad = state.customSquadOverrides.map { if (it.id == edited.id) edited else it }
        return state.copy(
            careerPlayer = nextCareer,
            customSquadOverrides = nextSquad,
            customPlayerEdits = nextEdits
        )
    }

    fun buildInitialTeamRankings(): List<TeamRankingRow> {
        return RealCricketDatabase.allTeams.map { team ->
            TeamRankingRow(
                teamId = team.id,
                teamName = team.name,
                shortCode = team.shortCode,
                ratingPoints = (team.teamRating * 1.45).roundToInt() + team.titlesWon * 6,
                winsCount = team.titlesWon
            )
        }.sortedByDescending { it.ratingPoints }
    }

    fun effectiveTeamRankings(state: GameState): List<TeamRankingRow> {
        return if (state.teamRankings.isEmpty()) buildInitialTeamRankings()
        else state.teamRankings.sortedByDescending { it.ratingPoints }
    }

    private fun updateTeamRankings(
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
        val pool = (RealCricketDatabase.allTeams.flatMap { t ->
            t.squad.map { p -> (state.customPlayerEdits[p.id] ?: p) to t.shortCode }
        } + listOf(state.careerPlayer to RealCricketDatabase.getTeamById(state.selectedTeamId).shortCode))
            .distinctBy { it.first.id }

        val batters = pool.map { (p, code) ->
            val bonus = (seasonMap[p.id]?.runs ?: 0) * 2
            PlayerRankingRow(p.id, p.name, code, p.role.badge, p.batting * 9 + bonus)
        }.sortedByDescending { it.ratingPoints }.take(8)

        val bowlers = pool.map { (p, code) ->
            val bonus = (seasonMap[p.id]?.wickets ?: 0) * 28
            PlayerRankingRow(p.id, p.name, code, p.role.badge, p.bowling * 9 + bonus)
        }.sortedByDescending { it.ratingPoints }.take(8)

        val allRounders = pool.filter { it.first.role == PlayerRole.ALL_ROUNDER }.map { (p, code) ->
            val st = seasonMap[p.id]
            val bonus = (st?.runs ?: 0) + (st?.wickets ?: 0) * 18
            PlayerRankingRow(p.id, p.name, code, p.role.badge, ((p.batting + p.bowling) * 4) + bonus)
        }.sortedByDescending { it.ratingPoints }.take(8)

        return Triple(batters, bowlers, allRounders)
    }

    // ==================== V5: BBL 16, SUPER OVER, TEST, BUSINESS, RECORDS ====================

    fun assignDesignatedBatter(state: GameState, batterId: String, fielderId: String): GameState {
        return state.copy(
            activeMatch = state.activeMatch.copy(
                designatedBatterId = batterId,
                designatedFielderId = fielderId
            )
        )
    }

    fun takeSecondNewBall(state: GameState): GameState {
        val m = state.activeMatch
        if (!m.matchFormat.isRedBall || m.secondNewBallTaken || m.ballsBowled < 80 * 6) return state
        return state.copy(
            activeMatch = m.copy(
                secondNewBallTaken = true,
                tactics = m.tactics.copy(lastDrsVerdict = "SECOND NEW BALL TAKEN! Extra pace swing unlocked!")
            )
        )
    }

    fun enforceFollowOn(state: GameState, enforce: Boolean): GameState {
        val m = state.activeMatch
        if (!m.followOnAvailable) return state
        return state.copy(
            activeMatch = m.copy(
                followOnEnforced = enforce,
                followOnAvailable = false,
                tactics = m.tactics.copy(lastDrsVerdict = if (enforce) "FOLLOW-ON ENFORCED! Opponent bats again!" else "Follow-on declined — batting again.")
            )
        )
    }

    fun startSuperOver(state: GameState): GameState {
        val m = state.activeMatch
        if (!m.superOverPending) return state
        val opponent = RealCricketDatabase.getTeamById(m.awayTeamId)
        val userLineup = activeBattingOrder(state).take(3)
        val oppBowlers = getOpponentBowlers(opponent)
        return state.copy(
            activeMatch = m.copy(
                isSuperOver = true,
                superOverRound = m.superOverRound + 1,
                superOverPending = false,
                inningsBreakPending = false,
                isFinished = false,
                inningsNumber = 1,
                inningsMode = InningsMode.BATTING,
                maxOvers = 1,
                originalOvers = 1,
                runs = 0,
                wickets = 0,
                ballsBowled = 0,
                target = 0,
                strikerIndex = 0,
                nonStrikerIndex = 1.coerceAtMost(userLineup.lastIndex),
                nextBatterIndex = 2.coerceAtMost(userLineup.lastIndex),
                batterScorecard = userLineup.map { BatterMatchStats(it.id, it.name) },
                bowlerScorecard = oppBowlers.map { BowlerMatchStats(it.id, it.name) },
                currentPartnershipRuns = 0,
                currentPartnershipBalls = 0,
                fallOfWickets = emptyList(),
                wagonShots = emptyList(),
                lastEvent = null,
                tactics = m.tactics.copy(lastDrsVerdict = "SUPER OVER ROUND ${m.superOverRound + 1} — 6 BALLS, 2 WKTS!")
            )
        )
    }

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
            )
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
            customSquadOverrides = listOf(newPlayer) + state.customSquadOverrides,
            business = state.business.copy(
                youthPool = state.business.youthPool.filterNot { it.id == prospect.id },
                financeLog = (listOf("Youth Regen promoted: ${prospect.name} (-₹${formatCr(prospect.costCr)}Cr)") + state.business.financeLog).take(12)
            )
        )
    }

    private fun updateRecordsOnInningsEnd(
        current: RecordsBookState,
        teamCode: String,
        inningsRuns: Int,
        batters: List<BatterMatchStats>,
        bowlers: List<BowlerMatchStats>,
        seasonTag: String
    ): RecordsBookState {
        var r = current
        if (inningsRuns > r.highestTotalScore) {
            r = r.copy(highestTotalScore = inningsRuns, highestTotalTeam = teamCode, highestTotalSeason = seasonTag)
        }
        batters.filter { it.runs >= 50 }.minByOrNull { it.balls }?.let { fast ->
            if (fast.balls < r.fastestFiftyBalls) {
                r = r.copy(fastestFiftyBalls = fast.balls, fastestFiftyHolder = "${fast.playerName} ($teamCode)")
            }
        }
        bowlers.maxWithOrNull(compareBy<BowlerMatchStats> { it.wickets }.thenByDescending { -it.runsConceded })?.let { best ->
            if (best.wickets > r.bestBowlingWkts || (best.wickets == r.bestBowlingWkts && best.runsConceded < r.bestBowlingRuns)) {
                r = r.copy(bestBowlingWkts = best.wickets, bestBowlingRuns = best.runsConceded, bestBowlingHolder = best.playerName)
            }
        }
        return r
    }

    private fun formatCr(v: Double): String = String.format(Locale.US, "%.1f", v)
}
