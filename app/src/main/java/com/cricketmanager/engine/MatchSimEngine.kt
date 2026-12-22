package com.cricketmanager.engine

import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.model.BallEvent
import com.cricketmanager.model.BatterMatchStats
import com.cricketmanager.model.BatterOrder
import com.cricketmanager.model.BowlerMatchStats
import com.cricketmanager.model.BowlingLength
import com.cricketmanager.model.BowlingLine
import com.cricketmanager.model.BowlingPlan
import com.cricketmanager.model.DeliveryType
import com.cricketmanager.model.DrsPendingReview
import com.cricketmanager.model.ExtrasBreakdown
import com.cricketmanager.model.FallOfWicket
import com.cricketmanager.model.FieldPreset
import com.cricketmanager.model.FormState
import com.cricketmanager.model.GameState
import com.cricketmanager.model.HallOfFameEntry
import com.cricketmanager.model.HawkEyeDelivery
import com.cricketmanager.model.HeadToHeadRow
import com.cricketmanager.model.InningsArchive
import com.cricketmanager.model.InningsMode
import com.cricketmanager.model.KeyMomentAlert
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.MatchState
import com.cricketmanager.model.OverSummary
import com.cricketmanager.model.PitchType
import com.cricketmanager.model.Player
import com.cricketmanager.model.PlayerRole
import com.cricketmanager.model.PlayoffStage
import com.cricketmanager.model.PressOption
import com.cricketmanager.model.PressQuestion
import com.cricketmanager.model.RecordsBookState
import com.cricketmanager.model.SeasonFixture
import com.cricketmanager.model.SeasonPlayerStat
import com.cricketmanager.model.ShotDirection
import com.cricketmanager.model.StandingRow
import com.cricketmanager.model.TacticalState
import com.cricketmanager.model.TeamClub
import com.cricketmanager.model.TeamTalkTone
import com.cricketmanager.model.TeamTempo
import com.cricketmanager.model.TestInningsSummary
import com.cricketmanager.model.WagonShot
import com.cricketmanager.model.WeatherCondition
import com.cricketmanager.nativeengine.AiFixtureOutcome
import com.cricketmanager.nativeengine.MonteCarloForecast
import com.cricketmanager.nativeengine.NativePhysicsBridge
import com.cricketmanager.nativeengine.ShotTrajectory3D
import com.cricketmanager.nativeengine.SolvedDelivery3D
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Complete Team Manager / Head Coach Match Simulation Engine (v9.0.0-coach).
 * Zero arcade timing meter — players execute autonomously based on real attributes,
 * Head Coach tactical orders (TeamTempo, BatterOrder, BowlingPlan, FieldPreset, Line/Length),
 * Eye-In Settledness, Dressing Room Morale, Pressure Index, Stamina, Form, Pitch/Weather,
 * AI Opposing Coach counter-tactics, and C++20 NDK RK4 ball physics.
 */
object MatchSimEngine {

    @Volatile var latestDelivery3D: SolvedDelivery3D? = null
    @Volatile var latestShot3D: ShotTrajectory3D? = null

    fun forecastMatch(state: GameState, iterations: Int = 1500): MonteCarloForecast {
        val m = state.activeMatch
        val isUserBat = m.inningsMode == InningsMode.BATTING
        val home = RealCricketDatabase.getTeamById(m.homeTeamId)
        val away = RealCricketDatabase.getTeamById(m.awayTeamId)
        val xi = CoachEngine.resolvePlayingXI(state)
        val userRating = if (xi.isNotEmpty()) xi.map { it.overallRating }.average().toInt() else home.teamRating
        val batSkill = if (isUserBat) userRating else away.teamRating
        val bwlSkill = if (isUserBat) away.teamRating else userRating
        val maxWkts = if (m.isSuperOver) 2 else 10
        return NativePhysicsBridge.runMonteCarlo(
            runs = m.runs,
            wickets = m.wickets,
            maxWickets = maxWkts,
            ballsBowled = m.ballsBowled,
            maxBalls = m.maxOvers * 6,
            inningsNumber = m.inningsNumber,
            target = m.target,
            isUserBatting = isUserBat,
            pitchType = m.pitch.ordinal,
            weather = m.tactics.weather.ordinal,
            battingSkill = batSkill,
            bowlingSkill = bwlSkill,
            iterations = iterations,
            seed = (m.animationSeq + 1L) * 2654435761L + m.runs * 31L + m.wickets * 7L
        )
    }

    fun activeUserBowlers(state: GameState): List<Player> {
        val xi = CoachEngine.resolvePlayingXI(state)
        val desBatId = state.activeMatch.designatedBatterId
        val desFldId = state.activeMatch.designatedFielderId
        val injured = state.business.injuredPlayerDays.keys
        val eligible = xi.filter { it.id != desBatId && it.id != desFldId && it.id !in injured }
        val pool = if (eligible.size >= 4) eligible else xi.filter { it.id != desBatId && it.id != desFldId }.ifEmpty { xi }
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
        val xi = CoachEngine.resolvePlayingXI(state)
        val activeNames = xi.map { it.name }.toSet()
        val overseasInXi = xi.count { it.isOverseas }
        val mustBeIndian = state.activeLeague == LeagueId.IPL && overseasInXi >= 4
        val benchSubs = CoachEngine.resolveBench(state).filter { !mustBeIndian || !it.isOverseas }
        val marketSubs = RealCricketDatabase.superstarAuctionPool.filter {
            it.name !in activeNames && (!mustBeIndian || !it.isOverseas)
        }
        return (benchSubs + marketSubs).distinctBy { it.id }.take(5)
    }

    fun getConcussionSubCandidates(state: GameState): List<Player> {
        val xiNames = CoachEngine.resolvePlayingXI(state).map { it.name }.toSet()
        val benchSubs = CoachEngine.resolveBench(state)
        val marketSubs = RealCricketDatabase.superstarAuctionPool.filter { it.name !in xiNames }
        return (benchSubs + marketSubs).distinctBy { it.id }.take(4)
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
        val userXI = CoachEngine.resolvePlayingXI(state)
        val userBowlers = activeUserBowlers(state)
        val oppXI = opponent.squad.take(11)
        val oppBowlers = getOpponentBowlers(opponent)
        val cap = CoachEngine.resolveCaptain(state)
        val wk = CoachEngine.resolveKeeper(state)

        val battingSquad = if (userBatsFirst) userXI else oppXI
        val bowlingSquad = if (userBatsFirst) oppBowlers else userBowlers

        val staminaInit = (userXI + oppXI).associate { it.id to Random.nextInt(88, 101) }
        val formInit = (userXI + oppXI).associate {
            val roll = Random.nextDouble()
            it.id to when {
                roll < 0.25 -> FormState.HOT
                roll < 0.80 -> FormState.STEADY
                else -> FormState.COLD
            }
        }
        val moraleInit = (userXI + oppXI).associate { it.id to (state.squadMorale[it.id] ?: Random.nextInt(68, 84)) }

        latestDelivery3D = null
        latestShot3D = null

        val defaultTempo = if (format.isRedBall) TeamTempo.BUILD else when (state.coach.philosophy.shortLabel) {
            "BAZBALL" -> TeamTempo.ATTACK
            "ATTRITION" -> TeamTempo.DEFEND
            else -> TeamTempo.BUILD
        }
        val defaultPlan = when (state.coach.philosophy.shortLabel) {
            "SPIN" -> BowlingPlan.SPIN_CHOKE
            "BAZBALL" -> BowlingPlan.ATTACK_STUMPS
            else -> BowlingPlan.HOLD_LINE
        }

        val initialTactics = TacticalState(
            fieldPreset = if (format.isRedBall) FieldPreset.SLIP_CORDON else FieldPreset.POWERPLAY_RING,
            bowlingLine = defaultPlan.lineBias,
            bowlingLength = defaultPlan.lengthBias,
            weather = weather,
            pitchWear = if (pitch == PitchType.DUSTY_TURN) 22 else 8,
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
            playerMorale = moraleInit,
            captainId = cap.id,
            wicketKeeperId = wk.id,
            originalOvers = overs,
            batFlipCall = if (state.activeLeague == LeagueId.BBL) (if (Random.nextBoolean()) "Hills" else "Flats") else "Heads",
            selectedPlayingXiIds = userXI.map { it.id },
            nominatedConcussionSubId = getConcussionSubCandidates(state).firstOrNull()?.id ?: "",
            fixtureId = fixtureId,
            stage = stage,
            coachModeEnabled = true,
            teamTempo = defaultTempo,
            strikerOrder = BatterOrder.NORMAL,
            nonStrikerOrder = BatterOrder.ROTATE,
            bowlingPlan = defaultPlan,
            timeoutsLeftUser = if (format.isRedBall) 0 else 1,
            timeoutsLeftOpp = if (format.isRedBall) 0 else 1,
            oppCoachLastMove = "${opponent.shortCode} Coach sets ${if (format.isRedBall) "Slip Attack" else "Powerplay Ring"}."
        )
    }

    // ==================== HEAD COACH TACTICAL ORDERS ====================

    fun setTeamTempo(state: GameState, tempo: TeamTempo): GameState =
        state.copy(activeMatch = state.activeMatch.copy(teamTempo = tempo))

    fun setStrikerOrder(state: GameState, order: BatterOrder): GameState =
        state.copy(activeMatch = state.activeMatch.copy(strikerOrder = order))

    fun setNonStrikerOrder(state: GameState, order: BatterOrder): GameState =
        state.copy(activeMatch = state.activeMatch.copy(nonStrikerOrder = order))

    fun setBowlingPlan(state: GameState, plan: BowlingPlan): GameState {
        val m = state.activeMatch
        return state.copy(
            activeMatch = m.copy(
                bowlingPlan = plan,
                tactics = m.tactics.copy(
                    bowlingLine = plan.lineBias,
                    bowlingLength = plan.lengthBias
                )
            )
        )
    }

    fun setFieldPreset(state: GameState, preset: FieldPreset): GameState =
        state.copy(activeMatch = state.activeMatch.copy(tactics = state.activeMatch.tactics.copy(fieldPreset = preset)))

    fun setBowlingLine(state: GameState, line: BowlingLine): GameState =
        state.copy(activeMatch = state.activeMatch.copy(tactics = state.activeMatch.tactics.copy(bowlingLine = line)))

    fun setBowlingLength(state: GameState, length: BowlingLength): GameState =
        state.copy(activeMatch = state.activeMatch.copy(tactics = state.activeMatch.tactics.copy(bowlingLength = length)))

    fun promoteNextBatter(state: GameState, playerId: String): GameState {
        return state.copy(activeMatch = state.activeMatch.copy(promotedNextBatterId = playerId))
    }

    fun callStrategicTimeout(state: GameState): GameState {
        val m = state.activeMatch
        if (m.timeoutsLeftUser <= 0 || m.isFinished || m.inningsBreakPending) return state
        val boostedMorale = m.playerMorale.mapValues { (_, v) -> (v + 7).coerceAtMost(100) }
        val calmDrop = if (m.pressureIndex > 45) 28 else 16
        return state.copy(
            activeMatch = m.copy(
                timeoutsLeftUser = m.timeoutsLeftUser - 1,
                pressureIndex = (m.pressureIndex - calmDrop).coerceIn(10, 100),
                playerMorale = boostedMorale,
                keyMomentBanner = "STRATEGIC TIMEOUT: Coach calmed dressing room (-$calmDrop% pressure, +7 morale)",
                lastKeyMoment = KeyMomentAlert.NONE
            )
        )
    }

    fun giveTeamTalk(state: GameState, tone: TeamTalkTone, isInningsBreak: Boolean): GameState {
        val m = state.activeMatch
        val moraleShift: Int
        val pressureShift: Int
        val msg: String

        val isTrailing = m.inningsNumber == 2 && m.requiredRunRate > 9.5
        val sufferedCollapse = m.wickets >= 4 && m.ballsBowled < (m.maxOvers * 3)

        when (tone) {
            TeamTalkTone.CALM_FOCUS -> {
                moraleShift = 5
                pressureShift = -22
                msg = "Players relaxed and focused — Pressure drops sharply!"
            }
            TeamTalkTone.FIERY_PASSION -> {
                if (isTrailing || sufferedCollapse) {
                    moraleShift = 10
                    pressureShift = -8
                    msg = "FIRED UP! Squad responded with roaring intensity (+10 morale)!"
                } else {
                    moraleShift = -3
                    pressureShift = 10
                    msg = "Slightly too tense — a few players looked jittery."
                }
            }
            TeamTalkTone.ENCOURAGE -> {
                moraleShift = 8
                pressureShift = -12
                msg = "Positive dressing-room vibe — confidence lifted across the XI!"
            }
            TeamTalkTone.TACTICAL_DETAIL -> {
                moraleShift = 4
                pressureShift = -10
                msg = "Clear matchup plans locked in (+Tactical focus)."
            }
            TeamTalkTone.CRITICIZE -> {
                if (sufferedCollapse || m.runs < m.ballsBowled * 0.9) {
                    moraleShift = 6
                    pressureShift = -6
                    msg = "Honest feedback sparked accountability!"
                } else {
                    moraleShift = -7
                    pressureShift = 12
                    msg = "Harsh criticism backfired slightly — team felt hard done by."
                }
            }
        }

        val nextMatchMorale = m.playerMorale.mapValues { (_, v) -> (v + moraleShift).coerceIn(25, 100) }
        val nextSquadMorale = state.squadMorale.mapValues { (_, v) -> (v + moraleShift / 2).coerceIn(25, 100) }
        val nextCoach = state.coach.copy(
            manManagement = (state.coach.manManagement + if (moraleShift >= 6) 1 else 0).coerceAtMost(99)
        )

        return state.copy(
            coach = nextCoach,
            squadMorale = nextSquadMorale,
            activeMatch = m.copy(
                teamTalkGivenPreMatch = if (!isInningsBreak) true else m.teamTalkGivenPreMatch,
                teamTalkGivenBreak = if (isInningsBreak) true else m.teamTalkGivenBreak,
                playerMorale = nextMatchMorale,
                pressureIndex = (m.pressureIndex + pressureShift).coerceIn(10, 100),
                teamTalkResult = msg
            )
        )
    }

