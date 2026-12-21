package com.cricketmanager.engine

import com.cricketmanager.model.BallEvent
import com.cricketmanager.model.Franchise
import com.cricketmanager.model.GameState
import com.cricketmanager.model.MatchState
import com.cricketmanager.model.PitchType
import com.cricketmanager.model.Player
import com.cricketmanager.model.PlayerRole
import com.cricketmanager.model.ShotAggression
import kotlin.random.Random

object MatchEngine {

    fun createNewGame(playerName: String = "Aarav Rao", teamName: String = "Coastal Royals"): GameState {
        val hero = Player(
            id = "p_hero",
            name = playerName,
            role = PlayerRole.ALL_ROUNDER,
            age = 19,
            batting = 64,
            bowling = 68,
            salaryLakhs = 40
        )

        val starterSquad = listOf(
            hero,
            Player("p_2", "Rohan Kulkarni", PlayerRole.BATTER, 24, batting = 76, bowling = 25, salaryLakhs = 120),
            Player("p_3", "Vikram Nair", PlayerRole.WICKET_KEEPER, 26, batting = 72, bowling = 15, salaryLakhs = 95),
            Player("p_4", "Karan Verma", PlayerRole.PACE_BOWLER, 23, batting = 30, bowling = 78, salaryLakhs = 140),
            Player("p_5", "Imran Shaikh", PlayerRole.SPIN_BOWLER, 27, batting = 35, bowling = 75, salaryLakhs = 110)
        )

        return GameState(
            careerPlayer = hero,
            franchise = Franchise(
                name = teamName,
                city = "Bengaluru",
                purseLakhs = 1500,
                fanBase = 12500,
                squad = starterSquad
            ),
            activeMatch = createFreshMatch()
        )
    }

    fun createFreshMatch(): MatchState {
        val opponents = listOf("Mumbai Strikers", "Chennai Kings XI", "Delhi Titans", "Hyderabad Blasters")
        val pitch = PitchType.entries.random()
        val maxOvers = 5
        val target = Random.nextInt(38, 62)
        return MatchState(
            opponentName = opponents.random(),
            pitch = pitch,
            maxOvers = maxOvers,
            target = target
        )
    }

    fun playNextBall(state: GameState, aggression: ShotAggression): GameState {
        val match = state.activeMatch
        if (match.isFinished) return state

        val batterSkill = (state.careerPlayer.batting + match.pitch.battingBonus).coerceIn(15, 99)
        val bowlerSkill = (68 + match.pitch.paceBonus).coerceIn(15, 99)
        val skillGap = (batterSkill - bowlerSkill) / 100.0

        val wicketChance = (0.065 - skillGap * 0.04).coerceIn(0.02, 0.16) * aggression.wicketRisk
        val sixChance = (0.06 + skillGap * 0.05).coerceIn(0.02, 0.18) * aggression.boundaryBoost
        val fourChance = (0.12 + skillGap * 0.06).coerceIn(0.05, 0.25) * aggression.boundaryBoost
        val doubleChance = 0.14
        val singleChance = 0.34

        val roll = Random.nextDouble()
        val nextBallNum = match.ballsBowled + 1
        val overLabel = "${(nextBallNum - 1) / 6}.${(nextBallNum - 1) % 6 + 1}"

        var runsAdded = 0
        var wicketFell = false
        val text: String

        when {
            roll < wicketChance -> {
                wicketFell = true
                text = "OUT! Sharp catch inside the ring after an edge."
            }
            roll < wicketChance + sixChance -> {
                runsAdded = 6
                text = "SIX! Clean strike sailing straight over long-on!"
            }
            roll < wicketChance + sixChance + fourChance -> {
                runsAdded = 4
                text = "FOUR! Timed crisply through the cover gap."
            }
            roll < wicketChance + sixChance + fourChance + doubleChance -> {
                runsAdded = 2
                text = "Two runs pushed neatly into the deep mid-wicket pocket."
            }
            roll < wicketChance + sixChance + fourChance + doubleChance + singleChance -> {
                runsAdded = 1
                text = "Quick single rotated off the back foot."
            }
            else -> {
                text = "Dot ball. Tight length cramps the batter for room."
            }
        }

        val updatedRuns = match.runs + runsAdded
        val updatedWickets = match.wickets + if (wicketFell) 1 else 0
        val event = BallEvent(overLabel, runsAdded, wicketFell, text)

        val chasedDown = updatedRuns >= match.target
        val allOut = updatedWickets >= 10
        val oversDone = nextBallNum >= match.maxOvers * 6
        val finished = chasedDown || allOut || oversDone

        val result = when {
            chasedDown -> "WON by ${10 - updatedWickets} wickets!"
            finished && updatedRuns == match.target - 1 -> "MATCH TIED!"
            finished -> "LOST by ${match.target - 1 - updatedRuns} runs."
            else -> ""
        }

        val updatedMatch = match.copy(
            runs = updatedRuns,
            wickets = updatedWickets,
            ballsBowled = nextBallNum,
            isFinished = finished,
            resultText = result,
            log = (listOf(event) + match.log).take(30)
        )

        val updatedPlayer = state.careerPlayer.copy(
            careerRuns = state.careerPlayer.careerRuns + runsAdded
        )

        val prizeMoney = if (chasedDown) 75 else if (finished) 20 else 0
        val fanBoost = if (chasedDown) 800 else 150

        return state.copy(
            matchesPlayed = state.matchesPlayed + if (finished) 1 else 0,
            wins = state.wins + if (chasedDown) 1 else 0,
            careerPlayer = updatedPlayer,
            franchise = state.franchise.copy(
                purseLakhs = state.franchise.purseLakhs + prizeMoney,
                fanBase = state.franchise.fanBase + if (finished) fanBoost else 0
            ),
            activeMatch = updatedMatch
        )
    }

    fun trainSkill(state: GameState, trainBatting: Boolean): GameState {
        val cost = 25
        if (state.franchise.purseLakhs < cost) return state
        val player = state.careerPlayer
        val upgraded = if (trainBatting) {
            player.copy(batting = (player.batting + 2).coerceAtMost(99))
        } else {
            player.copy(bowling = (player.bowling + 2).coerceAtMost(99))
        }
        return state.copy(
            careerPlayer = upgraded,
            franchise = state.franchise.copy(purseLakhs = state.franchise.purseLakhs - cost)
        )
    }
}
