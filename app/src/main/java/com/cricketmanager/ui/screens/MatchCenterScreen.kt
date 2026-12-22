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
import androidx.compose.runtime.mutableIntStateOf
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
import com.cricketmanager.engine.CoachEngine
import com.cricketmanager.engine.MatchSimEngine
import com.cricketmanager.model.BatterOrder
import com.cricketmanager.model.BowlingLength
import com.cricketmanager.model.BowlingLine
import com.cricketmanager.model.BowlingPlan
import com.cricketmanager.model.FieldPreset
import com.cricketmanager.model.FormState
import com.cricketmanager.model.GameState
import com.cricketmanager.model.InningsMode
import com.cricketmanager.model.KeyMomentAlert
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.MatchState
import com.cricketmanager.model.Player
import com.cricketmanager.model.TeamTalkTone
import com.cricketmanager.model.TeamTempo
import com.cricketmanager.nativeengine.MonteCarloForecast
import com.cricketmanager.nativeengine.NativePhysicsBridge
import com.cricketmanager.ui.components.CricketJerseyView
import com.cricketmanager.ui.components.LivePitchArena
import com.cricketmanager.ui.components.MatchAnalyticsPanel
import com.cricketmanager.ui.gl.Camera3DMode
import com.cricketmanager.ui.gl.StadiumGlArena
import com.cricketmanager.ui.gl.StadiumGlSceneData
import com.cricketmanager.ui.theme.StadiumPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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

    val userXI = CoachEngine.resolvePlayingXI(state)
    val userBowlers = MatchSimEngine.activeUserBowlers(state)
    val oppBowlers = MatchSimEngine.getOpponentBowlers(awayTeam)

    val isUserBatting = match.inningsMode == InningsMode.BATTING
    val activeBatLineup = (if (isUserBatting) userXI else awayTeam.squad.take(11)).ifEmpty { homeTeam.squad }
    val activeBowlLineup = (if (isUserBatting) oppBowlers else userBowlers).ifEmpty { awayTeam.squad }

    val striker = activeBatLineup.getOrElse(match.strikerIndex.coerceAtLeast(0)) { activeBatLineup.first() }
    val nonStriker = activeBatLineup.getOrElse(match.nonStrikerIndex.coerceAtLeast(0)) { activeBatLineup.first() }
    val safeBowlIdx = ((match.currentBowlerIndex % activeBowlLineup.size) + activeBowlLineup.size) % activeBowlLineup.size
    val currentBowler = if (isUserBatting) activeBowlLineup[safeBowlIdx]
    else userBowlers.firstOrNull { it.id == match.selectedUserBowlerId } ?: activeBowlLineup.first()

    val battingTeam = if (isUserBatting) homeTeam else awayTeam
    val bowlingTeam = if (isUserBatting) awayTeam else homeTeam
    val battingKit = CoachEngine.resolveTeamKit(state, battingTeam.id)
    val bowlingKit = CoachEngine.resolveTeamKit(state, bowlingTeam.id)

    val strikerRow = match.batterScorecard.firstOrNull { it.playerId == striker.id }
    val nonStrikerRow = match.batterScorecard.firstOrNull { it.playerId == nonStriker.id }
    val bowlerRow = match.bowlerScorecard.firstOrNull { it.playerId == currentBowler.id }

    val strikerForm = match.playerForm[striker.id] ?: FormState.STEADY
    val bowlerForm = match.playerForm[currentBowler.id] ?: FormState.STEADY
    val bowlerStamina = match.playerStamina[currentBowler.id] ?: 92
    val strikerMorale = match.playerMorale[striker.id] ?: (state.squadMorale[striker.id] ?: 72)
    val bowlerMorale = match.playerMorale[currentBowler.id] ?: (state.squadMorale[currentBowler.id] ?: 72)
    val scoutTag = MatchSimEngine.batterScoutTag(striker)

    var showFullScorecard by remember { mutableStateOf(false) }
    var showImpactSheet by remember { mutableStateOf(false) }
    var showAnalytics by remember { mutableStateOf(false) }
    var showConcussionSheet by remember { mutableStateOf(false) }
    var showPromoteSheet by remember { mutableStateOf(false) }
    var showDesignatedPicker by remember { mutableStateOf(false) }
    var selectedScorecardTab by remember { mutableIntStateOf(-1) }
    var arenaMode by remember { mutableStateOf("3D") }
    var mcForecast by remember { mutableStateOf<MonteCarloForecast?>(null) }

    // Live Head Coach Auto-Play Watch Mode (pauses automatically on Key Moments / DRS / Breaks!)
    var autoPlay by remember { mutableStateOf(false) }
    var autoSpeedMs by remember { mutableIntStateOf(1150) } // 1x = 1150ms, 3x = 420ms
    var pauseOnKeyMoments by remember { mutableStateOf(true) }

    val latestState by rememberUpdatedState(state)

    fun dispatchState(next: GameState) {
        onUpdate(next)
        val ev = next.activeMatch.lastEvent
        val wonFinal = next.activeMatch.isFinished && next.activeMatch.wonMatch && next.activeMatch.stage.name == "FINAL"
        if (ev != null && next.activeMatch.animationSeq != state.activeMatch.animationSeq) {
            onBallPlayed(ev.runsScored, ev.isWicket, wonFinal)
        }
    }

    // 1-second DRS countdown timer
    LaunchedEffect(tactics.pendingDrs?.id) {
        while (latestState.activeMatch.tactics.pendingDrs != null) {
            delay(1000L)
            onUpdate(MatchSimEngine.tickDrsCountdown(latestState))
        }
    }

    // Live Auto-Play Coach Watch Mode Loop
    LaunchedEffect(autoPlay, autoSpeedMs, pauseOnKeyMoments) {
        while (autoPlay) {
            val cur = latestState
            val m = cur.activeMatch
            if (m.isFinished || m.inningsBreakPending || m.superOverPending || m.tactics.pendingDrs != null) {
                autoPlay = false
                break
            }
            val next = MatchSimEngine.playCoachBall(cur)
            onUpdate(next)
            val ev = next.activeMatch.lastEvent
            if (ev != null && next.activeMatch.animationSeq != m.animationSeq) {
                onBallPlayed(
                    ev.runsScored,
                    ev.isWicket,
                    next.activeMatch.isFinished && next.activeMatch.wonMatch && next.activeMatch.stage.name == "FINAL"
                )
            }
            val km = next.activeMatch.lastKeyMoment
            if (pauseOnKeyMoments && km != KeyMomentAlert.NONE) {
                autoPlay = false
                break
            }
            if (next.activeMatch.isFinished || next.activeMatch.inningsBreakPending || next.activeMatch.superOverPending || next.activeMatch.tactics.pendingDrs != null) {
                autoPlay = false
                break
            }
            delay(autoSpeedMs.toLong())
        }
    }

    LaunchedEffect(match.animationSeq, match.inningsNumber, match.runs, match.wickets, match.ballsBowled) {
        mcForecast = withContext(Dispatchers.Default) {
            MatchSimEngine.forecastMatch(state, iterations = 1500)
        }
    }

    val runsNeeded = (match.target - match.runs).coerceAtLeast(0)
    val ballsLeft = (match.maxOvers * 6 - match.ballsBowled).coerceAtLeast(0)
    val winProb by animateFloatAsState(mcForecast?.userWinProb ?: 0.5f, tween(380), label = "winProb")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // 1. Broadcast Scoreboard + Coach HUD
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(battingKit.primaryHex).copy(alpha = 0.44f),
                                StadiumPalette.CardSurface,
                                Color(bowlingKit.primaryHex).copy(alpha = 0.36f)
                            )
                        )
                    )
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(18.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val fmt = when {
                            match.isSuperOver -> "SO R${match.superOverRound}"
                            match.matchFormat.isRedBall -> "TEST D${tactics.testDay} S${tactics.testSession}"
                            match.dlsApplied -> "${match.matchFormat.label} DLS"
                            else -> match.matchFormat.label
                        }
                        Text(
                            text = "COACH • $fmt • ${match.powerplayLabel} • ${tactics.weather.label.uppercase()}",
                            color = if (match.freeHitActive) StadiumPalette.LiveRed else StadiumPalette.BroadcastGold,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            MiniPill(if (state.soundEnabled) "SFX" else "MUTE", state.soundEnabled) {
                                onUpdate(state.copy(soundEnabled = !state.soundEnabled))
                            }
                            MiniPill(if (state.hapticsEnabled) "VIB" else "OFF", state.hapticsEnabled) {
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
                            CricketJerseyView(battingKit, striker.jerseyNumber, teamCode = battingTeam.shortCode, size = 48.dp)
                            Column {
                                Text("${battingTeam.shortCode} vs ${bowlingTeam.shortCode} • ${if (isUserBatting) "BATTING" else "BOWLING"}", color = StadiumPalette.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                Text("${match.runs}/${match.wickets}", color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.Black)
                                Text("OV ${match.oversDisplay}/${match.maxOvers}.0 • CRR ${String.format(Locale.US, "%.2f", match.currentRunRate)}", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            CricketJerseyView(bowlingKit, currentBowler.jerseyNumber, teamCode = bowlingTeam.shortCode, size = 38.dp)
                            Text(
                                text = if (match.inningsNumber == 2) "TARGET ${match.target}" else "PROJ ${match.projectedScore}",
                                color = StadiumPalette.BroadcastGold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text("PRESSURE ${match.pressureIndex}% • EXT ${match.extras.total}", color = if (match.pressureIndex > 68) StadiumPalette.LiveRed else StadiumPalette.ElectricBlue, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    val statusLine = when {
                        match.isFinished -> match.resultText
                        match.inningsBreakPending -> "INNINGS BREAK • Target ${match.runs + 1}"
                        match.inningsNumber == 2 -> "Need $runsNeeded off $ballsLeft (RRR ${String.format(Locale.US, "%.1f", match.requiredRunRate)})"
                        else -> "Proj: ${match.projectedScore} • Wear ${tactics.pitchWear}% • TO ${match.timeoutsLeftUser}"
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(statusLine, color = if (match.isFinished || match.inningsBreakPending) StadiumPalette.BroadcastGold else StadiumPalette.NeonTurf, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${homeTeam.shortCode} ${(winProb * 100).toInt()}%", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { winProb },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                        color = Color(CoachEngine.resolveTeamKit(state, homeTeam.id).primaryHex),
                        trackColor = Color(CoachEngine.resolveTeamKit(state, awayTeam.id).primaryHex).copy(alpha = 0.65f)
                    )
                    mcForecast?.let { fc ->
                        Text(
                            text = "${if (fc.fromNativeCpp) "C++20 MC" else "RK4 MC"} (${fc.iterationsRun}) • P10–P90: ${fc.p10Score.toInt()}–${fc.p90Score.toInt()} • Tie ${(fc.tieProb * 100f).toInt()}%",
                            color = StadiumPalette.ElectricBlue,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Pre-Match Toss + Pre-Match Coach Team Talk!
        if (match.inningsNumber == 1 && match.ballsBowled == 0 && !match.isFinished) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!match.tossCompleted) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(if (state.activeLeague == LeagueId.BBL) "BBL BAT FLIP:" else "COIN TOSS:", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (state.activeLeague == LeagueId.BBL) {
                                    TagChip("HILLS", false, StadiumPalette.BroadcastGold) { onUpdate(MatchSimEngine.flipTossCoin(state, "Hills")) }
                                    TagChip("FLATS", false, StadiumPalette.ElectricBlue) { onUpdate(MatchSimEngine.flipTossCoin(state, "Flats")) }
                                } else {
                                    TagChip("HEADS", false, StadiumPalette.BroadcastGold) { onUpdate(MatchSimEngine.flipTossCoin(state, "Heads")) }
                                    TagChip("TAILS", false, StadiumPalette.ElectricBlue) { onUpdate(MatchSimEngine.flipTossCoin(state, "Tails")) }
                                }
                            }
                        }
                    } else {
                        Text(match.tossResultText, color = StadiumPalette.NeonTurf, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("PLAY ORDER:", color = StadiumPalette.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TagChip("BAT FIRST", match.userBattingFirst, StadiumPalette.StadiumEmerald) { onUpdate(MatchSimEngine.chooseTossDecision(state, true)) }
                            TagChip("BOWL FIRST", !match.userBattingFirst, StadiumPalette.ElectricBlue) { onUpdate(MatchSimEngine.chooseTossDecision(state, false)) }
                        }
                    }
                    if (!match.teamTalkGivenPreMatch) {
                        Text("PRE-MATCH TEAM TALK:", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            items(TeamTalkTone.entries) { tone ->
                                TagChip(tone.label.uppercase(), false, StadiumPalette.CardElevated) {
                                    onUpdate(MatchSimEngine.giveTeamTalk(state, tone, isInningsBreak = false))
                                }
                            }
                        }
                    } else if (match.teamTalkResult.isNotEmpty()) {
                        Text("🗣️ ${match.teamTalkResult}", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 2. OpenGL ES 3.0 / GLSL 3D Stadium + Articulated 13-Player Rigs + 2D Fallback
        item {
            val activeCam = when {
                tactics.pendingDrs != null || tactics.drsOverlayActive -> Camera3DMode.HAWKEYE
                arenaMode == "BAT" -> Camera3DMode.BATTER
                arenaMode == "BOWL" -> Camera3DMode.BOWLER
                arenaMode == "HAWK" -> Camera3DMode.HAWKEYE
                else -> Camera3DMode.BROADCAST
            }
            val del3D = MatchSimEngine.latestDelivery3D
            val shot3D = MatchSimEngine.latestShot3D
            val show3D = arenaMode != "2D"

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(242.dp)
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
                        lastEvent = match.lastEvent, animationSeq = match.animationSeq,
                        wagonShots = match.wagonShots, hawkEyeHistory = match.hawkEyeHistory,
                        fieldPreset = tactics.fieldPreset, weather = tactics.weather,
                        pitchWear = tactics.pitchWear, rainActive = match.rainInterrupted,
                        pendingDrs = tactics.pendingDrs, drsOverlayActive = tactics.drsOverlayActive,
                        lastDrsVerdict = tactics.lastDrsVerdict, battingKit = battingKit,
                        bowlingKit = bowlingKit, stadiumLabel = match.stadiumName, activeRefreshHz = activeRefreshHz
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (show3D) "GLES3 • ${if (NativePhysicsBridge.isNativeLoaded) "C++20" else "RK4"} • ${activeRefreshHz}Hz" else "2D • ${activeRefreshHz}Hz",
                        color = StadiumPalette.BroadcastGold,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xBB060A13)).padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xCC060A13)).padding(2.dp)) {
                        listOf("3D", "BAT", "BOWL", "HAWK", "2D").forEach { mode ->
                            val act = arenaMode == mode
                            Text(
                                text = mode,
                                color = if (act) Color(0xFF060A13) else Color.White,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (act) StadiumPalette.BroadcastGold else Color.Transparent).clickable { arenaMode = mode }.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                val physLine = when {
                    tactics.pendingDrs != null -> "DRS • ${tactics.pendingDrs.pitchingLabel} • ${tactics.pendingDrs.impactLabel} • ${tactics.pendingDrs.wicketsLabel}"
                    match.lastCarryMeters > 10f -> "Carry ${String.format(Locale.US, "%.1f", match.lastCarryMeters)}m • Apex ${String.format(Locale.US, "%.1f", match.lastApexMeters)}m"
                    match.lastEvent != null -> "${String.format(Locale.US, "%.1f", match.lastEvent.speedKmh)} km/h • Dev ${String.format(Locale.US, "%+.1f", match.lastDeviationDeg)}° • Drag to orbit"
                    else -> "${match.stadiumName} • Drag to orbit 3D camera"
                }
                Text(
                    text = physLine,
                    color = if (tactics.pendingDrs != null) StadiumPalette.BroadcastGold else Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).clip(RoundedCornerShape(50)).background(Color(0xBC060A13)).padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        // Key-Moment & Opponent Coach Alert Ticker
        if (match.keyMomentBanner.isNotEmpty() || match.oppCoachLastMove.isNotEmpty()) {
            item {
                val isAlert = match.lastKeyMoment != KeyMomentAlert.NONE
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isAlert) Color(0xFF2B1A08) else StadiumPalette.CardSurface)
                        .border(1.dp, if (isAlert) StadiumPalette.BroadcastGold else StadiumPalette.BorderSubtle, RoundedCornerShape(10.dp))
                        .clickable { if (isAlert) onUpdate(MatchSimEngine.clearKeyMomentBanner(state)) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAlert) "⚡ ${match.keyMomentBanner}" else "🧠 ${match.oppCoachLastMove}",
                        color = if (isAlert) StadiumPalette.BroadcastGold else StadiumPalette.ElectricBlue,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isAlert) {
                        Text("OK", color = Color(0xFF060A13), fontSize = 8.sp, fontWeight = FontWeight.Black, modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(StadiumPalette.BroadcastGold).padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
            }
        }

        // Rain / DLS, Free Hit, BBL Surge, ODI 1-Ball, Super Over, DRS Prompts
        if (match.rainInterrupted && match.rainSummary.isNotEmpty()) {
            item { Text("🌧️ ${match.rainSummary}", color = StadiumPalette.ElectricBlue, fontSize = 10.sp, fontWeight = FontWeight.Black, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(Color(0xFF0A243B)).padding(horizontal = 10.dp, vertical = 6.dp)) }
        }
        if (match.freeHitActive && !match.isFinished) {
            item { Text("FREE HIT ACTIVE! Batter cannot be out except Run Out!", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(Color(0xFF7F1D1D)).border(1.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) }
        }
        if (state.activeLeague == LeagueId.BBL && !match.matchFormat.isRedBall && !match.powerSurgeUsed && isUserBatting && match.ballsBowled >= 10 * 6 && !match.isFinished && !match.inningsBreakPending) {
            item {
                Button(onClick = { onUpdate(MatchSimEngine.activatePowerSurge(state)) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))) {
                    Text("ACTIVATE BBL 2-OVER POWER SURGE", fontSize = 10.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        if (match.maxOvers >= 50 && !match.odiOneBallSelected && match.ballsBowled >= 34 * 6 && !isUserBatting && !match.isFinished) {
            item {
                Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF172554)).padding(9.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("ODI OVR 35–50 BALL:", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        TagChip("HARDER (PACE)", false, StadiumPalette.ElectricBlue) { onUpdate(MatchSimEngine.selectOdiBall(state, "Harder Ball (Pace)")) }
                        TagChip("SOFTER (SPIN)", false, StadiumPalette.StadiumEmerald) { onUpdate(MatchSimEngine.selectOdiBall(state, "Softer Ball (Spin)")) }
                    }
                }
            }
        }
        if (match.superOverPending) {
            item {
                Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF2E1A06)).border(2.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(14.dp)).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("MATCH TIED — SUPER OVER!", color = StadiumPalette.BroadcastGold, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    Button(onClick = { onUpdate(MatchSimEngine.startSuperOver(state)) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))) {
                        Text("LAUNCH SUPER OVER!", fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        val pendingDrs = tactics.pendingDrs
        if (pendingDrs != null) {
            item {
                Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF2B0E14)).border(1.8.dp, StadiumPalette.LiveRed, RoundedCornerShape(14.dp)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("COACH DRS DECISION!", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        Text("${pendingDrs.countdownSec}s", color = StadiumPalette.LiveRed, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                    Text("${pendingDrs.batterName} vs ${pendingDrs.bowlerName} • Call: ${if (pendingDrs.originalDecisionOut) "OUT" else "NOT OUT"}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val next = MatchSimEngine.resolveDrsReview(state, true)
                            onUpdate(next)
                            onBallPlayed(0, next.activeMatch.tactics.lastDrsVerdict.contains("OUT!"), false)
                        }, modifier = Modifier.weight(1.4f), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))) {
                            Text("REVIEW (${tactics.reviewsLeftUser})", fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                        OutlinedButton(onClick = { onUpdate(MatchSimEngine.resolveDrsReview(state, false)) }, modifier = Modifier.weight(0.9f)) {
                            Text("ACCEPT", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 3. Crease & Bowler Matchup Cards (Settledness, Morale, Stamina, Form, Scout)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val settledTag = if (match.strikerBallsSettled >= 18) "SET!" else "${match.strikerBallsSettled}b eye-in"
                Box(modifier = Modifier.weight(1.35f).clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp)).padding(9.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("CREASE • $settledTag • MOR $strikerMorale%", color = StadiumPalette.BroadcastGold, fontSize = 8.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("*${striker.name} ${strikerForm.arrow} ${strikerRow?.runs ?: 0}(${strikerRow?.balls ?: 0})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(" ${nonStriker.name} ${nonStrikerRow?.runs ?: 0}(${nonStrikerRow?.balls ?: 0}) • $scoutTag", color = StadiumPalette.TextMuted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp)).padding(9.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("BOWL • STM $bowlerStamina% • M $bowlerMorale%", color = if (bowlerStamina < 55) StadiumPalette.LiveRed else StadiumPalette.ElectricBlue, fontSize = 8.sp, fontWeight = FontWeight.Black, maxLines = 1)
                        Text("${currentBowler.name} ${bowlerForm.arrow}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${bowlerRow?.wickets ?: 0}/${bowlerRow?.runsConceded ?: 0} (${bowlerRow?.oversText ?: "0.0"})", color = StadiumPalette.NeonTurf, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Utility Row: Graphs, Scorecard, Impact Sub, Concussion Sub, Promote Batter, Timeout
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (match.timeoutsLeftUser > 0 && !match.isFinished && !match.inningsBreakPending) {
                        item { TagChip("TIMEOUT (${match.timeoutsLeftUser})", false, StadiumPalette.BroadcastGold) { onUpdate(MatchSimEngine.callStrategicTimeout(state)) } }
                    }
                    if (isUserBatting && !match.isFinished && !match.inningsBreakPending) {
                        item { TagChip("NEXT BAT", showPromoteSheet, StadiumPalette.StadiumEmerald) { showPromoteSheet = !showPromoteSheet } }
                    }
                    if (!tactics.impactSubUsedUser && !match.isFinished && state.activeLeague == LeagueId.IPL) {
                        item { TagChip("IMPACT SUB", showImpactSheet, StadiumPalette.NeonTurf) { showImpactSheet = !showImpactSheet } }
                    }
                    if (!match.concussionSubUsed && !match.isFinished) {
                        item { TagChip("CONC SUB", showConcussionSheet, StadiumPalette.LiveRed) { showConcussionSheet = !showConcussionSheet } }
                    }
                    if (state.activeLeague == LeagueId.BBL && match.ballsBowled == 0 && !match.isFinished) {
                        item { TagChip("DES-BAT", showDesignatedPicker, Color(0xFFF97316)) { showDesignatedPicker = !showDesignatedPicker } }
                    }
                    item { TagChip("GRAPHS", showAnalytics, StadiumPalette.ElectricBlue) { showAnalytics = !showAnalytics } }
                    item { TagChip("CARD", showFullScorecard, Color(0xFFA855F7)) { showFullScorecard = !showFullScorecard } }
                }

                if (showPromoteSheet && isUserBatting) {
                    val unbatted = userXI.filter { p ->
                        p.id != striker.id && p.id != nonStriker.id && match.batterScorecard.none { it.playerId == p.id && (it.isOut || it.balls > 0) }
                    }
                    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(StadiumPalette.CardElevated).border(1.dp, StadiumPalette.StadiumEmerald, RoundedCornerShape(10.dp)).padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("PROMOTE NEXT BATTER (PINCH-HITTER / NIGHTWATCHMAN)", color = StadiumPalette.StadiumEmerald, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(unbatted) { p ->
                                val active = match.promotedNextBatterId == p.id
                                TagChip("${p.name.substringAfterLast(" ")} (BAT ${p.batting})", active, StadiumPalette.StadiumEmerald) {
                                    onUpdate(MatchSimEngine.promoteNextBatter(state, p.id))
                                    showPromoteSheet = false
                                }
                            }
                        }
                    }
                }

                if (showImpactSheet && !tactics.impactSubUsedUser) {
                    val cands = MatchSimEngine.getImpactSubCandidates(state)
                    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(StadiumPalette.CardElevated).border(1.dp, StadiumPalette.NeonTurf, RoundedCornerShape(10.dp)).padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("IMPACT PLAYER SUB (MAX 1 / MATCH)", color = StadiumPalette.NeonTurf, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(cands) { sub ->
                                TagChip("${sub.name} (${sub.role.badge})", false, StadiumPalette.CardSurface) {
                                    onUpdate(MatchSimEngine.useImpactPlayer(state, sub)); showImpactSheet = false
                                }
                            }
                        }
                    }
                }

                if (showConcussionSheet && !match.concussionSubUsed) {
                    val cands = MatchSimEngine.getConcussionSubCandidates(state)
                    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF28121A)).border(1.dp, StadiumPalette.LiveRed, RoundedCornerShape(10.dp)).padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("CONCUSSION REPLACEMENT", color = StadiumPalette.LiveRed, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(cands) { sub ->
                                TagChip("${sub.name} (${sub.role.badge})", false, StadiumPalette.CardSurface) {
                                    onUpdate(MatchSimEngine.useConcussionSub(state, sub)); showConcussionSheet = false
                                }
                            }
                        }
                    }
                }

                if (showDesignatedPicker && state.activeLeague == LeagueId.BBL) {
                    val fldPick = userXI.lastOrNull { it.bowling < 65 } ?: userXI.last()
                    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(StadiumPalette.CardElevated).border(1.dp, Color(0xFFF97316), RoundedCornerShape(10.dp)).padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("BBL 16 DESIGNATED BATTER", color = Color(0xFFFB923C), fontSize = 9.sp, fontWeight = FontWeight.Black)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(userXI.take(6)) { pl ->
                                TagChip(pl.name.substringAfterLast(" "), match.designatedBatterId == pl.id, Color(0xFFF97316)) {
                                    onUpdate(MatchSimEngine.assignDesignatedBatter(state, pl.id, fldPick.id)); showDesignatedPicker = false
                                }
                            }
                        }
                    }
                }

                if (showAnalytics) {
                    MatchAnalyticsPanel(
                        overHistoryInn1 = match.overHistoryInn1, overHistoryInn2 = match.overHistoryInn2,
                        currentInningsOvers = if (match.inningsNumber == 1) match.overHistoryInn1 else match.overHistoryInn2,
                        partnershipRuns = match.currentPartnershipRuns, partnershipBalls = match.currentPartnershipBalls,
                        fallOfWickets = match.fallOfWickets,
                        homeColor = Color(CoachEngine.resolveTeamKit(state, homeTeam.id).primaryHex),
                        awayColor = Color(CoachEngine.resolveTeamKit(state, awayTeam.id).primaryHex)
                    )
                }

                if (showFullScorecard) {
                    FullScorecardCard(match, battingTeam.shortCode, bowlingTeam.shortCode, selectedScorecardTab) { selectedScorecardTab = it }
                }
            }
        }

        // 4. HEAD COACH DUGOUT CONSOLE (Tactical Orders + Auto-Play Watch Mode!)
        if (match.inningsBreakPending) {
            item {
                Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.5.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (match.matchFormat.isRedBall) "END OF TEST INNINGS ${match.inningsNumber}" else "INNINGS BREAK", color = StadiumPalette.BroadcastGold, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    Text("${battingTeam.shortCode} ${match.runs}/${match.wickets} (${match.oversDisplay} ov)", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black)
                    if (!match.teamTalkGivenBreak) {
                        Text("HALF-TIME TEAM TALK:", color = StadiumPalette.ElectricBlue, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            items(TeamTalkTone.entries) { tone ->
                                TagChip(tone.label.uppercase(), false, StadiumPalette.CardElevated) {
                                    onUpdate(MatchSimEngine.giveTeamTalk(state, tone, isInningsBreak = true))
                                }
                            }
                        }
                    } else if (match.teamTalkResult.isNotEmpty()) {
                        Text("🗣️ ${match.teamTalkResult}", color = StadiumPalette.NeonTurf, fontSize = 10.sp)
                    }
                    if (match.followOnAvailable) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onUpdate(MatchSimEngine.enforceFollowOn(state, true)) }, modifier = Modifier.weight(1f)) { Text("FOLLOW-ON", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                            OutlinedButton(onClick = { onUpdate(MatchSimEngine.enforceFollowOn(state, false)) }, modifier = Modifier.weight(1f)) { Text("BAT AGAIN", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                    Button(onClick = { onUpdate(MatchSimEngine.startSecondInnings(state)) }, modifier = Modifier.fillMaxWidth().height(46.dp), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))) {
                        Text("START INNINGS ${match.inningsNumber + 1}", fontWeight = FontWeight.Black)
                    }
                }
            }
        } else if (match.isFinished) {
            item {
                Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.5.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("MATCH PRESENTATION", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    Text(match.resultText, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                    if (match.manOfTheMatch.isNotEmpty()) {
                        Text("MOTM: ${match.manOfTheMatch} (${match.manOfTheMatchSummary})", color = StadiumPalette.NeonTurf, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    val pq = match.pendingPressQuestion
                    if (pq != null) {
                        Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardElevated).border(1.dp, StadiumPalette.ElectricBlue, RoundedCornerShape(12.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(pq.headline, color = StadiumPalette.ElectricBlue, fontSize = 9.sp, fontWeight = FontWeight.Black)
                            Text(pq.prompt, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            pq.options.forEachIndexed { idx, opt ->
                                Button(onClick = { onUpdate(CoachEngine.answerPressQuestion(state, idx)) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.CardSurface)) {
                                    Text("[${opt.toneTag}] ${opt.label}", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else if (match.teamTalkResult.isNotEmpty()) {
                        Text(match.teamTalkResult, color = StadiumPalette.ElectricBlue, fontSize = 10.sp)
                    }

                    if (state.lastChampionBanner.isNotEmpty()) {
                        Text(state.lastChampionBanner, color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        Button(onClick = { onUpdate(CoachEngine.startNextSeason(state)) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))) {
                            Text("START SEASON ${state.seasonNumber + 1}", fontWeight = FontWeight.Black)
                        }
                    } else {
                        Button(onClick = { onUpdate(MatchSimEngine.launchNextScheduledMatch(state)) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))) {
                            Text("NEXT SCHEDULED FIXTURE", fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        } else if (pendingDrs == null && !match.superOverPending) {
            // Active Live Head Coach Tactics Card
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(StadiumPalette.CardSurface).border(1.2.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.55f), RoundedCornerShape(15.dp)).padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isUserBatting) {
                        Text("DUGOUT BATTING ORDERS", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            TeamTempo.entries.forEach { t ->
                                val act = match.teamTempo == t
                                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (act) StadiumPalette.StadiumEmerald else StadiumPalette.CardElevated).clickable { onUpdate(MatchSimEngine.setTeamTempo(state, t)) }.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                    Text(t.shortLabel, color = if (act) Color(0xFF060A13) else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        Text("STRIKER ORDER (${striker.name.substringAfterLast(" ").uppercase()}):", color = StadiumPalette.TextMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            BatterOrder.entries.forEach { ord ->
                                val act = match.strikerOrder == ord
                                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(if (act) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated).clickable { onUpdate(MatchSimEngine.setStrikerOrder(state, ord)) }.padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
                                    Text(ord.shortLabel, color = if (act) Color(0xFF060A13) else Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    } else {
                        Text("DUGOUT BOWLING & FIELD ORDERS", color = StadiumPalette.ElectricBlue, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        BowlerSelectorRow(state, userBowlers, currentBowler.id, match, onUpdate)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            BowlingPlan.entries.forEach { bp ->
                                val act = match.bowlingPlan == bp
                                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(if (act) StadiumPalette.StadiumEmerald else StadiumPalette.CardElevated).clickable { onUpdate(MatchSimEngine.setBowlingPlan(state, bp)) }.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                    Text(bp.shortLabel, color = if (act) Color(0xFF060A13) else Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            BowlingLine.entries.forEach { ln ->
                                val act = tactics.bowlingLine == ln
                                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(if (act) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated).clickable { onUpdate(MatchSimEngine.setBowlingLine(state, ln)) }.padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                                    Text(ln.label, color = if (act) Color(0xFF060A13) else Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            BowlingLength.entries.forEach { lg ->
                                val act = tactics.bowlingLength == lg
                                Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(if (act) StadiumPalette.ElectricBlue else StadiumPalette.CardElevated).clickable { onUpdate(MatchSimEngine.setBowlingLength(state, lg)) }.padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                                    Text(lg.label, color = if (act) Color(0xFF060A13) else Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        if (match.matchFormat.isRedBall && !match.secondNewBallTaken && match.ballsBowled >= 80 * 6) {
                            OutlinedButton(onClick = { onUpdate(MatchSimEngine.takeSecondNewBall(state)) }, modifier = Modifier.fillMaxWidth()) {
                                Text("TAKE 2ND NEW BALL (+6 PACE SWING)", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }

                    // Live Field Preset (Moves 9 articulated 3D fielders live!)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FieldPreset.entries.forEach { fp ->
                            val act = tactics.fieldPreset == fp
                            Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(if (act) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated).clickable { onUpdate(MatchSimEngine.setFieldPreset(state, fp)) }.padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
                                Text(fp.shortLabel, color = if (act) Color(0xFF060A13) else Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }

                    // HEAD COACH WATCH / SIMULATION PACING BAR
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Button(
                            onClick = { dispatchState(MatchSimEngine.playCoachBall(state)) },
                            modifier = Modifier.weight(1.1f).height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                        ) { Text("1 BALL", fontSize = 11.sp, fontWeight = FontWeight.Black) }

                        Button(
                            onClick = { autoPlay = !autoPlay },
                            modifier = Modifier.weight(1.2f).height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (autoPlay) StadiumPalette.LiveRed else StadiumPalette.StadiumEmerald)
                        ) { Text(if (autoPlay) "PAUSE" else "AUTO WATCH", fontSize = 10.sp, fontWeight = FontWeight.Black) }

                        Button(
                            onClick = { autoPlay = false; dispatchState(MatchSimEngine.simulateOverCoach(state)) },
                            modifier = Modifier.weight(0.95f).height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.ElectricBlue, contentColor = Color(0xFF060A13))
                        ) { Text("OVER", fontSize = 10.sp, fontWeight = FontWeight.Black) }

                        Button(
                            onClick = { autoPlay = false; dispatchState(MatchSimEngine.simulateNOversCoach(state, 5)) },
                            modifier = Modifier.weight(0.85f).height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.CardElevated)
                        ) { Text("5 OV", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            MiniPill(if (autoSpeedMs <= 500) "3x SPD" else "1x SPD", autoSpeedMs <= 500) {
                                autoSpeedMs = if (autoSpeedMs <= 500) 1150 else 420
                            }
                            MiniPill(if (pauseOnKeyMoments) "PAUSE: KEY" else "NO PAUSE", pauseOnKeyMoments) {
                                pauseOnKeyMoments = !pauseOnKeyMoments
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (match.matchFormat.isRedBall && match.inningsNumber in listOf(1, 3) && isUserBatting && match.ballsBowled >= 12) {
                                TagChip("DECLARE", false, StadiumPalette.BroadcastGold) { onUpdate(MatchSimEngine.declareTestInnings(state)) }
                            }
                            TagChip("SIM INN", false, StadiumPalette.CardElevated) {
                                autoPlay = false
                                dispatchState(MatchSimEngine.simulateInningsCoach(state))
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
                        val lbl = when {
                            ball.isWicket -> "W"
                            ball.extraTag.isNotEmpty() -> if (ball.runsScored > 1) "${ball.extraTag}${ball.runsScored}" else ball.extraTag
                            ball.runsScored == 0 -> "•"
                            else -> "${ball.runsScored}"
                        }
                        Box(modifier = Modifier.size(30.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
                            Text(lbl, color = if (ball.runsScored == 6) Color(0xFF060A13) else Color.White, fontSize = if (lbl.length > 2) 8.sp else 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        // 6. Broadcast Commentary Feed
        item { Text("LIVE COMMENTARY", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp) }
        items(match.log.take(12)) { event ->
            val accent = when { event.isWicket -> StadiumPalette.LiveRed; event.runsScored == 6 -> StadiumPalette.BroadcastGold; event.runsScored == 4 -> StadiumPalette.StadiumEmerald; else -> StadiumPalette.BorderSubtle }
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardSurface).border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp)).padding(9.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Text(if (event.isWicket) "W" else "${event.runsScored}", color = if (accent == StadiumPalette.BorderSubtle) Color.White else accent, fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("OV ${event.overText}${if (event.isFreeHitDelivery) " • FH" else ""}${if (event.extraTag.isNotEmpty()) " • ${event.extraTag}" else ""} • ${event.timingLabel} • ${String.format(Locale.US, "%.1f", event.speedKmh)} km/h", color = StadiumPalette.TextMuted, fontSize = 8.sp)
                    Text(event.commentary, color = Color.White, fontSize = 11.sp)
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun BowlerSelectorRow(state: GameState, userBowlers: List<Player>, currentBowlerId: String, match: MatchState, onUpdate: (GameState) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(userBowlers) { bwl ->
            val picked = bwl.id == currentBowlerId
            val stm = match.playerStamina[bwl.id] ?: 92
            val ov = (match.bowlerScorecard.firstOrNull { it.playerId == bwl.id }?.balls ?: 0) / 6
            val allowed = MatchSimEngine.canBowlerBowlNow(match, bwl.id)
            val figs = match.bowlerScorecard.firstOrNull { it.playerId == bwl.id }
            val qNote = when {
                bwl.id == match.lastOverBowlerId && match.ballsBowled % 6 == 0 && match.ballsBowled > 0 -> "REST"
                ov >= match.maxOversPerBowler -> "MAX"
                match.matchFormat.isRedBall -> "${ov}ov"
                else -> "${ov}/${match.maxOversPerBowler}ov"
            }
            Column(
                modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(if (picked) StadiumPalette.ElectricBlue.copy(alpha = 0.24f) else if (!allowed) Color(0xFF141822) else StadiumPalette.CardElevated).border(1.dp, if (picked) StadiumPalette.ElectricBlue else StadiumPalette.BorderSubtle, RoundedCornerShape(9.dp)).clickable(enabled = allowed) { onUpdate(MatchSimEngine.selectUserBowler(state, bwl.id)) }.padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text("${bwl.name.substringAfterLast(" ")} (${figs?.wickets ?: 0}/${figs?.runsConceded ?: 0})", color = if (allowed) Color.White else StadiumPalette.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text("$qNote • STM $stm%", color = if (!allowed || stm < 55) StadiumPalette.LiveRed else StadiumPalette.BroadcastGold, fontSize = 8.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun FullScorecardCard(match: MatchState, battingCode: String, bowlingCode: String, selectedIdx: Int, onSelect: (Int) -> Unit) {
    val arch = if (selectedIdx in match.inningsArchives.indices) match.inningsArchives[selectedIdx] else null
    val viewBatCode = arch?.battingTeamCode ?: battingCode
    val viewBowlCode = arch?.bowlingTeamCode ?: bowlingCode
    val viewBat = arch?.battingCard ?: match.batterScorecard
    val viewBwl = arch?.bowlingCard ?: match.bowlerScorecard
    val viewExt = arch?.extras ?: match.extras
    val batted = viewBat.filter { it.balls > 0 || it.isOut }
    val dnb = viewBat.filter { it.balls == 0 && !it.isOut }.map { it.playerName.substringAfterLast(" ") }

    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(13.dp)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (match.inningsArchives.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                item { TagChip("LIVE", selectedIdx == -1, StadiumPalette.NeonTurf) { onSelect(-1) } }
                items(match.inningsArchives.size) { i ->
                    val a = match.inningsArchives[i]
                    TagChip("INN ${a.inningsNumber} (${a.battingTeamCode})", selectedIdx == i, StadiumPalette.BroadcastGold) { onSelect(i) }
                }
            }
        }
        Text("$viewBatCode ${arch?.runs ?: match.runs}/${arch?.wickets ?: match.wickets}${if (arch?.declared == true) "d" else ""} (${arch?.oversText ?: match.oversDisplay} ov)", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
        HorizontalDivider(color = StadiumPalette.BorderSubtle)
        batted.forEach { b ->
            Column {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(b.playerName + if (!b.isOut) "*" else "", color = if (b.isOut) StadiumPalette.TextMuted else Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2.4f))
                    Text("${b.runs}(${b.balls})", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.0f))
                    Text("${b.fours}x4 ${b.sixes}x6", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, modifier = Modifier.weight(1.1f))
                    Text(String.format(Locale.US, "%.0f", b.strikeRate), color = StadiumPalette.TextMuted, fontSize = 9.sp, modifier = Modifier.weight(0.6f))
                }
                Text(if (b.isOut) b.howOut.ifEmpty { "out" } else "not out", color = StadiumPalette.TextMuted, fontSize = 8.sp)
            }
        }
        Text("Extras: ${viewExt.displayLine}", color = StadiumPalette.ElectricBlue, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        if (dnb.isNotEmpty()) Text("DNB: ${dnb.joinToString(", ")}", color = StadiumPalette.TextMuted, fontSize = 8.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Text("$viewBowlCode BOWLING (O-M-R-W • E • WD/NB)", color = StadiumPalette.ElectricBlue, fontSize = 9.sp, fontWeight = FontWeight.Black)
        viewBwl.filter { it.balls > 0 || it.wides > 0 || it.noBalls > 0 }.forEach { bw ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(bw.playerName, color = Color.White, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2.0f))
                Text("${bw.oversText}-${bw.maidens}-${bw.runsConceded}-${bw.wickets}", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1.3f))
                Text("E:${bw.economyText}", color = StadiumPalette.TextMuted, fontSize = 9.sp, modifier = Modifier.weight(0.75f))
                Text("${bw.wides}w/${bw.noBalls}nb", color = StadiumPalette.TextMuted, fontSize = 8.sp, modifier = Modifier.weight(0.85f))
            }
        }
    }
}

@Composable
private fun MiniPill(label: String, active: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (active) Color(0xFF060A13) else StadiumPalette.TextMuted,
        fontSize = 8.sp,
        fontWeight = FontWeight.Black,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (active) StadiumPalette.NeonTurf else StadiumPalette.CardElevated).clickable { onClick() }.padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

@Composable
private fun TagChip(label: String, active: Boolean, activeColor: Color, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (active) Color(0xFF060A13) else Color.White,
        fontSize = 9.sp,
        fontWeight = FontWeight.Black,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (active) activeColor else StadiumPalette.CardElevated).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 5.dp)
    )
}
