package com.cricketmanager.model

enum class PlayerRole(val label: String) {
    BATTER("Batter"),
    PACE_BOWLER("Pace Bowler"),
    SPIN_BOWLER("Spin Bowler"),
    ALL_ROUNDER("All-Rounder"),
    WICKET_KEEPER("Wicket-Keeper")
}

enum class PitchType(val label: String, val battingBonus: Int, val paceBonus: Int, val spinBonus: Int) {
    BATTING_PARADISE("Flat Deck", 10, -5, -5),
    GREEN_SEAM("Green Top", -6, 12, -4),
    DUSTY_TURN("Rank Turner", -8, -4, 14),
    BALANCED("Sporting Pitch", 0, 2, 2)
}

enum class ShotAggression(val label: String, val boundaryBoost: Double, val wicketRisk: Double) {
    DEFENSIVE("Calm", 0.65, 0.55),
    BALANCED("Balanced", 1.0, 1.0),
    ATTACKING("Attack", 1.55, 1.75)
}

data class Player(
    val id: String,
    val name: String,
    val role: PlayerRole,
    val age: Int,
    val batting: Int,   // 1..100
    val bowling: Int,   // 1..100
    val stamina: Int = 100,
    val salaryLakhs: Int = 50,
    val careerRuns: Int = 0,
    val careerWickets: Int = 0
)

data class Franchise(
    val name: String,
    val city: String,
    val purseLakhs: Int,
    val fanBase: Int,
    val squad: List<Player>
)

data class BallEvent(
    val overText: String,
    val runsScored: Int,
    val isWicket: Boolean,
    val commentary: String
)

data class MatchState(
    val opponentName: String = "Mumbai Strikers",
    val pitch: PitchType = PitchType.BALANCED,
    val maxOvers: Int = 5,
    val runs: Int = 0,
    val wickets: Int = 0,
    val ballsBowled: Int = 0,
    val target: Int = 46,
    val isFinished: Boolean = false,
    val resultText: String = "",
    val log: List<BallEvent> = emptyList()
) {
    val oversDisplay: String
        get() = "${ballsBowled / 6}.${ballsBowled % 6}"
}

data class GameState(
    val season: Int = 1,
    val matchesPlayed: Int = 0,
    val wins: Int = 0,
    val careerPlayer: Player,
    val franchise: Franchise,
    val activeMatch: MatchState = MatchState()
)
