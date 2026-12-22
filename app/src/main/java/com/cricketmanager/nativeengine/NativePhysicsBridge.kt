package com.cricketmanager.nativeengine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class SolvedDelivery3D(
    val pointCount: Int,
    val trajXyz: FloatArray,
    val bounceX: Float,
    val bounceZ: Float,
    val pitchXNorm: Float,
    val pitchYNorm: Float,
    val swingOffsetNorm: Float,
    val impactX: Float,
    val impactY: Float,
    val stumpX: Float,
    val stumpY: Float,
    val bounceSpeedKmh: Float,
    val deviationDeg: Float,
    val hittingStumps: Int,  // 1=hitting, 2=clipping (umpire's call), 0=missing
    val pitchingInline: Boolean,
    val impactInline: Boolean,
    val fromNativeCpp: Boolean
)

data class ShotTrajectory3D(
    val pointCount: Int,
    val trajXyz: FloatArray,
    val carryMeters: Float,
    val apexMeters: Float,
    val flightSeconds: Float,
    val fromNativeCpp: Boolean
)

data class MonteCarloForecast(
    val userWinProb: Float,
    val tieProb: Float,
    val expectedScore: Float,
    val p10Score: Float,
    val p50Score: Float,
    val p90Score: Float,
    val iterationsRun: Int,
    val fromNativeCpp: Boolean
)

data class AiFixtureOutcome(
    val runsA: Int,
    val wktsA: Int,
    val ballsA: Int,
    val runsB: Int,
    val wktsB: Int,
    val ballsB: Int,
    val winner: Int, // 0=A, 1=B, 2=Tie
    val bonusPointWinner: Boolean,
    val aBatRuns: IntArray,
    val aBatBalls: IntArray,
    val aBwlWkts: IntArray,
    val aBwlRuns: IntArray,
    val aBwlBalls: IntArray,
    val bBatRuns: IntArray,
    val bBatBalls: IntArray,
    val bBwlWkts: IntArray,
    val bBwlRuns: IntArray,
    val bBwlBalls: IntArray,
    val fromNativeCpp: Boolean
)

object NativePhysicsBridge {
    private const val AI_TEAM_SIZE = 11
    private const val AI_HEADER = 8
    private const val AI_TOTAL = AI_HEADER + AI_TEAM_SIZE * 10
    private const val MAX_TRAJ_POINTS = 48

    val isNativeLoaded: Boolean = try {
        System.loadLibrary("cricket_physics")
        true
    } catch (_: Throwable) {
        false
    }

    val engineBadge: String
        get() = if (isNativeLoaded) {
            runCatching { nativeEngineInfo() }.getOrElse { "C++20 NDK" }
        } else {
            "Kotlin RK4 Fallback"
        }

    private external fun nativeEngineInfo(): String

    private external fun nativeSolveDelivery(
        speedKmh: Float,
        lineBias: Float,
        lengthRatio: Float,
        swingFactor: Float,
        pitchWear: Float,
        pitchType: Int,
        weather: Int,
        isPace: Int,
        seed: Long
    ): FloatArray

    private external fun nativeSolveShot(
        speedKmh: Float,
        launchDeg: Float,
        azimuthDeg: Float,
        spinRpm: Float,
        weather: Int
    ): FloatArray

    private external fun nativeSimulateAiMatch(
        batA: IntArray,
        bwlA: IntArray,
        paceA: IntArray,
        batB: IntArray,
        bwlB: IntArray,
        paceB: IntArray,
        maxOvers: Int,
        pitchType: Int,
        weather: Int,
        isSa20: Int,
        isTest: Int,
        seed: Long
    ): IntArray

    private external fun nativeRunMonteCarlo(
        runs: Int,
        wickets: Int,
        maxWickets: Int,
        ballsBowled: Int,
        maxBalls: Int,
        inningsNumber: Int,
        target: Int,
        isUserBatting: Int,
        pitchType: Int,
        weather: Int,
        battingSkill: Int,
        bowlingSkill: Int,
        iterations: Int,
        seed: Long
    ): FloatArray

