package com.cricketmanager.model

import java.util.Locale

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
    BALANCED("Timed", "Find gaps", 1.05, 0.95, 1.0),
    ATTACKING("Loft", "Clear ropes", 1.65, 1.75, 1.15)
}

enum class ShotDirection(
    val label: String,
    val angleMinDeg: Float,
    val angleMaxDeg: Float
) {
    OFF_SIDE("Off Side", 165f, 248f),
    STRAIGHT("Straight", 252f, 288f),
    LEG_SIDE("Leg Side", 292f, 375f)
}

enum class TimingGrade(
    val label: String,
    val boundaryMultiplier: Double,
    val wicketMultiplier: Double
) {
    PERFECT("PERFECT MIDDLE!", 1.55, 0.35),
    GOOD("GOOD TIMING", 1.15, 0.80),
    EARLY_LATE("MISTIMED", 0.70, 1.55),
    EDGE("THICK EDGE!", 0.45, 2.30)
}

enum class DeliveryType(
    val label: String,
    val subLabel: String,
    val speedDelta: Float,
    val swingFactor: Float,
    val wicketBoost: Double,
    val boundaryRisk: Double,
    val pitchLengthRatio: Float
) {
    YORKER("Yorker", "Toe-crusher", 4.5f, 0.25f, 1.35, 0.82, 0.88f),
    GOOD_LENGTH("Good Len", "Top of off", 1.0f, 0.65f, 1.15, 0.88, 0.62f),
    BOUNCER("Bouncer", "Short & sharp", 5.5f, 0.20f, 1.25, 1.32, 0.36f),
    SLOWER_GOOGLY("Slower/Spin", "Deception", -14.0f, 1.35f, 1.30, 1.12, 0.66f)
}

enum class InningsMode {
    BATTING,
    BOWLING
}