    fun clearKeyMomentBanner(state: GameState): GameState =
        state.copy(activeMatch = state.activeMatch.copy(lastKeyMoment = KeyMomentAlert.NONE))

    fun canBowlerBowlNow(match: MatchState, bowlerId: String): Boolean {
        if (bowlerId == match.lastOverBowlerId && match.ballsBowled % 6 == 0 && match.ballsBowled > 0) return false
        val stats = match.bowlerScorecard.firstOrNull { it.playerId == bowlerId }
        val oversBowled = (stats?.balls ?: 0) / 6
        return oversBowled < match.maxOversPerBowler
    }

    fun selectUserBowler(state: GameState, bowlerId: String): GameState {
        val match = state.activeMatch
        if (match.inningsMode != InningsMode.BOWLING) return state
        if (!canBowlerBowlNow(match, bowlerId)) return state
        return state.copy(activeMatch = match.copy(selectedUserBowlerId = bowlerId))
    }

    fun flipTossCoin(state: GameState, call: String): GameState {
        val m = state.activeMatch
        if (m.tossCompleted || m.ballsBowled > 0) return state
        val isBbl = state.activeLeague == LeagueId.BBL
        val actual = if (isBbl) (if (Random.nextBoolean()) "Hills" else "Flats") else (if (Random.nextBoolean()) "Heads" else "Tails")
        val userWon = actual.equals(call, ignoreCase = true)
        val userClub = RealCricketDatabase.getTeamById(m.homeTeamId)
        val oppClub = RealCricketDatabase.getTeamById(m.awayTeamId)
        return if (userWon) {
            state.copy(
                activeMatch = m.copy(
                    tossCompleted = true,
                    tossResultText = "${userClub.shortCode} won the ${if (isBbl) "Bat Flip" else "toss"} ($actual) — Choose Bat or Bowl!"
                )
            )
        } else {
            val oppBats = Random.nextBoolean()
            val refreshed = createFreshMatch(state, m.awayTeamId, m.fixtureId, m.stage, userBatsFirst = !oppBats)
            state.copy(
                activeMatch = refreshed.copy(
                    tossCompleted = true,
                    tossResultText = "${oppClub.shortCode} won the ${if (isBbl) "Bat Flip" else "toss"} ($actual) & elected to ${if (oppBats) "BAT" else "BOWL"} first!"
                )
            )
        }
    }

    fun chooseTossDecision(state: GameState, batFirst: Boolean): GameState {
        val match = state.activeMatch
        if (match.ballsBowled > 0 || match.inningsNumber != 1) return state
        val userClub = RealCricketDatabase.getTeamById(match.homeTeamId)
        val refreshed = createFreshMatch(state, match.awayTeamId, match.fixtureId, match.stage, batFirst)
        return state.copy(
            activeMatch = refreshed.copy(
                tossCompleted = true,
                tossResultText = "${userClub.shortCode} elected to ${if (batFirst) "BAT" else "BOWL"} first."
            )
        )
    }

    fun activatePowerSurge(state: GameState): GameState {
        val m = state.activeMatch
        if (state.activeLeague != LeagueId.BBL || m.powerSurgeUsed || m.powerSurgeActive || m.ballsBowled < 10 * 6 || m.matchFormat.isRedBall) return state
        return state.copy(
            activeMatch = m.copy(
                powerSurgeActive = true,
                powerSurgeUsed = true,
                powerSurgeOversLeft = 2,
                tactics = m.tactics.copy(
                    fieldPreset = FieldPreset.POWERPLAY_RING,
                    lastDrsVerdict = "BBL POWER SURGE! 2 Overs • Max 2 fielders outside!"
                )
            )
        )
    }

    fun selectOdiBall(state: GameState, ballLabel: String): GameState {
        val m = state.activeMatch
        if (m.maxOvers < 50 || m.odiOneBallSelected || m.ballsBowled < 34 * 6) return state
        return state.copy(
            activeMatch = m.copy(
                odiOneBallSelected = true,
                odiSelectedBallType = ballLabel,
                tactics = m.tactics.copy(lastDrsVerdict = "ICC ODI RULE: $ballLabel selected for Overs 35–50!")
            )
        )
    }

    fun useImpactPlayer(state: GameState, subIn: Player): GameState {
        val match = state.activeMatch
        if (match.tactics.impactSubUsedUser || match.isFinished) return state
        val xi = CoachEngine.resolvePlayingXI(state)
        if (xi.any { it.id == subIn.id }) return state
        val nextSquad = if (CoachEngine.resolveSquad(state).any { it.id == subIn.id }) {
            CoachEngine.resolveSquad(state)
        } else CoachEngine.resolveSquad(state) + subIn

        val updatedBatCard = if (match.inningsMode == InningsMode.BATTING) {
            match.batterScorecard + BatterMatchStats(subIn.id, "${subIn.name} (IMP)")
        } else match.batterScorecard
        val updatedBowlCard = if (match.inningsMode == InningsMode.BOWLING) {
            match.bowlerScorecard + BowlerMatchStats(subIn.id, "${subIn.name} (IMP)")
        } else match.bowlerScorecard

        return state.copy(
            customSquadOverrides = nextSquad,
            activeMatch = match.copy(
                batterScorecard = updatedBatCard,
                bowlerScorecard = updatedBowlCard,
                playerStamina = match.playerStamina + (subIn.id to 100),
                playerForm = match.playerForm + (subIn.id to FormState.HOT),
                playerMorale = match.playerMorale + (subIn.id to 88),
                promotedNextBatterId = if (match.inningsMode == InningsMode.BATTING) subIn.id else match.promotedNextBatterId,
                selectedUserBowlerId = if (match.inningsMode == InningsMode.BOWLING && subIn.bowling >= 68) subIn.id else match.selectedUserBowlerId,
                tactics = match.tactics.copy(
                    impactSubUsedUser = true,
                    lastDrsVerdict = "IMPACT SUB: ${subIn.name} enters the game!"
                )
            )
        )
    }

    fun useConcussionSub(state: GameState, subIn: Player): GameState {
        val m = state.activeMatch
        if (m.concussionSubUsed || m.isFinished) return state
        val squad = CoachEngine.resolveSquad(state)
        val nextSquad = if (squad.any { it.id == subIn.id }) squad else squad + subIn
        val nextBat = if (m.inningsMode == InningsMode.BATTING) m.batterScorecard + BatterMatchStats(subIn.id, "${subIn.name} (CONC)") else m.batterScorecard
        val nextBwl = if (m.inningsMode == InningsMode.BOWLING) m.bowlerScorecard + BowlerMatchStats(subIn.id, "${subIn.name} (CONC)") else m.bowlerScorecard
        return state.copy(
            customSquadOverrides = nextSquad,
            activeMatch = m.copy(
                concussionSubUsed = true,
                batterScorecard = nextBat,
                bowlerScorecard = nextBwl,
                tactics = m.tactics.copy(lastDrsVerdict = "CONCUSSION SUB: ${subIn.name} approved.")
            )
        )
    }