    fun solveDelivery(
        speedKmh: Float,
        lineBias: Float,
        lengthRatio: Float,
        swingFactor: Float,
        pitchWear: Float,
        pitchType: Int,
        weather: Int,
        isPace: Boolean,
        seed: Long
    ): SolvedDelivery3D {
        if (isNativeLoaded) {
            val raw = runCatching {
                nativeSolveDelivery(
                    speedKmh, lineBias, lengthRatio, swingFactor,
                    pitchWear, pitchType, weather, if (isPace) 1 else 0, seed
                )
            }.getOrNull()
            if (raw != null && raw.size >= 15 + MAX_TRAJ_POINTS * 3) {
                val count = raw[0].toInt().coerceIn(2, MAX_TRAJ_POINTS)
                val pts = FloatArray(MAX_TRAJ_POINTS * 3)
                System.arraycopy(raw, 15, pts, 0, count * 3)
                return SolvedDelivery3D(
                    pointCount = count,
                    trajXyz = pts,
                    bounceX = raw[1],
                    bounceZ = raw[2],
                    pitchXNorm = raw[3],
                    pitchYNorm = raw[4],
                    swingOffsetNorm = raw[5],
                    impactX = raw[6],
                    impactY = raw[7],
                    stumpX = raw[8],
                    stumpY = raw[9],
                    bounceSpeedKmh = raw[10],
                    deviationDeg = raw[11],
                    hittingStumps = raw[12].toInt(),
                    pitchingInline = raw[13] > 0.5f,
                    impactInline = raw[14] > 0.5f,
                    fromNativeCpp = true
                )
            }
        }
        return solveDeliveryFallback(speedKmh, lineBias, lengthRatio, swingFactor, pitchWear, pitchType, weather, isPace, seed)
    }

    fun solveShot(
        speedKmh: Float,
        launchDeg: Float,
        azimuthDeg: Float,
        spinRpm: Float,
        weather: Int
    ): ShotTrajectory3D {
        if (isNativeLoaded) {
            val raw = runCatching {
                nativeSolveShot(speedKmh, launchDeg, azimuthDeg, spinRpm, weather)
            }.getOrNull()
            if (raw != null && raw.size >= 4 + MAX_TRAJ_POINTS * 3) {
                val count = raw[0].toInt().coerceIn(2, MAX_TRAJ_POINTS)
                val pts = FloatArray(MAX_TRAJ_POINTS * 3)
                System.arraycopy(raw, 4, pts, 0, count * 3)
                return ShotTrajectory3D(
                    pointCount = count,
                    trajXyz = pts,
                    carryMeters = raw[1],
                    apexMeters = raw[2],
                    flightSeconds = raw[3],
                    fromNativeCpp = true
                )
            }
        }
        return solveShotFallback(speedKmh, launchDeg, azimuthDeg)
    }

    fun runMonteCarlo(
        runs: Int,
        wickets: Int,
        maxWickets: Int,
        ballsBowled: Int,
        maxBalls: Int,
        inningsNumber: Int,
        target: Int,
        isUserBatting: Boolean,
        pitchType: Int,
        weather: Int,
        battingSkill: Int,
        bowlingSkill: Int,
        iterations: Int = 1500,
        seed: Long = System.nanoTime()
    ): MonteCarloForecast {
        if (isNativeLoaded) {
            val raw = runCatching {
                nativeRunMonteCarlo(
                    runs, wickets, maxWickets, ballsBowled, maxBalls,
                    inningsNumber, target, if (isUserBatting) 1 else 0,
                    pitchType, weather, battingSkill, bowlingSkill, iterations, seed
                )
            }.getOrNull()
            if (raw != null && raw.size >= 7) {
                return MonteCarloForecast(
                    userWinProb = raw[0].coerceIn(0f, 1f),
                    tieProb = raw[1].coerceIn(0f, 1f),
                    expectedScore = raw[2],
                    p10Score = raw[3],
                    p50Score = raw[4],
                    p90Score = raw[5],
                    iterationsRun = raw[6].toInt(),
                    fromNativeCpp = true
                )
            }
        }
        return runMonteCarloFallback(runs, wickets, maxWickets, ballsBowled, maxBalls, inningsNumber, target, isUserBatting, pitchType)
    }