enum class PlayoffStage(val label: String) {
    LEAGUE("League Stage"),
    QUALIFIER_1("Qualifier 1"),
    ELIMINATOR("Eliminator"),
    QUALIFIER_2("Qualifier 2"),
    FINAL("GRAND FINAL")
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

data class HawkEyeDelivery(
    val pitchXNorm: Float,       // -1f (leg/off) .. +1f
    val pitchYNorm: Float,       // 0.25f (short) .. 0.92f (yorker)
    val swingOffsetNorm: Float,  // lateral deviation after bounce
    val isWicket: Boolean,
    val runs: Int,
    val deliveryLabel: String,
    val speedKmh: Float,
    val impactNote: String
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
    val commentary: String,
    val deliveryLabel: String = "Good Len",
    val timingLabel: String = "Timed",
    val pitchXNorm: Float = 0f,
    val pitchYNorm: Float = 0.64f,
    val swingOffsetNorm: Float = 0.18f,
    val isUserBatting: Boolean = true
)

data class BatterMatchStats(
    val playerId: String,
    val playerName: String,
    val runs: Int = 0,
    val balls: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    val isOut: Boolean = false
) {
    val strikeRate: Double
        get() = if (balls == 0) 0.0 else (runs * 100.0) / balls
}

data class BowlerMatchStats(
    val playerId: String,
    val playerName: String,
    val balls: Int = 0,
    val runsConceded: Int = 0,
    val wickets: Int = 0,
    val maidens: Int = 0
) {
    val oversText: String
        get() = "${balls / 6}.${balls % 6}"

    val economyText: String
        get() = if (balls == 0) "0.0" else String.format(Locale.US, "%.1f", runsConceded / (balls / 6.0))
}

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

data class SeasonPlayerStat(
    val playerId: String,
    val playerName: String,
    val teamShortCode: String,
    val runs: Int = 0,
    val balls: Int = 0,
    val wickets: Int = 0,
    val runsConceded: Int = 0,
    val ballsBowled: Int = 0
) {
    val strikeRate: Double
        get() = if (balls == 0) 0.0 else (runs * 100.0) / balls

    val economy: Double
        get() = if (ballsBowled == 0) 0.0 else runsConceded / (ballsBowled / 6.0)
}

data class SeasonFixture(
    val id: String,
    val roundNumber: Int,
    val stage: PlayoffStage,
    val homeTeamId: String,
    val awayTeamId: String,
    val isCompleted: Boolean = false,
    val summary: String = "",
    val winnerTeamId: String = ""
)

data class LiveAuctionState(
    val isActive: Boolean = false,
    val currentPlayer: Player? = null,
    val currentBidCrores: Double = 0.0,
    val highestBidderTeamId: String = "",
    val highestBidderCode: String = "",
    val rtmCardsLeft: Int = 2,
    val countdownSec: Int = 6,
    val awaitRtmDecision: Boolean = false,
    val gavelStatus: String = "Select a marquee star to begin live bidding",
    val bidLog: List<String> = emptyList(),
    val soldBanner: String = ""
)

data class MatchState(
    val leagueId: LeagueId = LeagueId.IPL,
    val homeTeamId: String = "rcb",
    val awayTeamId: String = "mi",
    val stadiumName: String = "M. Chinnaswamy Stadium, Bengaluru",
    val pitch: PitchType = PitchType.BATTING_PARADISE,
    val maxOvers: Int = 5,
    val inningsNumber: Int = 1,
    val userBattingFirst: Boolean = true,
    val inningsMode: InningsMode = InningsMode.BATTING,
    val firstInningsRuns: Int = 0,
    val firstInningsWickets: Int = 0,
    val firstInningsOvers: String = "0.0",
    val runs: Int = 0,
    val wickets: Int = 0,
    val ballsBowled: Int = 0,
    val target: Int = 0,
    val strikerIndex: Int = 0,
    val nonStrikerIndex: Int = 1,
    val nextBatterIndex: Int = 2,
    val currentBowlerIndex: Int = 0,
    val selectedUserBowlerId: String = "",
    val currentOverRuns: Int = 0,
    val batterScorecard: List<BatterMatchStats> = emptyList(),
    val bowlerScorecard: List<BowlerMatchStats> = emptyList(),
    val firstInningsBatting: List<BatterMatchStats> = emptyList(),
    val firstInningsBowling: List<BowlerMatchStats> = emptyList(),
    val wagonShots: List<WagonShot> = emptyList(),
    val hawkEyeHistory: List<HawkEyeDelivery> = emptyList(),
    val lastEvent: BallEvent? = null,
    val animationSeq: Long = 0L,
    val inningsBreakPending: Boolean = false,
    val isFinished: Boolean = false,
    val wonMatch: Boolean = false,
    val resultText: String = "",
    val manOfTheMatch: String = "",
    val manOfTheMatchSummary: String = "",
    val fixtureId: String = "",
    val stage: PlayoffStage = PlayoffStage.LEAGUE,
    val log: List<BallEvent> = emptyList()
) {
    val oversDisplay: String
        get() = "${ballsBowled / 6}.${ballsBowled % 6}"

    val currentRunRate: Double
        get() = if (ballsBowled == 0) 0.0 else (runs.toDouble() / (ballsBowled / 6.0))

    val requiredRunRate: Double
        get() {
            if (inningsNumber < 2 || target <= 0) return 0.0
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
    val purseCrores: Double = 36.0,
    val fanBase: Int = 185000,
    val careerPlayer: Player,
    val customSquadOverrides: List<Player> = emptyList(),
    val auctionPool: List<Player> = emptyList(),
    val standings: List<StandingRow> = emptyList(),
    val fixtures: List<SeasonFixture> = emptyList(),
    val seasonStats: List<SeasonPlayerStat> = emptyList(),
    val liveAuction: LiveAuctionState = LiveAuctionState(),
    val selectedOversPerMatch: Int = 5,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val lastChampionBanner: String = "",
    val activeMatch: MatchState = MatchState()
)
