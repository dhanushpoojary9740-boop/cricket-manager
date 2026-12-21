package com.cricketmanager.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.model.GameState
import com.cricketmanager.model.MatchHistoryEntry
import com.cricketmanager.nativeengine.NativePhysicsBridge
import com.cricketmanager.ui.components.CricketJerseyView
import com.cricketmanager.ui.theme.StadiumPalette
import java.util.Locale

@Composable
fun CareerScreen(
    state: GameState,
    matchHistory: List<MatchHistoryEntry> = emptyList(),
    archivedMatchesCount: Int = 0,
    loggedBallsCount: Int = 0,
    onUpdate: (GameState) -> Unit
) {
    val player = state.careerPlayer
    val team = RealCricketDatabase.getTeamById(state.selectedTeamId)
    val teamKit = MatchEngine.resolveTeamKit(state, team.id)
    val strikeRate = if (player.careerBalls == 0) 0.0 else (player.careerRuns * 100.0) / player.careerBalls

    var nameInput by remember(player.name) { mutableStateOf(player.name) }
    var numberInput by remember(player.jerseyNumber) { mutableStateOf(player.jerseyNumber.toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Luxury Back-Jersey Pro Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(teamKit.primaryHex).copy(alpha = 0.52f),
                                StadiumPalette.CardSurface
                            )
                        )
                    )
                    .border(1.5.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CricketJerseyView(
                        kit = teamKit,
                        jerseyNumber = player.jerseyNumber,
                        playerLastName = player.name.substringAfterLast(" "),
                        size = 96.dp,
                        showBackName = true
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${team.shortCode} PRO ALL-ROUNDER",
                            color = StadiumPalette.BroadcastGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                        Text(player.name, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black)
                        Text(
                            text = "OVR ${player.overallRating} • #${player.jerseyNumber} • ${team.name}",
                            color = StadiumPalette.TextMuted,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "Runs: ${player.careerRuns} (HS ${player.highScore}) • SR ${String.format(Locale.US, "%.1f", strikeRate)}",
                            color = StadiumPalette.NeonTurf,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "4s: ${player.careerFours} • 6s: ${player.careerSixes} • Wickets: ${player.careerWickets}",
                            color = Color.White,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Trophy Cabinet & Season Milestones
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("TROPHIES", "${state.trophiesWon}", StadiumPalette.BroadcastGold, Modifier.weight(1f))
                StatTile("SEASON", "S${state.seasonNumber}", StadiumPalette.ElectricBlue, Modifier.weight(1f))
                StatTile("WIN RATE", if (state.matchesPlayed == 0) "0%" else "${(state.wins * 100) / state.matchesPlayed}%", StadiumPalette.NeonTurf, Modifier.weight(1f))
            }
        }

        if (state.retiredPlayersLog.isNotEmpty() || state.business.activeMentorName.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(16.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text("CLUB MENTOR & ALUMNI", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    if (state.business.activeMentorName.isNotEmpty()) {
                        Text("Active Mentor: ${state.business.activeMentorName} (+${state.business.mentorBatBoost} BAT / +${state.business.mentorBwlBoost} BWL)", color = StadiumPalette.NeonTurf, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    state.retiredPlayersLog.take(4).forEach { r ->
                        Text("• $r", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                    }
                }
            }
        }

        // Skill Attribute Bars & High-Performance Training
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(StadiumPalette.CardSurface)
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("HIGH-PERFORMANCE ACADEMY (₹2.0 Cr / Session)", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)

                SkillBarRow("Batting Power & Timing", player.batting, StadiumPalette.StadiumEmerald)
                SkillBarRow("Bowling Pace / Spin Control", player.bowling, StadiumPalette.ElectricBlue)
                SkillBarRow("Athletic Fielding & Reflex", player.fielding, StadiumPalette.BroadcastGold)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onUpdate(MatchEngine.trainCareerSkill(state, "BAT")) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)
                    ) {
                        Text("+2 BAT", fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                    Button(
                        onClick = { onUpdate(MatchEngine.trainCareerSkill(state, "BWL")) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) {
                        Text("+2 BWL", fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                    Button(
                        onClick = { onUpdate(MatchEngine.trainCareerSkill(state, "FLD")) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                    ) {
                        Text("+2 FLD", fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        // Customize Career Name & Jersey Number
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(StadiumPalette.CardSurface)
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("CUSTOMIZE PRO JERSEY & NAME", color = StadiumPalette.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Player Name") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = numberInput,
                        onValueChange = { numberInput = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("No.") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                }
                Button(
                    onClick = {
                        val parsed = numberInput.toIntOrNull() ?: player.jerseyNumber
                        onUpdate(MatchEngine.updateCareerIdentity(state, nameInput, parsed))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StadiumPalette.BroadcastGold,
                        contentColor = Color(0xFF060A13)
                    )
                ) {
                    Text("SAVE PLAYER PROFILE", fontWeight = FontWeight.Black)
                }
            }
        }

        // Native Engine & SQLite Career Archive
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(StadiumPalette.CardSurface)
                    .border(1.dp, StadiumPalette.ElectricBlue.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("NATIVE ENGINE & SQLITE DATABASE", color = StadiumPalette.ElectricBlue, fontSize = 11.sp, fontWeight = FontWeight.Black)
                Text("Physics: ${NativePhysicsBridge.engineBadge}", color = StadiumPalette.NeonTurf, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("SQLite Records: $archivedMatchesCount matches archived • $loggedBallsCount balls logged", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                if (matchHistory.isEmpty()) {
                    Text("Complete a match to archive full results in SQLite!", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                } else {
                    matchHistory.take(8).forEach { h ->
                        Text(
                            text = "S${h.seasonNumber} ${h.leagueLabel} (${h.formatLabel}): ${h.homeCode} ${h.userRuns}/${h.userWickets} vs ${h.awayCode} ${h.oppRuns}/${h.oppWickets} • ${if (h.won) "W" else "L"}",
                            color = if (h.won) Color.White else StadiumPalette.TextMuted,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(StadiumPalette.CardSurface)
            .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = StadiumPalette.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(value, color = color, fontSize = 18.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun SkillBarRow(label: String, value: Int, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("$value / 99", color = color, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
        LinearProgressIndicator(
            progress = { (value / 99f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(50)),
            color = color,
            trackColor = StadiumPalette.CardElevated
        )
    }
}
