package com.cricketmanager.engine

import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.model.BallEvent
import com.cricketmanager.model.BatterMatchStats
import com.cricketmanager.model.BowlerMatchStats
import com.cricketmanager.model.DeliveryType
import com.cricketmanager.model.GameState
import com.cricketmanager.model.HawkEyeDelivery
import com.cricketmanager.model.InningsMode
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.LiveAuctionState
import com.cricketmanager.model.MatchState
import com.cricketmanager.model.PitchType
import com.cricketmanager.model.Player
import com.cricketmanager.model.PlayerRole
import com.cricketmanager.model.PlayoffStage
import com.cricketmanager.model.SeasonFixture
import com.cricketmanager.model.SeasonPlayerStat
import com.cricketmanager.model.ShotAggression
import com.cricketmanager.model.ShotDirection
import com.cricketmanager.model.StandingRow
import com.cricketmanager.model.TeamClub
import com.cricketmanager.model.TimingGrade
import com.cricketmanager.model.WagonShot
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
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
            selectedOversPerMatch = 5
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
        val fixtures = generateSeasonFixtures(current.activeLeague, current.selectedTeamId)
        val next = current.copy(
            seasonNumber = current.seasonNumber + 1,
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
        oversPerMatch: Int = current.selectedOversPerMatch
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
            selectedOversPerMatch = oversPerMatch,
            liveAuction = LiveAuctionState(),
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
        val base = if (state.customSquadOverrides.isNotEmpty()) {
            state.customSquadOverrides
        } else {
            RealCricketDatabase.getTeamById(state.selectedTeamId).squad
        }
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
        val bowlers = squad.filter {
            it.role == PlayerRole.PACE_BOWLER || it.role == PlayerRole.SPIN_BOWLER || it.role == PlayerRole.ALL_ROUNDER
        }.sortedByDescending { it.bowling }
        return if (bowlers.size >= 4) bowlers else squad.sortedByDescending { it.bowling }.take(5)
    }

    fun getOpponentBowlers(opponent: TeamClub): List<Player> {
        val specialists = opponent.squad.filter {
            it.role == PlayerRole.PACE_BOWLER || it.role == PlayerRole.SPIN_BOWLER || it.role == PlayerRole.ALL_ROUNDER
        }.sortedByDescending { it.bowling }
        return if (specialists.isNotEmpty()) specialists else opponent.squad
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

        val pitch = PitchType.entries.random()
        val overs = state.selectedOversPerMatch
        val userLineup = activeBattingOrder(state)
        val userBowlers = activeUserBowlers(state)
        val oppLineup = opponent.squad
        val oppBowlers = getOpponentBowlers(opponent)

        val battingSquad = if (userBatsFirst) userLineup else oppLineup
        val bowlingSquad = if (userBatsFirst) oppBowlers else userBowlers

        return MatchState(
            leagueId = state.activeLeague,
            homeTeamId = home.id,
            awayTeamId = opponent.id,
            stadiumName = "${home.homeGround}, ${home.city}",
            pitch = pitch,
            maxOvers = overs,
            inningsNumber = 1,
            userBattingFirst = userBatsFirst,
            inningsMode = if (userBatsFirst) InningsMode.BATTING else InningsMode.BOWLING,
            target = 0,
            strikerIndex = 0,
            nonStrikerIndex = 1.coerceAtMost(battingSquad.lastIndex),
            nextBatterIndex = 2.coerceAtMost(battingSquad.lastIndex),
            currentBowlerIndex = 0,
            selectedUserBowlerId = userBowlers.firstOrNull()?.id ?: "",
            batterScorecard = battingSquad.map { BatterMatchStats(it.id, it.name) },
            bowlerScorecard = bowlingSquad.map { BowlerMatchStats(it.id, it.name) },
            fixtureId = fixtureId,
            stage = stage
        )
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

    fun playUserBattingBall(
        state: GameState,
        aggression: ShotAggression,
        direction: ShotDirection,
        timingAccuracy: Float
    ): GameState {
        val match = state.activeMatch
        if (match.isFinished || match.inningsBreakPending || match.inningsMode != InningsMode.BATTING) return state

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

        val opponent = RealCricketDatabase.getTeamById(match.awayTeamId)
        val oppLineup = opponent.squad
        val userBowlers = activeUserBowlers(state)
        val striker = oppLineup.getOrElse(match.strikerIndex) { oppLineup.first() }
        val bowler = userBowlers.firstOrNull { it.id == match.selectedUserBowlerId }
            ?: userBowlers[match.currentBowlerIndex % userBowlers.size]

        val timing = evaluateTiming(accuracyPos)
        // AI chooses shot aggression based on required rate or innings phase
        val aiAggression = when {
            match.inningsNumber == 2 && match.requiredRunRate > 11.0 -> ShotAggression.ATTACKING
            match.wickets >= 5 -> ShotAggression.DEFENSIVE
            match.ballsBowled >= (match.maxOvers - 1) * 6 -> ShotAggression.ATTACKING
            else -> ShotAggression.BALANCED
        }
        val aiDirection = ShotDirection.entries.random()

        // When user is bowling, PERFECT release boosts bowler wicket chance and suppresses AI boundaries!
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
        val isPace = bowler.role != PlayerRole.SPIN_BOWLER
        val pitchBowlerBonus = if (isPace) match.pitch.paceBonus else match.pitch.spinBonus
        val batterSkill = (striker.batting + match.pitch.battingBonus).coerceIn(25, 99)
        val bowlerSkill = (bowler.bowling + pitchBowlerBonus).coerceIn(25, 99)
        val skillGap = (batterSkill - bowlerSkill) / 100.0

        val wicketChance = ((0.056 - skillGap * 0.042).coerceIn(0.015, 0.16)) *
            aggression.wicketRisk * timingGrade.wicketMultiplier * delivery.wicketBoost
        val sixChance = ((0.068 + skillGap * 0.065).coerceIn(0.02, 0.24)) *
            aggression.boundaryBoost * timingGrade.boundaryMultiplier * delivery.boundaryRisk
        val fourChance = ((0.135 + skillGap * 0.072).coerceIn(0.05, 0.30)) *
            aggression.boundaryBoost * timingGrade.boundaryMultiplier * delivery.boundaryRisk
        val doubleChance = 0.14
        val singleChance = (0.34 * aggression.dotReduction).coerceIn(0.20, 0.42)

        val roll = Random.nextDouble()
        val nextBallNum = match.ballsBowled + 1
        val overLabel = "${(nextBallNum - 1) / 6}.${(nextBallNum - 1) % 6 + 1}"

        val baseSpeed = if (isPace) 136.0f + Random.nextFloat() * 12.0f else 84.0f + Random.nextFloat() * 9.0f
        val speedKmh = (baseSpeed + delivery.speedDelta).coerceIn(72f, 155f)

        val pitchX = (Random.nextFloat() * 1.4f - 0.7f).coerceIn(-0.85f, 0.85f)
        val pitchY = (delivery.pitchLengthRatio + (Random.nextFloat() * 0.12f - 0.06f)).coerceIn(0.28f, 0.93f)
        val swingOffset = (if (Random.nextBoolean()) 1f else -1f) * delivery.swingFactor * (0.18f + Random.nextFloat() * 0.22f)

        var runsAdded = 0
        var wicketFell = false
        val angleDeg = (direction.angleMinDeg + Random.nextFloat() * (direction.angleMaxDeg - direction.angleMinDeg)) % 360f
        val distanceRatio: Float
        val commentary: String

        when {
            roll < wicketChance -> {
                wicketFell = true
                distanceRatio = 0.18f
                val dismissals = listOf(
                    "TIMBER! ${bowler.name}'s ${delivery.label} crashes into off stump!",
                    "OUT! ${striker.name} mistimes the ${delivery.label} straight to the fielder!",
                    "CAUGHT BEHIND! Feather edge off ${bowler.name} at ${String.format(Locale.US, "%.1f", speedKmh)} km/h!",
                    "LBW! ${striker.name} trapped dead in front by ${bowler.name}'s ${delivery.label}!"
                )
                commentary = dismissals.random()
            }
            roll < wicketChance + sixChance -> {
                runsAdded = 6
                distanceRatio = 1.0f
                commentary = "MASSIVE SIX! ${striker.name} launches ${bowler.name} over ${direction.label.lowercase()} — 95m!"
            }
            roll < wicketChance + sixChance + fourChance -> {
                runsAdded = 4
                distanceRatio = 0.88f
                commentary = "CRACKING FOUR! ${striker.name} pierces the ${direction.label.lowercase()} gap off ${bowler.name}!"
            }
            roll < wicketChance + sixChance + fourChance + doubleChance -> {
                runsAdded = 2
                distanceRatio = 0.56f
                commentary = "Quick two runs into the ${direction.label.lowercase()} pocket by ${striker.name}."
            }
            roll < wicketChance + sixChance + fourChance + doubleChance + singleChance -> {
                runsAdded = 1
                distanceRatio = 0.40f
                commentary = "Smart single rotated by ${striker.name} off ${bowler.name}'s ${delivery.label}."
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

        // Update batting scorecard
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

        // Update bowling scorecard
        val existingBowlerFound = match.bowlerScorecard.any { it.playerId == bowler.id }
        val baseBowlCard = if (existingBowlerFound) {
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
                // Auto-rotate to another bowler so same bowler doesn't bowl consecutive overs
                val nextBowler = bowlingLineup.firstOrNull { it.id != bowler.id } ?: bowlingLineup[nextBowlerIdx]
                nextSelectedUserBowler = nextBowler.id
            }
        }

        // Update season Orange / Purple Cap stats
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

        // Update career pro stats when hero is batting or bowling
        val heroBatRow = updatedBatCard.firstOrNull { it.playerId == state.careerPlayer.id }
        val updatedCareerPlayer = state.careerPlayer.copy(
            careerRuns = state.careerPlayer.careerRuns + if (isUserBatting && striker.id == state.careerPlayer.id) runsAdded else 0,
            careerBalls = state.careerPlayer.careerBalls + if (isUserBatting && striker.id == state.careerPlayer.id) 1 else 0,
            careerFours = state.careerPlayer.careerFours + if (isUserBatting && striker.id == state.careerPlayer.id && runsAdded == 4) 1 else 0,
            careerSixes = state.careerPlayer.careerSixes + if (isUserBatting && striker.id == state.careerPlayer.id && runsAdded == 6) 1 else 0,
            highScore = if (isUserBatting && heroBatRow != null) maxOf(state.careerPlayer.highScore, heroBatRow.runs) else state.careerPlayer.highScore,
            careerWickets = state.careerPlayer.careerWickets + if (!isUserBatting && bowler.id == state.careerPlayer.id && wicketFell) 1 else 0
        )

        val allOut = updatedWickets >= maxWickets
        val oversDone = nextBallNum >= match.maxOvers * 6
        val chasedInSecond = match.inningsNumber == 2 && match.target > 0 && updatedRuns >= match.target
        val inningsEnded = allOut || oversDone || chasedInSecond

        val updatedWagon = (match.wagonShots + WagonShot(angleDeg, distanceRatio, runsAdded, wicketFell)).takeLast(36)
        val updatedHawk = (match.hawkEyeHistory + hawkDelivery).takeLast(18)

        // Case A: End of 1st innings -> trigger Innings Break
        if (inningsEnded && match.inningsNumber == 1) {
            val breakMatch = match.copy(
                runs = updatedRuns,
                wickets = updatedWickets,
                ballsBowled = nextBallNum,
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
                lastEvent = event,
                animationSeq = match.animationSeq + 1L,
                inningsBreakPending = true,
                log = (listOf(event) + match.log).take(40)
            )
            return state.copy(
                careerPlayer = updatedCareerPlayer,
                seasonStats = updatedSeasonStats,
                activeMatch = breakMatch
            )
        }

        // Case B: End of 2nd innings -> Match Finished!
        if (inningsEnded && match.inningsNumber == 2) {
            val chasingTeamWon = updatedRuns >= match.target
            val isTie = updatedRuns == match.target - 1
            val userChasing = match.inningsMode == InningsMode.BATTING
            val userWon = if (isTie) true else if (userChasing) chasingTeamWon else !chasingTeamWon

            val resultText = when {
                isTie -> "SUPER OVER THRILLER! ${homeTeam.shortCode} EDGE A TIE!"
                userChasing && userWon -> "${homeTeam.shortCode} WON BY ${maxWickets - updatedWickets} WICKETS!"
                userChasing && !userWon -> "${awayTeam.shortCode} WON BY ${match.target - 1 - updatedRuns} RUNS"
                !userChasing && userWon -> "${homeTeam.shortCode} DEFENDED BY ${match.target - 1 - updatedRuns} RUNS!"
                else -> "${awayTeam.shortCode} WON BY ${maxWickets - updatedWickets} WICKETS"
            }

            val allBatters = match.firstInningsBatting + updatedBatCard
            val allBowlers = match.firstInningsBowling + updatedBowlCard
            val (motmName, motmSummary) = pickManOfTheMatch(allBatters, allBowlers)

            val finishedMatch = match.copy(
                runs = updatedRuns,
                wickets = updatedWickets,
                ballsBowled = nextBallNum,
                currentOverRuns = 0,
                batterScorecard = updatedBatCard,
                bowlerScorecard = updatedBowlCard,
                wagonShots = updatedWagon,
                hawkEyeHistory = updatedHawk,
                lastEvent = event,
                animationSeq = match.animationSeq + 1L,
                isFinished = true,
                wonMatch = userWon,
                resultText = resultText,
                manOfTheMatch = motmName,
                manOfTheMatchSummary = motmSummary,
                log = (listOf(event) + match.log).take(40)
            )

            return finalizeMatchProgress(
                state = state.copy(
                    careerPlayer = updatedCareerPlayer,
                    seasonStats = updatedSeasonStats,
                    activeMatch = finishedMatch
                ),
                userWon = userWon,
                userRuns = if (userChasing) updatedRuns else match.firstInningsRuns,
                oppRuns = if (userChasing) match.firstInningsRuns else updatedRuns,
                resultSummary = resultText
            )
        }

        // Case C: Match continues
        val ongoingMatch = match.copy(
            runs = updatedRuns,
            wickets = updatedWickets,
            ballsBowled = nextBallNum,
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
            lastEvent = event,
            animationSeq = match.animationSeq + 1L,
            log = (listOf(event) + match.log).take(40)
        )

        return state.copy(
            careerPlayer = updatedCareerPlayer,
            seasonStats = updatedSeasonStats,
            activeMatch = ongoingMatch
        )
    }

    fun startSecondInnings(state: GameState): GameState {
        val match = state.activeMatch
        if (!match.inningsBreakPending || match.inningsNumber != 1) return state

        val opponent = RealCricketDatabase.getTeamById(match.awayTeamId)
        val userLineup = activeBattingOrder(state)
        val userBowlers = activeUserBowlers(state)
        val oppLineup = opponent.squad
        val oppBowlers = getOpponentBowlers(opponent)

        val nextMode = if (match.inningsMode == InningsMode.BATTING) InningsMode.BOWLING else InningsMode.BATTING
        val nextBatSquad = if (nextMode == InningsMode.BATTING) userLineup else oppLineup
        val nextBowlSquad = if (nextMode == InningsMode.BATTING) oppBowlers else userBowlers

        val secondMatch = match.copy(
            inningsNumber = 2,
            inningsMode = nextMode,
            firstInningsRuns = match.runs,
            firstInningsWickets = match.wickets,
            firstInningsOvers = match.oversDisplay,
            firstInningsBatting = match.batterScorecard,
            firstInningsBowling = match.bowlerScorecard,
            target = match.runs + 1,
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
            if (!m.isFinished && !m.inningsBreakPending) {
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
        while (!cur.activeMatch.isFinished && !cur.activeMatch.inningsBreakPending && guard < 130) {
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
        map[batter.id] = prevBat.copy(
            runs = prevBat.runs + runs,
            balls = prevBat.balls + 1
        )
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

        // Update standings (only League stage updates league table; plus simulate AI vs AI matches in background)
        var updatedStandings = state.standings
        if (match.stage == PlayoffStage.LEAGUE) {
            updatedStandings = applyMatchToStandings(
                updatedStandings,
                match.homeTeamId,
                match.awayTeamId,
                userWon,
                userRuns,
                oppRuns,
                match.maxOvers
            )
            // Simulate one round of AI vs AI matches so table stays balanced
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

        // Mark completed fixture
        var updatedFixtures = state.fixtures.map { fx ->
            if (fx.id == match.fixtureId) {
                fx.copy(isCompleted = true, summary = resultSummary, winnerTeamId = winnerId)
            } else fx
        }

        var trophies = state.trophiesWon
        var championBanner = state.lastChampionBanner

        // Advance Playoffs when League Stage completes
        val allLeagueDone = updatedFixtures.filter { it.stage == PlayoffStage.LEAGUE }.all { it.isCompleted }
        val hasPlayoffs = updatedFixtures.any { it.stage != PlayoffStage.LEAGUE }

        if (allLeagueDone && !hasPlayoffs && updatedStandings.size >= 4) {
            val top4 = updatedStandings.take(4)
            val userInTop4 = top4.any { it.teamId == state.selectedTeamId }
            val q1Home = if (userInTop4) state.selectedTeamId else top4[0].teamId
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
                // User advances straight to Grand Final!
                val loserQ1 = match.awayTeamId
                val finalistOpp = if (Random.nextBoolean()) loserQ1 else elimWinner
                updatedFixtures = updatedFixtures + listOf(
                    SeasonFixture("PO_Q2", 8, PlayoffStage.QUALIFIER_2, loserQ1, elimWinner, isCompleted = true, winnerTeamId = finalistOpp, summary = "${RealCricketDatabase.getTeamById(finalistOpp).shortCode} won Qualifier 2"),
                    SeasonFixture("PO_FINAL", 9, PlayoffStage.FINAL, state.selectedTeamId, finalistOpp)
                )
            } else {
                // User drops to Qualifier 2 for second chance!
                updatedFixtures = updatedFixtures + SeasonFixture("PO_Q2", 8, PlayoffStage.QUALIFIER_2, state.selectedTeamId, elimWinner)
            }
        } else if (match.stage == PlayoffStage.QUALIFIER_2) {
            val q1Winner = updatedFixtures.firstOrNull { it.stage == PlayoffStage.QUALIFIER_1 }?.winnerTeamId
                ?: updatedStandings.first().teamId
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

        val purseDelta = when {
            match.stage == PlayoffStage.FINAL && userWon -> 15.0
            userWon -> 3.5
            else -> 1.2
        }
        val fanDelta = when {
            match.stage == PlayoffStage.FINAL && userWon -> 125000
            userWon -> 22000
            else -> 3000
        }

        return state.copy(
            matchesPlayed = state.matchesPlayed + 1,
            wins = state.wins + if (userWon) 1 else 0,
            trophiesWon = trophies,
            purseCrores = ((state.purseCrores + purseDelta) * 100).roundToInt() / 100.0,
            fanBase = state.fanBase + fanDelta,
            standings = updatedStandings,
            fixtures = updatedFixtures,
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

    // ==================== LIVE IPL-STYLE MEGA AUCTION ENGINE ====================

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
        if (!auc.isActive || auc.awaitRtmDecision) return state
        if (auc.highestBidderTeamId == state.selectedTeamId) return state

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

        // If user currently holds highest bid, AI rivals may jump back in before gavel falls!
        if (auc.highestBidderTeamId == state.selectedTeamId && auc.countdownSec in 2..4 && auc.currentBidCrores < maxAiWillingness) {
            if (Random.nextDouble() < 0.58) {
                val rivals = RealCricketDatabase.teamsForLeague(state.activeLeague).filter { it.id != state.selectedTeamId }
                val rival = rivals.randomOrNull() ?: RealCricketDatabase.allTeams.first { it.id != state.selectedTeamId }
                val inc = if (auc.currentBidCrores >= 10.0) 1.0 else 0.5
                val rivalBid = ((auc.currentBidCrores + inc) * 10).roundToInt() / 10.0
                val entry = "${rival.shortCode} counter-bids ₹${formatCr(rivalBid)} Cr!"
                return state.copy(
                    liveAuction = auc.copy(
                        currentBidCrores = rivalBid,
                        highestBidderTeamId = rival.id,
                        highestBidderCode = rival.shortCode,
                        countdownSec = 5,
                        gavelStatus = "${rival.shortCode} counter-bids! Raise paddle or let gavel fall.",
                        bidLog = (listOf(entry) + auc.bidLog).take(8)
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

        // Hammer falls!
        if (auc.highestBidderTeamId == state.selectedTeamId) {
            return completeUserSigning(state, player, auc.currentBidCrores, usedRtm = false)
        } else {
            // Offer RTM steal if user has RTM cards & enough purse
            val canRtm = auc.rtmCardsLeft > 0 && state.purseCrores >= auc.currentBidCrores
            return if (canRtm) {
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
        return completeUserSigning(state, player, auc.currentBidCrores, usedRtm = true)
    }

    private fun completeUserSigning(state: GameState, player: Player, finalPrice: Double, usedRtm: Boolean): GameState {
        val club = RealCricketDatabase.getTeamById(state.selectedTeamId)
        val signedPlayer = player.copy(priceCrores = finalPrice)
        val nextSquad = listOf(signedPlayer) + state.customSquadOverrides.filterNot { it.name == player.name }
        val nextPool = state.auctionPool.filterNot { it.id == player.id }
        val tag = if (usedRtm) "RTM MATCHED! " else "SOLD! "
        return state.copy(
            purseCrores = ((state.purseCrores - finalPrice) * 100).roundToInt() / 100.0,
            customSquadOverrides = nextSquad,
            auctionPool = nextPool,
            fanBase = state.fanBase + 32000,
            liveAuction = state.liveAuction.copy(
                isActive = false,
                currentPlayer = null,
                awaitRtmDecision = false,
                rtmCardsLeft = (state.liveAuction.rtmCardsLeft - if (usedRtm) 1 else 0).coerceAtLeast(0),
                gavelStatus = "${tag}${player.name} joins ${club.shortCode} for ₹${formatCr(finalPrice)} Cr!",
                soldBanner = "${tag}${player.name} -> ${club.shortCode} (₹${formatCr(finalPrice)} Cr)"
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
        return state.copy(
            careerPlayer = state.careerPlayer.copy(name = cleanName, jerseyNumber = cleanNum)
        )
    }

    private fun formatCr(v: Double): String = String.format(Locale.US, "%.1f", v)
}
