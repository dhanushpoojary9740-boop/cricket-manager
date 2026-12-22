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
    ),
    LEGENDS(
        shortName = "LEGENDS",
        fullName = "All-Time Greats & World XI",
        seasonLabel = "ATG XI",
        formatLabel = "Legends / Icons",
        defaultOvers = 20,
        accentHex = 0xFFFBBF24
    )
}

enum class MatchFormat(
    val label: String,
    val overs: Int,
    val isRedBall: Boolean
) {
    T20_5("5 OV", 5, false),
    T20_10("10 OV", 10, false),
    T20_20("T20", 20, false),
    ODI_50("ODI", 50, false),
    TEST("TEST", 90, true);

    companion object {
        fun fromOvers(ov: Int): MatchFormat =
            entries.firstOrNull { it.overs == ov } ?: T20_5
    }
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

enum class WeatherCondition(
    val label: String,
    val swingDelta: Float,
    val spinFactor: Float
) {
    SUNNY("Sunny", 0.0f, 1.08f),
    OVERCAST("Overcast", 0.42f, 0.92f),
    HUMID_DEW("Humid / Dew", -0.18f, 0.80f)
}

enum class FormState(val label: String, val arrow: String, val bonus: Int) {
    HOT("HOT", "↑", 5),
    STEADY("OK", "→", 0),
    COLD("COLD", "↓", -5)
}

enum class ControlMode(val label: String) {
    CLUTCH("Clutch Meter"),
    CAPTAIN_SIM("Captain Sim")
}

/**
 * Coordinates are normalized relative to oval radius (-1..1 for X and Y).
 * Batter stands near (0, +0.26); Bowler delivers from (0, -0.26).
 */
data class FieldDot(val x: Float, val y: Float)

enum class FieldPreset(
    val label: String,
    val shortLabel: String,
    val boundarySaveBoost: Double,
    val wicketBoost: Double,
    val singleLimit: Double,
    val dots: List<FieldDot>
) {
    SLIP_CORDON(
        label = "Slip Attack",
        shortLabel = "SLIP",
        boundarySaveBoost = 0.86,
        wicketBoost = 1.28,
        singleLimit = 1.10,
        dots = listOf(
            FieldDot(-0.14f, 0.36f), // 1st slip
            FieldDot(-0.24f, 0.32f), // 2nd slip
            FieldDot(-0.34f, 0.24f), // gully
            FieldDot(-0.46f, 0.06f), // point
            FieldDot(-0.42f, -0.22f), // cover
            FieldDot(-0.20f, -0.44f), // mid-off
            FieldDot(0.20f, -0.44f), // mid-on
            FieldDot(0.42f, -0.04f), // mid-wicket
            FieldDot(0.26f, 0.28f)   // fine leg
        )
    ),
    POWERPLAY_RING(
        label = "Powerplay Ring",
        shortLabel = "RING",
        boundarySaveBoost = 1.0,
        wicketBoost = 1.06,
        singleLimit = 0.84,
        dots = listOf(
            FieldDot(-0.48f, 0.14f), // backward point
            FieldDot(-0.50f, -0.14f), // extra cover
            FieldDot(-0.28f, -0.44f), // mid-off
            FieldDot(0.26f, -0.44f), // mid-on
            FieldDot(0.50f, -0.14f), // mid-wicket
            FieldDot(0.46f, 0.16f), // square leg
            FieldDot(0.30f, 0.56f), // fine leg
            FieldDot(-0.42f, 0.54f), // third man
            FieldDot(-0.18f, 0.36f)  // short third / slip
        )
    ),
    OFF_SIDE_TRAP(
        label = "Off-Side Trap",
        shortLabel = "OFF",
        boundarySaveBoost = 1.12,
        wicketBoost = 1.12,
        singleLimit = 0.92,
        dots = listOf(
            FieldDot(-0.26f, 0.32f), // slip
            FieldDot(-0.48f, 0.18f), // point
            FieldDot(-0.52f, -0.05f), // cover point
            FieldDot(-0.46f, -0.30f), // extra cover
            FieldDot(-0.80f, -0.18f), // deep cover
            FieldDot(-0.76f, 0.24f), // deep point
            FieldDot(-0.24f, -0.68f), // long-off
            FieldDot(0.26f, -0.42f), // mid-on
            FieldDot(0.48f, 0.08f)   // square leg
        )
    ),
    LEG_SIDE_TRAP(
        label = "Leg-Side Trap",
        shortLabel = "LEG",
        boundarySaveBoost = 1.10,
        wicketBoost = 1.14,
        singleLimit = 0.90,
        dots = listOf(
            FieldDot(-0.44f, 0.04f), // point
            FieldDot(-0.26f, -0.42f), // mid-off
            FieldDot(0.26f, -0.70f), // long-on
            FieldDot(0.48f, -0.18f), // mid-wicket
            FieldDot(0.82f, -0.10f), // deep mid-wicket
            FieldDot(0.50f, 0.14f), // square leg
            FieldDot(0.76f, 0.28f), // deep square
            FieldDot(0.32f, 0.38f), // short fine
            FieldDot(0.38f, 0.72f)  // fine leg
        )
    ),
    DEATH_SPREAD(
        label = "Death Spread",
        shortLabel = "DEATH",
        boundarySaveBoost = 1.28,
        wicketBoost = 0.94,
        singleLimit = 1.14,
        dots = listOf(
            FieldDot(-0.76f, 0.34f), // deep third
            FieldDot(-0.84f, -0.08f), // deep cover
            FieldDot(-0.48f, -0.72f), // long-off
            FieldDot(0.44f, -0.74f), // long-on
            FieldDot(0.84f, -0.10f), // deep mid-wicket
            FieldDot(0.76f, 0.32f), // deep square leg
            FieldDot(0.28f, 0.78f), // deep fine leg
            FieldDot(-0.42f, -0.22f), // cover
            FieldDot(0.42f, -0.16f)   // mid-wicket
        )
    )
}

enum class BowlingLine(val label: String, val xBias: Float, val edgeBoost: Double) {
    WIDE_OFF("Wide Off", -0.56f, 1.10),
    OFF_STUMP("Off Stump", -0.24f, 1.18),
    MIDDLE("Middle", 0.04f, 1.05),
    LEG_STUMP("Leg", 0.36f, 0.94)
}

enum class BowlingLength(val label: String, val yRatio: Float, val wicketBoost: Double, val boundaryRisk: Double) {
    YORKER("Yorker", 0.88f, 1.26, 0.80),
    FULL("Full", 0.74f, 1.08, 1.06),
    GOOD("Good", 0.60f, 1.18, 0.86),
    SHORT("Short", 0.36f, 1.12, 1.24)
}


enum class CoachPhilosophy(
    val label: String,
    val shortLabel: String,
    val description: String,
    val batMod: Double,
    val bwlMod: Double,
    val wktRiskMod: Double,
    val spinBonus: Int,
    val youthGrowthBonus: Int
) {
    BALANCED_PRO("Balanced Pro", "BALANCED", "Smart matchups & situational tempo", 1.0, 1.0, 1.0, 0, 0),
    AGGRESSIVE_BAZBALL("Ultra Attack", "BAZBALL", "Positive intent & boundary pressure", 1.14, 0.96, 1.14, 0, 0),
    DEFENSIVE_ATTRITION("Disciplined", "ATTRITION", "Protect wickets & choke scoring", 0.92, 1.08, 0.80, 1, 0),
    SPIN_CHOKE("Spin Master", "SPIN", "Build spin traps & dry up overs", 0.98, 1.05, 0.96, 5, 0),
    YOUTH_DEVELOPMENT("Youth Builder", "YOUTH", "Faster youngster growth & morale", 1.0, 1.0, 0.98, 0, 1)
}

enum class TeamTempo(
    val label: String,
    val shortLabel: String,
    val boundaryBoost: Double,
    val wicketRisk: Double,
    val dotReduction: Double,
    val pressureDelta: Int
) {
    DEFEND("Defend", "DEF", 0.50, 0.42, 0.78, -1),
    BUILD("Build", "BUILD", 0.88, 0.78, 0.96, 0),
    ATTACK("Attack", "ATK", 1.28, 1.24, 1.12, 1),
    ALL_OUT("All-Out", "SLOG", 1.68, 1.72, 1.20, 3)
}

enum class BatterOrder(
    val label: String,
    val shortLabel: String,
    val boundaryMult: Double,
    val wicketMult: Double,
    val singleMult: Double
) {
    ANCHOR("Anchor", "ANCH", 0.62, 0.58, 0.95),
    ROTATE("Rotate Strike", "ROT", 0.82, 0.74, 1.25),
    NORMAL("Play Natural", "NAT", 1.0, 1.0, 1.0),
    HIT_GAPS("Find Gaps", "GAPS", 1.22, 1.12, 1.10),
    POWER_HIT("Power-Hit", "PWR", 1.56, 1.58, 0.86)
}

enum class BowlingPlan(
    val label: String,
    val shortLabel: String,
    val lineBias: BowlingLine,
    val lengthBias: BowlingLength,
    val wicketMult: Double,
    val boundaryRisk: Double,
    val wideRiskMult: Double
) {
    ATTACK_STUMPS("Attack Stumps", "STUMPS", BowlingLine.OFF_STUMP, BowlingLength.GOOD, 1.16, 1.02, 0.90),
    HOLD_LINE("Hold Line", "HOLD", BowlingLine.WIDE_OFF, BowlingLength.GOOD, 0.96, 0.78, 1.05),
    BOUNCE_TRAP("Bounce Trap", "BOUNCE", BowlingLine.MIDDLE, BowlingLength.SHORT, 1.18, 1.26, 1.15),
    DEATH_YORKERS("Death Yorkers", "YORKER", BowlingLine.MIDDLE, BowlingLength.YORKER, 1.28, 0.76, 1.35),
    SPIN_CHOKE("Spin Choke", "CHOKE", BowlingLine.OFF_STUMP, BowlingLength.FULL, 1.12, 0.84, 0.82)
}

enum class TeamTalkTone(val label: String, val desc: String) {
    CALM_FOCUS("Calm Focus", "Cut pressure & steady nerves"),
    FIERY_PASSION("Fired Up", "High risk/reward intensity"),
    ENCOURAGE("Encourage", "Lift dressing-room morale"),
    TACTICAL_DETAIL("Tactical Plan", "Matchup focus (+skill)"),
    CRITICIZE("Demand More", "Push lazy/trailing squads")
}

enum class TrainingFocus(
    val label: String,
    val shortLabel: String,
    val desc: String,
    val batGain: Int,
    val bwlGain: Int,
    val fldGain: Int,
    val staminaDelta: Int,
    val moraleDelta: Int
) {
    BALANCED_NETS("Balanced Nets", "NETS", "All-round skills + light load", 1, 1, 1, -3, 2),
    BATTING_POWER("Batting Power", "BAT", "+2 BAT drills across squad", 2, 0, 0, -6, 1),
    DEATH_BOWLING("Death Bowling", "BWL", "+2 BWL yorker/seam school", 0, 2, 0, -7, 0),
    SPIN_ACADEMY("Spin Academy", "SPIN", "+2 BWL for spinners/ARs", 0, 2, 1, -5, 1),
    FITNESS_FIELDING("Fitness & Field", "FIT", "+2 FLD & higher stamina cap", 0, 0, 2, -2, 3),
    RECOVERY_REST("Recovery & Rest", "REST", "Full stamina & morale boost", 0, 0, 0, 18, 8)
}

enum class KeyMomentAlert(val label: String) {
    NONE(""),
    WICKET("WICKET FALLEN"),
    FIFTY("HALF-CENTURY"),
    HUNDRED("CENTURY"),
    HAT_TRICK_BALL("HAT-TRICK BALL"),
    DRS_APPEAL("DRS APPEAL"),
    CLUTCH_FINAL_OVER("FINAL OVER"),
    POWERPLAY_END("POWERPLAY END"),
    COLLAPSE("BATTING COLLAPSE"),
    PARTNERSHIP_FIFTY("50 PARTNERSHIP")
}

data class PressOption(
    val label: String,
    val toneTag: String,
    val moraleDelta: Int,
    val boardDelta: Int,
    val fansDelta: Int,
    val mediaDelta: Int
)

data class PressQuestion(
    val headline: String,
    val prompt: String,
    val options: List<PressOption>
)

data class JobOffer(
    val id: String,
    val teamId: String,
    val leagueId: LeagueId,
    val teamName: String,
    val shortCode: String,
    val objective: String,
    val budgetCr: Double,
    val requiredReputation: Int
)

data class CoachProfile(
    val name: String = "Head Coach",
    val age: Int = 34,
    val nationality: String = "IND",
    val philosophy: CoachPhilosophy = CoachPhilosophy.BALANCED_PRO,
    val reputation: Int = 58,           // 0..100
    val boardConfidence: Int = 72,      // 0..100
    val seasonObjective: String = "Reach Playoffs (Top 4)",
    val tacticalIQ: Int = 74,
    val manManagement: Int = 72,
    val youthDev: Int = 68,
    val auctionSavvy: Int = 70,
    val mediaHandling: Int = 66,
    val careerMatches: Int = 0,
    val careerWins: Int = 0,
    val careerLosses: Int = 0,
    val careerDraws: Int = 0,
    val careerTrophies: Int = 0,
    val teamsManaged: Int = 1,
    val trainingCampsUsedThisSeason: Int = 0
) {
    val coachRating: Int
        get() = (tacticalIQ + manManagement + youthDev + auctionSavvy + mediaHandling) / 5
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
    val pitchXNorm: Float,
    val pitchYNorm: Float,
    val swingOffsetNorm: Float,
    val isWicket: Boolean,
    val runs: Int,
    val deliveryLabel: String,
    val speedKmh: Float,
    val impactNote: String
)

data class DrsPendingReview(
    val id: Long = 0L,
    val batterName: String = "",
    val bowlerName: String = "",
    val deliveryLabel: String = "Good Len",
    val isUserReviewing: Boolean = true,
    val originalDecisionOut: Boolean = true,
    val pitchingLabel: String = "IN LINE",
    val impactLabel: String = "IN LINE",
    val wicketsLabel: String = "HITTING",
    val finalOut: Boolean = true,
    val isUmpiresCall: Boolean = false,
    val countdownSec: Int = 15,
    val pitchXNorm: Float = 0f,
    val pitchYNorm: Float = 0.62f,
    val swingOffsetNorm: Float = 0.15f,
    val speedKmh: Float = 138.0f
)

data class TacticalState(
    val fieldPreset: FieldPreset = FieldPreset.POWERPLAY_RING,
    val bowlingLine: BowlingLine = BowlingLine.OFF_STUMP,
    val bowlingLength: BowlingLength = BowlingLength.GOOD,
    val weather: WeatherCondition = WeatherCondition.SUNNY,
    val pitchWear: Int = 10,
    val controlMode: ControlMode = ControlMode.CLUTCH,
    val reviewsLeftUser: Int = 2,
    val reviewsLeftOpp: Int = 2,
    val impactSubUsedUser: Boolean = false,
    val pendingDrs: DrsPendingReview? = null,
    val lastDrsVerdict: String = "",
    val drsOverlayActive: Boolean = false,
    val testDay: Int = 1,
    val testSession: Int = 1,
    val userDeclaredInnings: Boolean = false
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
    val isUserBatting: Boolean = true,
    val isExtra: Boolean = false,
    val isLegalBall: Boolean = true,
    val extraTag: String = "",
    val isFreeHitDelivery: Boolean = false,
    val carryMeters: Float = 0f,
    val apexMeters: Float = 0f,
    val deviationDeg: Float = 0f
)

data class BatterMatchStats(
    val playerId: String,
    val playerName: String,
    val runs: Int = 0,
    val balls: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    val isOut: Boolean = false,
    val howOut: String = ""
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
    val maidens: Int = 0,
    val wides: Int = 0,
    val noBalls: Int = 0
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
    val netRunRate: Double = 0.0,
    val bonusPoints: Int = 0,
    val ties: Int = 0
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


data class OverSummary(
    val overNumber: Int,
    val runsInOver: Int,
    val cumulativeRuns: Int,
    val wicketsInOver: Int
)

data class FallOfWicket(
    val wicketNumber: Int,
    val runs: Int,
    val overText: String,
    val batterName: String
)

data class SponsorDeal(
    val id: String,
    val name: String,
    val category: String,
    val signingFeeCr: Double,
    val bonusPerWinCr: Double
)

data class MentorProfile(
    val id: String,
    val name: String,
    val defaultTeamId: String,
    val specialty: String,
    val costCr: Double,
    val batBoost: Int,
    val bwlBoost: Int,
    val composureNote: String
)

data class YouthProspect(
    val id: String,
    val name: String,
    val country: String,
    val role: PlayerRole,
    val age: Int,
    val batting: Int,
    val bowling: Int,
    val fielding: Int,
    val potential: Int,
    val costCr: Double
)

data class FranchiseBusinessState(
    val stadiumLevel: Int = 1,
    val pitchLevel: Int = 1,
    val sponsorId: String = "sp_starter",
    val sponsorName: String = "Regional Telecom",
    val sponsorWinBonusCr: Double = 0.8,
    val welfareFundCr: Double = 0.0,
    val totalTicketRevenueCr: Double = 0.0,
    val activeMentorId: String = "",
    val activeMentorName: String = "",
    val mentorBatBoost: Int = 0,
    val mentorBwlBoost: Int = 0,
    val battingCoachLevel: Int = 1,
    val bowlingCoachLevel: Int = 1,
    val injuredPlayerDays: Map<String, Int> = emptyMap(),
    val youthPool: List<YouthProspect> = emptyList(),
    val financeLog: List<String> = emptyList()
)

data class HeadToHeadRow(
    val opponentId: String,
    val opponentCode: String,
    val played: Int = 0,
    val won: Int = 0,
    val lost: Int = 0
)

data class HallOfFameEntry(
    val season: Int,
    val leagueLabel: String,
    val championName: String,
    val orangeCap: String,
    val purpleCap: String
)

data class RecordsBookState(
    val highestTotalScore: Int = 0,
    val highestTotalTeam: String = "—",
    val highestTotalSeason: String = "—",
    val fastestFiftyBalls: Int = 999,
    val fastestFiftyHolder: String = "—",
    val bestBowlingWkts: Int = 0,
    val bestBowlingRuns: Int = 999,
    val bestBowlingHolder: String = "—",
    val headToHead: List<HeadToHeadRow> = emptyList(),
    val hallOfFame: List<HallOfFameEntry> = emptyList()
)


data class ExtrasBreakdown(
    val byes: Int = 0,
    val legByes: Int = 0,
    val wides: Int = 0,
    val noBalls: Int = 0,
    val penalty: Int = 0
) {
    val total: Int
        get() = byes + legByes + wides + noBalls + penalty

    val displayLine: String
        get() = "$total (b $byes, lb $legByes, w $wides, nb $noBalls, p $penalty)"
}

data class InningsArchive(
    val inningsNumber: Int,
    val battingTeamCode: String,
    val bowlingTeamCode: String,
    val runs: Int,
    val wickets: Int,
    val oversText: String,
    val declared: Boolean = false,
    val extras: ExtrasBreakdown = ExtrasBreakdown(),
    val battingCard: List<BatterMatchStats> = emptyList(),
    val bowlingCard: List<BowlerMatchStats> = emptyList(),
    val fallOfWickets: List<FallOfWicket> = emptyList()
)

enum class DismissalType(val code: String) {
    BOWLED("b"),
    CAUGHT("c"),
    CAUGHT_AND_BOWLED("c & b"),
    LBW("lbw"),
    STUMPED("st"),
    RUN_OUT("run out"),
    HIT_WICKET("hit wkt")
}

data class TestInningsSummary(
    val inningsNumber: Int,
    val battingCode: String,
    val runs: Int,
    val wickets: Int,
    val oversText: String,
    val declared: Boolean = false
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
    val soldBanner: String = "",
    val lastWelfareContributionCr: Double = 0.0,
    val lastPlayerActualSalaryCr: Double = 0.0,
    val isMiniAuctionNoRtm: Boolean = false
)

data class MatchState(
    val leagueId: LeagueId = LeagueId.IPL,
    val homeTeamId: String = "rcb",
    val awayTeamId: String = "mi",
    val stadiumName: String = "M. Chinnaswamy Stadium, Bengaluru",
    val pitch: PitchType = PitchType.BATTING_PARADISE,
    val matchFormat: MatchFormat = MatchFormat.T20_5,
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
    val projectedScore: Int = 0,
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
    val tactics: TacticalState = TacticalState(),
    val playerStamina: Map<String, Int> = emptyMap(),
    val playerForm: Map<String, FormState> = emptyMap(),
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
    val designatedBatterId: String = "",
    val designatedFielderId: String = "",
    val overRatePenaltyActive: Boolean = false,
    val batFlipCall: String = "Hills",
    val rainInterrupted: Boolean = false,
    val rainSummary: String = "",
    val dlsApplied: Boolean = false,
    val originalOvers: Int = 5,
    val isSuperOver: Boolean = false,
    val superOverRound: Int = 0,
    val superOverPending: Boolean = false,
    val superOverSavedUserRuns: Int = 0,
    val testInningsHistory: List<TestInningsSummary> = emptyList(),
    val testUserTotal: Int = 0,
    val testOppTotal: Int = 0,
    val followOnAvailable: Boolean = false,
    val followOnEnforced: Boolean = false,
    val secondNewBallTaken: Boolean = false,
    val matchDrawn: Boolean = false,
    val overHistoryInn1: List<OverSummary> = emptyList(),
    val overHistoryInn2: List<OverSummary> = emptyList(),
    val currentPartnershipRuns: Int = 0,
    val currentPartnershipBalls: Int = 0,
    val fallOfWickets: List<FallOfWicket> = emptyList(),
    val extras: ExtrasBreakdown = ExtrasBreakdown(),
    val freeHitActive: Boolean = false,
    val lastOverBowlerId: String = "",
    val bouncersThisOver: Int = 0,
    val stopClockWarnings: Int = 0,
    val powerSurgeActive: Boolean = false,
    val powerSurgeUsed: Boolean = false,
    val powerSurgeOversLeft: Int = 0,
    val odiOneBallSelected: Boolean = false,
    val odiSelectedBallType: String = "",
    val concussionSubUsed: Boolean = false,
    val nominatedConcussionSubId: String = "",
    val tossCompleted: Boolean = false,
    val tossResultText: String = "",
    val selectedPlayingXiIds: List<String> = emptyList(),
    val inningsArchives: List<InningsArchive> = emptyList(),
    val lastCarryMeters: Float = 0f,
    val lastApexMeters: Float = 0f,
    val lastDeviationDeg: Float = 0f,
    val lastBounceSpeedKmh: Float = 0f,
    val coachModeEnabled: Boolean = true,
    val teamTempo: TeamTempo = TeamTempo.BUILD,
    val strikerOrder: BatterOrder = BatterOrder.NORMAL,
    val nonStrikerOrder: BatterOrder = BatterOrder.ROTATE,
    val bowlingPlan: BowlingPlan = BowlingPlan.ATTACK_STUMPS,
    val strikerBallsSettled: Int = 0,
    val nonStrikerBallsSettled: Int = 0,
    val pressureIndex: Int = 28,
    val playerMorale: Map<String, Int> = emptyMap(),
    val captainId: String = "",
    val wicketKeeperId: String = "",
    val timeoutsLeftUser: Int = 1,
    val timeoutsLeftOpp: Int = 1,
    val lastKeyMoment: KeyMomentAlert = KeyMomentAlert.NONE,
    val keyMomentBanner: String = "",
    val recentWicketsIn12Balls: Int = 0,
    val hatTrickBallPending: Boolean = false,
    val teamTalkGivenPreMatch: Boolean = false,
    val teamTalkGivenBreak: Boolean = false,
    val teamTalkResult: String = "",
    val pendingPressQuestion: PressQuestion? = null,
    val promotedNextBatterId: String = "",
    val oppCoachLastMove: String = "",
    val log: List<BallEvent> = emptyList()
) {
    val maxOversPerBowler: Int
        get() = when {
            isSuperOver -> 1
            matchFormat.isRedBall -> 999
            maxOvers >= 50 -> 10
            maxOvers >= 20 -> 4
            maxOvers >= 10 -> 2
            else -> 2
        }

    val maxBouncersPerOver: Int
        get() = if (leagueId == LeagueId.ICC && !matchFormat.isRedBall && maxOvers <= 20) 1 else 2

    val currentOverNum: Int
        get() = (ballsBowled / 6) + 1

    val powerplayLabel: String
        get() = when {
            matchFormat.isRedBall -> "TEST"
            isSuperOver -> "SO"
            powerSurgeActive -> "SURGE (2 OUT)"
            leagueId == LeagueId.BBL && ballsBowled < 4 * 6 -> "PP (2 OUT)"
            maxOvers >= 50 && ballsBowled < 10 * 6 -> "PP1 (2 OUT)"
            maxOvers >= 50 && ballsBowled < 40 * 6 -> "PP2 (4 OUT)"
            maxOvers >= 50 -> "PP3 (5 OUT)"
            maxOvers >= 20 && ballsBowled < 6 * 6 -> "PP (2 OUT)"
            maxOvers in 10..19 && ballsBowled < 3 * 6 -> "PP (2 OUT)"
            maxOvers in 5..9 && ballsBowled < 2 * 6 -> "PP (2 OUT)"
            overRatePenaltyActive -> if (leagueId == LeagueId.BBL) "PEN (2 OUT)" else "PEN (4 OUT)"
            else -> "MID (5 OUT)"
        }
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

data class MatchHistoryEntry(
    val seasonNumber: Int,
    val leagueLabel: String,
    val formatLabel: String,
    val homeCode: String,
    val awayCode: String,
    val resultText: String,
    val userRuns: Int,
    val userWickets: Int,
    val oppRuns: Int,
    val oppWickets: Int,
    val manOfTheMatch: String,
    val won: Boolean
)

data class TeamRankingRow(
    val teamId: String,
    val teamName: String,
    val shortCode: String,
    val ratingPoints: Int,
    val winsCount: Int = 0
)

data class PlayerRankingRow(
    val playerId: String,
    val playerName: String,
    val teamCode: String,
    val roleBadge: String,
    val ratingPoints: Int
)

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
    val selectedFormat: MatchFormat = MatchFormat.T20_5,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val lastChampionBanner: String = "",
    val customKits: Map<String, JerseyKit> = emptyMap(),
    val customPlayerEdits: Map<String, Player> = emptyMap(),
    val teamRankings: List<TeamRankingRow> = emptyList(),
    val business: FranchiseBusinessState = FranchiseBusinessState(),
    val records: RecordsBookState = RecordsBookState(),
    val playerAges: Map<String, Int> = emptyMap(),
    val retiredPlayersLog: List<String> = emptyList(),
    val latestAiResults: List<String> = emptyList(),
    val latestAiRoundNumber: Int = 0,
    val coach: CoachProfile = CoachProfile(),
    val trainingFocus: TrainingFocus = TrainingFocus.BALANCED_NETS,
    val squadMorale: Map<String, Int> = emptyMap(),
    val selectedXiIds: List<String> = emptyList(),
    val battingOrderIds: List<String> = emptyList(),
    val designatedCaptainId: String = "",
    val designatedKeeperId: String = "",
    val jobOffers: List<JobOffer> = emptyList(),
    val coachTimelineLog: List<String> = emptyList(),
    val activeMatch: MatchState = MatchState()
)