    private fun solveDeliveryFallback(
        speedKmh: Float,
        lineBias: Float,
        lengthRatio: Float,
        swingFactor: Float,
        pitchWear: Float,
        pitchType: Int,
        weather: Int,
        isPace: Boolean,
        seed: Long
    ): SolvedDelivery3D {
        val rng = Random(seed)
        val releaseZ = 8.95f
        val creaseZ = -8.84f
        val stumpsZ = -10.06f
        val releaseX = if (rng.nextBoolean()) -0.26f else 0.26f
        val bounceZ = releaseZ - lengthRatio.coerceIn(0.25f, 0.94f) * (releaseZ - creaseZ)
        val bounceX = (lineBias.coerceIn(-0.9f, 0.9f) * 0.42f + (rng.nextFloat() - 0.5f) * 0.12f)
        val sideSign = if (rng.nextBoolean()) 1f else -1f
        val turnMeters = sideSign * swingFactor.coerceIn(0.1f, 1.8f) * (if (isPace) 0.12f else 0.34f) * (1f + pitchWear / 140f)
        val stumpX = bounceX + turnMeters * (if (weather == 1 && isPace) 1.25f else 1.0f)
        val stumpY = when {
            lengthRatio > 0.80f -> 0.18f + rng.nextFloat() * 0.24f
            lengthRatio < 0.42f -> 0.85f + rng.nextFloat() * 0.45f
            else -> 0.38f + rng.nextFloat() * 0.38f
        }
        val pts = FloatArray(MAX_TRAJ_POINTS * 3)
        for (i in 0 until MAX_TRAJ_POINTS) {
            val u = i.toFloat() / (MAX_TRAJ_POINTS - 1)
            val z = releaseZ + (stumpsZ - releaseZ) * u
            val y = if (z >= bounceZ) {
                val tb = (releaseZ - z) / max(0.5f, releaseZ - bounceZ)
                max(0.04f, (2.1f * (1f - tb * tb)).coerceAtLeast(0.04f))
            } else {
                val ta = (bounceZ - z) / max(0.5f, bounceZ - stumpsZ)
                0.04f + (stumpY - 0.04f) * ta
            }
            val x = if (z >= bounceZ) {
                val tb = (releaseZ - z) / max(0.5f, releaseZ - bounceZ)
                releaseX + (bounceX - releaseX) * tb
            } else {
                val ta = (bounceZ - z) / max(0.5f, bounceZ - stumpsZ)
                bounceX + (stumpX - bounceX) * ta
            }
            pts[i * 3 + 0] = x
            pts[i * 3 + 1] = y
            pts[i * 3 + 2] = z
        }
        val absX = abs(stumpX)
        val hit = when {
            absX <= 0.1143f && stumpY <= 0.67f -> 1
            absX <= 0.1503f && stumpY <= 0.747f -> 2
            else -> 0
        }
        val dev = atan2((stumpX - bounceX).toDouble(), max(0.5, (bounceZ - stumpsZ).toDouble())).toFloat() * (180f / PI.toFloat())
        return SolvedDelivery3D(
            pointCount = MAX_TRAJ_POINTS,
            trajXyz = pts,
            bounceX = bounceX,
            bounceZ = bounceZ,
            pitchXNorm = (bounceX / 0.55f).coerceIn(-0.90f, 0.90f),
            pitchYNorm = ((releaseZ - bounceZ) / (releaseZ - creaseZ)).coerceIn(0.25f, 0.94f),
            swingOffsetNorm = ((stumpX - bounceX) / 0.45f).coerceIn(-0.85f, 0.85f),
            impactX = (bounceX + stumpX) * 0.5f,
            impactY = stumpY,
            stumpX = stumpX,
            stumpY = stumpY,
            bounceSpeedKmh = speedKmh * (if (pitchType == 1) 0.88f else 0.82f),
            deviationDeg = dev,
            hittingStumps = hit,
            pitchingInline = abs(bounceX) <= 0.194f,
            impactInline = abs((bounceX + stumpX) * 0.5f) <= 0.145f,
            fromNativeCpp = false
        )
    }

