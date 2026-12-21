package com.cricketmanager.model

enum class LeagueId(
    val shortName: String,
    val fullName: String,
    val seasonLabel: String,
    val formatLabel: String,
    val defaultOvers: Int,
    val accentHex: Long
) {
    IPL(
        shortName = "IPL",
        fullName = "TATA Indian Premier League",
        seasonLabel = "IPL 2027",
        formatLabel = "T20 Franchise",
        defaultOvers = 20,
        accentHex = 0xFFF5C451
    ),
    BBL(
        shortName = "BBL",
        fullName = "KFC Big Bash League",
        seasonLabel = "BBL 16",
        formatLabel = "T20 Australia",
        defaultOvers = 20,
        accentHex = 0xFF00E5A0
    ),
    SA20(
        shortName = "SA20",
        fullName = "Betway SA20 League",
        seasonLabel = "SA20 2026-27",
        formatLabel = "T20 South Africa",
        defaultOvers = 20,
        accentHex = 0xFF38BDF8
    ),
    ICC(
        shortName = "ICC WC",
        fullName = "ICC World Cup Championship",
        seasonLabel = "ICC 2026-27",
        formatLabel = "International",
        defaultOvers = 20,
        accentHex = 0xFFA855F7
    )
}

enum class PlayerRole(val label: String, val badge: String) {
    BATTER("Batter", "BAT"),
    PACE_BOWLER("Pace Bowler", "PACE"),
    SPIN_BOWLER("Spin Bowler", "SPIN"),
    ALL_ROUNDER("All-Rounder", "AR"),
    WICKET_KEEPER("Wicket-Keeper", "WK")
}

enum class JerseyPattern {
    ROYAL_CHEVRON,
    GOLD_STRIPES,
    FLAME_DIAGONAL,
    CLASSIC_BAND,
    LIGHTNING_V,
    ROYAL_SASH,
    TIGER_SLASH,
    STAR_PANEL
}

data class JerseyKit(
    val primaryHex: Long,
    val secondaryHex: Long,
    val trimHex: Long,
    val numberHex: Long,
    val pattern: JerseyPattern,
    val sponsorTag: String
)

enum class PitchType(
    val label: String,
    val shortNote: String,
    val battingBonus: Int,
    val paceBonus: Int,
    val spinBonus: Int
) {
    BATTING_PARADISE("Flat Deck", "High-scoring belter", 10, -4, -4),
    GREEN_SEAM("Green Top", "Seam & bounce early", -6, 12, -3),
    DUSTY_TURN("Rank Turner", "Grip & sharp spin", -7, -3, 13),
    BALANCED("Sporting Pitch", "Fair bat-ball contest", 2, 3, 3)
}

enum class ShotAggression(
    val label: String,
    val subLabel: String,
    val boundaryBoost: Double,
    val wicketRisk: Double,
    val dotReduction: Double
) {
    DEFENSIVE("Calm", "Rotate strike", 0.55, 0.45, 0.85),
    BALANCED("Timed", "Find the gaps", 1.05, 0.95, 1.0),
    ATTACKING("Loft", "Clear ropes", 1.65, 1.75, 1.15)
}

data class Player(
    val id: String,
    val name: String,
    val country: String,
    val role: PlayerRole,
    val jerseyNumber: Int,
    val age: Int,
    val batting: Int,
    val bowling: Int,
    val fielding: Int = 78,
    val priceCrores: Double = 4.0,
    val isCaptain: Boolean = false,
    val isOverseas: Boolean = false,
    val careerRuns: Int = 0,
    val careerBalls: Int = 0,
    val careerWickets: Int = 0,
    val careerFours: Int = 0,
    val careerSixes: Int = 0,
    val highScore: Int = 0
) {
    val overallRating: Int
        get() = when (role) {
            PlayerRole.BATTER, PlayerRole.WICKET_KEEPER -> ((batting * 0.78) + (fielding * 0.22)).toInt()
            PlayerRole.PACE_BOWLER, PlayerRole.SPIN_BOWLER -> ((bowling * 0.78) + (fielding * 0.22)).toInt()
            PlayerRole.ALL_ROUNDER -> ((batting * 0.45) + (bowling * 0.45) + (fielding * 0.10)).toInt()
        }
}

