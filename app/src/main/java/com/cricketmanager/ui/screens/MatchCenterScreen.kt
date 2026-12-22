package com.cricketmanager.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.model.BowlingLength
import com.cricketmanager.model.BowlingLine
import com.cricketmanager.model.ControlMode
import com.cricketmanager.model.DeliveryType
import com.cricketmanager.model.FieldPreset
import com.cricketmanager.model.FormState
import com.cricketmanager.model.GameState
import com.cricketmanager.model.InningsMode
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.MatchState
import com.cricketmanager.model.ShotAggression
import com.cricketmanager.model.ShotDirection
import com.cricketmanager.ui.components.CricketJerseyView
import com.cricketmanager.nativeengine.MonteCarloForecast
import com.cricketmanager.nativeengine.NativePhysicsBridge
import com.cricketmanager.ui.components.LivePitchArena
import com.cricketmanager.ui.gl.Camera3DMode
import com.cricketmanager.ui.gl.StadiumGlArena
import com.cricketmanager.ui.gl.StadiumGlSceneData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.cricketmanager.ui.components.MatchAnalyticsPanel
import com.cricketmanager.ui.components.TimingMeterBar
import com.cricketmanager.ui.theme.StadiumPalette
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun MatchCenterScreen(
    state: GameState,
    activeRefreshHz: Int,
    onUpdate: (GameState) -> Unit,
    onBallPlayed: (runs: Int, isWicket: Boolean, wonFinal: Boolean) -> Unit
) {
    val match = state.activeMatch
    val tactics = match.tactics
    val homeTeam = RealCricketDatabase.getTeamById(match.homeTeamId)
    val awayTeam = RealCricketDatabase.getTeamById(match.awayTeamId)

    val userLineup = MatchEngine.activeBattingOrder(state)
    val userBowlers = MatchEngine.activeUserBowlers(state)
    val oppBowlers = MatchEngine.getOpponentBowlers(awayTeam)

    val isUserBatting = match.inningsMode == InningsMode.BATTING
    val activeBatLineup = (if (isUserBatting) userLineup else awayTeam.squad).ifEmpty { homeTeam.squad }
    val activeBowlLineup = (if (isUserBatting) oppBowlers else userBowlers).ifEmpty { awayTeam.squad }

    val striker = activeBatLineup.getOrElse(match.strikerIndex.coerceAtLeast(0)) { activeBatLineup.first() }
    val nonStriker = activeBatLineup.getOrElse(match.nonStrikerIndex.coerceAtLeast(0)) { activeBatLineup.first() }
    val safeBowlerIdx = ((match.currentBowlerIndex % activeBowlLineup.size) + activeBowlLineup.size) % activeBowlLineup.size
    val currentBowler = if (isUserBatting) {
        activeBowlLineup[safeBowlerIdx]
    } else {
        userBowlers.firstOrNull { it.id == match.selectedUserBowlerId } ?: activeBowlLineup.first()
    }

    val battingTeam = if (isUserBatting) homeTeam else awayTeam
    val bowlingTeam = if (isUserBatting) awayTeam else homeTeam
    val battingKit = MatchEngine.resolveTeamKit(state, battingTeam.id)
    val bowlingKit = MatchEngine.resolveTeamKit(state, bowlingTeam.id)

    val strikerRow = match.batterScorecard.firstOrNull { it.playerId == striker.id }
    val nonStrikerRow = match.batterScorecard.firstOrNull { it.playerId == nonStriker.id }
    val bowlerRow = match.bowlerScorecard.firstOrNull { it.playerId == currentBowler.id }

    val strikerForm = match.playerForm[striker.id] ?: FormState.STEADY
    val bowlerForm = match.playerForm[currentBowler.id] ?: FormState.STEADY
    val bowlerStamina = match.playerStamina[currentBowler.id] ?: 92
    val scoutTag = MatchEngine.batterScoutTag(striker)

    var selectedAggression by remember { mutableStateOf(ShotAggression.BALANCED) }
    var selectedDirection by remember { mutableStateOf(ShotDirection.STRAIGHT) }
    var selectedDelivery by remember { mutableStateOf(DeliveryType.GOOD_LENGTH) }
    var showFullScorecard by remember { mutableStateOf(false) }
    var showImpactSheet by remember { mutableStateOf(false) }
    var showAnalytics by remember { mutableStateOf(false) }
    var showDesignatedPicker by remember { mutableStateOf(false) }
    var showConcussionSheet by remember { mutableStateOf(false) }
    var selectedScorecardTab by remember { mutableStateOf(-1) }
    var arenaMode by remember { mutableStateOf("3D") }
    var mcForecast by remember { mutableStateOf<MonteCarloForecast?>(null) }

    val latestState by rememberUpdatedState(state)

    // 1-second timer for live 15s DRS countdown
    LaunchedEffect(tactics.pendingDrs?.id) {
        while (latestState.activeMatch.tactics.pendingDrs != null) {
            delay(1000L)
            onUpdate(MatchEngine.tickDrsCountdown(latestState))
        }
    }

    val runsNeeded = (match.target - match.runs).coerceAtLeast(0)
    val ballsLeft = (match.maxOvers * 6 - match.ballsBowled).coerceAtLeast(0)
    val isClutchMoment = !match.isFinished && !match.inningsBreakPending &&
        ((match.inningsNumber == 2 && ballsLeft <= 12) || ballsLeft <= 12)

    val rawWinProb = when {
        match.isFinished && match.wonMatch -> 1f
        match.isFinished -> 0f
        match.inningsNumber == 1 -> {
            val crrBoost = ((match.currentRunRate - 8.5) * 0.03).toFloat()
            val wktImpact = match.wickets * 0.045f
            val base = if (isUserBatting) 0.52f + crrBoost - wktImpact else 0.48f - crrBoost + wktImpact
            base.coerceIn(0.15f, 0.88f)
        }
        else -> {
            val rrr = match.requiredRunRate
            val chaseProb = (0.55f + ((9.5 - rrr) * 0.045).toFloat() - (match.wickets * 0.055f)).coerceIn(0.08f, 0.94f)
            if (isUserBatting) chaseProb else (1f - chaseProb)
        }
    }
    LaunchedEffect(match.animationSeq, match.inningsNumber, match.runs, match.wickets, match.ballsBowled) {
        mcForecast = withContext(Dispatchers.Default) {
            MatchEngine.forecastMatch(state, iterations = 1500)
        }
    }
    val effectiveWinProb = mcForecast?.userWinProb ?: rawWinProb
    val winProb by animateFloatAsState(effectiveWinProb, tween(400), label = "winProb")

    fun dispatchState(next: GameState) {
        onUpdate(next)
        val ev = next.activeMatch.lastEvent
        val wonFinal = next.activeMatch.isFinished && next.activeMatch.wonMatch &&
            next.activeMatch.stage.name == "FINAL"
        if (ev != null && next.activeMatch.animationSeq != state.activeMatch.animationSeq) {
            onBallPlayed(ev.runsScored, ev.isWicket, wonFinal)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Broadcast Scoreboard + Weather / Wear / Format / Score Predictor
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(battingKit.primaryHex).copy(alpha = 0.44f),
                                StadiumPalette.CardSurface,
                                Color(bowlingKit.primaryHex).copy(alpha = 0.36f)
                            )
                        )
                    )
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(20.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val formatBadge = when {
                            match.isSuperOver -> "SUPER OVER R${match.superOverRound}"
                            match.matchFormat.isRedBall -> "TEST D${tactics.testDay} S${tactics.testSession}"
                            match.dlsApplied -> "${match.matchFormat.label} (DLS)"
                            else -> match.matchFormat.label
                        }
                        Text(
                            text = "$formatBadge • ${match.powerplayLabel} • ${tactics.weather.label.uppercase()}${if (match.stopClockWarnings > 0) " • SC:${match.stopClockWarnings}/2" else ""}",
                            color = if (match.freeHitActive) StadiumPalette.LiveRed else StadiumPalette.BroadcastGold,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            MiniTogglePill(if (state.soundEnabled) "SFX" else "MUTE", state.soundEnabled) {
                                onUpdate(state.copy(soundEnabled = !state.soundEnabled))
                            }
                            MiniTogglePill(if (state.hapticsEnabled) "VIB" else "OFF", state.hapticsEnabled) {
                                onUpdate(state.copy(hapticsEnabled = !state.hapticsEnabled))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CricketJerseyView(battingKit, striker.jerseyNumber, teamCode = battingTeam.shortCode, size = 50.dp)
                            Column {
                                Text("${battingTeam.shortCode} vs ${bowlingTeam.shortCode}", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text("${match.runs}/${match.wickets}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                                Text("OV ${match.oversDisplay}/${match.maxOvers}.0 • CRR ${String.format(Locale.US, "%.2f", match.currentRunRate)}", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            CricketJerseyView(bowlingKit, currentBowler.jerseyNumber, teamCode = bowlingTeam.shortCode, size = 40.dp)
                            Text(
                                text = if (match.inningsNumber == 2) "TARGET ${match.target}" else "PROJ ${match.projectedScore}",
                                color = StadiumPalette.BroadcastGold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "EXT ${match.extras.total} • B:${match.bouncersThisOver}/${match.maxBouncersPerOver} • DRS:${tactics.reviewsLeftUser}",
                                color = if (match.freeHitActive) StadiumPalette.LiveRed else StadiumPalette.ElectricBlue,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    val statusLine = when {
                        match.isFinished -> match.resultText
                        match.inningsBreakPending -> "INNINGS BREAK! Target ${match.runs + 1}"
                        match.inningsNumber == 2 -> "Need $runsNeeded off $ballsLeft balls (RRR ${String.format(Locale.US, "%.1f", match.requiredRunRate)})"
                        else -> "Projected: ${match.projectedScore} • Pitch wear ${tactics.pitchWear}%"
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(statusLine, color = if (match.isFinished || match.inningsBreakPending) StadiumPalette.BroadcastGold else StadiumPalette.NeonTurf, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${homeTeam.shortCode} ${(winProb * 100).toInt()}%", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { winProb },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                        color = Color(MatchEngine.resolveTeamKit(state, homeTeam.id).primaryHex),
                        trackColor = Color(MatchEngine.resolveTeamKit(state, awayTeam.id).primaryHex).copy(alpha = 0.65f)
                    )
                    mcForecast?.let { fc ->
                        Text(
                            text = "${if (fc.fromNativeCpp) "C++20 MC" else "RK4 MC"} (${fc.iterationsRun} sims) • P10–P90: ${fc.p10Score.toInt()}–${fc.p90Score.toInt()} • Tie ${(fc.tieProb * 100f).toInt()}%",
                            color = StadiumPalette.ElectricBlue,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Pre-match Real Coin / Bat Flip Toss + Bat/Bowl Election
        if (match.inningsNumber == 1 && match.ballsBowled == 0 && !match.isFinished) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.55f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!match.tossCompleted) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (state.activeLeague == LeagueId.BBL) "BBL BAT FLIP:" else "COIN TOSS:", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (state.activeLeague == LeagueId.BBL) {
                                    ChoiceChip("CALL HILLS", false, StadiumPalette.BroadcastGold) { onUpdate(MatchEngine.flipTossCoin(state, "Hills")) }
                                    ChoiceChip("CALL FLATS", false, StadiumPalette.ElectricBlue) { onUpdate(MatchEngine.flipTossCoin(state, "Flats")) }
                                } else {
                                    ChoiceChip("HEADS", false, StadiumPalette.BroadcastGold) { onUpdate(MatchEngine.flipTossCoin(state, "Heads")) }
                                    ChoiceChip("TAILS", false, StadiumPalette.ElectricBlue) { onUpdate(MatchEngine.flipTossCoin(state, "Tails")) }
                                }
                            }
                        }
                    } else {
                        Text(match.tossResultText, color = StadiumPalette.NeonTurf, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("PLAY ORDER:", color = StadiumPalette.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip("BAT FIRST", match.userBattingFirst, StadiumPalette.StadiumEmerald) { onUpdate(MatchEngine.chooseTossDecision(state, true)) }
                            ChoiceChip("BOWL FIRST", !match.userBattingFirst, StadiumPalette.ElectricBlue) { onUpdate(MatchEngine.chooseTossDecision(state, false)) }
                        }
                    }
                }
            }
        }

        // 2. OpenGL ES 3.0 / GLSL 3D Stadium & Hawk-Eye Arena (C++20 RK4 Powered) + 2D Canvas Toggle
        item {
            val activeCam = when {
                tactics.pendingDrs != null || tactics.drsOverlayActive -> Camera3DMode.HAWKEYE
                arenaMode == "BAT" -> Camera3DMode.BATTER
                arenaMode == "BOWL" -> Camera3DMode.BOWLER
                arenaMode == "HAWK" -> Camera3DMode.HAWKEYE
                else -> Camera3DMode.BROADCAST
            }
            val del3D = MatchEngine.latestDelivery3D
            val shot3D = MatchEngine.latestShot3D
            val show3D = arenaMode != "2D"

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(254.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (show3D) Color.Transparent else Color(0xFF060B15))
                        .border(1.dp, if (tactics.pendingDrs != null) StadiumPalette.LiveRed else StadiumPalette.BorderSubtle, RoundedCornerShape(18.dp))
                ) {
                    if (show3D) {
                        StadiumGlArena(
                            sceneData = StadiumGlSceneData(
                                cameraMode = activeCam,
                                animationSeq = match.animationSeq,
                                deliveryTrajXyz = del3D?.trajXyz,
                                deliveryPointCount = del3D?.pointCount ?: 0,
                                shotTrajXyz = shot3D?.trajXyz,
                                shotPointCount = shot3D?.pointCount ?: 0,
                                wagonShots = match.wagonShots,
                                fieldPreset = tactics.fieldPreset,
                                battingKit = battingKit,
                                bowlingKit = bowlingKit,
                                weather = tactics.weather,
                                pitchWear = tactics.pitchWear,
                                rainActive = match.rainInterrupted,
                                lastRuns = match.lastEvent?.runsScored ?: 0,
                                lastIsWicket = match.lastEvent?.isWicket ?: false,
                                lastIsWide = match.lastEvent?.extraTag == "WD",
                                shotAzimuthDeg = match.lastEvent?.shotAngleDeg ?: 270f,
                                bounceX = del3D?.bounceX ?: 0f,
                                bounceZ = del3D?.bounceZ ?: -2f
                            ),
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LivePitchArena(
                            lastEvent = match.lastEvent,
                            animationSeq = match.animationSeq,
                            wagonShots = match.wagonShots,
                            hawkEyeHistory = match.hawkEyeHistory,
                            fieldPreset = tactics.fieldPreset,
                            weather = tactics.weather,
                            pitchWear = tactics.pitchWear,
                            rainActive = match.rainInterrupted,
                            pendingDrs = tactics.pendingDrs,
                            drsOverlayActive = tactics.drsOverlayActive,
                            lastDrsVerdict = tactics.lastDrsVerdict,
                            battingKit = battingKit,
                            bowlingKit = bowlingKit,
                            stadiumLabel = match.stadiumName,
                            activeRefreshHz = activeRefreshHz
                        )
                    }

                    // Overlay HUD: Live Engine Tag + Camera Switcher
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (show3D) "GLES3 v8 • ${if (NativePhysicsBridge.isNativeLoaded) "C++20" else "RK4"} • ${activeRefreshHz}Hz" else "2D • ${activeRefreshHz}Hz",
                            color = StadiumPalette.BroadcastGold,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xBB060A13))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xCC060A13))
                                .padding(2.dp)
                        ) {
                            listOf("3D", "BAT", "BOWL", "HAWK", "2D").forEach { mode ->
                                val active = arenaMode == mode
                                Text(
                                    text = mode,
                                    color = if (active) Color(0xFF060A13) else Color.White,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (active) StadiumPalette.BroadcastGold else Color.Transparent)
                                        .clickable { arenaMode = mode }
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // Bottom physics telemetry bar
                    val physLine = when {
                        tactics.pendingDrs != null -> "DRS • ${tactics.pendingDrs.pitchingLabel} • ${tactics.pendingDrs.impactLabel} • ${tactics.pendingDrs.wicketsLabel}"
                        match.lastCarryMeters > 10f -> "Carry ${String.format(Locale.US, "%.1f", match.lastCarryMeters)}m • Apex ${String.format(Locale.US, "%.1f", match.lastApexMeters)}m • Drag to orbit"
                        match.lastEvent != null -> "${String.format(Locale.US, "%.1f", match.lastEvent.speedKmh)} km/h • Dev ${String.format(Locale.US, "%+.1f", match.lastDeviationDeg)}° • Drag to orbit"
                        else -> "${match.stadiumName} • Drag horizontally to orbit 3D camera"
                    }
                    Text(
                        text = physLine,
                        color = if (tactics.pendingDrs != null) StadiumPalette.BroadcastGold else Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xBC060A13))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // 2a. Rain/DLS, Over-Rate Penalty & 4-Innings Test Score Strip
        if (match.rainInterrupted && match.rainSummary.isNotEmpty()) {
            item {
                Text(
                    text = "🌧️ ${match.rainSummary}",
                    color = StadiumPalette.ElectricBlue,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF0A243B)).border(1.dp, StadiumPalette.ElectricBlue, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
        if (match.overRatePenaltyActive) {
            item {
                Text(
                    text = "⏱ BBL 16 OVER-RATE PENALTY ACTIVE • Max 2 fielders outside 30-yd circle",
                    color = StadiumPalette.LiveRed,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF2B0E14)).border(1.dp, StadiumPalette.LiveRed, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        if (match.matchFormat.isRedBall && match.testInningsHistory.isNotEmpty()) {
            item {
                val curUserTot = match.testUserTotal + if (isUserBatting) match.runs else 0
                val curOppTot = match.testOppTotal + if (!isUserBatting) match.runs else 0
                val diff = curUserTot - curOppTot
                val leadTxt = if (diff >= 0) "${homeTeam.shortCode} lead by $diff" else "${homeTeam.shortCode} trail by ${-diff}"
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text("TEST MATCH SUMMARY • $leadTxt", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(match.testInningsHistory) { inn ->
                            Text(
                                text = "Inn ${inn.inningsNumber}: ${inn.battingCode} ${inn.runs}/${inn.wickets}${if (inn.declared) "d" else ""}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Super Over Shootout Banner
        if (match.superOverPending) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF2E1A06)).border(2.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(16.dp)).padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("MATCH TIED — PLAYABLE SUPER OVER!", color = StadiumPalette.BroadcastGold, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    Text("6 Balls • 2 Wickets Max • Winner Takes All", color = Color.White, fontSize = 11.sp)
                    Button(
                        onClick = { onUpdate(MatchEngine.startSuperOver(state)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                    ) { Text("LAUNCH SUPER OVER!", fontWeight = FontWeight.Black) }
                }
            }
        }

        // 2a-ii. Free Hit, BBL Power Surge & ODI 2->1 Ball Alerts
        if (match.freeHitActive && !match.isFinished) {
            item {
                Text(
                    text = "FREE HIT ACTIVE! Batter CANNOT be out bowled, caught, LBW or stumped (Run Out only)!",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF7F1D1D)).border(1.5.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        if (state.activeLeague == LeagueId.BBL && !match.matchFormat.isRedBall && !match.powerSurgeUsed && isUserBatting && match.ballsBowled >= 10 * 6 && !match.isFinished && !match.inningsBreakPending) {
            item {
                Button(
                    onClick = { onUpdate(MatchEngine.activatePowerSurge(state)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                ) {
                    Text("ACTIVATE BBL 2-OVER POWER SURGE (MAX 2 OUTSIDE CIRCLE)", fontSize = 10.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        if (match.maxOvers >= 50 && !match.odiOneBallSelected && match.ballsBowled >= 34 * 6 && !isUserBatting && !match.isFinished) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF172554)).border(1.dp, StadiumPalette.ElectricBlue, RoundedCornerShape(12.dp)).padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ODI OVR 35–50: PICK 1 BALL:", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChoiceChip("HARDER (PACE)", false, StadiumPalette.ElectricBlue) { onUpdate(MatchEngine.selectOdiBall(state, "Harder Ball (Pace)")) }
                        ChoiceChip("SOFTER (SPIN)", false, StadiumPalette.StadiumEmerald) { onUpdate(MatchEngine.selectOdiBall(state, "Softer Ball (Reverse/Spin)")) }
                    }
                }
            }
        }

        // 2b. LIVE DRS UMPIRE REVIEW BANNER (15s timer)
        val pendingDrs = tactics.pendingDrs
        if (pendingDrs != null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF2B0E14))
                        .border(1.8.dp, StadiumPalette.LiveRed, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("CLOSE APPEAL — DRS AVAILABLE!", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        Text("${pendingDrs.countdownSec}s", color = StadiumPalette.LiveRed, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                    Text(
                        text = "${pendingDrs.batterName} vs ${pendingDrs.bowlerName} • On-field: ${if (pendingDrs.originalDecisionOut) "OUT" else "NOT OUT"}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val next = MatchEngine.resolveDrsReview(state, callReview = true)
                                onUpdate(next)
                                onBallPlayed(0, next.activeMatch.tactics.lastDrsVerdict.contains("OUT!"), false)
                            },
                            modifier = Modifier.weight(1.4f),
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                        ) {
                            Text("REVIEW (${tactics.reviewsLeftUser} LEFT)", fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                        OutlinedButton(
                            onClick = { onUpdate(MatchEngine.resolveDrsReview(state, callReview = false)) },
                            modifier = Modifier.weight(0.9f)
                        ) {
                            Text("ACCEPT", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 3. Matchup Strip with Form Arrows, Stamina & Batter Weakness Scout
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier.weight(1.35f).clip(RoundedCornerShape(13.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(13.dp)).padding(9.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("CREASE • SCOUT: ${scoutTag.uppercase()}", color = StadiumPalette.BroadcastGold, fontSize = 8.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("*${striker.name} ${strikerForm.arrow} ${strikerRow?.runs ?: 0}(${strikerRow?.balls ?: 0})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(" ${nonStriker.name} ${nonStrikerRow?.runs ?: 0}(${nonStrikerRow?.balls ?: 0})", color = StadiumPalette.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(13.dp)).padding(9.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("BOWLING • STM $bowlerStamina%", color = if (bowlerStamina < 55) StadiumPalette.LiveRed else StadiumPalette.ElectricBlue, fontSize = 8.sp, fontWeight = FontWeight.Black)
                            Text("${currentBowler.name} ${bowlerForm.arrow}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${bowlerRow?.wickets ?: 0}/${bowlerRow?.runsConceded ?: 0} (${bowlerRow?.oversText ?: "0.0"})", color = StadiumPalette.NeonTurf, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Hybrid Control Mode Toggle + Impact Player + Concussion Sub + Graphs + Scorecard Bar
                LazyRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        ChoiceChip("CAPTAIN SIM", tactics.controlMode == ControlMode.CAPTAIN_SIM, StadiumPalette.ElectricBlue) {
                            onUpdate(MatchEngine.setControlMode(state, ControlMode.CAPTAIN_SIM))
                        }
                    }
                    item {
                        ChoiceChip(
                            label = if (isClutchMoment) "CLUTCH! TAKE CTRL" else "CLUTCH METER",
                            active = tactics.controlMode == ControlMode.CLUTCH,
                            activeColor = StadiumPalette.BroadcastGold
                        ) {
                            onUpdate(MatchEngine.setControlMode(state, ControlMode.CLUTCH))
                        }
                    }
                    if (!tactics.impactSubUsedUser && !match.isFinished && state.activeLeague == LeagueId.IPL) {
                        item {
                            ChoiceChip("IMPACT SUB", showImpactSheet, StadiumPalette.StadiumEmerald) {
                                showImpactSheet = !showImpactSheet
                            }
                        }
                    }
                    if (!match.concussionSubUsed && !match.isFinished) {
                        item {
                            ChoiceChip("CONC SUB", showConcussionSheet, StadiumPalette.LiveRed) {
                                showConcussionSheet = !showConcussionSheet
                            }
                        }
                    }
                    item {
                        ChoiceChip("GRAPHS", showAnalytics, StadiumPalette.NeonTurf) {
                            showAnalytics = !showAnalytics
                        }
                    }
                    if (state.activeLeague == LeagueId.BBL && match.ballsBowled == 0 && !match.isFinished) {
                        item {
                            ChoiceChip("DES-BAT", showDesignatedPicker, Color(0xFFF97316)) {
                                showDesignatedPicker = !showDesignatedPicker
                            }
                        }
                    }
                    item {
                        ChoiceChip("CARD", showFullScorecard, Color(0xFFA855F7)) {
                            showFullScorecard = !showFullScorecard
                        }
                    }
                }

                // Optional Impact Player Picker
                if (showImpactSheet && !tactics.impactSubUsedUser) {
                    val candidates = MatchEngine.getImpactSubCandidates(state)
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardElevated).border(1.dp, StadiumPalette.StadiumEmerald, RoundedCornerShape(12.dp)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("SELECT IMPACT PLAYER SUB (1 PER MATCH)", color = StadiumPalette.StadiumEmerald, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(candidates) { sub ->
                                Column(
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(StadiumPalette.CardSurface).clickable {
                                        onUpdate(MatchEngine.useImpactPlayer(state, sub))
                                        showImpactSheet = false
                                    }.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(sub.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("${sub.role.badge} • BAT ${sub.batting} BWL ${sub.bowling}", color = StadiumPalette.BroadcastGold, fontSize = 9.sp)
                                }
                            }
                        }
                    }
                }

                if (showDesignatedPicker && state.activeLeague == LeagueId.BBL) {
                    val squad = MatchEngine.activeBattingOrder(state)
                    val batPick = squad.firstOrNull { it.role.badge == "BAT" } ?: squad.first()
                    val fldPick = squad.lastOrNull { it.id != batPick.id && it.bowling < 65 } ?: squad.last()
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardElevated).border(1.dp, Color(0xFFF97316), RoundedCornerShape(12.dp)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text("BBL 16 DESIGNATED BATTER & FIELDER", color = Color(0xFFFB923C), fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Text("Tap a player to lock as Designated Batter (bats only; ${fldPick.name.substringAfterLast(" ")} fields):", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(squad.take(6)) { pl ->
                                val active = match.designatedBatterId == pl.id
                                Text(
                                    text = pl.name.substringAfterLast(" "),
                                    color = if (active) Color(0xFF060A13) else Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (active) Color(0xFFF97316) else StadiumPalette.CardSurface).clickable {
                                        onUpdate(MatchEngine.assignDesignatedBatter(state, pl.id, fldPick.id))
                                        showDesignatedPicker = false
                                    }.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                if (showAnalytics) {
                    MatchAnalyticsPanel(
                        overHistoryInn1 = match.overHistoryInn1,
                        overHistoryInn2 = match.overHistoryInn2,
                        currentInningsOvers = if (match.inningsNumber == 1) match.overHistoryInn1 else match.overHistoryInn2,
                        partnershipRuns = match.currentPartnershipRuns,
                        partnershipBalls = match.currentPartnershipBalls,
                        fallOfWickets = match.fallOfWickets,
                        homeColor = Color(MatchEngine.resolveTeamKit(state, homeTeam.id).primaryHex),
                        awayColor = Color(MatchEngine.resolveTeamKit(state, awayTeam.id).primaryHex)
                    )
                }

                if (showConcussionSheet && !match.concussionSubUsed) {
                    val concCands = MatchEngine.getConcussionSubCandidates(state)
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF28121A)).border(1.dp, StadiumPalette.LiveRed, RoundedCornerShape(12.dp)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text("ICC CONCUSSION REPLACEMENT (7-DAY STAND-DOWN)", color = StadiumPalette.LiveRed, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(concCands) { sub ->
                                Column(
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(StadiumPalette.CardSurface).clickable {
                                        onUpdate(MatchEngine.useConcussionSub(state, sub))
                                        showConcussionSheet = false
                                    }.padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Text(sub.name, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Text("${sub.role.badge} • Like-for-like", color = StadiumPalette.BroadcastGold, fontSize = 8.sp)
                                }
                            }
                        }
                    }
                }

                // Expandable Full Scorecard (All Innings Archive + Extras + How Out + DNB + O-M-R-W-WD-NB)
                if (showFullScorecard) {
                    FullScorecardCard(
                        match = match,
                        battingCode = battingTeam.shortCode,
                        bowlingCode = bowlingTeam.shortCode,
                        selectedArchiveIdx = selectedScorecardTab,
                        onSelectArchive = { selectedScorecardTab = it }
                    )
                }
            }
        }

        // 4. CC26 Tactical Captaincy Panel: Field Preset (Moves 9 dots LIVE!)
        if (!match.isFinished && !match.inningsBreakPending && pendingDrs == null) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(13.dp)).padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("FIELD PLACEMENT (LIVE ON ARENA)", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        FieldPreset.entries.forEach { fp ->
                            val active = tactics.fieldPreset == fp
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated)
                                    .clickable { onUpdate(MatchEngine.setFieldPreset(state, fp)) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(fp.shortLabel, color = if (active) Color(0xFF060A13) else Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }

        // 5. Recent Balls Timeline Strip
        if (match.log.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    items(match.log.take(10).reversed()) { ball ->
                        val bg = when {
                            ball.isWicket -> StadiumPalette.LiveRed
                            ball.runsScored == 6 -> StadiumPalette.BroadcastGold
                            ball.runsScored == 4 -> StadiumPalette.StadiumEmerald
                            ball.runsScored == 0 -> StadiumPalette.CardElevated
                            else -> Color(0xFF1E3A8A)
                        }
                        Box(
                            modifier = Modifier.size(30.dp).clip(CircleShape).background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                            val pillLabel = when {
                                ball.isWicket -> "W"
                                ball.extraTag.isNotEmpty() -> if (ball.runsScored > 1) "${ball.extraTag}${ball.runsScored}" else ball.extraTag
                                ball.runsScored == 0 -> "•"
                                else -> "${ball.runsScored}"
                            }
                            Text(pillLabel, color = if (ball.runsScored == 6) Color(0xFF060A13) else Color.White, fontSize = if (pillLabel.length > 2) 8.sp else 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        // 6. Gameplay Actions (Break / Finish / Captain Sim / Clutch Timing Meter)
        item {
            when {
                match.inningsBreakPending -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.5.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(if (match.matchFormat.isRedBall) "END OF TEST INNINGS ${match.inningsNumber}" else "END OF 1ST INNINGS", color = StadiumPalette.BroadcastGold, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        if (match.followOnAvailable) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onUpdate(MatchEngine.enforceFollowOn(state, true)) }, modifier = Modifier.weight(1f)) {
                                    Text("ENFORCE FOLLOW-ON", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                }
                                OutlinedButton(onClick = { onUpdate(MatchEngine.enforceFollowOn(state, false)) }, modifier = Modifier.weight(1f)) {
                                    Text("BAT AGAIN", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Text("${battingTeam.shortCode} ${match.runs}/${match.wickets} (${match.oversDisplay} ov)", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black)
                        Button(
                            onClick = { onUpdate(MatchEngine.startSecondInnings(state)) },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                        ) {
                            Text("START INNINGS ${match.inningsNumber + 1}", fontWeight = FontWeight.Black)
                        }
                    }
                }

                match.isFinished -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.5.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("MATCH PRESENTATION", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        Text(match.resultText, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                        if (match.manOfTheMatch.isNotEmpty()) {
                            Text("MOTM: ${match.manOfTheMatch} (${match.manOfTheMatchSummary})", color = StadiumPalette.NeonTurf, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        if (state.lastChampionBanner.isNotEmpty()) {
                            Text(state.lastChampionBanner, color = StadiumPalette.BroadcastGold, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            Button(
                                onClick = { onUpdate(MatchEngine.startNextSeason(state)) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                            ) { Text("START SEASON ${state.seasonNumber + 1}", fontWeight = FontWeight.Black) }
                        } else {
                            Button(
                                onClick = { onUpdate(MatchEngine.launchNextScheduledMatch(state)) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                            ) { Text("PLAY NEXT SCHEDULED MATCH", fontWeight = FontWeight.Black) }
                        }
                    }
                }

                pendingDrs != null || match.superOverPending -> { /* Pause controls during DRS / Super Over prompt */ }

                tactics.controlMode == ControlMode.CAPTAIN_SIM -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.ElectricBlue.copy(alpha = 0.6f), RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("CAPTAIN TACTICAL SIM MODE", color = StadiumPalette.ElectricBlue, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        if (!isUserBatting) {
                            BowlerSelectorAndLineGrid(state, userBowlers, currentBowler.id, match, onUpdate)
                        } else {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ShotAggression.entries.forEach { agg ->
                                    ChoiceChip(agg.label.uppercase(), selectedAggression == agg, StadiumPalette.StadiumEmerald) { selectedAggression = agg }
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { dispatchState(MatchEngine.simulateOver(state, selectedAggression, selectedDirection, selectedDelivery)) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.ElectricBlue, contentColor = Color(0xFF060A13))
                            ) { Text("SIM 1 OVER", fontWeight = FontWeight.Black, fontSize = 12.sp) }
                            Button(
                                onClick = { dispatchState(MatchEngine.simulateInnings(state, selectedAggression, selectedDirection, selectedDelivery)) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.CardElevated)
                            ) { Text("SIM INNINGS", color = StadiumPalette.BroadcastGold, fontWeight = FontWeight.Black, fontSize = 12.sp) }
                        }
                        if (match.matchFormat.isRedBall && match.inningsNumber in listOf(1, 3) && isUserBatting && match.ballsBowled >= 12) {
                            OutlinedButton(onClick = { onUpdate(MatchEngine.declareTestInnings(state)) }, modifier = Modifier.fillMaxWidth()) {
                                Text("DECLARE TEST INNINGS", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                isUserBatting -> {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShotDirection.entries.forEach { dir ->
                                val active = selectedDirection == dir
                                Box(
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (active) StadiumPalette.ElectricBlue else StadiumPalette.CardSurface).border(1.dp, if (active) Color.White else StadiumPalette.BorderSubtle, RoundedCornerShape(9.dp)).clickable { selectedDirection = dir }.padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(dir.label.uppercase(), color = if (active) Color(0xFF060A13) else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShotAggression.entries.forEach { agg ->
                                val active = selectedAggression == agg
                                val col = when (agg) {
                                    ShotAggression.DEFENSIVE -> Color(0xFF2563EB)
                                    ShotAggression.BALANCED -> StadiumPalette.StadiumEmerald
                                    ShotAggression.ATTACKING -> Color(0xFFDC2626)
                                }
                                Box(
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (active) col else StadiumPalette.CardSurface).clickable { selectedAggression = agg }.padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(agg.label.uppercase(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        TimingMeterBar(
                            title = "90FPS SWEET-SPOT TIMING METER",
                            actionButtonLabel = "PLAY ${selectedAggression.label.uppercase()} (${selectedDirection.label.uppercase()})",
                            speedMultiplier = if (selectedAggression == ShotAggression.ATTACKING) 1.40f else if (selectedAggression == ShotAggression.DEFENSIVE) 0.85f else 1.10f,
                            accentColor = StadiumPalette.BroadcastGold,
                            enabled = true,
                            onTrigger = { pos -> dispatchState(MatchEngine.playUserBattingBall(state, selectedAggression, selectedDirection, pos)) }
                        )
                        if (match.matchFormat.isRedBall && match.inningsNumber in listOf(1, 3) && match.ballsBowled >= 12) {
                            OutlinedButton(onClick = { onUpdate(MatchEngine.declareTestInnings(state)) }, modifier = Modifier.fillMaxWidth()) {
                                Text("DECLARE TEST INNINGS", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        BowlerSelectorAndLineGrid(state, userBowlers, currentBowler.id, match, onUpdate)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            DeliveryType.entries.forEach { del ->
                                val active = selectedDelivery == del
                                Box(
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (active) StadiumPalette.StadiumEmerald else StadiumPalette.CardSurface).clickable { selectedDelivery = del }.padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(del.label, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black, maxLines = 1)
                                }
                            }
                        }
                        if (match.matchFormat.isRedBall && !match.secondNewBallTaken && match.ballsBowled >= 80 * 6) {
                            OutlinedButton(
                                onClick = { onUpdate(MatchEngine.takeSecondNewBall(state)) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("TAKE 2ND NEW BALL (+6 PACE SWING)", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        TimingMeterBar(
                            title = "90FPS BOWLING RELEASE ACCURACY",
                            actionButtonLabel = "BOWL ${tactics.bowlingLine.label.uppercase()} ${tactics.bowlingLength.label.uppercase()}",
                            speedMultiplier = if (selectedDelivery == DeliveryType.YORKER) 1.32f else 1.05f,
                            accentColor = StadiumPalette.ElectricBlue,
                            enabled = true,
                            onTrigger = { pos -> dispatchState(MatchEngine.playUserBowlingBall(state, selectedDelivery, pos)) }
                        )
                    }
                }
            }
        }

        // 7. Broadcast Commentary
        item {
            Text("BROADCAST COMMENTARY", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        }
        items(match.log.take(10)) { event ->
            val accent = when {
                event.isWicket -> StadiumPalette.LiveRed
                event.runsScored == 6 -> StadiumPalette.BroadcastGold
                event.runsScored == 4 -> StadiumPalette.StadiumEmerald
                else -> StadiumPalette.BorderSubtle
            }
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(StadiumPalette.CardSurface).border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(13.dp)).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Text(if (event.isWicket) "W" else "${event.runsScored}", color = if (accent == StadiumPalette.BorderSubtle) Color.White else accent, fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("OV ${event.overText}${if (event.isFreeHitDelivery) " • FREE HIT" else ""}${if (event.extraTag.isNotEmpty()) " • ${event.extraTag}" else ""} • ${event.deliveryLabel} • ${String.format(Locale.US, "%.1f", event.speedKmh)} km/h", color = if (event.isFreeHitDelivery) StadiumPalette.LiveRed else StadiumPalette.TextMuted, fontSize = 9.sp)
                    Text(event.commentary, color = Color.White, fontSize = 12.sp)
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun BowlerSelectorAndLineGrid(
    state: GameState,
    userBowlers: List<com.cricketmanager.model.Player>,
    currentBowlerId: String,
    match: MatchState,
    onUpdate: (GameState) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(userBowlers) { bwl ->
                val picked = bwl.id == currentBowlerId
                val stm = match.playerStamina[bwl.id] ?: 92
                val ovBowled = (match.bowlerScorecard.firstOrNull { it.playerId == bwl.id }?.balls ?: 0) / 6
                val allowed = MatchEngine.canBowlerBowlNow(match, bwl.id)
                val quotaNote = when {
                    bwl.id == match.lastOverBowlerId && match.ballsBowled % 6 == 0 && match.ballsBowled > 0 -> "LAST OV"
                    ovBowled >= match.maxOversPerBowler -> "MAX"
                    match.matchFormat.isRedBall -> "${ovBowled}ov"
                    else -> "${ovBowled}/${match.maxOversPerBowler}ov"
                }
                Column(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (picked) StadiumPalette.ElectricBlue.copy(alpha = 0.24f) else if (!allowed) Color(0xFF141822) else StadiumPalette.CardSurface).border(1.dp, if (picked) StadiumPalette.ElectricBlue else if (!allowed) Color(0xFF334155) else StadiumPalette.BorderSubtle, RoundedCornerShape(10.dp)).clickable(enabled = allowed) { onUpdate(MatchEngine.selectUserBowler(state, bwl.id)) }.padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(bwl.name.substringAfterLast(" "), color = if (allowed) Color.White else StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("$quotaNote • STM $stm%", color = if (!allowed || stm < 55) StadiumPalette.LiveRed else StadiumPalette.BroadcastGold, fontSize = 8.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BowlingLine.entries.forEach { ln ->
                val active = match.tactics.bowlingLine == ln
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(if (active) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated).clickable { onUpdate(MatchEngine.setBowlingLine(state, ln)) }.padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(ln.label, color = if (active) Color(0xFF060A13) else Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BowlingLength.entries.forEach { lg ->
                val active = match.tactics.bowlingLength == lg
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(if (active) StadiumPalette.ElectricBlue else StadiumPalette.CardElevated).clickable { onUpdate(MatchEngine.setBowlingLength(state, lg)) }.padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(lg.label, color = if (active) Color(0xFF060A13) else Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
private fun FullScorecardCard(
    match: MatchState,
    battingCode: String,
    bowlingCode: String,
    selectedArchiveIdx: Int,
    onSelectArchive: (Int) -> Unit
) {
    val archive = if (selectedArchiveIdx in match.inningsArchives.indices) match.inningsArchives[selectedArchiveIdx] else null
    val viewBatCode = archive?.battingTeamCode ?: battingCode
    val viewBowlCode = archive?.bowlingTeamCode ?: bowlingCode
    val viewBatCard = archive?.battingCard ?: match.batterScorecard
    val viewBowlCard = archive?.bowlingCard ?: match.bowlerScorecard
    val viewExtras = archive?.extras ?: match.extras
    val viewRuns = archive?.runs ?: match.runs
    val viewWkts = archive?.wickets ?: match.wickets
    val viewOv = archive?.oversText ?: match.oversDisplay
    val viewDeclared = archive?.declared == true

    val batted = viewBatCard.filter { it.balls > 0 || it.isOut }
    val didNotBat = viewBatCard.filter { it.balls == 0 && !it.isOut }.map { it.playerName.substringAfterLast(" ") }

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (match.inningsArchives.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    ChoiceChip("LIVE", selectedArchiveIdx == -1, StadiumPalette.NeonTurf) { onSelectArchive(-1) }
                }
                items(match.inningsArchives.size) { idx ->
                    val ar = match.inningsArchives[idx]
                    ChoiceChip("INN ${ar.inningsNumber} (${ar.battingTeamCode})", selectedArchiveIdx == idx, StadiumPalette.BroadcastGold) { onSelectArchive(idx) }
                }
            }
        }
        Text("$viewBatCode BATTING — $viewRuns/$viewWkts${if (viewDeclared) "d" else ""} ($viewOv ov)", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("BATTER", color = StadiumPalette.TextMuted, fontSize = 9.sp, modifier = Modifier.weight(2.4f))
            Text("R", color = StadiumPalette.TextMuted, fontSize = 9.sp, modifier = Modifier.weight(0.45f))
            Text("B", color = StadiumPalette.TextMuted, fontSize = 9.sp, modifier = Modifier.weight(0.45f))
            Text("4s", color = StadiumPalette.TextMuted, fontSize = 9.sp, modifier = Modifier.weight(0.4f))
            Text("6s", color = StadiumPalette.TextMuted, fontSize = 9.sp, modifier = Modifier.weight(0.4f))
            Text("SR", color = StadiumPalette.TextMuted, fontSize = 9.sp, modifier = Modifier.weight(0.75f))
        }
        HorizontalDivider(color = StadiumPalette.BorderSubtle)
        batted.take(12).forEach { b ->
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(b.playerName + if (!b.isOut) "*" else "", color = if (b.isOut) StadiumPalette.TextMuted else Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2.4f))
                    Text("${b.runs}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.45f))
                    Text("${b.balls}", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.45f))
                    Text("${b.fours}", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.4f))
                    Text("${b.sixes}", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, modifier = Modifier.weight(0.4f))
                    Text(String.format(Locale.US, "%.0f", b.strikeRate), color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.75f))
                }
                Text(
                    text = if (b.isOut) b.howOut.ifEmpty { "out" } else "not out",
                    color = StadiumPalette.TextMuted,
                    fontSize = 8.sp
                )
            }
        }
        Text("Extras: ${viewExtras.displayLine}", color = StadiumPalette.ElectricBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        if (didNotBat.isNotEmpty()) {
            Text("Did Not Bat: ${didNotBat.joinToString(", ")}", color = StadiumPalette.TextMuted, fontSize = 9.sp)
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text("$viewBowlCode BOWLING (O-M-R-W-EC • WD/NB)", color = StadiumPalette.ElectricBlue, fontSize = 9.sp, fontWeight = FontWeight.Black)
        viewBowlCard.filter { it.balls > 0 || it.wides > 0 || it.noBalls > 0 }.forEach { bw ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(bw.playerName, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2.0f))
                Text("${bw.oversText}-${bw.maidens}-${bw.runsConceded}-${bw.wickets}", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1.4f))
                Text("E:${bw.economyText}", color = StadiumPalette.TextMuted, fontSize = 9.sp, modifier = Modifier.weight(0.8f))
                Text("${bw.wides}w/${bw.noBalls}nb", color = StadiumPalette.TextMuted, fontSize = 8.sp, modifier = Modifier.weight(0.85f))
            }
        }
    }
}

@Composable
private fun MiniTogglePill(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (active) Color(0xFF060A13) else StadiumPalette.TextMuted,
        fontSize = 9.sp,
        fontWeight = FontWeight.Black,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (active) StadiumPalette.NeonTurf else StadiumPalette.CardElevated).clickable { onClick() }.padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

@Composable
private fun ChoiceChip(label: String, active: Boolean, activeColor: Color, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (active) Color(0xFF060A13) else Color.White,
        fontSize = 9.sp,
        fontWeight = FontWeight.Black,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (active) activeColor else StadiumPalette.CardElevated).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 5.dp)
    )
}