    private fun solveShotFallback(speedKmh: Float, launchDeg: Float, azimuthDeg: Float): ShotTrajectory3D {
        val v = speedKmh / 3.6f
        val rad = launchDeg * PI.toFloat() / 180f
        val az = azimuthDeg * PI.toFloat() / 180f
        val range = ((v * v * sin(2f * rad)) / 9.81f * 0.72f).coerceIn(5f, 118f)
        val apex = ((v * sin(rad)) * (v * sin(rad)) / (2f * 9.81f) * 0.78f).coerceIn(1.2f, 34f)
        val pts = FloatArray(MAX_TRAJ_POINTS * 3)
        for (i in 0 until MAX_TRAJ_POINTS) {
            val u = i.toFloat() / (MAX_TRAJ_POINTS - 1)
            val dist = range * u
            pts[i * 3 + 0] = dist * cos(az)
            pts[i * 3 + 1] = max(0.05f, 4f * apex * u * (1f - u))
            pts[i * 3 + 2] = -8.84f + dist * sin(az)
        }
        return ShotTrajectory3D(MAX_TRAJ_POINTS, pts, range, apex, (2f * v * sin(rad) / 9.81f).coerceAtLeast(0.4f), false)
    }

    private fun runMonteCarloFallback(
        runs: Int,
        wickets: Int,
        maxWickets: Int,
        ballsBowled: Int,
        maxBalls: Int,
        inningsNumber: Int,
        target: Int,
        isUserBatting: Boolean,
        pitchType: Int
    ): MonteCarloForecast {
        val remBalls = (maxBalls - ballsBowled).coerceAtLeast(0)
        val parRate = when (pitchType) { 0 -> 1.62f; 1, 2 -> 1.24f; else -> 1.44f }
        val expScore = runs + remBalls * parRate * (1f - wickets * 0.045f).coerceIn(0.45f, 1f)
        val win = if (inningsNumber == 2 && target > 0) {
            val margin = (expScore - target) / max(8f, remBalls * 0.35f)
            val batProb = (1f / (1f + exp(-margin.toDouble()).toFloat())).coerceIn(0.03f, 0.97f)
            if (isUserBatting) batProb else (1f - batProb)
        } else {
            val parTotal = parRate * maxBalls
            val margin = (expScore - parTotal) / max(10f, parTotal * 0.14f)
            val batProb = (1f / (1f + exp(-margin.toDouble()).toFloat())).coerceIn(0.10f, 0.90f)
            if (isUserBatting) batProb else (1f - batProb)
        }
        val spread = max(6f, remBalls * 0.25f)
        return MonteCarloForecast(win, 0.02f, expScore, (expScore - spread).coerceAtLeast(runs.toFloat()), expScore, expScore + spread, 256, false)
    }

