package com.cricketmanager.engine

import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.model.BallEvent
import com.cricketmanager.model.BatterMatchStats
import com.cricketmanager.model.GameState
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.MatchState
import com.cricketmanager.model.PitchType
import com.cricketmanager.model.Player
import com.cricketmanager.model.PlayerRole
import com.cricketmanager.model.ShotAggression
import com.cricketmanager.model.StandingRow
import com.cricketmanager.model.TeamClub
import com.cricketmanager.model.WagonShot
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
            batting = 84,
            bowling = 86,
            fielding = 88,
            priceCrores = 12.5,
            isCaptain = false
        )

        val leagueTeams = RealCricketDatabase.teamsForLeague(leagueId)
        val initialStandings = leagueTeams.map {
            StandingRow(teamId = it.id, teamName = it.name, shortCode = it.shortCode)
        }

        val state = GameState(
            activeLeague = leagueId,
            selectedTeamId = club.id,
            careerPlayer = careerPro,
            customSquadOverrides = club.squad,
            auctionPool = RealCricketDatabase.superstarAuctionPool,
            standings = initialStandings,
            selectedOversPerMatch = 5
        )
        return state.copy(activeMatch = createFreshMatch(state))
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
        val next = current.copy(
            activeLeague = leagueId,
            selectedTeamId = club.id,
            customSquadOverrides = club.squad,
            standings = standings,
            selectedOversPerMatch = oversPerMatch
        )
        return next.copy(activeMatch = createFreshMatch(next))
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

    fun createFreshMatch(state: GameState, forcedOpponentId: String? = null): MatchState {
        val leagueTeams = RealCricketDatabase.teamsForLeague(state.activeLeague)
        val home = RealCricketDatabase.getTeamById(state.selectedTeamId)
        val opponent = if (forcedOpponentId != null && forcedOpponentId != home.id) {
            RealCricketDatabase.getTeamById(forcedOpponentId)
        } else {
            leagueTeams.filter { it.id != home.id }.randomOrNull() ?: RealCricketDatabase.allTeams.first { it.id != home.id }
        }

        val pitch = PitchType.entries.random()
        val overs = state.selectedOversPerMatch
        val parPerOver = when (pitch) {
            PitchType.BATTING_PARADISE -> Random.nextDouble(9.6, 11.4)
            PitchType.BALANCED -> Random.nextDouble(8.4, 10.2)
            PitchType.GREEN_SEAM -> Random.nextDouble(7.4, 9.2)
            PitchType.DUSTY_TURN -> Random.nextDouble(7.2, 8.9)
        }
        val strengthFactor = (opponent.teamRating - 82) * 0.14
        val target = ((parPerOver + strengthFactor) * overs).roundToInt().coerceAtLeast(overs * 6)

        val lineup = activeBattingOrder(state)
        val scorecard = lineup.map {
            BatterMatchStats(playerId = it.id, playerName = it.name)
        }

        return MatchState(
            leagueId = state.activeLeague,
            homeTeamId = home.id,
            awayTeamId = opponent.id,
            stadiumName = "${home.homeGround}, ${home.city}",
            pitch = pitch,
            maxOvers = overs,
            target = target,
            strikerIndex = 0,
            nonStrikerIndex = 1.coerceAtMost(lineup.lastIndex),
            nextBatterIndex = 2.coerceAtMost(lineup.lastIndex),
            currentBowlerIndex = 0,
            batterScorecard = scorecard
        )
    }

    fun getOpponentBowlers(opponent: TeamClub): List<Player> {
        val specialists = opponent.squad.filter {
            it.role == PlayerRole.PACE_BOWLER || it.role == PlayerRole.SPIN_BOWLER || it.role == PlayerRole.ALL_ROUNDER
        }.sortedByDescending { it.bowling }
        return if (specialists.isNotEmpty()) specialists else opponent.squad
    }

    fun playNextBall(state: GameState, aggression: ShotAggression): GameState {
        val match = state.activeMatch
        if (match.isFinished) return state

        val lineup = activeBattingOrder(state)
        val opponent = RealCricketDatabase.getTeamById(match.awayTeamId)
        val bowlers = getOpponentBowlers(opponent)

        val striker = lineup.getOrElse(match.strikerIndex) { state.careerPlayer }
        val bowler = bowlers[match.currentBowlerIndex % bowlers.size]
        val isPace = bowler.role != PlayerRole.SPIN_BOWLER

        val pitchBowlerBonus = if (isPace) match.pitch.paceBonus else match.pitch.spinBonus
        val batterSkill = (striker.batting + match.pitch.battingBonus).coerceIn(25, 99)
        val bowlerSkill = (bowler.bowling + pitchBowlerBonus).coerceIn(25, 99)
        val skillGap = (batterSkill - bowlerSkill) / 100.0

        val wicketChance = ((0.058 - skillGap * 0.045).coerceIn(0.018, 0.15)) * aggression.wicketRisk
        val sixChance = ((0.068 + skillGap * 0.065).coerceIn(0.025, 0.22)) * aggression.boundaryBoost
        val fourChance = ((0.135 + skillGap * 0.075).coerceIn(0.06, 0.28)) * aggression.boundaryBoost
        val doubleChance = 0.14
        val singleChance = (0.35 * aggression.dotReduction).coerceIn(0.22, 0.42)

        val roll = Random.nextDouble()
        val nextBallNum = match.ballsBowled + 1
        val overLabel = "${(nextBallNum - 1) / 6}.${(nextBallNum - 1) % 6 + 1}"
        val speedKmh = if (isPace) {
            (131.5f + Random.nextFloat() * 19.5f)
        } else {
            (81.0f + Random.nextFloat() * 14.5f)
        }

        var runsAdded = 0
        var wicketFell = false
        val angleDeg = Random.nextFloat() * 360f
        val distanceRatio: Float
        val commentary: String

        when {
            roll < wicketChance -> {
                wicketFell = true
                distanceRatio = 0.16f
                val dismissals = listOf(
                    "TIMBER! ${bowler.name} beats ${striker.name} through the gate!",
                    "OUT! ${striker.name} skies it off ${bowler.name} — safe catch at deep cover!",
                    "CAUGHT BEHIND! Feather edge off ${bowler.name} at ${"%.1f".format(speedKmh)} km/h!",
                    "LBW! Trapped dead in front by a sharp ${if (isPace) "yorker" else "googly"} from ${bowler.name}!"
                )
                commentary = dismissals.random()
            }
            roll < wicketChance + sixChance -> {
                runsAdded = 6
                distanceRatio = 1.0f
                val sixLines = listOf(
                    "MASSIVE SIX! ${striker.name} launches ${bowler.name} 96m into the upper tier!",
                    "MAXIMUM! Clean pick-up over deep mid-wicket by ${striker.name}!",
                    "OUT OF THE PARK! ${striker.name} deposits ${bowler.name} straight down the ground!"
                )
                commentary = sixLines.random()
            }
            roll < wicketChance + sixChance + fourChance -> {
                runsAdded = 4
                distanceRatio = 0.88f
                val fourLines = listOf(
                    "CRACKING FOUR! ${striker.name} threads the cover boundary off ${bowler.name}!",
                    "FOUR RUNS! Sweet late cut past backward point by ${striker.name}!",
                    "SMASHED! Bullet straight drive races across the turf for four!"
                )
                commentary = fourLines.random()
            }
            roll < wicketChance + sixChance + fourChance + doubleChance -> {
                runsAdded = 2
                distanceRatio = 0.58f
                commentary = "Hard running! ${striker.name} nudges ${bowler.name} into the deep for two."
            }
            roll < wicketChance + sixChance + fourChance + doubleChance + singleChance -> {
                runsAdded = 1
                distanceRatio = 0.42f
                commentary = "Smart single rotated off the pads by ${striker.name}."
            }
            else -> {
                distanceRatio = 0.22f
                commentary = "Dot ball. ${bowler.name} nails a disciplined length at ${"%.1f".format(speedKmh)} km/h."
            }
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
            commentary = commentary
        )

        val updatedScorecard = match.batterScorecard.map { row ->
            if (row.playerId == striker.id) {
                row.copy(
                    runs = row.runs + runsAdded,
                    balls = row.balls + 1,
                    fours = row.fours + if (runsAdded == 4) 1 else 0,
                    sixes = row.sixes + if (runsAdded == 6) 1 else 0,
                    isOut = wicketFell
                )
            } else {
                row
            }
        }

        var nextStriker = match.strikerIndex
        var nextNonStriker = match.nonStrikerIndex
        var nextBatter = match.nextBatterIndex

        val updatedWickets = match.wickets + if (wicketFell) 1 else 0
        val updatedRuns = match.runs + runsAdded
        val maxWickets = (lineup.size - 1).coerceAtLeast(1)

        if (wicketFell) {
            if (nextBatter <= lineup.lastIndex) {
                nextStriker = nextBatter
                nextBatter += 1
            }
        } else if (runsAdded % 2 == 1) {
            val tmp = nextStriker
            nextStriker = nextNonStriker
            nextNonStriker = tmp
        }

        val isOverEnd = nextBallNum % 6 == 0
        var nextBowlerIndex = match.currentBowlerIndex
        if (isOverEnd) {
            val tmp = nextStriker
            nextStriker = nextNonStriker
            nextNonStriker = tmp
            nextBowlerIndex = (match.currentBowlerIndex + 1) % bowlers.size
        }

        val chasedDown = updatedRuns >= match.target
        val allOut = updatedWickets >= maxWickets
        val oversDone = nextBallNum >= match.maxOvers * 6
        val finished = chasedDown || allOut || oversDone

        val homeTeam = RealCricketDatabase.getTeamById(match.homeTeamId)
        val resultText = when {
            chasedDown -> "${homeTeam.shortCode} WON BY ${maxWickets - updatedWickets} WICKETS!"
            finished && updatedRuns == match.target - 1 -> "THRILLING TIE AT ${homeTeam.city.uppercase()}!"
            finished -> "${opponent.shortCode} WON BY ${match.target - 1 - updatedRuns} RUNS"
            else -> ""
        }

        val updatedWagon = (match.wagonShots + WagonShot(angleDeg, distanceRatio, runsAdded, wicketFell)).takeLast(36)

        val updatedMatch = match.copy(
            runs = updatedRuns,
            wickets = updatedWickets,
            ballsBowled = nextBallNum,
            strikerIndex = nextStriker,
            nonStrikerIndex = nextNonStriker,
            nextBatterIndex = nextBatter,
            currentBowlerIndex = nextBowlerIndex,
            batterScorecard = updatedScorecard,
            wagonShots = updatedWagon,
            lastEvent = event,
            animationSeq = match.animationSeq + 1L,
            isFinished = finished,
            wonMatch = chasedDown,
            resultText = resultText,
            log = (listOf(event) + match.log).take(40)
        )

        val heroStats = updatedScorecard.firstOrNull { it.playerId == state.careerPlayer.id }
        val heroBatUpdated = if (striker.id == state.careerPlayer.id) {
            state.careerPlayer.copy(
                careerRuns = state.careerPlayer.careerRuns + runsAdded,
                careerBalls = state.careerPlayer.careerBalls + 1,
                careerFours = state.careerPlayer.careerFours + if (runsAdded == 4) 1 else 0,
                careerSixes = state.careerPlayer.careerSixes + if (runsAdded == 6) 1 else 0,
                highScore = maxOf(state.careerPlayer.highScore, heroStats?.runs ?: 0)
            )
        } else {
            state.careerPlayer
        }

        val updatedStandings = if (finished) {
            updateLeagueStandings(state.standings, match.homeTeamId, match.awayTeamId, chasedDown, updatedRuns, match.target, match.maxOvers)
        } else {
            state.standings
        }

        val purseDelta = when {
            chasedDown -> 3.5
            finished -> 1.0
            else -> 0.0
        }
        val fanDelta = when {
            chasedDown -> 18500
            finished -> 2400
            else -> 0
        }

        val heroWicketsBonus = if (finished) Random.nextInt(0, 3) else 0
        val finalHero = heroBatUpdated.copy(
            careerWickets = heroBatUpdated.careerWickets + heroWicketsBonus
        )

        val nextMatchesPlayed = state.matchesPlayed + if (finished) 1 else 0
        val earnedTrophy = finished && chasedDown && nextMatchesPlayed % 6 == 0

        return state.copy(
            matchesPlayed = nextMatchesPlayed,
            wins = state.wins + if (chasedDown) 1 else 0,
            trophiesWon = state.trophiesWon + if (earnedTrophy) 1 else 0,
            purseCrores = ((state.purseCrores + purseDelta) * 100).roundToInt() / 100.0,
            fanBase = state.fanBase + fanDelta,
            careerPlayer = finalHero,
            standings = updatedStandings,
            activeMatch = updatedMatch
        )
    }

    fun simulateOver(state: GameState, aggression: ShotAggression): GameState {
        var current = state
        val remainingInOver = 6 - (current.activeMatch.ballsBowled % 6)
        repeat(remainingInOver) {
            if (!current.activeMatch.isFinished) {
                current = playNextBall(current, aggression)
            }
        }
        return current
    }

    private fun updateLeagueStandings(
        current: List<StandingRow>,
        homeId: String,
        awayId: String,
        homeWon: Boolean,
        homeRuns: Int,
        target: Int,
        overs: Int
    ): List<StandingRow> {
        val marginNrr = ((homeRuns - (target - 1)).toDouble() / overs.coerceAtLeast(1)) * 0.45
        val updated = current.map { row ->
            when (row.teamId) {
                homeId -> row.copy(
                    played = row.played + 1,
                    won = row.won + if (homeWon) 1 else 0,
                    lost = row.lost + if (homeWon) 0 else 1,
                    points = row.points + if (homeWon) 2 else 0,
                    netRunRate = ((row.netRunRate + marginNrr) * 100).roundToInt() / 100.0
                )
                awayId -> row.copy(
                    played = row.played + 1,
                    won = row.won + if (homeWon) 0 else 1,
                    lost = row.lost + if (homeWon) 1 else 0,
                    points = row.points + if (homeWon) 0 else 2,
                    netRunRate = ((row.netRunRate - marginNrr) * 100).roundToInt() / 100.0
                )
                else -> row
            }
        }
        return updated.sortedWith(compareByDescending<StandingRow> { it.points }.thenByDescending { it.netRunRate })
    }

    fun signAuctionPlayer(state: GameState, player: Player): GameState {
        if (state.purseCrores < player.priceCrores) return state
        if (state.customSquadOverrides.any { it.name == player.name }) return state
        val nextSquad = listOf(player) + state.customSquadOverrides
        val nextPool = state.auctionPool.filterNot { it.id == player.id }
        return state.copy(
            purseCrores = ((state.purseCrores - player.priceCrores) * 100).roundToInt() / 100.0,
            customSquadOverrides = nextSquad,
            auctionPool = nextPool,
            fanBase = state.fanBase + 25000
        )
    }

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
}
