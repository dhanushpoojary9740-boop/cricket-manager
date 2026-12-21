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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.cricketmanager.model.DeliveryType
import com.cricketmanager.model.GameState
import com.cricketmanager.model.InningsMode
import com.cricketmanager.model.ShotAggression
import com.cricketmanager.model.ShotDirection
import com.cricketmanager.ui.components.CricketJerseyView
import com.cricketmanager.ui.components.LivePitchArena
import com.cricketmanager.ui.components.TimingMeterBar
import com.cricketmanager.ui.theme.StadiumPalette
import java.util.Locale

@Composable
fun MatchCenterScreen(
    state: GameState,
    activeRefreshHz: Int,
    onUpdate: (GameState) -> Unit,
    onBallPlayed: (runs: Int, isWicket: Boolean, wonFinal: Boolean) -> Unit
) {
    val match = state.activeMatch
    val homeTeam = RealCricketDatabase.getTeamById(match.homeTeamId)
    val awayTeam = RealCricketDatabase.getTeamById(match.awayTeamId)

    val userLineup = MatchEngine.activeBattingOrder(state)
    val userBowlers = MatchEngine.activeUserBowlers(state)
    val oppBowlers = MatchEngine.getOpponentBowlers(awayTeam)

    val isUserBatting = match.inningsMode == InningsMode.BATTING
    val activeBatLineup = if (isUserBatting) userLineup else awayTeam.squad
    val activeBowlLineup = if (isUserBatting) oppBowlers else userBowlers

    val striker = activeBatLineup.getOrElse(match.strikerIndex) { activeBatLineup.first() }
    val nonStriker = activeBatLineup.getOrElse(match.nonStrikerIndex) { activeBatLineup.first() }
    val currentBowler = if (isUserBatting) {
        activeBowlLineup[match.currentBowlerIndex % activeBowlLineup.size]
    } else {
        userBowlers.firstOrNull { it.id == match.selectedUserBowlerId } ?: userBowlers.first()
    }

    val battingTeam = if (isUserBatting) homeTeam else awayTeam
    val bowlingTeam = if (isUserBatting) awayTeam else homeTeam

    val strikerRow = match.batterScorecard.firstOrNull { it.playerId == striker.id }
    val nonStrikerRow = match.batterScorecard.firstOrNull { it.playerId == nonStriker.id }
    val bowlerRow = match.bowlerScorecard.firstOrNull { it.playerId == currentBowler.id }

    var selectedAggression by remember { mutableStateOf(ShotAggression.BALANCED) }
    var selectedDirection by remember { mutableStateOf(ShotDirection.STRAIGHT) }
    var selectedDelivery by remember { mutableStateOf(DeliveryType.GOOD_LENGTH) }
    var showFullScorecard by remember { mutableStateOf(false) }

    val runsNeeded = (match.target - match.runs).coerceAtLeast(0)
    val ballsLeft = (match.maxOvers * 6 - match.ballsBowled).coerceAtLeast(0)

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
    val winProb by animateFloatAsState(
        targetValue = rawWinProb,
        animationSpec = tween(durationMillis = 400),
        label = "winProb"
    )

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
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        // 1. Broadcast 2-Innings Scoreboard + Audio/Haptics Toggles
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(battingTeam.jersey.primaryHex).copy(alpha = 0.44f),
                                StadiumPalette.CardSurface,
                                Color(bowlingTeam.jersey.primaryHex).copy(alpha = 0.36f)
                            )
                        )
                    )
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(20.dp))
                    .padding(13.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${match.stage.label.uppercase()} • INN ${match.inningsNumber} (${if (isUserBatting) "YOU BAT" else "YOU BOWL"})",
                            color = StadiumPalette.BroadcastGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniTogglePill(
                                label = if (state.soundEnabled) "SFX ON" else "SFX OFF",
                                active = state.soundEnabled
                            ) { onUpdate(state.copy(soundEnabled = !state.soundEnabled)) }
                            MiniTogglePill(
                                label = if (state.hapticsEnabled) "VIB ON" else "VIB OFF",
                                active = state.hapticsEnabled
                            ) { onUpdate(state.copy(hapticsEnabled = !state.hapticsEnabled)) }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            CricketJerseyView(
                                kit = battingTeam.jersey,
                                jerseyNumber = striker.jerseyNumber,
                                teamCode = battingTeam.shortCode,
                                size = 54.dp
                            )
                            Column {
                                Text(
                                    text = "${battingTeam.shortCode} vs ${bowlingTeam.shortCode}",
                                    color = StadiumPalette.TextMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${match.runs}/${match.wickets}",
                                    color = Color.White,
                                    fontSize = 31.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = "OV ${match.oversDisplay}/${match.maxOvers}.0 • CRR ${String.format(Locale.US, "%.2f", match.currentRunRate)}",
                                    color = StadiumPalette.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            CricketJerseyView(
                                kit = bowlingTeam.jersey,
                                jerseyNumber = currentBowler.jerseyNumber,
                                teamCode = bowlingTeam.shortCode,
                                size = 44.dp
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (match.inningsNumber == 2) "TARGET ${match.target}" else "1ST INNINGS",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = match.pitch.label,
                                color = StadiumPalette.ElectricBlue,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    val statusLine = when {
                        match.isFinished -> match.resultText
                        match.inningsBreakPending -> "INNINGS BREAK! ${battingTeam.shortCode} posted ${match.runs}/${match.wickets} — Target ${match.runs + 1}"
                        match.inningsNumber == 2 -> "${battingTeam.shortCode} need $runsNeeded off $ballsLeft balls (RRR ${String.format(Locale.US, "%.1f", match.requiredRunRate)})"
                        else -> "${battingTeam.shortCode} setting a target • ${ballsLeft} balls left"
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = statusLine,
                                color = if (match.isFinished || match.inningsBreakPending) StadiumPalette.BroadcastGold else StadiumPalette.NeonTurf,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${homeTeam.shortCode} ${(winProb * 100).toInt()}%",
                                color = StadiumPalette.TextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { winProb },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = Color(homeTeam.jersey.primaryHex),
                            trackColor = Color(awayTeam.jersey.primaryHex).copy(alpha = 0.65f)
                        )
                    }
                }
            }
        }

        // Pre-match Toss Decision Strip (only before first ball of Innings 1)
        if (match.inningsNumber == 1 && match.ballsBowled == 0 && !match.isFinished) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(StadiumPalette.CardSurface)
                        .border(1.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("TOSS CALL:", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip("BAT FIRST", match.userBattingFirst, StadiumPalette.StadiumEmerald) {
                            onUpdate(MatchEngine.chooseTossDecision(state, batFirst = true))
                        }
                        ChoiceChip("BOWL FIRST", !match.userBattingFirst, StadiumPalette.ElectricBlue) {
                            onUpdate(MatchEngine.chooseTossDecision(state, batFirst = false))
                        }
                    }
                }
            }
        }

        // 2. 90fps Live Stadium + Hawk-Eye 3D Pitch Map
        item {
            LivePitchArena(
                lastEvent = match.lastEvent,
                animationSeq = match.animationSeq,
                wagonShots = match.wagonShots,
                hawkEyeHistory = match.hawkEyeHistory,
                battingKit = battingTeam.jersey,
                bowlingKit = bowlingTeam.jersey,
                stadiumLabel = match.stadiumName,
                activeRefreshHz = activeRefreshHz
            )
        }

        // 3. Real Player Matchup + Expandable Full Scorecard Toggle
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1.35f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(StadiumPalette.CardSurface)
                            .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("ON CREASE (${battingTeam.shortCode})", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, fontWeight = FontWeight.Black)
                            Text(
                                text = "*${striker.name} ${strikerRow?.runs ?: 0} (${strikerRow?.balls ?: 0})",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = " ${nonStriker.name} ${nonStrikerRow?.runs ?: 0} (${nonStrikerRow?.balls ?: 0})",
                                color = StadiumPalette.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(StadiumPalette.CardSurface)
                            .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("BOWLING (${bowlingTeam.shortCode})", color = StadiumPalette.ElectricBlue, fontSize = 9.sp, fontWeight = FontWeight.Black)
                            Text(
                                text = currentBowler.name,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${bowlerRow?.wickets ?: 0}/${bowlerRow?.runsConceded ?: 0} (${bowlerRow?.oversText ?: "0.0"})",
                                color = StadiumPalette.NeonTurf,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Expandable Full Scorecard Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StadiumPalette.CardElevated)
                        .clickable { showFullScorecard = !showFullScorecard }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (showFullScorecard) "HIDE FULL SCORECARD ▲" else "VIEW FULL BATTING & BOWLING (O-M-R-W) SCORECARD ▼",
                        color = StadiumPalette.BroadcastGold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                if (showFullScorecard) {
                    FullScorecardCard(match = match, battingCode = battingTeam.shortCode, bowlingCode = bowlingTeam.shortCode)
                }
            }
        }

        // 4. Recent Balls Strip
        if (match.log.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                    items(match.log.take(10).reversed()) { ball ->
                        val bg = when {
                            ball.isWicket -> StadiumPalette.LiveRed
                            ball.runsScored == 6 -> StadiumPalette.BroadcastGold
                            ball.runsScored == 4 -> StadiumPalette.StadiumEmerald
                            ball.runsScored == 0 -> StadiumPalette.CardElevated
                            else -> Color(0xFF1E3A8A)
                        }
                        val txtColor = if (ball.runsScored == 6) Color(0xFF060A13) else Color.White
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(bg)
                                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (ball.isWicket) "W" else if (ball.runsScored == 0) "•" else "${ball.runsScored}",
                                color = txtColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // 5. Interactive Gameplay Controls (Innings Break / Finished / Batting Meter / Bowling Control)
        item {
            when {
                match.inningsBreakPending -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(StadiumPalette.CardSurface)
                            .border(1.5.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("END OF 1ST INNINGS", color = StadiumPalette.BroadcastGold, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        Text("${battingTeam.shortCode} ${match.runs}/${match.wickets} (${match.oversDisplay} ov)", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                        Text(
                            text = if (isUserBatting) "Time to bowl & defend ${match.runs + 1}!" else "Time to bat & chase ${match.runs + 1}!",
                            color = StadiumPalette.NeonTurf,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Button(
                            onClick = { onUpdate(MatchEngine.startSecondInnings(state)) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                        ) {
                            Text("START 2ND INNINGS", fontWeight = FontWeight.Black, fontSize = 14.sp)
                        }
                    }
                }

                match.isFinished -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(StadiumPalette.CardSurface)
                            .border(1.5.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("MATCH PRESENTATION", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        Text(match.resultText, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                        if (match.manOfTheMatch.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(StadiumPalette.CardElevated)
                                    .padding(10.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                    Text("MAN OF THE MATCH", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                    Text(match.manOfTheMatch, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                                    Text(match.manOfTheMatchSummary, color = StadiumPalette.NeonTurf, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (state.lastChampionBanner.isNotEmpty()) {
                            Text(state.lastChampionBanner, color = StadiumPalette.BroadcastGold, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            Button(
                                onClick = { onUpdate(MatchEngine.startNextSeason(state)) },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                            ) {
                                Text("START SEASON ${state.seasonNumber + 1}", fontWeight = FontWeight.Black)
                            }
                        } else {
                            Button(
                                onClick = { onUpdate(MatchEngine.launchNextScheduledMatch(state)) },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                            ) {
                                Text("PLAY NEXT SCHEDULED MATCH", fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                isUserBatting -> {
                    // ==================== INTERACTIVE BATTING MODE ====================
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Shot Direction Selector
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShotDirection.entries.forEach { dir ->
                                val active = selectedDirection == dir
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) StadiumPalette.ElectricBlue else StadiumPalette.CardSurface)
                                        .border(1.dp, if (active) Color.White else StadiumPalette.BorderSubtle, RoundedCornerShape(10.dp))
                                        .clickable { selectedDirection = dir }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dir.label.uppercase(),
                                        color = if (active) Color(0xFF060A13) else Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }

                        // Shot Aggression Selector
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShotAggression.entries.forEach { agg ->
                                val active = selectedAggression == agg
                                val col = when (agg) {
                                    ShotAggression.DEFENSIVE -> Color(0xFF2563EB)
                                    ShotAggression.BALANCED -> StadiumPalette.StadiumEmerald
                                    ShotAggression.ATTACKING -> Color(0xFFDC2626)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) col else StadiumPalette.CardSurface)
                                        .border(1.dp, if (active) Color.White else StadiumPalette.BorderSubtle, RoundedCornerShape(10.dp))
                                        .clickable { selectedAggression = agg }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(agg.label.uppercase(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                        Text(agg.subLabel, color = Color.White.copy(alpha = 0.8f), fontSize = 9.sp)
                                    }
                                }
                            }
                        }

                        // 90fps Sweet-Spot Batting Timing Meter
                        val meterSpeed = when (selectedAggression) {
                            ShotAggression.DEFENSIVE -> 0.85f
                            ShotAggression.BALANCED -> 1.10f
                            ShotAggression.ATTACKING -> 1.42f
                        }
                        TimingMeterBar(
                            title = "90FPS SWEET-SPOT TIMING METER",
                            actionButtonLabel = "PLAY ${selectedAggression.label.uppercase()} SHOT (${selectedDirection.label.uppercase()})",
                            speedMultiplier = meterSpeed,
                            accentColor = StadiumPalette.BroadcastGold,
                            enabled = true,
                            onTrigger = { pos ->
                                dispatchState(MatchEngine.playUserBattingBall(state, selectedAggression, selectedDirection, pos))
                            }
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { dispatchState(MatchEngine.simulateOver(state, selectedAggression, selectedDirection, selectedDelivery)) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("SIM OVER", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { dispatchState(MatchEngine.simulateInnings(state, selectedAggression, selectedDirection, selectedDelivery)) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("SIM INNINGS", color = StadiumPalette.ElectricBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                else -> {
                    // ==================== INTERACTIVE BOWLING MODE ====================
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("SELECT BOWLER FROM PLAYING XI", color = StadiumPalette.ElectricBlue, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(userBowlers) { bwl ->
                                val picked = bwl.id == currentBowler.id
                                val figs = match.bowlerScorecard.firstOrNull { it.playerId == bwl.id }
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (picked) StadiumPalette.ElectricBlue.copy(alpha = 0.24f) else StadiumPalette.CardSurface)
                                        .border(1.2.dp, if (picked) StadiumPalette.ElectricBlue else StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp))
                                        .clickable { onUpdate(MatchEngine.selectUserBowler(state, bwl.id)) }
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Text(bwl.name.substringAfterLast(" "), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("${bwl.role.badge} ${bwl.bowling} • ${figs?.wickets ?: 0}/${figs?.runsConceded ?: 0}", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Delivery Type Selector
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DeliveryType.entries.forEach { del ->
                                val active = selectedDelivery == del
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) StadiumPalette.StadiumEmerald else StadiumPalette.CardSurface)
                                        .border(1.dp, if (active) Color.White else StadiumPalette.BorderSubtle, RoundedCornerShape(10.dp))
                                        .clickable { selectedDelivery = del }
                                        .padding(vertical = 8.dp, horizontal = 3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(del.label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1)
                                        Text(del.subLabel, color = Color.White.copy(alpha = 0.78f), fontSize = 8.sp, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // 90fps Bowling Release Accuracy Meter
                        TimingMeterBar(
                            title = "90FPS BOWLING RELEASE ACCURACY",
                            actionButtonLabel = "BOWL ${selectedDelivery.label.uppercase()} (${currentBowler.name.substringAfterLast(" ").uppercase()})",
                            speedMultiplier = if (selectedDelivery == DeliveryType.YORKER) 1.32f else 1.05f,
                            accentColor = StadiumPalette.ElectricBlue,
                            enabled = true,
                            onTrigger = { pos ->
                                dispatchState(MatchEngine.playUserBowlingBall(state, selectedDelivery, pos))
                            }
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { dispatchState(MatchEngine.simulateOver(state, selectedAggression, selectedDirection, selectedDelivery)) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("SIM OVER", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { dispatchState(MatchEngine.simulateInnings(state, selectedAggression, selectedDirection, selectedDelivery)) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("SIM INNINGS", color = StadiumPalette.ElectricBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // 6. Live Broadcast Commentary
        item {
            Text(
                text = "BROADCAST COMMENTARY",
                color = StadiumPalette.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
        }

        items(match.log.take(10)) { event ->
            val accent = when {
                event.isWicket -> StadiumPalette.LiveRed
                event.runsScored == 6 -> StadiumPalette.BroadcastGold
                event.runsScored == 4 -> StadiumPalette.StadiumEmerald
                else -> StadiumPalette.BorderSubtle
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StadiumPalette.CardSurface)
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(11.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(accent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (event.isWicket) "W" else "${event.runsScored}",
                        color = if (accent == StadiumPalette.BorderSubtle) Color.White else accent,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "OV ${event.overText} • ${event.deliveryLabel} • ${String.format(Locale.US, "%.1f", event.speedKmh)} km/h • ${event.timingLabel}",
                        color = StadiumPalette.TextMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(event.commentary, color = Color.White, fontSize = 12.sp)
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun FullScorecardCard(
    match: com.cricketmanager.model.MatchState,
    battingCode: String,
    bowlingCode: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StadiumPalette.CardSurface)
            .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("$battingCode BATTING (INN ${match.inningsNumber})", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("BATTER", color = StadiumPalette.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(2.2f))
            Text("R", color = StadiumPalette.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(0.55f))
            Text("B", color = StadiumPalette.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(0.55f))
            Text("4s", color = StadiumPalette.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(0.5f))
            Text("6s", color = StadiumPalette.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(0.5f))
            Text("SR", color = StadiumPalette.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(0.9f))
        }
        HorizontalDivider(color = StadiumPalette.BorderSubtle)
        match.batterScorecard.filter { it.balls > 0 || it.isOut }.take(11).forEach { b ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = b.playerName + if (!b.isOut) "*" else "",
                    color = if (b.isOut) StadiumPalette.TextMuted else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(2.2f)
                )
                Text("${b.runs}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.55f))
                Text("${b.balls}", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.55f))
                Text("${b.fours}", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.5f))
                Text("${b.sixes}", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, modifier = Modifier.weight(0.5f))
                Text(String.format(Locale.US, "%.0f", b.strikeRate), color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.9f))
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text("$bowlingCode BOWLING (O-M-R-W)", color = StadiumPalette.ElectricBlue, fontSize = 10.sp, fontWeight = FontWeight.Black)
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("BOWLER", color = StadiumPalette.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(2.2f))
            Text("O", color = StadiumPalette.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(0.6f))
            Text("M", color = StadiumPalette.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(0.45f))
            Text("R", color = StadiumPalette.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(0.55f))
            Text("W", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.5f))
            Text("EC", color = StadiumPalette.TextMuted, fontSize = 10.sp, modifier = Modifier.weight(0.8f))
        }
        HorizontalDivider(color = StadiumPalette.BorderSubtle)
        match.bowlerScorecard.filter { it.balls > 0 }.forEach { bw ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(bw.playerName, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2.2f))
                Text(bw.oversText, color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.6f))
                Text("${bw.maidens}", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.45f))
                Text("${bw.runsConceded}", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(0.55f))
                Text("${bw.wickets}", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(0.5f))
                Text(bw.economyText, color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.8f))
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
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) StadiumPalette.NeonTurf else StadiumPalette.CardElevated)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun ChoiceChip(label: String, active: Boolean, activeColor: Color, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (active) Color(0xFF060A13) else Color.White,
        fontSize = 10.sp,
        fontWeight = FontWeight.Black,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeColor else StadiumPalette.CardElevated)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}
