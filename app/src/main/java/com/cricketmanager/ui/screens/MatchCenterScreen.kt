package com.cricketmanager.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.cricketmanager.model.GameState
import com.cricketmanager.model.ShotAggression
import com.cricketmanager.ui.components.CricketJerseyView
import com.cricketmanager.ui.components.LivePitchArena
import com.cricketmanager.ui.theme.StadiumPalette
import java.util.Locale

@Composable
fun MatchCenterScreen(
    state: GameState,
    activeRefreshHz: Int,
    onUpdate: (GameState) -> Unit
) {
    val match = state.activeMatch
    val homeTeam = RealCricketDatabase.getTeamById(match.homeTeamId)
    val awayTeam = RealCricketDatabase.getTeamById(match.awayTeamId)
    val lineup = MatchEngine.activeBattingOrder(state)
    val bowlers = MatchEngine.getOpponentBowlers(awayTeam)

    val striker = lineup.getOrElse(match.strikerIndex) { state.careerPlayer }
    val nonStriker = lineup.getOrElse(match.nonStrikerIndex) { lineup.first() }
    val currentBowler = bowlers[match.currentBowlerIndex % bowlers.size]

    val strikerRow = match.batterScorecard.firstOrNull { it.playerId == striker.id }
    val nonStrikerRow = match.batterScorecard.firstOrNull { it.playerId == nonStriker.id }

    val runsNeeded = (match.target - match.runs).coerceAtLeast(0)
    val ballsLeft = (match.maxOvers * 6 - match.ballsBowled).coerceAtLeast(0)

    val rawWinProb = when {
        match.isFinished && match.wonMatch -> 1f
        match.isFinished -> 0f
        else -> {
            val rrr = match.requiredRunRate
            val base = 0.55f + ((9.5 - rrr) * 0.045).toFloat() - (match.wickets * 0.055f)
            base.coerceIn(0.08f, 0.94f)
        }
    }
    val winProb by animateFloatAsState(
        targetValue = rawWinProb,
        animationSpec = tween(durationMillis = 420),
        label = "winProb"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Broadcast Scoreboard with Real Team Jerseys
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(homeTeam.jersey.primaryHex).copy(alpha = 0.42f),
                                StadiumPalette.CardSurface,
                                Color(awayTeam.jersey.primaryHex).copy(alpha = 0.35f)
                            )
                        )
                    )
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(20.dp))
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CricketJerseyView(
                                kit = homeTeam.jersey,
                                jerseyNumber = striker.jerseyNumber,
                                teamCode = homeTeam.shortCode,
                                size = 56.dp
                            )
                            Column {
                                Text(
                                    text = "${homeTeam.shortCode} vs ${awayTeam.shortCode}",
                                    color = StadiumPalette.BroadcastGold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "${match.runs}/${match.wickets}",
                                    color = Color.White,
                                    fontSize = 32.sp,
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
                                kit = awayTeam.jersey,
                                jerseyNumber = currentBowler.jerseyNumber,
                                teamCode = awayTeam.shortCode,
                                size = 46.dp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "TARGET ${match.target}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = match.pitch.label,
                                color = StadiumPalette.ElectricBlue,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Equation + Animated Win Predictor
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (match.isFinished) match.resultText else "Need $runsNeeded off $ballsLeft balls (RRR ${String.format(Locale.US, "%.1f", match.requiredRunRate)})",
                                color = if (match.isFinished) StadiumPalette.BroadcastGold else StadiumPalette.NeonTurf,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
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

        // 2. 90fps Live Stadium & Pitch Animation Canvas
        item {
            LivePitchArena(
                lastEvent = match.lastEvent,
                animationSeq = match.animationSeq,
                wagonShots = match.wagonShots,
                homeKit = homeTeam.jersey,
                awayKit = awayTeam.jersey,
                stadiumLabel = match.stadiumName,
                activeRefreshHz = activeRefreshHz
            )
        }

        // 3. Real Player Matchup Strip (Batters + Bowler)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.35f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(StadiumPalette.CardSurface)
                        .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("ON CREASE", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        Text(
                            text = "*${striker.name}  ${strikerRow?.runs ?: 0} (${strikerRow?.balls ?: 0})",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = " ${nonStriker.name}  ${nonStrikerRow?.runs ?: 0} (${nonStrikerRow?.balls ?: 0})",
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
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("BOWLING", color = StadiumPalette.ElectricBlue, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        Text(
                            text = currentBowler.name,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${currentBowler.role.badge} • RTG ${currentBowler.bowling}",
                            color = StadiumPalette.TextMuted,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        // 4. Recent Balls Timeline Strip
        if (match.log.isNotEmpty()) {
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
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
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(bg)
                                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (ball.isWicket) "W" else if (ball.runsScored == 0) "•" else "${ball.runsScored}",
                                color = txtColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // 5. Tactical Shot Controls or Next Match
        item {
            if (match.isFinished) {
                Button(
                    onClick = { onUpdate(state.copy(activeMatch = MatchEngine.createFreshMatch(state))) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StadiumPalette.BroadcastGold,
                        contentColor = Color(0xFF060A13)
                    )
                ) {
                    Text("PLAY NEXT FIXTURE", fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShotAggression.entries.forEach { mode ->
                            val btnColor = when (mode) {
                                ShotAggression.DEFENSIVE -> Color(0xFF1E3A5F)
                                ShotAggression.BALANCED -> StadiumPalette.StadiumEmerald
                                ShotAggression.ATTACKING -> Color(0xFFDC2626)
                            }
                            Button(
                                onClick = { onUpdate(MatchEngine.playNextBall(state, mode)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = btnColor)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(mode.label.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color.White)
                                    Text(mode.subLabel, fontSize = 9.sp, color = Color.White.copy(alpha = 0.85f))
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { onUpdate(MatchEngine.simulateOver(state, ShotAggression.BALANCED)) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("SIMULATE FULL OVER", color = StadiumPalette.BroadcastGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        // 6. Live Broadcast Commentary Feed
        item {
            Text(
                text = "BROADCAST COMMENTARY",
                color = StadiumPalette.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
        }

        items(match.log.take(12)) { event ->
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
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (event.isWicket) "W" else "${event.runsScored}",
                        color = if (accent == StadiumPalette.BorderSubtle) Color.White else accent,
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "OV ${event.overText} • ${event.bowlerName} to ${event.batterName} • ${String.format(Locale.US, "%.1f", event.speedKmh)} km/h",
                        color = StadiumPalette.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = event.commentary,
                        color = Color.White,
                        fontSize = 13.sp
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