    fun simulateAiFixture(
        batA: IntArray,
        bwlA: IntArray,
        paceA: IntArray,
        batB: IntArray,
        bwlB: IntArray,
        paceB: IntArray,
        maxOvers: Int,
        pitchType: Int,
        weather: Int,
        isSa20: Boolean,
        isTest: Boolean,
        seed: Long = System.nanoTime()
    ): AiFixtureOutcome {
        if (isNativeLoaded) {
            val raw = runCatching {
                nativeSimulateAiMatch(
                    batA, bwlA, paceA, batB, bwlB, paceB,
                    maxOvers, pitchType, weather,
                    if (isSa20) 1 else 0,
                    if (isTest) 1 else 0,
                    seed
                )
            }.getOrNull()
            if (raw != null && raw.size >= AI_TOTAL) {
                fun slice(idx: Int): IntArray = IntArray(AI_TEAM_SIZE) { raw[AI_HEADER + idx * AI_TEAM_SIZE + it] }
                return AiFixtureOutcome(
                    runsA = raw[0], wktsA = raw[1], ballsA = raw[2],
                    runsB = raw[3], wktsB = raw[4], ballsB = raw[5],
                    winner = raw[6],
                    bonusPointWinner = raw[7] == 1,
                    aBatRuns = slice(0), aBatBalls = slice(1),
                    aBwlWkts = slice(2), aBwlRuns = slice(3), aBwlBalls = slice(4),
                    bBatRuns = slice(5), bBatBalls = slice(6),
                    bBwlWkts = slice(7), bBwlRuns = slice(8), bBwlBalls = slice(9),
                    fromNativeCpp = true
                )
            }
        }
        return simulateAiFixtureFallback(batA, bwlA, paceA, batB, bwlB, paceB, maxOvers, pitchType, weather, isSa20, isTest, seed)
    }