data class TeamClub(
    val id: String,
    val leagueId: LeagueId,
    val name: String,
    val shortCode: String,
    val homeGround: String,
    val city: String,
    val titlesWon: Int,
    val jersey: JerseyKit,
    val squad: List<Player>
) {
    val teamRating: Int
        get() = if (squad.isEmpty()) 75 else squad.take(11).map { it.overallRating }.average().toInt()
}

data class WagonShot(
    val angleDegrees: Float,
    val distanceRatio: Float,
    val runs: Int,
    val isWicket: Boolean
)

data class BallEvent(
    val id: Long,
    val overText: String,
    val batterName: String,
    val bowlerName: String,
    val runsScored: Int,
    val isWicket: Boolean,
    val isPace: Boolean,
    val speedKmh: Float,
    val shotAngleDeg: Float,
    val shotDistance: Float,
    val commentary: String
)

data class BatterMatchStats(
    val playerId: String,
    val playerName: String,
    val runs: Int = 0,
    val balls: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    val isOut: Boolean = false
)

data class StandingRow(
    val teamId: String,
    val teamName: String,
    val shortCode: String,
    val played: Int = 0,
    val won: Int = 0,
    val lost: Int = 0,
    val points: Int = 0,
    val netRunRate: Double = 0.0
)

data class MatchState(
    val leagueId: LeagueId = LeagueId.IPL,
    val homeTeamId: String = "rcb",
    val awayTeamId: String = "mi",
    val stadiumName: String = "M. Chinnaswamy Stadium, Bengaluru",
    val pitch: PitchType = PitchType.BATTING_PARADISE,
    val maxOvers: Int = 5,
    val runs: Int = 0,
    val wickets: Int = 0,
    val ballsBowled: Int = 0,
    val target: Int = 58,
    val strikerIndex: Int = 0,
    val nonStrikerIndex: Int = 1,
    val nextBatterIndex: Int = 2,
    val currentBowlerIndex: Int = 0,
    val batterScorecard: List<BatterMatchStats> = emptyList(),
    val wagonShots: List<WagonShot> = emptyList(),
    val lastEvent: BallEvent? = null,
    val animationSeq: Long = 0L,
    val isFinished: Boolean = false,
    val wonMatch: Boolean = false,
    val resultText: String = "",
    val log: List<BallEvent> = emptyList()
) {
    val oversDisplay: String
        get() = "${ballsBowled / 6}.${ballsBowled % 6}"

    val currentRunRate: Double
        get() = if (ballsBowled == 0) 0.0 else (runs.toDouble() / (ballsBowled / 6.0))

    val requiredRunRate: Double
        get() {
            val ballsLeft = (maxOvers * 6 - ballsBowled).coerceAtLeast(1)
            val runsLeft = (target - runs).coerceAtLeast(0)
            return runsLeft.toDouble() / (ballsLeft / 6.0)
        }
}

data class GameState(
    val activeLeague: LeagueId = LeagueId.IPL,
    val selectedTeamId: String = "rcb",
    val seasonNumber: Int = 1,
    val trophiesWon: Int = 0,
    val matchesPlayed: Int = 0,
    val wins: Int = 0,
    val purseCrores: Double = 32.5,
    val fanBase: Int = 185000,
    val careerPlayer: Player,
    val customSquadOverrides: List<Player> = emptyList(),
    val auctionPool: List<Player> = emptyList(),
    val standings: List<StandingRow> = emptyList(),
    val selectedOversPerMatch: Int = 5,
    val activeMatch: MatchState = MatchState()
)