    fun assignDesignatedBatter(state: GameState, batterId: String, fielderId: String): GameState =
        state.copy(activeMatch = state.activeMatch.copy(designatedBatterId = batterId, designatedFielderId = fielderId))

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
                tactics = m.tactics.copy(lastDrsVerdict = if (enforce) "FOLLOW-ON ENFORCED!" else "Follow-on declined — batting again.")
            )
        )
    }

    fun declareTestInnings(state: GameState): GameState {
        val match = state.activeMatch
        if (!match.matchFormat.isRedBall || match.inningsMode != InningsMode.BATTING || match.inningsNumber !in listOf(1, 3)) return state
        if (match.ballsBowled < 12) return state
        val battingCode = RealCricketDatabase.getTeamById(match.homeTeamId).shortCode
        val bowlingCode = RealCricketDatabase.getTeamById(match.awayTeamId).shortCode
        val hist = match.testInningsHistory + TestInningsSummary(match.inningsNumber, battingCode, match.runs, match.wickets, match.oversDisplay, declared = true)
        val arch = InningsArchive(match.inningsNumber, battingCode, bowlingCode, match.runs, match.wickets, match.oversDisplay, true, match.extras, match.batterScorecard, match.bowlerScorecard, match.fallOfWickets)
        return state.copy(
            activeMatch = match.copy(
                inningsBreakPending = true,
                testInningsHistory = hist,
                inningsArchives = match.inningsArchives + arch,
                testUserTotal = match.testUserTotal + match.runs,
                tactics = match.tactics.copy(userDeclaredInnings = true, lastDrsVerdict = "INNINGS DECLARED at ${match.runs}/${match.wickets}!")
            )
        )
    }

    fun launchNextScheduledMatch(state: GameState): GameState {
        val nextFixture = state.fixtures.firstOrNull {
            !it.isCompleted && (it.homeTeamId == state.selectedTeamId || it.awayTeamId == state.selectedTeamId)
        }
        return if (nextFixture != null) {
            val oppId = if (nextFixture.homeTeamId == state.selectedTeamId) nextFixture.awayTeamId else nextFixture.homeTeamId
            state.copy(activeMatch = createFreshMatch(state, oppId, nextFixture.id, nextFixture.stage, userBatsFirst = true))
        } else {
            state.copy(activeMatch = createFreshMatch(state, userBatsFirst = true))
        }
    }

    // ==================== DRS REVIEW RESOLUTION ====================

    fun tickDrsCountdown(state: GameState): GameState {
        val drs = state.activeMatch.tactics.pendingDrs ?: return state
        if (!drs.isUserReviewing) return state
        val nextSec = drs.countdownSec - 1
        return if (nextSec <= 0) {
            resolveDrsReview(state, callReview = false)
        } else {
            state.copy(activeMatch = state.activeMatch.copy(tactics = state.activeMatch.tactics.copy(pendingDrs = drs.copy(countdownSec = nextSec))))
        }
    }

    fun resolveDrsReview(state: GameState, callReview: Boolean): GameState {
        val match = state.activeMatch
        val drs = match.tactics.pendingDrs ?: return state
        if (!callReview) {
            return state.copy(
                activeMatch = match.copy(
                    tactics = match.tactics.copy(pendingDrs = null, drsOverlayActive = false, lastDrsVerdict = "On-field call upheld: ${if (drs.originalDecisionOut) "OUT" else "NOT OUT"}")
                )
            )
        }

        val overturned = drs.originalDecisionOut != drs.finalOut
        val nextReviews = if (!overturned && !drs.isUmpiresCall) (match.tactics.reviewsLeftUser - 1).coerceAtLeast(0) else match.tactics.reviewsLeftUser
        val verdict = when {
            overturned && !drs.finalOut -> "DRS OVERTURNED! ${drs.batterName} NOT OUT (Review kept)"
            overturned && drs.finalOut -> "DRS OVERTURNED! ${drs.batterName} given OUT!"
            drs.isUmpiresCall -> "UMPIRE'S CALL: ${if (drs.finalOut) "OUT" else "NOT OUT"} (Review kept)"
            else -> "DRS UPHELD: ${if (drs.finalOut) "OUT" else "NOT OUT"} (Review lost)"
        }

        var nextWickets = match.wickets
        var nextBatCard = match.batterScorecard
        var nextBowlCard = match.bowlerScorecard
        var nextStrikerIdx = match.strikerIndex
        var nextBatterIdx = match.nextBatterIndex

        if (drs.originalDecisionOut && !drs.finalOut) {
            nextWickets = (match.wickets - 1).coerceAtLeast(0)
            nextBatCard = match.batterScorecard.map { if (it.playerName == drs.batterName && it.isOut) it.copy(isOut = false, howOut = "") else it }
            nextBowlCard = match.bowlerScorecard.map { if (it.playerName == drs.bowlerName && it.wickets > 0) it.copy(wickets = it.wickets - 1) else it }
            val restoredIdx = nextBatCard.indexOfFirst { it.playerName == drs.batterName }
            if (restoredIdx >= 0) {
                nextStrikerIdx = restoredIdx
                nextBatterIdx = (match.nextBatterIndex - 1).coerceAtLeast(2)
            }
        } else if (!drs.originalDecisionOut && drs.finalOut) {
            nextWickets = match.wickets + 1
            nextBatCard = match.batterScorecard.map { if (it.playerName == drs.batterName) it.copy(isOut = true, howOut = "lbw b ${drs.bowlerName.substringAfterLast(" ")}") else it }
            nextBowlCard = match.bowlerScorecard.map { if (it.playerName == drs.bowlerName) it.copy(wickets = it.wickets + 1) else it }
            val outIdx = nextBatCard.indexOfFirst { it.playerName == drs.batterName }
            if (outIdx == match.strikerIndex && match.nextBatterIndex <= nextBatCard.lastIndex) {
                nextStrikerIdx = match.nextBatterIndex
                nextBatterIdx = (match.nextBatterIndex + 1).coerceAtMost(nextBatCard.lastIndex)
            }
        }

        return state.copy(
            activeMatch = match.copy(
                wickets = nextWickets,
                strikerIndex = nextStrikerIdx,
                nextBatterIndex = nextBatterIdx,
                batterScorecard = nextBatCard,
                bowlerScorecard = nextBowlCard,
                tactics = match.tactics.copy(reviewsLeftUser = nextReviews, pendingDrs = null, drsOverlayActive = true, lastDrsVerdict = verdict),
                lastKeyMoment = KeyMomentAlert.NONE
            )
        )
    }

    // ==================== HEAD COACH AUTONOMOUS BALL SIMULATION ====================

    /**
     * Plays 1 ball autonomously under the active Head Coach instructions!
     * Zero manual timing meter — pure tactical simulation.
     */
    fun playCoachBall(state: GameState): GameState {
        val match = state.activeMatch
        if (match.isFinished || match.inningsBreakPending || match.superOverPending || match.tactics.pendingDrs != null) {
            return state
        }
        val isUserBat = match.inningsMode == InningsMode.BATTING
        val opponent = RealCricketDatabase.getTeamById(match.awayTeamId)
        val userXI = CoachEngine.resolvePlayingXI(state)
        val userBowlers = activeUserBowlers(state)
        val oppBowlers = getOpponentBowlers(opponent)

        val batLineup = if (isUserBat) userXI else opponent.squad.take(11)
        val bwlLineup = if (isUserBat) oppBowlers else userBowlers
        val striker = batLineup.getOrElse(match.strikerIndex.coerceAtLeast(0)) { batLineup.first() }
        val bowler = if (isUserBat) {
            bwlLineup[((match.currentBowlerIndex % bwlLineup.size) + bwlLineup.size) % bwlLineup.size]
        } else {
            userBowlers.firstOrNull { it.id == match.selectedUserBowlerId } ?: bwlLineup.first()
        }

        // AI Opposing Coach selects field/plan/tempo dynamically!
        val oppCoachNote = computeOpponentCoachMove(match, opponent, striker, isUserBat)

        // Delivery type chosen by active bowler/coach plan
        val delivery = if (isUserBat) {
            when {
                bowler.role == PlayerRole.SPIN_BOWLER -> DeliveryType.SLOWER_GOOGLY
                match.ballsBowled >= (match.maxOvers - 2) * 6 -> if (Random.nextDouble() < 0.55) DeliveryType.YORKER else DeliveryType.SLOWER_GOOGLY
                else -> DeliveryType.entries.random()
            }
        } else {
            when (match.bowlingPlan) {
                BowlingPlan.DEATH_YORKERS -> if (Random.nextDouble() < 0.65) DeliveryType.YORKER else DeliveryType.GOOD_LENGTH
                BowlingPlan.BOUNCE_TRAP -> if (Random.nextDouble() < 0.60) DeliveryType.BOUNCER else DeliveryType.GOOD_LENGTH
                BowlingPlan.SPIN_CHOKE -> DeliveryType.SLOWER_GOOGLY
                BowlingPlan.HOLD_LINE -> DeliveryType.GOOD_LENGTH
                BowlingPlan.ATTACK_STUMPS -> if (bowler.role == PlayerRole.SPIN_BOWLER) DeliveryType.SLOWER_GOOGLY else if (Random.nextDouble() < 0.35) DeliveryType.YORKER else DeliveryType.GOOD_LENGTH
            }
        }

        val direction = ShotDirection.entries.random()
        return resolveCoachBall(
            state = state,
            battingLineup = batLineup,
            bowlingLineup = bwlLineup,
            striker = striker,
            bowler = bowler,
            direction = direction,
            delivery = delivery,
            isUserBatting = isUserBat,
            oppCoachNote = oppCoachNote
        )
    }

    private fun computeOpponentCoachMove(
        match: MatchState,
        opp: TeamClub,
        striker: Player,
        isUserBat: Boolean
    ): String {
        val code = opp.shortCode
        return when {
            isUserBat && match.ballsBowled >= (match.maxOvers - 2) * 6 && !match.matchFormat.isRedBall ->
                "$code Coach spreads deep fielders & calls death yorkers"
            isUserBat && striker.batting >= 90 && match.strikerBallsSettled >= 16 ->
                "$code Coach switches defensive plan to contain set ${striker.name.substringAfterLast(" ")}"
            !isUserBat && match.inningsNumber == 2 && match.requiredRunRate > 10.5 ->
                "$code Coach sends aggressive attack message to batters!"
            !isUserBat && match.wickets >= 5 ->
                "$code Coach instructs middle order to rebuild safely"
            else -> match.oppCoachLastMove.ifEmpty { "$code Coach backs current gameplan" }
        }
    }

    fun simulateOverCoach(state: GameState): GameState {
        var cur = state
        val targetOverEnd = ((cur.activeMatch.ballsBowled / 6) + 1) * 6
        var guard = 0
        while (cur.activeMatch.ballsBowled < targetOverEnd && guard < 16) {
            val m = cur.activeMatch
            if (m.isFinished || m.inningsBreakPending || m.superOverPending || m.tactics.pendingDrs != null) break
            cur = playCoachBall(cur)
            guard++
        }
        return cur
    }

    fun simulateNOversCoach(state: GameState, oversCount: Int): GameState {
        var cur = state
        val targetBalls = cur.activeMatch.ballsBowled + (oversCount * 6)
        var guard = 0
        while (cur.activeMatch.ballsBowled < targetBalls && guard < 90) {
            val m = cur.activeMatch
            if (m.isFinished || m.inningsBreakPending || m.superOverPending || m.tactics.pendingDrs != null) break
            cur = playCoachBall(cur)
            guard++
        }
        return cur
    }

    fun simulateInningsCoach(state: GameState): GameState {
        var cur = state
        var guard = 0
        while (!cur.activeMatch.isFinished && !cur.activeMatch.inningsBreakPending && !cur.activeMatch.superOverPending && cur.activeMatch.tactics.pendingDrs == null && guard < 620) {
            cur = playCoachBall(cur)
            guard++
        }
        return cur
    }

    private fun resolveCoachBall(
        state: GameState,
        battingLineup: List<Player>,
        bowlingLineup: List<Player>,
        striker: Player,
        bowler: Player,
        direction: ShotDirection,
        delivery: DeliveryType,
        isUserBatting: Boolean,
        oppCoachNote: String
    ): GameState {
        val match = state.activeMatch
        val tactics = match.tactics
        val isPace = bowler.role != PlayerRole.SPIN_BOWLER
        val wearBonusSpin = (tactics.pitchWear / 100.0) * 10.0
        val pitchBowlerBonus = if (isPace) match.pitch.paceBonus else (match.pitch.spinBonus + wearBonusSpin.toInt())

        val homeTeam = RealCricketDatabase.getTeamById(match.homeTeamId)
        val awayTeam = RealCricketDatabase.getTeamById(match.awayTeamId)
        val bowlingSquad = if (isUserBatting) awayTeam.squad else CoachEngine.resolvePlayingXI(state)
        val wk = bowlingSquad.firstOrNull { it.id == match.wicketKeeperId }
            ?: bowlingSquad.firstOrNull { it.role == PlayerRole.WICKET_KEEPER }
            ?: bowlingSquad.first()
        val randomFielder = bowlingSquad.filter { it.id != bowler.id }.randomOrNull() ?: wk

        val batStamina = match.playerStamina[striker.id] ?: 92
        val bwlStamina = match.playerStamina[bowler.id] ?: 92
        val batForm = match.playerForm[striker.id] ?: FormState.STEADY
        val bwlForm = match.playerForm[bowler.id] ?: FormState.STEADY
        val batMorale = match.playerMorale[striker.id] ?: (state.squadMorale[striker.id] ?: 72)
        val bwlMorale = match.playerMorale[bowler.id] ?: (state.squadMorale[bowler.id] ?: 72)

        // Settledness (Eye-In) bonus: brand-new batters (0-6 balls) vulnerable, set batters (20+ balls) dangerous!
        val settledBalls = match.strikerBallsSettled
        val settledBatMod = when {
            settledBalls < 4 -> -6
            settledBalls < 10 -> -2
            settledBalls < 24 -> 4
            settledBalls < 45 -> 7
            else -> 10
        }
        val settledWktMult = when {
            settledBalls < 4 -> 1.28
            settledBalls < 10 -> 1.10
            settledBalls < 28 -> 0.86
            else -> 0.72
        }

        // Morale & Pressure effect
        val moraleBatMod = ((batMorale - 65) / 8).coerceIn(-5, 5)
        val moraleBwlMod = ((bwlMorale - 65) / 8).coerceIn(-5, 5)
        val pressureDrag = if (match.pressureIndex > 70) -4 else if (match.pressureIndex < 30) 2 else 0
        val pressureMistakeWkt = if (match.pressureIndex > 72) 1.24 else 1.0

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
        val philSpinBoost = if (!isUserBatting && !isPace) state.coach.philosophy.spinBonus else 0
        val coachTacBonus = (state.coach.tacticalIQ - 65) / 10
        val newBallBonus = if (match.secondNewBallTaken && isPace) 6 else 0
        val injuryBatPenalty = if ((state.business.injuredPlayerDays[striker.id] ?: 0) > 0) -6 else 0
        val fatigueBwl = if (bwlStamina < 50) -7 else if (bwlStamina < 70) -3 else 0
        val fatigueBat = if (batStamina < 45) -4 else 0

        val batterSkill = (striker.batting + match.pitch.battingBonus + batForm.bonus + settledBatMod + moraleBatMod + pressureDrag + fatigueBat + matchupBonus + mentorBat + pitchFacilityBonus + injuryBatPenalty + (if (isUserBatting) coachTacBonus else 0)).coerceIn(25, 99)
        val bowlerSkill = (bowler.bowling + pitchBowlerBonus + bwlForm.bonus + moraleBwlMod + fatigueBwl + mentorBwl + newBallBonus + philSpinBoost + (if (!isUserBatting) coachTacBonus else 0)).coerceIn(25, 99)
        val skillGap = (batterSkill - bowlerSkill) / 100.0

        // Combine Team Tempo + Individual Striker Order (when user batting) OR AI Opponent Coach tempo!
        val activeTempo: TeamTempo
        val activeOrder: BatterOrder
        if (isUserBatting) {
            activeTempo = match.teamTempo
            activeOrder = match.strikerOrder
        } else {
            activeTempo = when {
                match.inningsNumber == 2 && match.requiredRunRate > 11.5 -> TeamTempo.ALL_OUT
                match.inningsNumber == 2 && match.requiredRunRate > 9.0 -> TeamTempo.ATTACK
                match.matchFormat.isRedBall -> TeamTempo.DEFEND
                match.wickets >= 5 -> TeamTempo.DEFEND
                match.ballsBowled >= (match.maxOvers - 2) * 6 -> TeamTempo.ATTACK
                else -> TeamTempo.BUILD
            }
            activeOrder = BatterOrder.NORMAL
        }

        val activePlan = if (!isUserBatting) match.bowlingPlan else BowlingPlan.ATTACK_STUMPS
        val philBat = if (isUserBatting) state.coach.philosophy.batMod else 1.0
        val philBwl = if (!isUserBatting) state.coach.philosophy.bwlMod else 1.0
        val philWktRisk = if (isUserBatting) state.coach.philosophy.wktRiskMod else 1.0

        val isFieldRestricted = match.powerSurgeActive ||
            (match.leagueId == LeagueId.BBL && match.ballsBowled < 4 * 6 && !match.matchFormat.isRedBall) ||
            (match.maxOvers >= 50 && match.ballsBowled < 10 * 6 && !match.matchFormat.isRedBall) ||
            (match.maxOvers in 20..49 && match.ballsBowled < 6 * 6 && !match.matchFormat.isRedBall) ||
            (match.maxOvers < 20 && match.ballsBowled < 2 * 6 && !match.matchFormat.isRedBall) ||
            match.overRatePenaltyActive
        val fieldPreset = if (isFieldRestricted && tactics.fieldPreset == FieldPreset.DEATH_SPREAD) FieldPreset.POWERPLAY_RING else tactics.fieldPreset

        val testTempo = if (match.matchFormat.isRedBall) 0.44 else 1.0
        val testWktCalm = if (match.matchFormat.isRedBall) 0.45 else 1.0
        val dewSpinPenalty = if (tactics.weather == WeatherCondition.HUMID_DEW && !isPace && match.inningsNumber == 2) 1.18 else 1.0
        val overcastSwing = if (tactics.weather == WeatherCondition.OVERCAST && isPace) 1.16 else 1.0
        val surgeBat = if (match.powerSurgeActive) 1.24 else 1.0

        // C++20 NDK RK4 Delivery Solver
        val baseSpeed = if (isPace) 136.0f + Random.nextFloat() * 12.0f else 84.0f + Random.nextFloat() * 9.0f
        val speedDrop = if (bwlStamina < 55) -5.5f else 0f
        val speedKmh = (baseSpeed + delivery.speedDelta + speedDrop).coerceIn(70f, 155f)
        val reqLineBias = if (!isUserBatting) tactics.bowlingLine.xBias else (Random.nextFloat() * 1.2f - 0.6f)
        val baseLenY = if (!isUserBatting) tactics.bowlingLength.yRatio else delivery.pitchLengthRatio
        val swingBase = (delivery.swingFactor + tactics.weather.swingDelta).coerceAtLeast(0.15f)
        val solvedDelivery = NativePhysicsBridge.solveDelivery(
            speedKmh = speedKmh,
            lineBias = reqLineBias,
            lengthRatio = baseLenY,
            swingFactor = swingBase,
            pitchWear = tactics.pitchWear.toFloat(),
            pitchType = match.pitch.ordinal,
            weather = tactics.weather.ordinal,
            isPace = isPace,
            seed = System.nanoTime() xor (match.animationSeq * 0x517CC1B727220A95L)
        )
        latestDelivery3D = solvedDelivery
        val pitchX = solvedDelivery.pitchXNorm
        val pitchY = solvedDelivery.pitchYNorm
        val swingOffset = solvedDelivery.swingOffsetNorm

        val angleDeg = (direction.angleMinDeg + Random.nextFloat() * (direction.angleMaxDeg - direction.angleMinDeg)) % 360f
        val angleRad = (angleDeg * PI / 180.0).toFloat()
        val projectedX = cos(angleRad) * 0.65f
        val projectedY = sin(angleRad) * 0.65f
        val stoppedByFielder = (fieldPreset.dots.minOfOrNull { hypot(it.x - projectedX, it.y - projectedY) } ?: 1f) < 0.20f

        val isBouncer = isPace && (delivery == DeliveryType.BOUNCER || tactics.bowlingLength == BowlingLength.SHORT)
        val nextBouncers = if (isBouncer) match.bouncersThisOver + 1 else match.bouncersThisOver
        val excessiveBouncerNb = isBouncer && nextBouncers > match.maxBouncersPerOver

        val wideChance = (if (bwlStamina < 60) 0.062 else 0.032) * activePlan.wideRiskMult * (if (match.pressureIndex > 72) 1.2 else 1.0)
        val isWide = !excessiveBouncerNb && Random.nextDouble() < wideChance
        val isNoBall = excessiveBouncerNb || (!isWide && Random.nextDouble() < (if (isPace) 0.017 else 0.008))

        val isFreeHitNow = match.freeHitActive
        var nextFreeHit = isFreeHitNow
        var runsAdded = 0; var batterRuns = 0; var bowlerRuns = 0
        var extraB = 0; var extraLb = 0; var extraWd = 0; var extraNb = 0; var extraPen = 0
        var isLegal = true; var isExtra = false; var extraTag = ""
        var wicketFell = false; var creditBowlerWkt = false; var howOutText = ""
        var distanceRatio = 0.20f
        var commentary: String

        if (isWide) {
            isLegal = false; isExtra = true; extraTag = "WD"
            extraWd = if (Random.nextDouble() < 0.10) 2 else 1
            runsAdded = extraWd; bowlerRuns = extraWd; distanceRatio = 0.12f
            commentary = "WIDE! ${bowler.name} misses the line (+${extraWd})."
        } else if (isNoBall) {
            isLegal = false; isExtra = true; extraTag = "NB"; extraNb = 1
            val hitOff = if (Random.nextDouble() < 0.34) listOf(0, 1, 4, 6).random() else 0
            batterRuns = hitOff; runsAdded = 1 + hitOff; bowlerRuns = 1 + hitOff
            nextFreeHit = !match.matchFormat.isRedBall
            distanceRatio = if (hitOff >= 4) 0.90f else 0.18f
            commentary = if (excessiveBouncerNb) "NO-BALL! Bouncer limit exceeded by ${bowler.name}!${if (nextFreeHit) " FREE HIT!" else ""}"
            else "NO-BALL! ${bowler.name} oversteps (+$runsAdded).${if (nextFreeHit) " FREE HIT!" else ""}"
        } else {
            nextFreeHit = false
            val byeRoll = Random.nextDouble()
            if (byeRoll < 0.021) {
                isExtra = true; extraTag = "LB"
                extraLb = if (Random.nextDouble() < 0.22) 4 else 1
                runsAdded = extraLb; distanceRatio = if (extraLb == 4) 0.85f else 0.32f
                commentary = "$extraLb LEG-BYE(S) off ${striker.name}'s pads."
            } else if (byeRoll < 0.035) {
                isExtra = true; extraTag = "B"
                extraB = if (Random.nextDouble() < 0.18) 4 else 1
                runsAdded = extraB; distanceRatio = if (extraB == 4) 0.85f else 0.30f
                commentary = "$extraB BYE(S) slips past ${wk.name}."
            } else {
                val wktChance = ((0.052 - skillGap * 0.038).coerceIn(0.015, 0.15)) *
                    activeTempo.wicketRisk * activeOrder.wicketMult * settledWktMult *
                    delivery.wicketBoost * fieldPreset.wicketBoost *
                    activePlan.wicketMult * pressureMistakeWkt * overcastSwing * philWktRisk * philBwl * testWktCalm
                val sixChance = ((0.062 + skillGap * 0.058).coerceIn(0.018, 0.22)) *
                    activeTempo.boundaryBoost * activeOrder.boundaryMult *
                    delivery.boundaryRisk * activePlan.boundaryRisk * dewSpinPenalty * surgeBat * philBat * testTempo
                val fourChance = (((0.125 + skillGap * 0.068).coerceIn(0.045, 0.28)) *
                    activeTempo.boundaryBoost * activeOrder.boundaryMult *
                    delivery.boundaryRisk * activePlan.boundaryRisk * dewSpinPenalty * surgeBat * philBat * testTempo) / fieldPreset.boundarySaveBoost
                val twoChance = 0.13 * testTempo
                val singleChance = (0.34 * activeTempo.dotReduction * activeOrder.singleMult * fieldPreset.singleLimit).coerceIn(0.18, 0.48)
                val roll = Random.nextDouble()

                when {
                    roll < wktChance -> {
                        val dRoll = Random.nextDouble()
                        if (isFreeHitNow && dRoll < 0.90) {
                            batterRuns = if (Random.nextDouble() < 0.45) 1 else 0
                            runsAdded = batterRuns; bowlerRuns = batterRuns; distanceRatio = 0.34f
                            commentary = "FREE HIT! ${striker.name} survives — cannot be out except Run Out!"
                        } else {
                            wicketFell = true; distanceRatio = 0.20f
                            val dm = if (isFreeHitNow) 0.95 else Random.nextDouble()
                            when {
                                dm < 0.24 -> { creditBowlerWkt = true; howOutText = "b ${bowler.name.substringAfterLast(" ")}"; commentary = "TIMBER! ${bowler.name} knocks over ${striker.name}!" }
                                dm < 0.58 -> { creditBowlerWkt = true; howOutText = "c ${randomFielder.name.substringAfterLast(" ")} b ${bowler.name.substringAfterLast(" ")}"; commentary = "CAUGHT! ${striker.name} holes out to ${randomFielder.name} (${fieldPreset.shortLabel})!" }
                                dm < 0.72 -> { creditBowlerWkt = true; howOutText = "lbw b ${bowler.name.substringAfterLast(" ")}"; commentary = "LBW! ${bowler.name} pins ${striker.name} in front!" }
                                dm < 0.80 -> { creditBowlerWkt = true; howOutText = "c & b ${bowler.name.substringAfterLast(" ")}"; commentary = "CAUGHT & BOWLED! Reflex snag by ${bowler.name}!" }
                                dm < 0.88 && !isPace -> { creditBowlerWkt = true; howOutText = "st †${wk.name.substringAfterLast(" ")} b ${bowler.name.substringAfterLast(" ")}"; commentary = "STUMPED! Sharp work by ${wk.name} off ${bowler.name}!" }
                                dm < 0.91 -> { creditBowlerWkt = true; howOutText = "hit wkt b ${bowler.name.substringAfterLast(" ")}"; commentary = "HIT WICKET! ${striker.name} disturbs the stumps!" }
                                else -> { creditBowlerWkt = false; howOutText = "run out (${randomFielder.name.substringAfterLast(" ")})"; commentary = "RUN OUT! Direct hit from ${randomFielder.name}!" }
                            }
                        }
                    }
                    roll < wktChance + sixChance -> {
                        batterRuns = 6; runsAdded = 6; bowlerRuns = 6; distanceRatio = 1.0f
                        commentary = "SIX! ${striker.name} follows orders (${activeOrder.shortLabel}) & clears ${direction.label.lowercase()}!"
                    }
                    roll < wktChance + sixChance + fourChance -> {
                        if (stoppedByFielder && Random.nextDouble() < 0.45) {
                            batterRuns = 1; runsAdded = 1; bowlerRuns = 1; distanceRatio = 0.45f
                            commentary = "FIELDED! ${randomFielder.name} saves a boundary in ${fieldPreset.label} — just 1!"
                        } else {
                            batterRuns = 4; runsAdded = 4; bowlerRuns = 4; distanceRatio = 0.88f
                            commentary = "FOUR! ${striker.name} drills ${bowler.name} through the ${direction.label.lowercase()} gap!"
                        }
                    }
                    roll < wktChance + sixChance + fourChance + twoChance -> {
                        batterRuns = if (stoppedByFielder) 1 else 2
                        runsAdded = batterRuns; bowlerRuns = batterRuns; distanceRatio = if (stoppedByFielder) 0.40f else 0.56f
                        commentary = if (stoppedByFielder) "Tight fielding restricts to a single." else "Driven into the deep for a well-run two."
                    }
                    roll < wktChance + sixChance + fourChance + twoChance + singleChance -> {
                        batterRuns = 1; runsAdded = 1; bowlerRuns = 1; distanceRatio = 0.40f
                        commentary = "Smart strike rotation by ${striker.name} off ${bowler.name}."
                    }
                    else -> {
                        distanceRatio = 0.20f
                        commentary = "Dot ball. Disciplined ${delivery.label} from ${bowler.name} (${String.format(Locale.US, "%.1f", speedKmh)} km/h)."
                    }
                }
            }
        }

        val nextBallNum = if (isLegal) match.ballsBowled + 1 else match.ballsBowled
        val dispBall = if (isLegal) nextBallNum else match.ballsBowled + 1
        val overLabel = "${(dispBall - 1) / 6}.${(dispBall - 1) % 6 + 1}${if (!isLegal) "*" else ""}"
        val isOverEnd = isLegal && nextBallNum > 0 && nextBallNum % 6 == 0

        var nextStopClock = match.stopClockWarnings
        var scNote = ""
        if (isOverEnd) {
            if (match.matchFormat.isRedBall && nextBallNum % (80 * 6) == 0) nextStopClock = 0
            if (Random.nextDouble() < 0.04) {
                if (nextStopClock < 2) { nextStopClock++; scNote = " [SC $nextStopClock/2]" }
                else { extraPen += 5; runsAdded += 5; scNote = " [STOP-CLOCK +5!]" }
            }
        }

        // C++20 RK4 Shot Projectile Solver
        val solvedShot = if (!isWide && !wicketFell && batterRuns > 0) {
            NativePhysicsBridge.solveShot(
                speedKmh = when { batterRuns == 6 -> 136f + Random.nextFloat() * 20f; batterRuns == 4 -> 114f + Random.nextFloat() * 16f; batterRuns == 2 -> 78f; else -> 56f },
                launchDeg = when { batterRuns == 6 -> 28f + Random.nextFloat() * 10f; batterRuns == 4 -> 10f + Random.nextFloat() * 7f; else -> 14f },
                azimuthDeg = angleDeg,
                spinRpm = if (batterRuns == 6) -240f else 80f,
                weather = tactics.weather.ordinal
            )
        } else null
        latestShot3D = solvedShot
        val carryM = solvedShot?.carryMeters ?: 0f
        val apexM = solvedShot?.apexMeters ?: 0f
        if (batterRuns == 6 && carryM > 10f) {
            commentary = "MASSIVE ${String.format(Locale.US, "%.1f", carryM)}m SIX! ${striker.name} clears ${direction.label.lowercase()} (apex ${String.format(Locale.US, "%.1f", apexM)}m)!"
        }

        // DRS Appeal check
        val drsEligible = wicketFell && (howOutText.startsWith("lbw") || howOutText.startsWith("c "))
        var pendingDrs: DrsPendingReview? = null
        if (drsEligible && isUserBatting && tactics.reviewsLeftUser > 0 && Random.nextDouble() < 0.36) {
            val hitCode = solvedDelivery.hittingStumps
            val missing = hitCode == 0 || !solvedDelivery.pitchingInline
            pendingDrs = DrsPendingReview(
                id = match.animationSeq + 1L, batterName = striker.name, bowlerName = bowler.name,
                deliveryLabel = delivery.label, isUserReviewing = true, originalDecisionOut = true,
                pitchingLabel = if (solvedDelivery.pitchingInline) "IN LINE" else if (solvedDelivery.bounceX < 0f) "OUTSIDE OFF" else "OUTSIDE LEG",
                impactLabel = if (solvedDelivery.impactInline) "IN LINE" else if (hitCode == 2) "UMPIRE'S CALL" else "OUTSIDE",
                wicketsLabel = when (hitCode) { 1 -> "HITTING STUMPS"; 2 -> "CLIPPING (U.C.)"; else -> "MISSING STUMPS" },
                finalOut = !missing, isUmpiresCall = hitCode == 2, countdownSec = 15,
                pitchXNorm = pitchX, pitchYNorm = pitchY, swingOffsetNorm = swingOffset, speedKmh = speedKmh
            )
        } else if (!wicketFell && isLegal && !isExtra && !isUserBatting && tactics.reviewsLeftUser > 0 && batterRuns == 0 && abs(pitchX) < 0.25f && Random.nextDouble() < 0.12) {
            val out = Random.nextDouble() < 0.38
            pendingDrs = DrsPendingReview(
                id = match.animationSeq + 1L, batterName = striker.name, bowlerName = bowler.name,
                deliveryLabel = delivery.label, isUserReviewing = true, originalDecisionOut = false,
                pitchingLabel = "IN LINE", impactLabel = if (out) "IN LINE" else "UMPIRE'S CALL",
                wicketsLabel = if (out) "HITTING STUMPS" else "MISSING STUMPS",
                finalOut = out, isUmpiresCall = !out && Random.nextDouble() < 0.25, countdownSec = 15,
                pitchXNorm = pitchX, pitchYNorm = pitchY, swingOffsetNorm = swingOffset, speedKmh = speedKmh
            )
        }

        val event = BallEvent(
            id = match.animationSeq + 1L, overText = overLabel, batterName = striker.name, bowlerName = bowler.name,
            runsScored = runsAdded, isWicket = wicketFell, isPace = isPace, speedKmh = speedKmh,
            shotAngleDeg = angleDeg, shotDistance = distanceRatio, commentary = commentary + scNote,
            deliveryLabel = delivery.label, timingLabel = "Plan: ${if (isUserBatting) activeOrder.shortLabel else activePlan.shortLabel}",
            pitchXNorm = pitchX, pitchYNorm = pitchY, swingOffsetNorm = swingOffset,
            isUserBatting = isUserBatting, isExtra = isExtra, isLegalBall = isLegal, extraTag = extraTag,
            isFreeHitDelivery = isFreeHitNow, carryMeters = carryM, apexMeters = apexM, deviationDeg = solvedDelivery.deviationDeg
        )

        val hawk = HawkEyeDelivery(pitchX, pitchY, swingOffset, wicketFell, runsAdded, delivery.label, speedKmh, if (wicketFell) "HITTING STUMPS (OUT)" else "TRACKED")

        // Update Scorecards
        val prevBatterRuns = match.batterScorecard.firstOrNull { it.playerId == striker.id }?.runs ?: 0
        val newBatterRuns = prevBatterRuns + batterRuns
        val updatedBatCard = match.batterScorecard.map { row ->
            if (row.playerId == striker.id) {
                row.copy(
                    runs = newBatterRuns,
                    balls = row.balls + if (!isWide) 1 else 0,
                    fours = row.fours + if (batterRuns == 4) 1 else 0,
                    sixes = row.sixes + if (batterRuns == 6) 1 else 0,
                    isOut = wicketFell, howOut = if (wicketFell) howOutText else row.howOut
                )
            } else row
        }

        val overRunsTotal = match.currentOverRuns + runsAdded
        val maiden = isOverEnd && (match.currentOverRuns + bowlerRuns) == 0
        val baseBowl = if (match.bowlerScorecard.any { it.playerId == bowler.id }) match.bowlerScorecard else match.bowlerScorecard + BowlerMatchStats(bowler.id, bowler.name)
        val updatedBowlCard = baseBowl.map { row ->
            if (row.playerId == bowler.id) {
                row.copy(
                    balls = row.balls + if (isLegal) 1 else 0,
                    runsConceded = row.runsConceded + bowlerRuns,
                    wickets = row.wickets + if (creditBowlerWkt) 1 else 0,
                    maidens = row.maidens + if (maiden) 1 else 0,
                    wides = row.wides + if (isWide) 1 else 0,
                    noBalls = row.noBalls + if (isNoBall) 1 else 0
                )
            } else row
        }

        // Update Psychology: Settledness, Pressure Index, Morale & Key-Moment Alert!
        val nextStrikerSettled = if (wicketFell) 0 else match.strikerBallsSettled + if (!isWide) 1 else 0
        val nextNonStrikerSettled = match.nonStrikerBallsSettled
        var nextPressure = match.pressureIndex + activeTempo.pressureDelta + when {
            wicketFell -> 16
            runsAdded >= 6 -> -12
            runsAdded == 4 -> -7
            runsAdded == 0 && isLegal -> 3
            else -> -1
        }
        nextPressure = nextPressure.coerceIn(10, 100)

        val nextMorale = match.playerMorale.toMutableMap()
        if (wicketFell) {
            nextMorale[bowler.id] = ((nextMorale[bowler.id] ?: 72) + 6).coerceAtMost(100)
            nextMorale[striker.id] = ((nextMorale[striker.id] ?: 72) - 5).coerceAtLeast(25)
        } else if (batterRuns >= 4) {
            nextMorale[striker.id] = ((nextMorale[striker.id] ?: 72) + 3).coerceAtMost(100)
        }

        val recentWkts12 = (if (wicketFell) 1 else 0) + match.log.take(11).count { it.isWicket }
        val hatTrickNow = creditBowlerWkt && match.log.firstOrNull()?.let { it.bowlerName == bowler.name && it.isWicket } == true

        val nextPartRuns = if (wicketFell) 0 else match.currentPartnershipRuns + runsAdded
        val nextPartBalls = if (wicketFell) 0 else match.currentPartnershipBalls + if (!isWide) 1 else 0

        val keyMoment: KeyMomentAlert
        val keyBanner: String
        when {
            pendingDrs != null -> { keyMoment = KeyMomentAlert.DRS_APPEAL; keyBanner = "DRS APPEAL: ${striker.name} vs ${bowler.name}" }
            hatTrickNow -> { keyMoment = KeyMomentAlert.HAT_TRICK_BALL; keyBanner = "HAT-TRICK BALL for ${bowler.name}!" }
            wicketFell && recentWkts12 >= 3 -> { keyMoment = KeyMomentAlert.COLLAPSE; keyBanner = "COLLAPSE ALERT! $recentWkts12 wickets in last 12 balls!" }
            wicketFell -> { keyMoment = KeyMomentAlert.WICKET; keyBanner = "WICKET: ${striker.name} $newBatterRuns (${howOutText})" }
            prevBatterRuns < 100 && newBatterRuns >= 100 -> { keyMoment = KeyMomentAlert.HUNDRED; keyBanner = "CENTURY! ${striker.name} raises the bat!" }
            prevBatterRuns < 50 && newBatterRuns >= 50 -> { keyMoment = KeyMomentAlert.FIFTY; keyBanner = "FIFTY! ${striker.name} reaches 50!" }
            match.currentPartnershipRuns < 50 && nextPartRuns >= 50 -> { keyMoment = KeyMomentAlert.PARTNERSHIP_FIFTY; keyBanner = "50-RUN PARTNERSHIP!" }
            isOverEnd && !match.matchFormat.isRedBall && nextBallNum == (match.maxOvers - 1) * 6 -> { keyMoment = KeyMomentAlert.CLUTCH_FINAL_OVER; keyBanner = "FINAL OVER! Time for Coach's Clutch Call!" }
            else -> { keyMoment = KeyMomentAlert.NONE; keyBanner = "" }
        }

        // Rotation & Next-Batter Promotion by Head Coach!
        var nextStriker = match.strikerIndex
        var nextNonStriker = match.nonStrikerIndex
        var nextBatter = match.nextBatterIndex
        var sSet = nextStrikerSettled
        var nsSet = nextNonStrikerSettled
        var clearedPromo = match.promotedNextBatterId

        if (wicketFell) {
            val promoIdx = if (match.promotedNextBatterId.isNotEmpty()) {
                battingLineup.indexOfFirst { p ->
                    p.id == match.promotedNextBatterId && match.batterScorecard.none { sc -> sc.playerId == p.id && (sc.isOut || sc.balls > 0) }
                }
            } else -1
            if (promoIdx >= 0 && promoIdx != nextNonStriker) {
                nextStriker = promoIdx
                clearedPromo = ""
            } else if (nextBatter <= battingLineup.lastIndex) {
                while (nextBatter <= battingLineup.lastIndex && (nextBatter == nextNonStriker || updatedBatCard.getOrNull(nextBatter)?.isOut == true)) {
                    nextBatter++
                }
                if (nextBatter <= battingLineup.lastIndex) {
                    nextStriker = nextBatter
                    nextBatter++
                }
            }
            sSet = 0
        } else if ((batterRuns + extraB + extraLb) % 2 == 1) {
            val ti = nextStriker; nextStriker = nextNonStriker; nextNonStriker = ti
            val ts = sSet; sSet = nsSet; nsSet = ts
        }

        var nextBowlerIdx = match.currentBowlerIndex
        var nextSelectedBowler = match.selectedUserBowlerId
        var nextLastOverBowlerId = match.lastOverBowlerId
        if (isOverEnd) {
            nextLastOverBowlerId = bowler.id
            val ti = nextStriker; nextStriker = nextNonStriker; nextNonStriker = ti
            val ts = sSet; sSet = nsSet; nsSet = ts
            val elig = bowlingLineup.filter { cand -> cand.id != bowler.id && ((updatedBowlCard.firstOrNull { it.playerId == cand.id }?.balls ?: 0) / 6) < match.maxOversPerBowler }
            val chosen = elig.firstOrNull() ?: bowlingLineup.firstOrNull { it.id != bowler.id } ?: bowler
            nextBowlerIdx = bowlingLineup.indexOfFirst { it.id == chosen.id }.coerceAtLeast(0)
            if (!isUserBatting) nextSelectedBowler = chosen.id
        }

        // Extras, Rain/DLS, Power Surge, Over-rate penalty, Stamina, Wear, Worm/Manhattan, FoW
        val nextExtras = match.extras.copy(byes = match.extras.byes + extraB, legByes = match.extras.legByes + extraLb, wides = match.extras.wides + extraWd, noBalls = match.extras.noBalls + extraNb, penalty = match.extras.penalty + extraPen)
        val nextSurgeOv = if (isOverEnd && match.powerSurgeActive) (match.powerSurgeOversLeft - 1).coerceAtLeast(0) else match.powerSurgeOversLeft
        val nextSurgeAct = match.powerSurgeActive && nextSurgeOv > 0
        val penaltyHit = !match.matchFormat.isRedBall && !match.isSuperOver && match.maxOvers >= 5 && isOverEnd && nextBallNum >= (match.maxOvers * 6 * 0.72).toInt() && !match.overRatePenaltyActive && Random.nextDouble() < 0.07
        val nextPenalty = match.overRatePenaltyActive || penaltyHit
        val nextFieldPreset = if (nextPenalty || nextSurgeAct) FieldPreset.POWERPLAY_RING else tactics.fieldPreset

        var nextMaxOvers = match.maxOvers; var nextTarget = match.target
        var nextRain = match.rainInterrupted; var nextRainSum = match.rainSummary; var nextDls = match.dlsApplied
        if (!match.matchFormat.isRedBall && !match.isSuperOver && !match.rainInterrupted && match.maxOvers >= 5 && match.inningsNumber == 2 && isOverEnd && Random.nextDouble() < 0.07) {
            val drop = if (match.maxOvers >= 20) 3 else 1
            val redOv = (match.maxOvers - drop).coerceAtLeast((nextBallNum / 6) + 1)
            if (redOv < match.maxOvers) {
                val rr = redOv.toDouble() / match.originalOvers.coerceAtLeast(1)
                val wr = (1.0 - match.wickets * 0.03).coerceIn(0.65, 1.0)
                val dt = ((match.firstInningsRuns * rr * wr) + match.runs * 0.14 + 1).roundToInt().coerceAtLeast(match.runs + 2)
                nextMaxOvers = redOv; nextTarget = dt; nextRain = true; nextDls = true
                nextRainSum = "RAIN DELAY! Reduced to $redOv ov • DLS Target: $dt"
            }
        }

        val updatedFow = if (wicketFell) match.fallOfWickets + FallOfWicket(match.wickets + 1, match.runs + runsAdded, overLabel, striker.name) else match.fallOfWickets
        val curOvNum = nextBallNum / 6
        val ovWkts = (if (wicketFell) 1 else 0) + match.log.take(5).count { it.isWicket && it.overText.startsWith("${curOvNum - 1}.") }
        val overObj = OverSummary(curOvNum, overRunsTotal, match.runs + runsAdded, ovWkts)
        val nextOvers1 = if (isOverEnd && match.inningsNumber == 1) match.overHistoryInn1 + overObj else match.overHistoryInn1
        val nextOvers2 = if (isOverEnd && match.inningsNumber == 2) match.overHistoryInn2 + overObj else match.overHistoryInn2

        val nextStamina = match.playerStamina.toMutableMap()
        if (isLegal) nextStamina[striker.id] = ((nextStamina[striker.id] ?: 92) - 1).coerceAtLeast(35)
        if (isOverEnd) {
            nextStamina[bowler.id] = ((nextStamina[bowler.id] ?: 92) - if (isPace) 12 else 7).coerceAtLeast(32)
            bowlingLineup.filter { it.id != bowler.id }.forEach { nextStamina[it.id] = ((nextStamina[it.id] ?: 90) + 4).coerceAtMost(100) }
        }
        val nextWear = (tactics.pitchWear + if (isOverEnd) (if (match.matchFormat.isRedBall) 2 else 1) else 0).coerceAtMost(100)
        val nextDay = if (match.matchFormat.isRedBall) (1 + (nextBallNum / 180)).coerceAtMost(5) else tactics.testDay
        val nextSession = if (match.matchFormat.isRedBall) (1 + ((nextBallNum / 60) % 3)) else tactics.testSession

        val updatedRuns = match.runs + runsAdded
        val updatedWickets = match.wickets + if (wicketFell) 1 else 0
        val maxWktsEff = if (match.isSuperOver) 2 else (battingLineup.size - 1).coerceAtLeast(1)
        val allOut = updatedWickets >= maxWktsEff
        val oversDone = nextBallNum >= nextMaxOvers * 6
        val finalChaseInn = (match.matchFormat.isRedBall && match.inningsNumber == 4) || (!match.matchFormat.isRedBall && match.inningsNumber == 2)
        val chased = finalChaseInn && nextTarget > 0 && updatedRuns >= nextTarget
        val inningsEnded = (allOut || oversDone || chased) && pendingDrs == null

        val batCode = if (isUserBatting) homeTeam.shortCode else awayTeam.shortCode
        val bwlCode = if (isUserBatting) awayTeam.shortCode else homeTeam.shortCode
        val updatedStats = if (!isWide) updateSeasonStats(state.seasonStats, striker, batCode, bowler, bwlCode, batterRuns, creditBowlerWkt) else state.seasonStats
        val projected = computeProjectedScore(updatedRuns, updatedWickets, nextBallNum, nextMaxOvers, match.pitch, tactics.weather)
        val updatedForm = match.playerForm.toMutableMap()
        if (newBatterRuns >= 40) updatedForm[striker.id] = FormState.HOT
        if (creditBowlerWkt) updatedForm[bowler.id] = FormState.HOT

        val nextBaseMatch = match.copy(
            maxOvers = nextMaxOvers, target = nextTarget, runs = updatedRuns, wickets = updatedWickets, ballsBowled = nextBallNum,
            projectedScore = projected, currentOverRuns = if (isOverEnd) 0 else overRunsTotal,
            strikerIndex = nextStriker, nonStrikerIndex = nextNonStriker, nextBatterIndex = nextBatter,
            currentBowlerIndex = nextBowlerIdx, selectedUserBowlerId = nextSelectedBowler,
            lastOverBowlerId = nextLastOverBowlerId, bouncersThisOver = if (isOverEnd) 0 else nextBouncers,
            stopClockWarnings = nextStopClock, freeHitActive = nextFreeHit, extras = nextExtras,
            powerSurgeActive = nextSurgeAct, powerSurgeOversLeft = nextSurgeOv,
            batterScorecard = updatedBatCard, bowlerScorecard = updatedBowlCard,
            wagonShots = (match.wagonShots + WagonShot(angleDeg, distanceRatio, runsAdded, wicketFell)).takeLast(36),
            hawkEyeHistory = (match.hawkEyeHistory + hawk).takeLast(18),
            tactics = tactics.copy(
                fieldPreset = nextFieldPreset, pitchWear = nextWear, pendingDrs = pendingDrs,
                drsOverlayActive = pendingDrs != null,
                lastDrsVerdict = when { scNote.isNotEmpty() -> scNote.trim(); penaltyHit -> "SLOW OVER-RATE PENALTY!"; nextDls && !match.dlsApplied -> nextRainSum; pendingDrs != null -> "CLOSE CALL! Review available"; nextFreeHit && isNoBall -> "FREE HIT NEXT BALL!"; else -> tactics.lastDrsVerdict },
                testDay = nextDay, testSession = nextSession
            ),
            playerStamina = nextStamina, playerForm = updatedForm, playerMorale = nextMorale,
            strikerBallsSettled = sSet, nonStrikerBallsSettled = nsSet, pressureIndex = nextPressure,
            overRatePenaltyActive = nextPenalty, rainInterrupted = nextRain, rainSummary = nextRainSum, dlsApplied = nextDls,
            overHistoryInn1 = nextOvers1, overHistoryInn2 = nextOvers2,
            currentPartnershipRuns = nextPartRuns, currentPartnershipBalls = nextPartBalls, fallOfWickets = updatedFow,
            lastCarryMeters = carryM, lastApexMeters = apexM, lastDeviationDeg = solvedDelivery.deviationDeg, lastBounceSpeedKmh = solvedDelivery.bounceSpeedKmh,
            lastKeyMoment = keyMoment, keyMomentBanner = keyBanner, recentWicketsIn12Balls = recentWkts12,
            hatTrickBallPending = hatTrickNow, promotedNextBatterId = clearedPromo, oppCoachLastMove = oppCoachNote,
            lastEvent = event, animationSeq = match.animationSeq + 1L, log = (listOf(event) + match.log).take(40)
        )

        val isIntermediate = inningsEnded && ((!match.matchFormat.isRedBall && match.inningsNumber == 1) || (match.matchFormat.isRedBall && match.inningsNumber in 1..3))
        if (isIntermediate) {
            val arch = InningsArchive(match.inningsNumber, batCode, bwlCode, updatedRuns, updatedWickets, "${nextBallNum / 6}.${nextBallNum % 6}", false, nextExtras, updatedBatCard, updatedBowlCard, updatedFow)
            val nUT = match.testUserTotal + if (isUserBatting) updatedRuns else 0
            val nOT = match.testOppTotal + if (!isUserBatting) updatedRuns else 0
            val tHist = if (match.matchFormat.isRedBall) match.testInningsHistory + TestInningsSummary(match.inningsNumber, batCode, updatedRuns, updatedWickets, "${nextBallNum / 6}.${nextBallNum % 6}") else match.testInningsHistory
            val canFo = match.matchFormat.isRedBall && match.inningsNumber == 2 && (nUT - nOT >= 200) && !isUserBatting
            val nextRec = updateRecordsOnInningsEnd(state.records, batCode, updatedRuns, updatedBatCard, updatedBowlCard, "${state.activeLeague.seasonLabel} S${state.seasonNumber}")
            return state.copy(
                seasonStats = updatedStats, records = nextRec,
                activeMatch = nextBaseMatch.copy(inningsBreakPending = true, inningsArchives = match.inningsArchives + arch, testInningsHistory = tHist, testUserTotal = nUT, testOppTotal = nOT, followOnAvailable = canFo, teamTalkGivenBreak = false)
            )
        }

        if (inningsEnded && finalChaseInn) {
            val isTie = !match.matchFormat.isRedBall && updatedRuns == nextTarget - 1
            val testDraw = match.matchFormat.isRedBall && oversDone && updatedRuns < nextTarget && !allOut
            val chasingWon = updatedRuns >= nextTarget
            val userChasing = match.inningsMode == InningsMode.BATTING

            if (isTie) {
                val msg = if (match.isSuperOver) "SUPER OVER R${match.superOverRound} TIED! Sudden Death!" else "MATCH TIED! Playable Super Over!"
                return state.copy(seasonStats = updatedStats, activeMatch = nextBaseMatch.copy(superOverPending = true, resultText = msg))
            }

            val userWon = if (testDraw) false else if (userChasing) chasingWon else !chasingWon
            val resTxt = when {
                testDraw -> "TEST MATCH DRAWN after 5 days!"
                match.isSuperOver && userWon -> "${homeTeam.shortCode} WON SUPER OVER (R${match.superOverRound})!"
                match.isSuperOver && !userWon -> "${awayTeam.shortCode} WON SUPER OVER (R${match.superOverRound})!"
                userChasing && userWon -> "${homeTeam.shortCode} WON BY ${maxWktsEff - updatedWickets} WICKETS!${if (nextDls) " (DLS)" else ""}"
                userChasing && !userWon -> "${awayTeam.shortCode} WON BY ${nextTarget - 1 - updatedRuns} RUNS${if (nextDls) " (DLS)" else ""}"
                !userChasing && userWon -> "${homeTeam.shortCode} DEFENDED BY ${nextTarget - 1 - updatedRuns} RUNS!${if (nextDls) " (DLS)" else ""}"
                else -> "${awayTeam.shortCode} WON BY ${maxWktsEff - updatedWickets} WICKETS${if (nextDls) " (DLS)" else ""}"
            }

            val finArch = InningsArchive(match.inningsNumber, batCode, bwlCode, updatedRuns, updatedWickets, "${nextBallNum / 6}.${nextBallNum % 6}", false, nextExtras, updatedBatCard, updatedBowlCard, updatedFow)
            val allArch = match.inningsArchives + finArch
            val (motm, motmSum) = pickManOfTheMatch(allArch.flatMap { it.battingCard }, allArch.flatMap { it.bowlingCard })
            val pressQ = generatePostMatchPressQuestion(homeTeam.name, awayTeam.shortCode, userWon, testDraw)

            val finishedMatch = nextBaseMatch.copy(
                currentOverRuns = 0, isFinished = true, wonMatch = userWon, matchDrawn = testDraw,
                resultText = resTxt, inningsArchives = allArch,
                testInningsHistory = if (match.matchFormat.isRedBall) match.testInningsHistory + TestInningsSummary(match.inningsNumber, batCode, updatedRuns, updatedWickets, "${nextBallNum / 6}.${nextBallNum % 6}") else match.testInningsHistory,
                testUserTotal = match.testUserTotal + if (isUserBatting) updatedRuns else 0,
                testOppTotal = match.testOppTotal + if (!isUserBatting) updatedRuns else 0,
                manOfTheMatch = motm, manOfTheMatchSummary = motmSum, pendingPressQuestion = pressQ
            )
            val nextRec = updateRecordsOnInningsEnd(state.records, batCode, updatedRuns, updatedBatCard, updatedBowlCard, "${state.activeLeague.seasonLabel} S${state.seasonNumber}")
            val oBalls = match.firstInningsOvers.split(".").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 6 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
            return finalizeMatchProgress(
                state = state.copy(seasonStats = updatedStats, records = nextRec, activeMatch = finishedMatch),
                userWon = userWon, isDraw = testDraw,
                userRuns = if (userChasing) updatedRuns else match.firstInningsRuns,
                oppRuns = if (userChasing) match.firstInningsRuns else updatedRuns,
                userBallsFaced = if (userChasing) nextBallNum else oBalls,
                oppBallsFaced = if (userChasing) oBalls else nextBallNum,
                resultSummary = resTxt
            )
        }

        return state.copy(seasonStats = updatedStats, activeMatch = nextBaseMatch)
    }

    private fun generatePostMatchPressQuestion(teamName: String, oppCode: String, won: Boolean, draw: Boolean): PressQuestion {
        return when {
            won -> PressQuestion(
                headline = "POST-MATCH PRESS CONFERENCE",
                prompt = "\"Coach, a great win against $oppCode! What made the difference today?\"",
                options = listOf(
                    PressOption("Praise the whole squad's teamwork", "TEAM", +8, +3, +4000, +1),
                    PressOption("Credit our tactical blueprint & prep", "TACTIC", +3, +6, +3000, +2),
                    PressOption("Stay humble — eyes on the trophy", "HUMBLE", +5, +5, +6000, +2)
                )
            )
            draw -> PressQuestion(
                headline = "POST-MATCH PRESS CONFERENCE",
                prompt = "\"Tough 5-day battle ended in a draw vs $oppCode. Your takeaway?\"",
                options = listOf(
                    PressOption("Proud of the fighting grit", "GRIT", +6, +2, +2000, +1),
                    PressOption("We'll push harder for wickets next Test", "HUNGRY", +2, +4, +1500, +1),
                    PressOption("Fair result on a tricky pitch", "CALM", +4, +1, +1000, +1)
                )
            )
            else -> PressQuestion(
                headline = "POST-MATCH PRESS CONFERENCE",
                prompt = "\"Disappointing loss against $oppCode today. What's your message to fans?\"",
                options = listOf(
                    PressOption("I take full responsibility as Coach", "SHIELD", +9, -2, +5000, +2),
                    PressOption("Back the boys — we'll bounce back!", "BACK", +7, +1, +3500, +1),
                    PressOption("Demand higher standards next match", "TOUGH", -4, +4, +1000, 0)
                )
            )
        }
    }

    fun startSecondInnings(state: GameState): GameState {
        latestDelivery3D = null; latestShot3D = null
        val match = state.activeMatch
        if (!match.inningsBreakPending) return state
        val opponent = RealCricketDatabase.getTeamById(match.awayTeamId)
        val userXI = CoachEngine.resolvePlayingXI(state)
        val userBowlers = activeUserBowlers(state)
        val oppXI = opponent.squad.take(11)
        val oppBowlers = getOpponentBowlers(opponent)

        val nextInnNum = match.inningsNumber + 1
        val enforcedFo = match.followOnEnforced && nextInnNum == 3
        val nextMode = if (enforcedFo) match.inningsMode else if (match.inningsMode == InningsMode.BATTING) InningsMode.BOWLING else InningsMode.BATTING
        val nextBat = if (nextMode == InningsMode.BATTING) userXI else oppXI
        val nextBwl = if (nextMode == InningsMode.BATTING) oppBowlers else userBowlers
        val calcTarget = when {
            !match.matchFormat.isRedBall -> match.runs + 1
            nextInnNum == 4 -> {
                val leadT = if (nextMode == InningsMode.BATTING) match.testOppTotal else match.testUserTotal
                val chaseT = if (nextMode == InningsMode.BATTING) match.testUserTotal else match.testOppTotal
                (leadT - chaseT + 1).coerceAtLeast(1)
            }
            else -> 0
        }
        return state.copy(
            activeMatch = match.copy(
                inningsNumber = nextInnNum, inningsMode = nextMode,
                firstInningsRuns = match.runs, firstInningsWickets = match.wickets, firstInningsOvers = match.oversDisplay,
                firstInningsBatting = match.batterScorecard, firstInningsBowling = match.bowlerScorecard,
                target = calcTarget, runs = 0, wickets = 0, ballsBowled = 0, currentOverRuns = 0,
                extras = ExtrasBreakdown(), freeHitActive = false, lastOverBowlerId = "", bouncersThisOver = 0,
                powerSurgeActive = false, powerSurgeUsed = false, powerSurgeOversLeft = 0, odiOneBallSelected = false,
                strikerIndex = 0, nonStrikerIndex = 1.coerceAtMost(nextBat.lastIndex), nextBatterIndex = 2.coerceAtMost(nextBat.lastIndex),
                strikerBallsSettled = 0, nonStrikerBallsSettled = 0, pressureIndex = 32,
                currentPartnershipRuns = 0, currentPartnershipBalls = 0, fallOfWickets = emptyList(),
                followOnAvailable = false, timeoutsLeftUser = if (match.matchFormat.isRedBall) 0 else 1,
                currentBowlerIndex = 0, selectedUserBowlerId = userBowlers.firstOrNull()?.id ?: "",
                batterScorecard = nextBat.map { BatterMatchStats(it.id, it.name) },
                bowlerScorecard = nextBwl.map { BowlerMatchStats(it.id, it.name) },
                wagonShots = emptyList(), hawkEyeHistory = emptyList(),
                tactics = match.tactics.copy(reviewsLeftUser = 2, reviewsLeftOpp = 2, pendingDrs = null, drsOverlayActive = false, lastDrsVerdict = "", testDay = if (match.matchFormat.isRedBall) (match.tactics.testDay + 1).coerceAtMost(5) else match.tactics.testDay),
                inningsBreakPending = false, lastEvent = null, promotedNextBatterId = "",
                lastKeyMoment = KeyMomentAlert.NONE, keyMomentBanner = ""
            )
        )
    }

    fun startSuperOver(state: GameState): GameState {
        val m = state.activeMatch
        if (!m.superOverPending) return state
        val opponent = RealCricketDatabase.getTeamById(m.awayTeamId)
        val userTop3 = CoachEngine.resolvePlayingXI(state).take(3)
        val oppBwl = getOpponentBowlers(opponent)
        return state.copy(
            activeMatch = m.copy(
                isSuperOver = true, superOverRound = m.superOverRound + 1, superOverPending = false,
                inningsBreakPending = false, isFinished = false, inningsNumber = 1, inningsMode = InningsMode.BATTING,
                maxOvers = 1, originalOvers = 1, runs = 0, wickets = 0, ballsBowled = 0, target = 0,
                strikerIndex = 0, nonStrikerIndex = 1.coerceAtMost(userTop3.lastIndex), nextBatterIndex = 2.coerceAtMost(userTop3.lastIndex),
                batterScorecard = userTop3.map { BatterMatchStats(it.id, it.name) },
                bowlerScorecard = oppBwl.map { BowlerMatchStats(it.id, it.name) },
                extras = ExtrasBreakdown(), freeHitActive = false, lastOverBowlerId = "", bouncersThisOver = 0,
                currentPartnershipRuns = 0, currentPartnershipBalls = 0, fallOfWickets = emptyList(),
                wagonShots = emptyList(), lastEvent = null, strikerBallsSettled = 0, nonStrikerBallsSettled = 0, pressureIndex = 88,
                keyMomentBanner = "SUPER OVER ROUND ${m.superOverRound + 1}!"
            )
        )
    }

    private fun pickManOfTheMatch(batters: List<BatterMatchStats>, bowlers: List<BowlerMatchStats>): Pair<String, String> {
        val topBat = batters.maxByOrNull { it.runs * 1.4 + it.sixes * 4 + it.fours * 2 }
        val topBowl = bowlers.maxByOrNull { it.wickets * 28.0 - it.runsConceded * 0.4 }
        return if (topBowl != null && topBowl.wickets * 28.0 >= (topBat?.runs ?: 0) * 1.4 + (topBat?.sixes ?: 0) * 4 && topBowl.wickets > 0) {
            topBowl.playerName to "${topBowl.wickets}/${topBowl.runsConceded} (${topBowl.oversText} ov)"
        } else if (topBat != null) {
            topBat.playerName to "${topBat.runs} (${topBat.balls}) • ${topBat.fours}x4, ${topBat.sixes}x6"
        } else "Match Star" to "Match-winning effort"
    }

    private fun updateSeasonStats(current: List<SeasonPlayerStat>, batter: Player, batCode: String, bowler: Player, bwlCode: String, runs: Int, isWkt: Boolean): List<SeasonPlayerStat> {
        val map = current.associateBy { it.playerId }.toMutableMap()
        val pb = map[batter.id] ?: SeasonPlayerStat(batter.id, batter.name, batCode)
        map[batter.id] = pb.copy(runs = pb.runs + runs, balls = pb.balls + 1)
        val pw = map[bowler.id] ?: SeasonPlayerStat(bowler.id, bowler.name, bwlCode)
        map[bowler.id] = pw.copy(wickets = pw.wickets + if (isWkt) 1 else 0, runsConceded = pw.runsConceded + runs, ballsBowled = pw.ballsBowled + 1)
        return map.values.toList()
    }

    private fun updateRecordsOnInningsEnd(current: RecordsBookState, teamCode: String, runs: Int, batters: List<BatterMatchStats>, bowlers: List<BowlerMatchStats>, seasonTag: String): RecordsBookState {
        var r = current
        if (runs > r.highestTotalScore) r = r.copy(highestTotalScore = runs, highestTotalTeam = teamCode, highestTotalSeason = seasonTag)
        batters.filter { it.runs >= 50 }.minByOrNull { it.balls }?.let { f -> if (f.balls < r.fastestFiftyBalls) r = r.copy(fastestFiftyBalls = f.balls, fastestFiftyHolder = "${f.playerName} ($teamCode)") }
        bowlers.maxWithOrNull(compareBy<BowlerMatchStats> { it.wickets }.thenByDescending { -it.runsConceded })?.let { b ->
            if (b.wickets > r.bestBowlingWkts || (b.wickets == r.bestBowlingWkts && b.runsConceded < r.bestBowlingRuns)) r = r.copy(bestBowlingWkts = b.wickets, bestBowlingRuns = b.runsConceded, bestBowlingHolder = b.playerName)
        }
        return r
    }

    private fun finalizeMatchProgress(
        state: GameState,
        userWon: Boolean,
        isDraw: Boolean,
        userRuns: Int,
        oppRuns: Int,
        userBallsFaced: Int,
        oppBallsFaced: Int,
        resultSummary: String
    ): GameState {
        val match = state.activeMatch
        val winnerId = if (userWon) match.homeTeamId else match.awayTeamId
        var updatedStandings = state.standings
        var updatedAiStats = state.seasonStats
        var newAiSummaries = state.latestAiResults

        if (match.stage == PlayoffStage.LEAGUE) {
            val uRr = if (userBallsFaced <= 0) 0.0 else userRuns / (userBallsFaced / 6.0)
            val oRr = if (oppBallsFaced <= 0) 0.0 else oppRuns / (oppBallsFaced / 6.0)
            val earnedBp = state.activeLeague == LeagueId.SA20 && !isDraw && ((userWon && oRr > 0 && uRr >= 1.25 * oRr) || (!userWon && uRr > 0 && oRr >= 1.25 * uRr))
            updatedStandings = applyMatchToStandings(updatedStandings, match.homeTeamId, match.awayTeamId, userWon, userRuns, oppRuns, match.maxOvers, state.activeLeague, earnedBp, isDraw)
            val (aiSt, aiStats, aiSums) = simulateAiRoundFixtures(updatedStandings, state.seasonStats, setOf(match.homeTeamId, match.awayTeamId), match.maxOvers, state.activeLeague, match.matchFormat.isRedBall, state.customPlayerEdits)
            updatedStandings = aiSt; updatedAiStats = aiStats; newAiSummaries = aiSums
        }

        var updatedFixtures = state.fixtures.map { fx ->
            if (fx.id == match.fixtureId) fx.copy(isCompleted = true, summary = resultSummary, winnerTeamId = if (isDraw) "" else winnerId) else fx
        }
        var trophies = state.trophiesWon; var coachTrophies = state.coach.careerTrophies
        var championBanner = state.lastChampionBanner
        val allLeagueDone = updatedFixtures.filter { it.stage == PlayoffStage.LEAGUE }.all { it.isCompleted }
        val hasPlayoffs = updatedFixtures.any { it.stage != PlayoffStage.LEAGUE }

        if (allLeagueDone && !hasPlayoffs && updatedStandings.size >= 4) {
            val top4 = updatedStandings.take(4)
            val q1H = if (top4.any { it.teamId == state.selectedTeamId }) state.selectedTeamId else top4[0].teamId
            val q1A = top4.first { it.teamId != q1H }.teamId
            val eH = top4.first { it.teamId != q1H && it.teamId != q1A }.teamId
            val eA = top4.last { it.teamId != q1H && it.teamId != q1A }.teamId
            updatedFixtures = updatedFixtures + listOf(
                SeasonFixture("PO_Q1", 7, PlayoffStage.QUALIFIER_1, q1H, q1A),
                SeasonFixture("PO_ELIM", 7, PlayoffStage.ELIMINATOR, eH, eA, true, "${RealCricketDatabase.getTeamById(eH).shortCode} won Eliminator", eH)
            )
        } else if (match.stage == PlayoffStage.QUALIFIER_1) {
            val eW = updatedFixtures.firstOrNull { it.stage == PlayoffStage.ELIMINATOR }?.winnerTeamId ?: updatedStandings.getOrNull(2)?.teamId ?: match.awayTeamId
            if (userWon) {
                val finOpp = if (Random.nextBoolean()) match.awayTeamId else eW
                updatedFixtures = updatedFixtures + listOf(
                    SeasonFixture("PO_Q2", 8, PlayoffStage.QUALIFIER_2, match.awayTeamId, eW, true, "${RealCricketDatabase.getTeamById(finOpp).shortCode} won Qualifier 2", finOpp),
                    SeasonFixture("PO_FINAL", 9, PlayoffStage.FINAL, state.selectedTeamId, finOpp)
                )
            } else {
                updatedFixtures = updatedFixtures + SeasonFixture("PO_Q2", 8, PlayoffStage.QUALIFIER_2, state.selectedTeamId, eW)
            }
        } else if (match.stage == PlayoffStage.QUALIFIER_2) {
            val q1W = updatedFixtures.firstOrNull { it.stage == PlayoffStage.QUALIFIER_1 }?.winnerTeamId ?: updatedStandings.first().teamId
            if (userWon) updatedFixtures = updatedFixtures + SeasonFixture("PO_FINAL", 9, PlayoffStage.FINAL, state.selectedTeamId, q1W)
            else championBanner = "Season ${state.seasonNumber} ended in Qualifier 2 — Start Next Season!"
        } else if (match.stage == PlayoffStage.FINAL) {
            val uc = RealCricketDatabase.getTeamById(state.selectedTeamId)
            val oc = RealCricketDatabase.getTeamById(match.awayTeamId)
            if (userWon) { trophies++; coachTrophies++; championBanner = "CHAMPIONS! Coach ${state.coach.name} led ${uc.name} to the ${state.activeLeague.seasonLabel} Trophy!" }
            else championBanner = "${oc.name} won the ${state.activeLeague.seasonLabel} Final."
        }

        val boardDelta = when {
            match.stage == PlayoffStage.FINAL && userWon -> 22
            userWon -> 4
            isDraw -> 1
            else -> -4
        }
        val repDelta = when {
            match.stage == PlayoffStage.FINAL && userWon -> 10
            userWon -> 2
            else -> -1
        }
        val ticketRev = 0.6 + state.business.stadiumLevel * 0.55
        val spBonus = if (userWon) state.business.sponsorWinBonusCr else 0.0
        val prize = if (match.stage == PlayoffStage.FINAL && userWon) 15.0 else if (userWon) 2.8 else 1.0
        val totalIn = ((ticketRev + spBonus + prize) * 100).roundToInt() / 100.0

        val nextInjuries = state.business.injuredPlayerDays.mapValues { it.value - 1 }.filterValues { it > 0 }.toMutableMap()
        match.playerStamina.entries.firstOrNull { it.value < 45 }?.let { (pid, _) -> if (pid !in nextInjuries && Random.nextDouble() < 0.30) nextInjuries[pid] = Random.nextInt(1, 3) }
        val nextBiz = state.business.copy(
            totalTicketRevenueCr = ((state.business.totalTicketRevenueCr + ticketRev) * 100).roundToInt() / 100.0,
            injuredPlayerDays = nextInjuries,
            financeLog = (listOf("M${state.matchesPlayed + 1}: Ticket ₹${formatCr(ticketRev)}Cr + Sponsor ₹${formatCr(spBonus)}Cr + Prize ₹${formatCr(prize)}Cr") + state.business.financeLog).take(12)
        )

        val oppObj = RealCricketDatabase.getTeamById(match.awayTeamId)
        val h2h = state.records.headToHead.toMutableList()
        val hi = h2h.indexOfFirst { it.opponentId == match.awayTeamId }
        if (hi >= 0) { val r = h2h[hi]; h2h[hi] = r.copy(played = r.played + 1, won = r.won + if (userWon) 1 else 0, lost = r.lost + if (!userWon && !isDraw) 1 else 0) }
        else h2h.add(HeadToHeadRow(match.awayTeamId, oppObj.shortCode, 1, if (userWon) 1 else 0, if (!userWon && !isDraw) 1 else 0))

        val nextHof = state.records.hallOfFame.toMutableList()
        if (match.stage == PlayoffStage.FINAL) {
            val champ = if (userWon) RealCricketDatabase.getTeamById(match.homeTeamId).name else oppObj.name
            val oc = updatedAiStats.maxByOrNull { it.runs }?.let { "${it.playerName} (${it.runs})" } ?: "—"
            val pc = updatedAiStats.maxByOrNull { it.wickets }?.let { "${it.playerName} (${it.wickets})" } ?: "—"
            nextHof.add(0, HallOfFameEntry(state.seasonNumber, state.activeLeague.seasonLabel, champ, oc, pc))
        }

        val nextCoach = state.coach.copy(
            boardConfidence = (state.coach.boardConfidence + boardDelta).coerceIn(5, 100),
            reputation = (state.coach.reputation + repDelta).coerceIn(10, 100),
            tacticalIQ = (state.coach.tacticalIQ + if (userWon) 1 else 0).coerceAtMost(99),
            careerMatches = state.coach.careerMatches + 1,
            careerWins = state.coach.careerWins + if (userWon) 1 else 0,
            careerLosses = state.coach.careerLosses + if (!userWon && !isDraw) 1 else 0,
            careerDraws = state.coach.careerDraws + if (isDraw) 1 else 0,
            careerTrophies = coachTrophies
        )

        val updated = state.copy(
            matchesPlayed = state.matchesPlayed + 1,
            wins = state.wins + if (userWon) 1 else 0,
            trophiesWon = trophies,
            purseCrores = ((state.purseCrores + totalIn) * 100).roundToInt() / 100.0,
            fanBase = state.fanBase + if (userWon) 22000 else 3000,
            business = nextBiz,
            records = state.records.copy(headToHead = h2h, hallOfFame = nextHof.take(15)),
            seasonStats = updatedAiStats,
            standings = updatedStandings,
            fixtures = updatedFixtures,
            teamRankings = CoachEngine.updateTeamRankings(state.teamRankings, match.homeTeamId, match.awayTeamId, userWon),
            latestAiResults = newAiSummaries,
            latestAiRoundNumber = if (newAiSummaries !== state.latestAiResults) state.latestAiRoundNumber + 1 else state.latestAiRoundNumber,
            lastChampionBanner = championBanner,
            coach = nextCoach
        )
        return if (match.stage == PlayoffStage.FINAL || state.matchesPlayed % 3 == 0) {
            updated.copy(jobOffers = CoachEngine.generateJobOffers(updated))
        } else updated
    }

    private fun applyMatchToStandings(current: List<StandingRow>, teamA: String, teamB: String, teamAWon: Boolean, runsA: Int, runsB: Int, overs: Int, leagueId: LeagueId = LeagueId.IPL, bonusEarnedByWinner: Boolean = false, isTie: Boolean = false): List<StandingRow> {
        val marginNrr = ((runsA - runsB).toDouble() / overs.coerceAtLeast(1)) * 0.42
        val baseWinPts = if (leagueId == LeagueId.SA20) 4 else 2
        val tiePts = if (leagueId == LeagueId.SA20) 2 else 1
        val bonusPt = if (leagueId == LeagueId.SA20 && bonusEarnedByWinner && !isTie) 1 else 0
        return current.map { row ->
            when (row.teamId) {
                teamA -> row.copy(played = row.played + 1, won = row.won + if (!isTie && teamAWon) 1 else 0, lost = row.lost + if (!isTie && !teamAWon) 1 else 0, ties = row.ties + if (isTie) 1 else 0, points = row.points + if (isTie) tiePts else if (teamAWon) (baseWinPts + bonusPt) else 0, bonusPoints = row.bonusPoints + if (!isTie && teamAWon) bonusPt else 0, netRunRate = ((row.netRunRate + marginNrr) * 100).roundToInt() / 100.0)
                teamB -> row.copy(played = row.played + 1, won = row.won + if (!isTie && !teamAWon) 1 else 0, lost = row.lost + if (!isTie && teamAWon) 1 else 0, ties = row.ties + if (isTie) 1 else 0, points = row.points + if (isTie) tiePts else if (!teamAWon) (baseWinPts + bonusPt) else 0, bonusPoints = row.bonusPoints + if (!isTie && !teamAWon) bonusPt else 0, netRunRate = ((row.netRunRate - marginNrr) * 100).roundToInt() / 100.0)
                else -> row
            }
        }.sortedWith(compareByDescending<StandingRow> { it.points }.thenByDescending { it.won }.thenByDescending { it.bonusPoints }.thenByDescending { it.netRunRate })
    }

    private fun padSquadTo11(club: TeamClub, edits: Map<String, Player>): List<Player> {
        val edited = club.squad.map { edits[it.id] ?: it }
        if (edited.size >= 11) return edited.take(11)
        val out = edited.toMutableList()
        var idx = 0
        while (out.size < 11) {
            val base = edited[idx % edited.size]
            out.add(base.copy(id = "${base.id}_sub$idx", name = "${base.name} II", batting = (base.batting - 4).coerceAtLeast(30), bowling = (base.bowling - 4).coerceAtLeast(30)))
            idx++
        }
        return out
    }

    private fun simulateAiRoundFixtures(standings: List<StandingRow>, currentStats: List<SeasonPlayerStat>, excludeIds: Set<String>, maxOvers: Int, leagueId: LeagueId, isTest: Boolean, customEdits: Map<String, Player>): Triple<List<StandingRow>, List<SeasonPlayerStat>, List<String>> {
        val others = standings.map { it.teamId }.filter { it !in excludeIds }.shuffled()
        var st = standings
        val statMap = currentStats.associateBy { it.playerId }.toMutableMap()
        val summaries = mutableListOf<String>()

        var i = 0
        while (i + 1 < others.size) {
            val clubA = RealCricketDatabase.getTeamById(others[i])
            val clubB = RealCricketDatabase.getTeamById(others[i + 1])
            val xiA = padSquadTo11(clubA, customEdits)
            val xiB = padSquadTo11(clubB, customEdits)
            val outcome: AiFixtureOutcome = NativePhysicsBridge.simulateAiFixture(
                batA = xiA.map { it.batting }.toIntArray(), bwlA = xiA.map { it.bowling }.toIntArray(), paceA = xiA.map { if (it.role == PlayerRole.SPIN_BOWLER) 0 else 1 }.toIntArray(),
                batB = xiB.map { it.batting }.toIntArray(), bwlB = xiB.map { it.bowling }.toIntArray(), paceB = xiB.map { if (it.role == PlayerRole.SPIN_BOWLER) 0 else 1 }.toIntArray(),
                maxOvers = maxOvers, pitchType = PitchType.entries.random().ordinal, weather = WeatherCondition.entries.random().ordinal,
                isSa20 = leagueId == LeagueId.SA20, isTest = isTest, seed = System.nanoTime() xor (i.toLong() * 0x517CC1B727220A95L)
            )
            fun mergeTeam(xi: List<Player>, code: String, br: IntArray, bb: IntArray, bw: IntArray, brc: IntArray, bbc: IntArray) {
                for (k in 0 until 11) {
                    val pl = xi[k]
                    if (pl.id.contains("_sub")) continue
                    val prev = statMap[pl.id] ?: SeasonPlayerStat(pl.id, pl.name, code)
                    statMap[pl.id] = prev.copy(runs = prev.runs + br[k], balls = prev.balls + bb[k], wickets = prev.wickets + bw[k], runsConceded = prev.runsConceded + brc[k], ballsBowled = prev.ballsBowled + bbc[k])
                }
            }
            mergeTeam(xiA, clubA.shortCode, outcome.aBatRuns, outcome.aBatBalls, outcome.aBwlWkts, outcome.aBwlRuns, outcome.aBwlBalls)
            mergeTeam(xiB, clubB.shortCode, outcome.bBatRuns, outcome.bBatBalls, outcome.bBwlWkts, outcome.bBwlRuns, outcome.bBwlBalls)

            val isTie = outcome.winner == 2
            val aWon = outcome.winner == 0
            st = applyMatchToStandings(st, clubA.id, clubB.id, aWon, outcome.runsA, outcome.runsB, maxOvers, leagueId, outcome.bonusPointWinner, isTie)
            val tbA = (0 until 11).maxByOrNull { outcome.aBatRuns[it] } ?: 0
            val tbB = (0 until 11).maxByOrNull { outcome.bBatRuns[it] } ?: 0
            val topStr = if (outcome.aBatRuns[tbA] >= outcome.bBatRuns[tbB]) "${xiA[tbA].name.substringAfterLast(" ")} ${outcome.aBatRuns[tbA]}(${outcome.aBatBalls[tbA]})" else "${xiB[tbB].name.substringAfterLast(" ")} ${outcome.bBatRuns[tbB]}(${outcome.bBatBalls[tbB]})"
            val ovA = "${outcome.ballsA / 6}.${outcome.ballsA % 6}"; val ovB = "${outcome.ballsB / 6}.${outcome.ballsB % 6}"
            val bp = if (outcome.bonusPointWinner) " [BP]" else ""
            summaries.add(
                when {
                    isTie -> "${clubA.shortCode} ${outcome.runsA}/${outcome.wktsA} tied ${clubB.shortCode} ${outcome.runsB}/${outcome.wktsB} • $topStr"
                    aWon -> "${clubA.shortCode} ${outcome.runsA}/${outcome.wktsA}($ovA) def. ${clubB.shortCode} ${outcome.runsB}/${outcome.wktsB}($ovB)$bp • $topStr"
                    else -> "${clubB.shortCode} ${outcome.runsB}/${outcome.wktsB}($ovB) def. ${clubA.shortCode} ${outcome.runsA}/${outcome.wktsA}($ovA)$bp • $topStr"
                }
            )
            i += 2
        }
        return Triple(st, statMap.values.toList(), summaries)
    }

    fun simulateAiRoundStandalone(state: GameState): GameState {
        val (st, stats, sums) = simulateAiRoundFixtures(state.standings, state.seasonStats, emptySet(), state.selectedOversPerMatch, state.activeLeague, state.selectedFormat.isRedBall, state.customPlayerEdits)
        return state.copy(standings = st, seasonStats = stats, latestAiResults = sums, latestAiRoundNumber = state.latestAiRoundNumber + 1)
    }

    private fun formatCr(v: Double): String = String.format(Locale.US, "%.1f", v)
}