    private fun simulateAiFixtureFallback(
        batA: IntArray, bwlA: IntArray, paceA: IntArray,
        batB: IntArray, bwlB: IntArray, paceB: IntArray,
        maxOvers: Int, pitchType: Int, weather: Int,
        isSa20: Boolean, isTest: Boolean, seed: Long
    ): AiFixtureOutcome {
        val rng = Random(seed)
        val aBatR = IntArray(AI_TEAM_SIZE); val aBatB = IntArray(AI_TEAM_SIZE)
        val aBwlW = IntArray(AI_TEAM_SIZE); val aBwlR = IntArray(AI_TEAM_SIZE); val aBwlB = IntArray(AI_TEAM_SIZE)
        val bBatR = IntArray(AI_TEAM_SIZE); val bBatB = IntArray(AI_TEAM_SIZE)
        val bBwlW = IntArray(AI_TEAM_SIZE); val bBwlR = IntArray(AI_TEAM_SIZE); val bBwlB = IntArray(AI_TEAM_SIZE)

        fun simInn(bat: IntArray, bwl: IntArray, pace: IntArray, innNum: Int, target: Int, br: IntArray, bb: IntArray, bw: IntArray, brc: IntArray, bbc: IntArray): Triple<Int, Int, Int> {
            val ov = maxOvers.coerceIn(1, 90)
            val maxBalls = ov * 6
            val maxOvBwl = if (isTest) 30 else max(1, (ov + 4) / 5)
            val order = (0 until AI_TEAM_SIZE).sortedByDescending { bwl.getOrElse(it) { 60 } }
            val activeBwl = min(AI_TEAM_SIZE, if (ov >= 20) 5 else 4)
            var s = 0; var ns = 1; var nb = 2; var r = 0; var w = 0; var lastB = -1; var curB = order[0]; var legal = 0
            val pBat = when (pitchType) { 0 -> 10; 1 -> -6; 2 -> -7; else -> 2 }
            val pPace = when (pitchType) { 0 -> -4; 1 -> 12; 2 -> -3; else -> 3 }
            val pSpin = when (pitchType) { 0 -> -4; 1 -> -3; 2 -> 13; else -> 3 }
            val tempo = if (isTest) 0.36f else 1.0f
            val wktCalm = if (isTest) 0.34f else 1.0f

            var b = 0
            while (b < maxBalls && w < AI_TEAM_SIZE - 1) {
                if (b % 6 == 0) {
                    val start = (b / 6) % activeBwl
                    curB = (0 until activeBwl).map { order[(start + it) % activeBwl] }
                        .firstOrNull { it != lastB && (bbc[it] / 6) < maxOvBwl }
                        ?: if (order[0] != lastB) order[0] else order[1]
                }
                val isPace = (pace.getOrElse(curB) { 1 }) != 0
                val gap = ((bat.getOrElse(s) { 75 } + pBat).coerceIn(25, 99) - (bwl.getOrElse(curB) { 65 } + if (isPace) pPace else pSpin).coerceIn(25, 99)) / 100f
                val prog = b.toFloat() / maxBalls
                val agg = if (innNum == 2 && target > 0) {
                    val rrr = (target - r).coerceAtLeast(0) / max(0.167f, (maxBalls - b) / 6f)
                    when { rrr > 11.5f -> 1.38f; rrr > 9.2f -> 1.20f; rrr < 6.5f -> 0.94f; else -> 1.0f }
                } else if (!isTest && prog > 0.72f) 1.24f else if (!isTest && prog < 0.30f) 1.10f else 1.0f

                val pW = (0.046f - gap * 0.036f).coerceIn(0.014f, 0.135f) * (0.72f + agg * 0.30f) * (if (weather == 1 && isPace) 1.16f else 1f) * wktCalm
                val p6 = (0.052f + gap * 0.050f).coerceIn(0.015f, 0.19f) * agg * tempo * (if (weather == 2 && !isPace && innNum == 2) 1.16f else 1f)
                val p4 = (0.112f + gap * 0.062f).coerceIn(0.045f, 0.26f) * agg * tempo * (if (weather == 2 && !isPace && innNum == 2) 1.16f else 1f)
                val p2 = 0.10f * tempo
                val p1 = 0.34f

                if (rng.nextFloat() < 0.032f) {
                    r += 1; brc[curB] += 1
                    if (innNum == 2 && target > 0 && r >= target) break
                    continue
                }
                b++; legal++; bb[s]++; bbc[curB]++
                val u = rng.nextFloat()
                if (u < pW) {
                    w++; bw[curB]++
                    if (nb < AI_TEAM_SIZE) s = nb++
                } else {
                    val sc = when { u < pW + p6 -> 6; u < pW + p6 + p4 -> 4; u < pW + p6 + p4 + p2 -> 2; u < pW + p6 + p4 + p2 + p1 -> 1; else -> 0 }
                    r += sc; br[s] += sc; brc[curB] += sc
                    if (sc % 2 == 1) { val t = s; s = ns; ns = t }
                }
                if (innNum == 2 && target > 0 && r >= target) break
                if (legal % 6 == 0) { lastB = curB; val t = s; s = ns; ns = t }
            }
            return Triple(r, w, legal)
        }

        val (ra, wa, ba) = simInn(batA, bwlB, paceB, 1, 0, aBatR, aBatB, bBwlW, bBwlR, bBwlB)
        val (rb, wb, bb) = simInn(batB, bwlA, paceA, 2, ra + 1, bBatR, bBatB, aBwlW, aBwlR, aBwlB)
        val win = when { ra > rb -> 0; rb > ra -> 1; else -> 2 }
        var bp = false
        if (isSa20 && win != 2) {
            val full = max(6, maxOvers * 6)
            val eA = if (wa >= AI_TEAM_SIZE - 1) full else max(1, ba)
            val eB = if (wb >= AI_TEAM_SIZE - 1) full else max(1, bb)
            val rrA = ra / (eA / 6f); val rrB = rb / (eB / 6f)
            bp = (win == 0 && rrB > 0f && rrA >= 1.25f * rrB) || (win == 1 && rrA > 0f && rrB >= 1.25f * rrA)
        }
        return AiFixtureOutcome(ra, wa, ba, rb, wb, bb, win, bp, aBatR, aBatB, aBwlW, aBwlR, aBwlB, bBatR, bBatB, bBwlW, bBwlR, bBwlB, false)
    }

}
