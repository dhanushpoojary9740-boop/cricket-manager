package com.cricketmanager.engine

import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.nativeengine.AiFixtureOutcome
import com.cricketmanager.nativeengine.MonteCarloForecast
import com.cricketmanager.nativeengine.NativePhysicsBridge
import com.cricketmanager.nativeengine.ShotTrajectory3D
import com.cricketmanager.nativeengine.SolvedDelivery3D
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
import com.cricketmanager.model.ExtrasBreakdown
import com.cricketmanager.model.FallOfWicket
import com.cricketmanager.model.InningsArchive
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

    @Volatile var latestDelivery3D: SolvedDelivery3D? = null
    @Volatile var latestShot3D: ShotTrajectory3D? = null

    fun forecastMatch(state: GameState, iterations: Int = 1500): MonteCarloForecast {
        val m = state.activeMatch
        val isUserBat = m.inningsMode == InningsMode.BATTING
        val home = RealCricketDatabase.getTeamById(m.homeTeamId)
        val away = RealCricketDatabase.getTeamById(m.awayTeamId)
        val batSkill = if (isUserBat) home.teamRating else away.teamRating
        val bwlSkill = if (isUserBat) away.teamRating else home.teamRating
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
        val xi = activeBattingOrder(state).take(11)
        val activeNames = xi.map { it.name }.toSet()
        val overseasInXi = xi.count { it.isOverseas }
        val mustBeIndian = state.activeLeague == LeagueId.IPL && overseasInXi >= 4
        return RealCricketDatabase.superstarAuctionPool
            .filter { it.name !in activeNames && (!mustBeIndian || !it.isOverseas) }
            .take(5)
    }

    fun getConcussionSubCandidates(state: GameState): List<Player> {
        val activeNames = activeBattingOrder(state).take(11).map { it.name }.toSet()
        return RealCricketDatabase.superstarAuctionPool
            .filter { it.name !in activeNames }
            .take(4)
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

        latestDelivery3D = null
        latestShot3D = null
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
            selectedPlayingXiIds = userLineup.take(11).map { it.id },
            nominatedConcussionSubId = RealCricketDatabase.superstarAuctionPool.firstOrNull { p -> userLineup.none { it.name == p.name } }?.id ?: "",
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
        val userClub = RealCricketDatabase.getTeamById(match.homeTeamId)
        val refreshed = createFreshMatch(
            state = state,
            forcedOpponentId = match.awayTeamId,
            fixtureId = match.fixtureId,
            stage = match.stage,
            userBatsFirst = batFirst
        )
        return state.copy(
            activeMatch = refreshed.copy(
                tossCompleted = true,
                tossResultText = "${userClub.shortCode} elected to ${if (batFirst) "BAT" else "BOWL"} first."
            )
        )
    }

    fun canBowlerBowlNow(match: MatchState, bowlerId: String): Boolean {
        if (bowlerId == match.lastOverBowlerId && match.ballsBowled % 6 == 0 && match.ballsBowled > 0) return false
        val stats = match.bowlerScorecard.firstOrNull { it.playerId == bowlerId }
        val oversBowled = (stats?.balls ?: 0) / 6
        return oversBowled < match.maxOversPerBowler
    }

    fun selectUserBowler(state: GameState, bowlerId: String): GameState {
        val match = state.activeMatch
        if (match.inningsMode != InningsMode.BOWLING) return state
        // Enforce consecutive-over & max-overs quota rules
        if (!canBowlerBowlNow(match, bowlerId)) return state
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
        val bowlingCode = RealCricketDatabase.getTeamById(match.awayTeamId).shortCode
        val hist = match.testInningsHistory + TestInningsSummary(match.inningsNumber, battingCode, match.runs, match.wickets, match.oversDisplay, declared = true)
        val arch = InningsArchive(
            inningsNumber = match.inningsNumber,
            battingTeamCode = battingCode,
            bowlingTeamCode = bowlingCode,
            runs = match.runs,
            wickets = match.wickets,
            oversText = match.oversDisplay,
            declared = true,
            extras = match.extras,
            battingCard = match.batterScorecard,
            bowlingCard = match.bowlerScorecard,
            fallOfWickets = match.fallOfWickets
        )
        return state.copy(
            activeMatch = match.copy(
                inningsBreakPending = true,
                testInningsHistory = hist,
                inningsArchives = match.inningsArchives + arch,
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

        val homeTeam = RealCricketDatabase.getTeamById(match.homeTeamId)
        val awayTeam = RealCricketDatabase.getTeamById(match.awayTeamId)
        val bowlingTeamSquad = if (isUserBatting) awayTeam.squad else battingLineup
        val wicketKeeper = bowlingTeamSquad.firstOrNull { it.role == PlayerRole.WICKET_KEEPER } ?: bowlingTeamSquad.first()
        val randomFielder = bowlingTeamSquad.filter { it.id != bowler.id }.randomOrNull() ?: wicketKeeper

        val batStamina = match.playerStamina[striker.id] ?: 92
        val bwlStamina = match.playerStamina[bowler.id] ?: 92
        val batForm = match.playerForm[striker.id] ?: FormState.STEADY
        val bwlForm = match.playerForm[bowler.id] ?: FormState.STEADY

        val fatiguePenaltyBwl = if (bwlStamina < 50) -7 else if (bwlStamina < 70) -3 else 0
        val fatiguePenaltyBat = if (batStamina < 45) -4 else 0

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

        // Powerplay / Power Surge dynamic fielding restriction
        val isFieldRestricted = match.powerSurgeActive ||
            (match.leagueId == LeagueId.BBL && match.ballsBowled < 4 * 6 && !match.matchFormat.isRedBall) ||
            (match.maxOvers >= 50 && match.ballsBowled < 10 * 6 && !match.matchFormat.isRedBall) ||
            (match.maxOvers in 20..49 && match.ballsBowled < 6 * 6 && !match.matchFormat.isRedBall) ||
            (match.maxOvers < 20 && match.ballsBowled < 2 * 6 && !match.matchFormat.isRedBall) ||
            match.overRatePenaltyActive
        val fieldPreset = if (isFieldRestricted && tactics.fieldPreset == FieldPreset.DEATH_SPREAD) FieldPreset.POWERPLAY_RING else tactics.fieldPreset

        val tacticalLineEdge = if (!isUserBatting) tactics.bowlingLine.edgeBoost else 1.0
        val tacticalLengthWkt = if (!isUserBatting) tactics.bowlingLength.wicketBoost else 1.0
        val tacticalLengthBdy = if (!isUserBatting) tactics.bowlingLength.boundaryRisk else 1.0
        val dewSpinPenalty = if (tactics.weather == WeatherCondition.HUMID_DEW && !isPace && match.inningsNumber == 2) 1.18 else 1.0
        val overcastSwingBoost = if (tactics.weather == WeatherCondition.OVERCAST && isPace) 1.16 else 1.0
        val surgeBatBoost = if (match.powerSurgeActive) 1.24 else 1.0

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
            seed = System.nanoTime() xor (match.animationSeq * 6364136223846793005L)
        )
        latestDelivery3D = solvedDelivery
        val pitchX = solvedDelivery.pitchXNorm
        val pitchY = solvedDelivery.pitchYNorm
        val swingOffset = solvedDelivery.swingOffsetNorm

        val angleDeg = (direction.angleMinDeg + Random.nextFloat() * (direction.angleMaxDeg - direction.angleMinDeg)) % 360f
        val angleRad = (angleDeg * PI / 180.0).toFloat()
        val projectedX = cos(angleRad) * 0.65f
        val projectedY = sin(angleRad) * 0.65f
        val nearestFielderDist = fieldPreset.dots.minOfOrNull { hypot(it.x - projectedX, it.y - projectedY) } ?: 1f
        val stoppedByFielder = nearestFielderDist < 0.20f

        // Check format bouncer limit BEFORE resolving delivery!
        val isBouncerDelivery = isPace && (delivery == DeliveryType.BOUNCER || tactics.bowlingLength == BowlingLength.SHORT)
        val nextBouncersThisOver = if (isBouncerDelivery) match.bouncersThisOver + 1 else match.bouncersThisOver
        val excessiveBouncerNb = isBouncerDelivery && nextBouncersThisOver > match.maxBouncersPerOver

        // Extra delivery check (Wide or No-Ball — does NOT consume a legal ball!)
        val wideRoll = Random.nextDouble()
        val nbRoll = Random.nextDouble()
        val isWide = !excessiveBouncerNb && wideRoll < (if (bwlStamina < 60) 0.065 else 0.036)
        val isNoBall = excessiveBouncerNb || (!isWide && nbRoll < (if (isPace) 0.018 else 0.008))

        val isFreeHitNow = match.freeHitActive
        var nextFreeHit = isFreeHitNow
        var runsAdded = 0
        var batterRuns = 0
        var bowlerRuns = 0
        var extraByes = 0
        var extraLegByes = 0
        var extraWides = 0
        var extraNoBalls = 0
        var extraPenalty = 0
        var isLegalBall = true
        var isExtra = false
        var extraTag = ""
        var wicketFell = false
        var creditBowlerWicket = false
        var howOutText = ""
        var distanceRatio = 0.20f
        var commentary: String

        if (isWide) {
            isLegalBall = false
            isExtra = true
            extraTag = "WD"
            extraWides = if (Random.nextDouble() < 0.10) 2 else 1
            runsAdded = extraWides
            bowlerRuns = extraWides
            distanceRatio = 0.12f
            commentary = if (extraWides > 1) {
                "WIDE + 1! ${bowler.name} sprays it down leg past ${wicketKeeper.name} (2 wides)!"
            } else {
                "WIDE! ${bowler.name} drifts outside the guideline — extra ball to be bowled."
            }
        } else if (isNoBall) {
            isLegalBall = false
            isExtra = true
            extraTag = "NB"
            extraNoBalls = 1
            val batHitOffNb = if (Random.nextDouble() < 0.35) (listOf(0, 1, 4, 6).random()) else 0
            batterRuns = batHitOffNb
            runsAdded = 1 + batHitOffNb
            bowlerRuns = 1 + batHitOffNb
            nextFreeHit = !match.matchFormat.isRedBall
            distanceRatio = if (batHitOffNb >= 4) 0.90f else 0.18f
            commentary = when {
                excessiveBouncerNb -> "NO-BALL! Excessive bouncer (${nextBouncersThisOver}/${match.maxBouncersPerOver} limit exceeded) by ${bowler.name}!${if (nextFreeHit) " FREE HIT!" else ""}"
                batHitOffNb == 6 -> "NO-BALL + SIX! ${striker.name} smashes ${bowler.name} out of the ground!${if (nextFreeHit) " FREE HIT stays!" else ""}"
                batHitOffNb == 4 -> "NO-BALL + FOUR! ${striker.name} punishes the overstep!${if (nextFreeHit) " FREE HIT next!" else ""}"
                else -> "NO-BALL! ${bowler.name} oversteps the popping crease (+1 run).${if (nextFreeHit) " FREE HIT coming up!" else ""}"
            }
        } else {
            // Legal delivery! Reset Free Hit flag after this ball finishes
            nextFreeHit = false
            val byeRoll = Random.nextDouble()
            if (byeRoll < 0.022) {
                isExtra = true
                extraTag = "LB"
                extraLegByes = if (Random.nextDouble() < 0.25) 4 else 1
                runsAdded = extraLegByes
                distanceRatio = if (extraLegByes == 4) 0.85f else 0.32f
                commentary = "${extraLegByes} LEG-BYE(S)! Deflects off the pad of ${striker.name} (not charged to ${bowler.name})."
            } else if (byeRoll < 0.036) {
                isExtra = true
                extraTag = "B"
                extraByes = if (Random.nextDouble() < 0.20) 4 else 1
                runsAdded = extraByes
                distanceRatio = if (extraByes == 4) 0.85f else 0.30f
                commentary = "${extraByes} BYE(S)! Beats bat and ${wicketKeeper.name} behind the stumps."
            } else {
                val wicketChance = ((0.056 - skillGap * 0.042).coerceIn(0.015, 0.16)) *
                    aggression.wicketRisk * timingGrade.wicketMultiplier * delivery.wicketBoost *
                    fieldPreset.wicketBoost * tacticalLineEdge * tacticalLengthWkt * overcastSwingBoost
                val sixChance = ((0.068 + skillGap * 0.065).coerceIn(0.02, 0.24)) *
                    aggression.boundaryBoost * timingGrade.boundaryMultiplier * delivery.boundaryRisk *
                    tacticalLengthBdy * dewSpinPenalty * surgeBatBoost
                val fourChance = (((0.135 + skillGap * 0.072).coerceIn(0.05, 0.30)) *
                    aggression.boundaryBoost * timingGrade.boundaryMultiplier * delivery.boundaryRisk *
                    tacticalLengthBdy * dewSpinPenalty * surgeBatBoost) / fieldPreset.boundarySaveBoost
                val doubleChance = 0.14
                val singleChance = (0.34 * aggression.dotReduction * fieldPreset.singleLimit).coerceIn(0.18, 0.44)
                val roll = Random.nextDouble()

                when {
                    roll < wicketChance -> {
                        // FREE HIT protection: can only be out Run Out!
                        val dRoll = Random.nextDouble()
                        if (isFreeHitNow && dRoll < 0.90) {
                            batterRuns = if (Random.nextDouble() < 0.45) 1 else 0
                            runsAdded = batterRuns
                            bowlerRuns = batterRuns
                            distanceRatio = 0.34f
                            commentary = "FREE HIT! ${striker.name} escapes — cannot be out ${if (dRoll < 0.45) "caught" else "bowled"} on a Free Hit!"
                        } else {
                            wicketFell = true
                            distanceRatio = 0.20f
                            val dismissalRoll = if (isFreeHitNow) 0.95 else Random.nextDouble()
                            when {
                                dismissalRoll < 0.24 -> {
                                    creditBowlerWicket = true
                                    howOutText = "b ${bowler.name.substringAfterLast(" ")}"
                                    commentary = "TIMBER! ${bowler.name}'s ${delivery.label} crashes into off stump!"
                                }
                                dismissalRoll < 0.58 -> {
                                    creditBowlerWicket = true
                                    howOutText = "c ${randomFielder.name.substringAfterLast(" ")} b ${bowler.name.substringAfterLast(" ")}"
                                    val catchNote = if (Random.nextDouble() < 0.18) " (single airborne touch inside the rope — clean under 2026 Law!)" else ""
                                    commentary = "CAUGHT! ${striker.name} picked out ${randomFielder.name} in ${fieldPreset.label}$catchNote!"
                                }
                                dismissalRoll < 0.72 -> {
                                    creditBowlerWicket = true
                                    howOutText = "lbw b ${bowler.name.substringAfterLast(" ")}"
                                    commentary = "LBW! ${striker.name} trapped dead in front by ${bowler.name}!"
                                }
                                dismissalRoll < 0.80 -> {
                                    creditBowlerWicket = true
                                    howOutText = "c & b ${bowler.name.substringAfterLast(" ")}"
                                    commentary = "CAUGHT & BOWLED! Sharp return grab by ${bowler.name}!"
                                }
                                dismissalRoll < 0.88 && !isPace -> {
                                    creditBowlerWicket = true
                                    howOutText = "st †${wicketKeeper.name.substringAfterLast(" ")} b ${bowler.name.substringAfterLast(" ")}"
                                    commentary = "STUMPED! Lightning glovework by ${wicketKeeper.name} off ${bowler.name}!"
                                }
                                dismissalRoll < 0.91 -> {
                                    creditBowlerWicket = true
                                    howOutText = "hit wkt b ${bowler.name.substringAfterLast(" ")}"
                                    commentary = "HIT WICKET! ${striker.name} steps onto the stumps!"
                                }
                                else -> {
                                    creditBowlerWicket = false
                                    howOutText = "run out (${randomFielder.name.substringAfterLast(" ")})"
                                    commentary = "RUN OUT! Direct hit from ${randomFielder.name} catches ${striker.name} short!"
                                }
                            }
                        }
                    }
                    roll < wicketChance + sixChance -> {
                        batterRuns = 6
                        runsAdded = 6
                        bowlerRuns = 6
                        distanceRatio = 1.0f
                        commentary = "MASSIVE SIX! ${striker.name} launches ${bowler.name} over ${direction.label.lowercase()} — clears the ${fieldPreset.shortLabel}!"
                    }
                    roll < wicketChance + sixChance + fourChance -> {
                        if (stoppedByFielder && Random.nextDouble() < 0.45) {
                            batterRuns = 1
                            runsAdded = 1
                            bowlerRuns = 1
                            distanceRatio = 0.46f
                            commentary = "SAVED! Diving stop by ${randomFielder.name} cuts off a certain four — just 1!"
                        } else {
                            batterRuns = 4
                            runsAdded = 4
                            bowlerRuns = 4
                            distanceRatio = 0.88f
                            commentary = "CRACKING FOUR! ${striker.name} pierces the ${fieldPreset.shortLabel} gap off ${bowler.name}!"
                        }
                    }
                    roll < wicketChance + sixChance + fourChance + doubleChance -> {
                        val isOverthrow = Random.nextDouble() < 0.04
                        batterRuns = if (isOverthrow) 5 else if (stoppedByFielder) 1 else 2
                        runsAdded = batterRuns
                        bowlerRuns = batterRuns
                        distanceRatio = if (isOverthrow) 0.82f else if (stoppedByFielder) 0.40f else 0.56f
                        commentary = if (isOverthrow) "OVERTHROW! Wild shy at the stumps races away for 4 bonus runs (5 total)!" else if (stoppedByFielder) "Sharp fielding keeps it to a single." else "Good running into the deep for two."
                    }
                    roll < wicketChance + sixChance + fourChance + doubleChance + singleChance -> {
                        batterRuns = 1
                        runsAdded = 1
                        bowlerRuns = 1
                        distanceRatio = 0.40f
                        commentary = "Smart single rotated by ${striker.name} off ${bowler.name}."
                    }
                    else -> {
                        distanceRatio = 0.20f
                        commentary = "Dot ball! Tight ${delivery.label} from ${bowler.name} at ${String.format(Locale.US, "%.1f", speedKmh)} km/h."
                    }
                }
            }
        }

        val nextBallNum = if (isLegalBall) match.ballsBowled + 1 else match.ballsBowled
        val displayOverNum = if (isLegalBall) nextBallNum else match.ballsBowled + 1
        val overLabel = "${(displayOverNum - 1) / 6}.${(displayOverNum - 1) % 6 + 1}" + (if (!isLegalBall) "*" else "")
        val isOverEnd = isLegalBall && nextBallNum > 0 && nextBallNum % 6 == 0

        // Stop Clock 60-second rule (all 3 formats; Tests reset warnings every 80 overs!)
        var nextStopClockWarnings = match.stopClockWarnings
        var stopClockNote = ""
        if (isOverEnd) {
            if (match.matchFormat.isRedBall && nextBallNum % (80 * 6) == 0) {
                nextStopClockWarnings = 0
            }
            if (Random.nextDouble() < 0.05) {
                if (nextStopClockWarnings < 2) {
                    nextStopClockWarnings += 1
                    stopClockNote = " [STOP-CLOCK WARNING $nextStopClockWarnings/2]"
                } else {
                    extraPenalty += 5
                    runsAdded += 5
                    stopClockNote = " [STOP-CLOCK: +5 PENALTY RUNS!]"
                }
            }
        }

        // Solve 3D post-bat shot arc via C++20 RK4 (for real carry distance in meters + 3D GLSL trail)
        val shotSpeedKmh = when {
            batterRuns == 6 -> 134f + Random.nextFloat() * 22f
            batterRuns == 4 -> 112f + Random.nextFloat() * 18f
            batterRuns == 2 -> 78f + Random.nextFloat() * 14f
            batterRuns == 1 -> 58f + Random.nextFloat() * 12f
            else -> 36f
        }
        val shotLaunchDeg = when {
            batterRuns == 6 -> 27f + Random.nextFloat() * 11f
            batterRuns == 4 -> 9f + Random.nextFloat() * 8f
            batterRuns > 0 -> 14f + Random.nextFloat() * 10f
            else -> 6f
        }
        val solvedShot = if (!isWide && !wicketFell && batterRuns > 0) {
            NativePhysicsBridge.solveShot(
                speedKmh = shotSpeedKmh,
                launchDeg = shotLaunchDeg,
                azimuthDeg = angleDeg,
                spinRpm = if (batterRuns == 6) -240f else 80f,
                weather = tactics.weather.ordinal
            )
        } else null
        latestShot3D = solvedShot
        val shotCarryM = solvedShot?.carryMeters ?: 0f
        val shotApexM = solvedShot?.apexMeters ?: 0f

        if (batterRuns == 6 && shotCarryM > 10f) {
            commentary = "MASSIVE ${String.format(Locale.US, "%.1f", shotCarryM)}m SIX! ${striker.name} launches ${bowler.name} over ${direction.label.lowercase()} (apex ${String.format(Locale.US, "%.1f", shotApexM)}m)!"
        }

        val impactNote = when {
            isWide -> "WIDE BALL (+1)"
            isNoBall -> "NO-BALL (+1)"
            wicketFell -> "HITTING STUMPS (OUT)"
            abs(pitchX + swingOffset) < 0.25f -> "IN LINE WITH STUMPS"
            pitchX + swingOffset < 0f -> "MOVING OUTSIDE OFF"
            else -> "DRIFTING DOWN LEG"
        }

        // DRS Review prompt only for LBW/Caught-Behind/Edge wickets or close LBW shouts (not Run Outs or Free Hits!)
        val drsEligibleWicket = wicketFell && (howOutText.startsWith("lbw") || howOutText.startsWith("c "))
        var newPendingDrs: DrsPendingReview? = null
        if (drsEligibleWicket && isUserBatting && tactics.reviewsLeftUser > 0 && Random.nextDouble() < 0.42) {
            val hitCode = solvedDelivery.hittingStumps // 1=hitting, 2=clipping(UC), 0=missing
            val isMissing = hitCode == 0 || !solvedDelivery.pitchingInline
            val umpCall = hitCode == 2
            val finalOut = !isMissing
            newPendingDrs = DrsPendingReview(
                id = match.animationSeq + 1L,
                batterName = striker.name,
                bowlerName = bowler.name,
                deliveryLabel = delivery.label,
                isUserReviewing = true,
                originalDecisionOut = true,
                pitchingLabel = if (solvedDelivery.pitchingInline) "IN LINE" else if (solvedDelivery.bounceX < 0f) "OUTSIDE OFF" else "OUTSIDE LEG",
                impactLabel = if (solvedDelivery.impactInline) "IN LINE" else if (umpCall) "UMPIRE'S CALL" else "OUTSIDE",
                wicketsLabel = when (hitCode) { 1 -> "HITTING STUMPS"; 2 -> "CLIPPING (U.C.)"; else -> "MISSING STUMPS" },
                finalOut = finalOut,
                isUmpiresCall = umpCall,
                countdownSec = 15,
                pitchXNorm = pitchX,
                pitchYNorm = pitchY,
                swingOffsetNorm = swingOffset,
                speedKmh = speedKmh
            )
        } else if (!wicketFell && isLegalBall && !isExtra && !isUserBatting && tactics.reviewsLeftUser > 0 && batterRuns == 0 && abs(pitchX) < 0.28f && Random.nextDouble() < 0.14) {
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
            commentary = commentary + stopClockNote,
            deliveryLabel = delivery.label,
            timingLabel = displayTimingLabel,
            pitchXNorm = pitchX,
            pitchYNorm = pitchY,
            swingOffsetNorm = swingOffset,
            isUserBatting = isUserBatting,
            isExtra = isExtra,
            isLegalBall = isLegalBall,
            extraTag = extraTag,
            isFreeHitDelivery = isFreeHitNow,
            carryMeters = shotCarryM,
            apexMeters = shotApexM,
            deviationDeg = solvedDelivery.deviationDeg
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

        // Batting scorecard: Wides don't count as ball faced; Byes/LegByes count as ball faced with 0 batter runs
        val updatedBatCard = match.batterScorecard.map { row ->
            if (row.playerId == striker.id) {
                row.copy(
                    runs = row.runs + batterRuns,
                    balls = row.balls + if (!isWide) 1 else 0,
                    fours = row.fours + if (batterRuns == 4) 1 else 0,
                    sixes = row.sixes + if (batterRuns == 6) 1 else 0,
                    isOut = wicketFell,
                    howOut = if (wicketFell) howOutText else row.howOut
                )
            } else row
        }

        val overRunsTotal = match.currentOverRuns + runsAdded
        val maidenAwarded = isOverEnd && (match.currentOverRuns + bowlerRuns) == 0

        val baseBowlCard = if (match.bowlerScorecard.any { it.playerId == bowler.id }) {
            match.bowlerScorecard
        } else {
            match.bowlerScorecard + BowlerMatchStats(bowler.id, bowler.name)
        }
        val updatedBowlCard = baseBowlCard.map { row ->
            if (row.playerId == bowler.id) {
                row.copy(
                    balls = row.balls + if (isLegalBall) 1 else 0,
                    runsConceded = row.runsConceded + bowlerRuns,
                    wickets = row.wickets + if (creditBowlerWicket) 1 else 0,
                    maidens = row.maidens + if (maidenAwarded) 1 else 0,
                    wides = row.wides + if (isWide) 1 else 0,
                    noBalls = row.noBalls + if (isNoBall) 1 else 0
                )
            } else row
        }

        val nextExtras = match.extras.copy(
            byes = match.extras.byes + extraByes,
            legByes = match.extras.legByes + extraLegByes,
            wides = match.extras.wides + extraWides,
            noBalls = match.extras.noBalls + extraNoBalls,
            penalty = match.extras.penalty + extraPenalty
        )

        // Power Surge countdown
        val nextSurgeOversLeft = if (isOverEnd && match.powerSurgeActive) (match.powerSurgeOversLeft - 1).coerceAtLeast(0) else match.powerSurgeOversLeft
        val nextSurgeActive = match.powerSurgeActive && nextSurgeOversLeft > 0

        // Over-rate penalty (BBL: 2 outside; ICC/IPL: 4 outside)
        val bblPenaltyTriggered = !match.matchFormat.isRedBall && !match.isSuperOver && match.maxOvers >= 5 && isOverEnd && nextBallNum >= (match.maxOvers * 6 * 0.72).toInt() && !match.overRatePenaltyActive && Random.nextDouble() < 0.08
        val nextOverRatePenalty = match.overRatePenaltyActive || bblPenaltyTriggered
        val nextFieldPreset = if (nextOverRatePenalty || nextSurgeActive) FieldPreset.POWERPLAY_RING else tactics.fieldPreset

        // Live rain interruption & DLS revised target
        var nextMaxOvers = match.maxOvers
        var nextTarget = match.target
        var nextRain = match.rainInterrupted
        var nextRainSummary = match.rainSummary
        var nextDls = match.dlsApplied
        if (!match.matchFormat.isRedBall && !match.isSuperOver && !match.rainInterrupted && match.maxOvers >= 5 && match.inningsNumber == 2 && isOverEnd && Random.nextDouble() < 0.08) {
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

        val nextPartRuns = if (wicketFell) 0 else match.currentPartnershipRuns + runsAdded
        val nextPartBalls = if (wicketFell) 0 else match.currentPartnershipBalls + if (!isWide) 1 else 0
        val updatedFow = if (wicketFell) {
            match.fallOfWickets + FallOfWicket(
                wicketNumber = match.wickets + 1,
                runs = match.runs + runsAdded,
                overText = overLabel,
                batterName = striker.name
            )
        } else match.fallOfWickets

        val prevOvers1 = match.overHistoryInn1
        val prevOvers2 = match.overHistoryInn2
        val currentOverNum = nextBallNum / 6
        val updatedWicketsInThisOver = (if (wicketFell) 1 else 0) + match.log.take(5).count { it.isWicket && it.overText.startsWith("${currentOverNum - 1}.") }
        val newOverObj = OverSummary(
            overNumber = currentOverNum,
            runsInOver = overRunsTotal,
            cumulativeRuns = match.runs + runsAdded,
            wicketsInOver = updatedWicketsInThisOver
        )
        val nextOvers1 = if (isOverEnd && match.inningsNumber == 1) prevOvers1 + newOverObj else prevOvers1
        val nextOvers2 = if (isOverEnd && match.inningsNumber == 2) prevOvers2 + newOverObj else prevOvers2

        val updatedStamina = match.playerStamina.toMutableMap()
        if (isLegalBall) updatedStamina[striker.id] = ((updatedStamina[striker.id] ?: 92) - 1).coerceAtLeast(35)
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
        } else if ((batterRuns + extraByes + extraLegByes) % 2 == 1) {
            val tmp = nextStriker
            nextStriker = nextNonStriker
            nextNonStriker = tmp
        }

        var nextBowlerIdx = match.currentBowlerIndex
        var nextSelectedUserBowler = match.selectedUserBowlerId
        var nextLastOverBowlerId = match.lastOverBowlerId
        if (isOverEnd) {
            nextLastOverBowlerId = bowler.id
            val tmp = nextStriker
            nextStriker = nextNonStriker
            nextNonStriker = tmp
            // Pick next eligible bowler respecting maxOversPerBowler & no consecutive overs!
            val eligibleNext = bowlingLineup.filter { cand ->
                cand.id != bowler.id && ((updatedBowlCard.firstOrNull { it.playerId == cand.id }?.balls ?: 0) / 6) < match.maxOversPerBowler
            }
            val chosenNext = eligibleNext.firstOrNull() ?: bowlingLineup.firstOrNull { it.id != bowler.id } ?: bowler
            nextBowlerIdx = bowlingLineup.indexOfFirst { it.id == chosenNext.id }.coerceAtLeast(0)
            if (!isUserBatting) {
                nextSelectedUserBowler = chosenNext.id
            }
        }

        val battingTeamCode = if (isUserBatting) homeTeam.shortCode else awayTeam.shortCode
        val bowlingTeamCode = if (isUserBatting) awayTeam.shortCode else homeTeam.shortCode
        val updatedSeasonStats = if (!isWide) {
            updateSeasonStats(
                current = state.seasonStats,
                batter = striker,
                batterTeamCode = battingTeamCode,
                bowler = bowler,
                bowlerTeamCode = bowlingTeamCode,
                runs = batterRuns,
                isWicket = creditBowlerWicket
            )
        } else state.seasonStats

        val heroBatRow = updatedBatCard.firstOrNull { it.playerId == state.careerPlayer.id }
        val updatedCareerPlayer = state.careerPlayer.copy(
            careerRuns = state.careerPlayer.careerRuns + if (isUserBatting && striker.id == state.careerPlayer.id) batterRuns else 0,
            careerBalls = state.careerPlayer.careerBalls + if (isUserBatting && striker.id == state.careerPlayer.id && !isWide) 1 else 0,
            careerFours = state.careerPlayer.careerFours + if (isUserBatting && striker.id == state.careerPlayer.id && batterRuns == 4) 1 else 0,
            careerSixes = state.careerPlayer.careerSixes + if (isUserBatting && striker.id == state.careerPlayer.id && batterRuns == 6) 1 else 0,
            highScore = if (isUserBatting && heroBatRow != null) maxOf(state.careerPlayer.highScore, heroBatRow.runs) else state.careerPlayer.highScore,
            careerWickets = state.careerPlayer.careerWickets + if (!isUserBatting && bowler.id == state.careerPlayer.id && creditBowlerWicket) 1 else 0
        )

        val updatedForm = match.playerForm.toMutableMap()
        if ((heroBatRow?.runs ?: 0) >= 30) updatedForm[state.careerPlayer.id] = FormState.HOT
        if (creditBowlerWicket) updatedForm[bowler.id] = FormState.HOT

        val projected = computeProjectedScore(updatedRuns, updatedWickets, nextBallNum, nextMaxOvers, match.pitch, tactics.weather)
        val updatedTactics = tactics.copy(
            fieldPreset = nextFieldPreset,
            pitchWear = nextWear,
            pendingDrs = newPendingDrs,
            drsOverlayActive = newPendingDrs != null,
            lastDrsVerdict = when {
                stopClockNote.isNotEmpty() -> stopClockNote.trim()
                bblPenaltyTriggered -> if (state.activeLeague == LeagueId.BBL) "BBL OVER-RATE PENALTY! Max 2 outside!" else "SLOW OVER-RATE! Max 4 outside!"
                nextDls && !match.dlsApplied -> nextRainSummary
                newPendingDrs != null -> "CLOSE CALL! Review available (${tactics.reviewsLeftUser} left)"
                nextFreeHit && isNoBall -> "FREE HIT ACTIVE ON NEXT LEGAL BALL!"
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
            lastOverBowlerId = nextLastOverBowlerId,
            bouncersThisOver = if (isOverEnd) 0 else nextBouncersThisOver,
            stopClockWarnings = nextStopClockWarnings,
            freeHitActive = nextFreeHit,
            extras = nextExtras,
            powerSurgeActive = nextSurgeActive,
            powerSurgeOversLeft = nextSurgeOversLeft,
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
            lastCarryMeters = shotCarryM,
            lastApexMeters = shotApexM,
            lastDeviationDeg = solvedDelivery.deviationDeg,
            lastBounceSpeedKmh = solvedDelivery.bounceSpeedKmh,
            lastEvent = event,
            animationSeq = match.animationSeq + 1L,
            log = (listOf(event) + match.log).take(40)
        )

        val isIntermediateInnings = inningsEnded && (
            (!match.matchFormat.isRedBall && match.inningsNumber == 1) ||
            (match.matchFormat.isRedBall && match.inningsNumber in 1..3)
        )
        if (isIntermediateInnings) {
            val arch = InningsArchive(
                inningsNumber = match.inningsNumber,
                battingTeamCode = battingTeamCode,
                bowlingTeamCode = bowlingTeamCode,
                runs = updatedRuns,
                wickets = updatedWickets,
                oversText = "${nextBallNum / 6}.${nextBallNum % 6}",
                extras = nextExtras,
                battingCard = updatedBatCard,
                bowlingCard = updatedBowlCard,
                fallOfWickets = updatedFow
            )
            val addUser = if (isUserBatting) updatedRuns else 0
            val addOpp = if (!isUserBatting) updatedRuns else 0
            val nextUserTot = match.testUserTotal + addUser
            val nextOppTot = match.testOppTotal + addOpp
            val nextTestHist = if (match.matchFormat.isRedBall) {
                match.testInningsHistory + TestInningsSummary(match.inningsNumber, battingTeamCode, updatedRuns, updatedWickets, "${nextBallNum / 6}.${nextBallNum % 6}")
            } else match.testInningsHistory
            // TRUE MCC Law 14.1: Follow-on requires 200-run lead in 5-day Tests!
            val canFollowOn = match.matchFormat.isRedBall && match.inningsNumber == 2 && (nextUserTot - nextOppTot >= 200) && !isUserBatting
            val nextRecords = updateRecordsOnInningsEnd(state.records, battingTeamCode, updatedRuns, updatedBatCard, updatedBowlCard, "${state.activeLeague.seasonLabel} S${state.seasonNumber}")
            return state.copy(
                careerPlayer = updatedCareerPlayer,
                seasonStats = updatedSeasonStats,
                records = nextRecords,
                activeMatch = nextBaseMatch.copy(
                    inningsBreakPending = true,
                    inningsArchives = match.inningsArchives + arch,
                    testInningsHistory = nextTestHist,
                    testUserTotal = nextUserTot,
                    testOppTotal = nextOppTot,
                    followOnAvailable = canFollowOn
                )
            )
        }

        if (inningsEnded && finalChaseInn) {
            val isTie = !match.matchFormat.isRedBall && updatedRuns == nextTarget - 1
            val testDraw = match.matchFormat.isRedBall && oversDone && updatedRuns < nextTarget && !allOut
            val chasingTeamWon = updatedRuns >= nextTarget
            val userChasing = match.inningsMode == InningsMode.BATTING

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

            val finalArch = InningsArchive(
                inningsNumber = match.inningsNumber,
                battingTeamCode = battingTeamCode,
                bowlingTeamCode = bowlingTeamCode,
                runs = updatedRuns,
                wickets = updatedWickets,
                oversText = "${nextBallNum / 6}.${nextBallNum % 6}",
                extras = nextExtras,
                battingCard = updatedBatCard,
                bowlingCard = updatedBowlCard,
                fallOfWickets = updatedFow
            )
            val allArchives = match.inningsArchives + finalArch
            val allBatters = allArchives.flatMap { it.battingCard }
            val allBowlers = allArchives.flatMap { it.bowlingCard }
            val (motmName, motmSummary) = pickManOfTheMatch(allBatters, allBowlers)

            val nextTestHist = if (match.matchFormat.isRedBall) {
                match.testInningsHistory + TestInningsSummary(match.inningsNumber, battingTeamCode, updatedRuns, updatedWickets, "${nextBallNum / 6}.${nextBallNum % 6}")
            } else match.testInningsHistory
            val nextRecords = updateRecordsOnInningsEnd(state.records, battingTeamCode, updatedRuns, updatedBatCard, updatedBowlCard, "${state.activeLeague.seasonLabel} S${state.seasonNumber}")

            val finishedMatch = nextBaseMatch.copy(
                currentOverRuns = 0,
                isFinished = true,
                wonMatch = userWon,
                matchDrawn = testDraw,
                resultText = resultText,
                inningsArchives = allArchives,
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
                userBallsFaced = if (userChasing) nextBallNum else (match.firstInningsOvers.split(".").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 6 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }),
                oppBallsFaced = if (userChasing) (match.firstInningsOvers.split(".").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 6 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }) else nextBallNum,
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
        latestDelivery3D = null
        latestShot3D = null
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
            extras = ExtrasBreakdown(),
            freeHitActive = false,
            lastOverBowlerId = "",
            bouncersThisOver = 0,
            powerSurgeActive = false,
            powerSurgeUsed = false,
            powerSurgeOversLeft = 0,
            odiOneBallSelected = false,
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
        val targetOverEnd = ((cur.activeMatch.ballsBowled / 6) + 1) * 6
        var safety = 0
        while (cur.activeMatch.ballsBowled < targetOverEnd && safety < 14) {
            val m = cur.activeMatch
            if (m.isFinished || m.inningsBreakPending || m.superOverPending || m.tactics.pendingDrs != null) break
            cur = if (m.inningsMode == InningsMode.BATTING) {
                playUserBattingBall(cur, aggression, direction, 0.42f + Random.nextFloat() * 0.16f)
            } else {
                playUserBowlingBall(cur, delivery, 0.42f + Random.nextFloat() * 0.16f)
            }
            safety++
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
        while (!cur.activeMatch.isFinished && !cur.activeMatch.inningsBreakPending && !cur.activeMatch.superOverPending && cur.activeMatch.tactics.pendingDrs == null && guard < 600) {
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
        userBallsFaced: Int = 30,
        oppBallsFaced: Int = 30,
        resultSummary: String
    ): GameState {
        val match = state.activeMatch
        val winnerId = if (userWon) match.homeTeamId else match.awayTeamId

        var updatedStandings = state.standings
        var updatedAiStats = state.seasonStats
        var newAiSummaries = state.latestAiResults
        if (match.stage == PlayoffStage.LEAGUE) {
            val userRr = if (userBallsFaced <= 0) 0.0 else userRuns / (userBallsFaced / 6.0)
            val oppRr = if (oppBallsFaced <= 0) 0.0 else oppRuns / (oppBallsFaced / 6.0)
            val earnedBonus = state.activeLeague == LeagueId.SA20 && (
                (userWon && oppRr > 0.0 && userRr >= 1.25 * oppRr) ||
                (!userWon && userRr > 0.0 && oppRr >= 1.25 * userRr)
            )
            updatedStandings = applyMatchToStandings(
                current = updatedStandings,
                teamA = match.homeTeamId,
                teamB = match.awayTeamId,
                teamAWon = userWon,
                runsA = userRuns,
                runsB = oppRuns,
                overs = match.maxOvers,
                leagueId = state.activeLeague,
                bonusEarnedByWinner = earnedBonus
            )
            val (aiStandings, aiStats, aiSummaries) = simulateAiRoundFixtures(
                standings = updatedStandings,
                currentStats = state.seasonStats,
                excludeIds = setOf(match.homeTeamId, match.awayTeamId),
                maxOvers = match.maxOvers,
                leagueId = state.activeLeague,
                isTest = match.matchFormat.isRedBall,
                customEdits = state.customPlayerEdits
            )
            updatedStandings = aiStandings
            updatedAiStats = aiStats
            newAiSummaries = aiSummaries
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
            seasonStats = updatedAiStats,
            standings = updatedStandings,
            fixtures = updatedFixtures,
            teamRankings = updateTeamRankings(state.teamRankings, match.homeTeamId, match.awayTeamId, userWon),
            latestAiResults = newAiSummaries,
            latestAiRoundNumber = if (newAiSummaries !== state.latestAiResults) state.latestAiRoundNumber + 1 else state.latestAiRoundNumber,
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
        overs: Int,
        leagueId: LeagueId = LeagueId.IPL,
        bonusEarnedByWinner: Boolean = false,
        isTie: Boolean = false
    ): List<StandingRow> {
        val marginNrr = ((runsA - runsB).toDouble() / overs.coerceAtLeast(1)) * 0.42
        val baseWinPts = if (leagueId == LeagueId.SA20) 4 else 2
        val tiePts = if (leagueId == LeagueId.SA20) 2 else 1
        val bonusPt = if (leagueId == LeagueId.SA20 && bonusEarnedByWinner && !isTie) 1 else 0
        return current.map { row ->
            when (row.teamId) {
                teamA -> row.copy(
                    played = row.played + 1,
                    won = row.won + if (!isTie && teamAWon) 1 else 0,
                    lost = row.lost + if (!isTie && !teamAWon) 1 else 0,
                    ties = row.ties + if (isTie) 1 else 0,
                    points = row.points + if (isTie) tiePts else if (teamAWon) (baseWinPts + bonusPt) else 0,
                    bonusPoints = row.bonusPoints + if (!isTie && teamAWon) bonusPt else 0,
                    netRunRate = ((row.netRunRate + marginNrr) * 100).roundToInt() / 100.0
                )
                teamB -> row.copy(
                    played = row.played + 1,
                    won = row.won + if (!isTie && !teamAWon) 1 else 0,
                    lost = row.lost + if (!isTie && teamAWon) 1 else 0,
                    ties = row.ties + if (isTie) 1 else 0,
                    points = row.points + if (isTie) tiePts else if (!teamAWon) (baseWinPts + bonusPt) else 0,
                    bonusPoints = row.bonusPoints + if (!isTie && !teamAWon) bonusPt else 0,
                    netRunRate = ((row.netRunRate - marginNrr) * 100).roundToInt() / 100.0
                )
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

    private fun simulateAiRoundFixtures(
        standings: List<StandingRow>,
        currentStats: List<SeasonPlayerStat>,
        excludeIds: Set<String>,
        maxOvers: Int,
        leagueId: LeagueId,
        isTest: Boolean,
        customEdits: Map<String, Player>
    ): Triple<List<StandingRow>, List<SeasonPlayerStat>, List<String>> {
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
            val pitch = PitchType.entries.random()
            val weather = WeatherCondition.entries.random()

            val outcome: AiFixtureOutcome = NativePhysicsBridge.simulateAiFixture(
                batA = xiA.map { it.batting }.toIntArray(),
                bwlA = xiA.map { it.bowling }.toIntArray(),
                paceA = xiA.map { if (it.role == PlayerRole.SPIN_BOWLER) 0 else 1 }.toIntArray(),
                batB = xiB.map { it.batting }.toIntArray(),
                bwlB = xiB.map { it.bowling }.toIntArray(),
                paceB = xiB.map { if (it.role == PlayerRole.SPIN_BOWLER) 0 else 1 }.toIntArray(),
                maxOvers = maxOvers,
                pitchType = pitch.ordinal,
                weather = weather.ordinal,
                isSa20 = leagueId == LeagueId.SA20,
                isTest = isTest,
                seed = System.nanoTime() xor (i.toLong() * 0x9E3779B97F4A7C15L)
            )

            // Merge all 22 players into seasonStats (Orange/Purple Caps + ICC Player Rankings!)
            fun mergeTeamStats(xi: List<Player>, code: String, br: IntArray, bb: IntArray, bw: IntArray, brc: IntArray, bbc: IntArray) {
                for (k in 0 until 11) {
                    val pl = xi[k]
                    if (pl.id.contains("_sub")) continue
                    val prev = statMap[pl.id] ?: SeasonPlayerStat(pl.id, pl.name, code)
                    statMap[pl.id] = prev.copy(
                        runs = prev.runs + br[k],
                        balls = prev.balls + bb[k],
                        wickets = prev.wickets + bw[k],
                        runsConceded = prev.runsConceded + brc[k],
                        ballsBowled = prev.ballsBowled + bbc[k]
                    )
                }
            }
            mergeTeamStats(xiA, clubA.shortCode, outcome.aBatRuns, outcome.aBatBalls, outcome.aBwlWkts, outcome.aBwlRuns, outcome.aBwlBalls)
            mergeTeamStats(xiB, clubB.shortCode, outcome.bBatRuns, outcome.bBatBalls, outcome.bBwlWkts, outcome.bBwlRuns, outcome.bBwlBalls)

            val isTie = outcome.winner == 2
            val teamAWon = outcome.winner == 0
            st = applyMatchToStandings(
                current = st,
                teamA = clubA.id,
                teamB = clubB.id,
                teamAWon = teamAWon,
                runsA = outcome.runsA,
                runsB = outcome.runsB,
                overs = maxOvers,
                leagueId = leagueId,
                bonusEarnedByWinner = outcome.bonusPointWinner,
                isTie = isTie
            )

            val topBatIdxA = (0 until 11).maxByOrNull { outcome.aBatRuns[it] } ?: 0
            val topBatIdxB = (0 until 11).maxByOrNull { outcome.bBatRuns[it] } ?: 0
            val topBatStr = if (outcome.aBatRuns[topBatIdxA] >= outcome.bBatRuns[topBatIdxB]) {
                "${xiA[topBatIdxA].name.substringAfterLast(" ")} ${outcome.aBatRuns[topBatIdxA]}(${outcome.aBatBalls[topBatIdxA]})"
            } else {
                "${xiB[topBatIdxB].name.substringAfterLast(" ")} ${outcome.bBatRuns[topBatIdxB]}(${outcome.bBatBalls[topBatIdxB]})"
            }
            val topBwlIdxA = (0 until 11).maxByOrNull { outcome.aBwlWkts[it] * 100 - outcome.aBwlRuns[it] } ?: 0
            val topBwlIdxB = (0 until 11).maxByOrNull { outcome.bBwlWkts[it] * 100 - outcome.bBwlRuns[it] } ?: 0
            val topBwlStr = if (outcome.aBwlWkts[topBwlIdxA] >= outcome.bBwlWkts[topBwlIdxB]) {
                "${xiA[topBwlIdxA].name.substringAfterLast(" ")} ${outcome.aBwlWkts[topBwlIdxA]}/${outcome.aBwlRuns[topBwlIdxA]}"
            } else {
                "${xiB[topBwlIdxB].name.substringAfterLast(" ")} ${outcome.bBwlWkts[topBwlIdxB]}/${outcome.bBwlRuns[topBwlIdxB]}"
            }

            val ovA = "${outcome.ballsA / 6}.${outcome.ballsA % 6}"
            val ovB = "${outcome.ballsB / 6}.${outcome.ballsB % 6}"
            val bpTag = if (outcome.bonusPointWinner) " [BP]" else ""
            val line = when {
                isTie -> "${clubA.shortCode} ${outcome.runsA}/${outcome.wktsA} tied ${clubB.shortCode} ${outcome.runsB}/${outcome.wktsB} • $topBatStr"
                teamAWon -> "${clubA.shortCode} ${outcome.runsA}/${outcome.wktsA}($ovA) def. ${clubB.shortCode} ${outcome.runsB}/${outcome.wktsB}($ovB)$bpTag • $topBatStr, $topBwlStr"
                else -> "${clubB.shortCode} ${outcome.runsB}/${outcome.wktsB}($ovB) def. ${clubA.shortCode} ${outcome.runsA}/${outcome.wktsA}($ovA)$bpTag • $topBatStr, $topBwlStr"
            }
            summaries.add(line)
            i += 2
        }
        return Triple(st, statMap.values.toList(), summaries)
    }

    fun simulateAiRoundStandalone(state: GameState): GameState {
        val (nextStandings, nextStats, summaries) = simulateAiRoundFixtures(
            standings = state.standings,
            currentStats = state.seasonStats,
            excludeIds = emptySet(),
            maxOvers = state.selectedOversPerMatch,
            leagueId = state.activeLeague,
            isTest = state.selectedFormat.isRedBall,
            customEdits = state.customPlayerEdits
        )
        return state.copy(
            standings = nextStandings,
            seasonStats = nextStats,
            latestAiResults = summaries,
            latestAiRoundNumber = state.latestAiRoundNumber + 1
        )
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
                extras = ExtrasBreakdown(),
                freeHitActive = false,
                lastOverBowlerId = "",
                bouncersThisOver = 0,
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

    // ==================== V6: REAL TOSS, POWER SURGE, ODI 1-BALL, CONCUSSION SUB, AUCTION MODE ====================

    fun flipTossCoin(state: GameState, call: String): GameState {
        val m = state.activeMatch
        if (m.tossCompleted || m.ballsBowled > 0) return state
        val isBbl = state.activeLeague == LeagueId.BBL
        val actual = if (isBbl) (if (Random.nextBoolean()) "Hills" else "Flats") else (if (Random.nextBoolean()) "Heads" else "Tails")
        val userWon = actual.equals(call, ignoreCase = true)
        val userClub = RealCricketDatabase.getTeamById(m.homeTeamId)
        val oppClub = RealCricketDatabase.getTeamById(m.awayTeamId)
        if (userWon) {
            return state.copy(
                activeMatch = m.copy(
                    tossCompleted = true,
                    tossResultText = "${userClub.shortCode} won the ${if (isBbl) "Bat Flip" else "toss"} ($actual) — Choose Bat or Bowl!"
                )
            )
        } else {
            val oppBats = Random.nextBoolean()
            val refreshed = createFreshMatch(
                state = state,
                forcedOpponentId = m.awayTeamId,
                fixtureId = m.fixtureId,
                stage = m.stage,
                userBatsFirst = !oppBats
            )
            return state.copy(
                activeMatch = refreshed.copy(
                    tossCompleted = true,
                    tossResultText = "${oppClub.shortCode} won the ${if (isBbl) "Bat Flip" else "toss"} ($actual) and chose to ${if (oppBats) "BAT" else "BOWL"} first!"
                )
            )
        }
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
                    lastDrsVerdict = "BBL POWER SURGE ACTIVATED! 2 Overs • Max 2 fielders outside!"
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

    fun useConcussionSub(state: GameState, subIn: Player): GameState {
        val m = state.activeMatch
        if (m.concussionSubUsed || m.isFinished) return state
        val cur = activeBattingOrder(state)
        if (cur.any { it.id == subIn.id }) return state
        val replaced = if (cur.size >= 11) cur.dropLast(1) + subIn else cur + subIn
        val nextBat = if (m.inningsMode == InningsMode.BATTING) m.batterScorecard + BatterMatchStats(subIn.id, "${subIn.name} (CONC)") else m.batterScorecard
        val nextBwl = if (m.inningsMode == InningsMode.BOWLING) m.bowlerScorecard + BowlerMatchStats(subIn.id, "${subIn.name} (CONC)") else m.bowlerScorecard
        return state.copy(
            customSquadOverrides = replaced,
            activeMatch = m.copy(
                concussionSubUsed = true,
                batterScorecard = nextBat,
                bowlerScorecard = nextBwl,
                tactics = m.tactics.copy(lastDrsVerdict = "CONCUSSION SUB: ${subIn.name} approved (7-day stand-down logged).")
            )
        )
    }

    fun toggleMiniAuctionMode(state: GameState, miniNoRtm: Boolean): GameState {
        return state.copy(
            liveAuction = state.liveAuction.copy(isMiniAuctionNoRtm = miniNoRtm)
        )
    }

    private fun formatCr(v: Double): String = String.format(Locale.US, "%.1f", v)
}
