package com.cricketmanager.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import com.cricketmanager.engine.CoachEngine
import com.cricketmanager.model.CoachPhilosophy
import com.cricketmanager.model.GameState
import com.cricketmanager.model.MatchHistoryEntry
import com.cricketmanager.nativeengine.NativePhysicsBridge
import com.cricketmanager.ui.components.CricketJerseyView
import com.cricketmanager.ui.theme.StadiumPalette

@Composable
fun CareerScreen(
    state: GameState,
    matchHistory: List<MatchHistoryEntry> = emptyList(),
    archivedMatchesCount: Int = 0,
    loggedBallsCount: Int = 0,
    onUpdate: (GameState) -> Unit
) {
    val coach = state.coach
    val team = RealCricketDatabase.getTeamById(state.selectedTeamId)
    val teamKit = CoachEngine.resolveTeamKit(state, team.id)
    val winPct = if (coach.careerMatches == 0) 0 else (coach.careerWins * 100) / coach.careerMatches

    var nameInput by remember(coach.name) { mutableStateOf(coach.name) }
    var selectedPhil by remember(coach.philosophy) { mutableStateOf(coach.philosophy) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Head Coach / Manager License Card
        item {
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(Color(teamKit.primaryHex).copy(alpha = 0.48f), StadiumPalette.CardSurface))).border(1.5.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.7f), RoundedCornerShape(20.dp)).padding(16.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CricketJerseyView(teamKit, 1, teamCode = "COACH", size = 72.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("HEAD COACH & TEAM MANAGER", color = StadiumPalette.BroadcastGold, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                        Text(coach.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                        Text("${team.name} • ${coach.philosophy.label}", color = StadiumPalette.TextMuted, fontSize = 11.sp)
                        Text("Reputation ${coach.reputation}/100 • Coach OVR ${coach.coachRating}", color = StadiumPalette.NeonTurf, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Board Confidence & Season Objective
        item {
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("BOARD CONFIDENCE", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    Text("${coach.boardConfidence}%", color = if (coach.boardConfidence >= 60) StadiumPalette.NeonTurf else StadiumPalette.LiveRed, fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
                LinearProgressIndicator(
                    progress = { (coach.boardConfidence / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                    color = if (coach.boardConfidence >= 60) StadiumPalette.StadiumEmerald else StadiumPalette.LiveRed,
                    trackColor = StadiumPalette.CardElevated
                )
                Text("Season Objective: ${coach.seasonObjective}", color = StadiumPalette.TextMuted, fontSize = 10.sp)
            }
        }

        // Manager Record Summary
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                CoachTile("TROPHIES", "${coach.careerTrophies}", StadiumPalette.BroadcastGold, Modifier.weight(1f))
                CoachTile("WIN %", "$winPct%", StadiumPalette.NeonTurf, Modifier.weight(1f))
                CoachTile("MATCHES", "${coach.careerMatches}", StadiumPalette.ElectricBlue, Modifier.weight(1f))
                CoachTile("CLUBS", "${coach.teamsManaged}", Color(0xFFC084FC), Modifier.weight(1f))
            }
        }

        // Coaching Attribute Bars
        item {
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("COACHING CREDENTIALS", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                BadgeBar("Tactical IQ", coach.tacticalIQ, StadiumPalette.BroadcastGold)
                BadgeBar("Man Management", coach.manManagement, StadiumPalette.StadiumEmerald)
                BadgeBar("Youth Development", coach.youthDev, StadiumPalette.ElectricBlue)
                BadgeBar("Auction Savvy", coach.auctionSavvy, Color(0xFFF97316))
                BadgeBar("Media Handling", coach.mediaHandling, Color(0xFFC084FC))
            }
        }

        // Edit Coach Identity & Tactical Philosophy
        item {
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("COACH PROFILE & PHILOSOPHY", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Black)
                OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text("Manager / Coach Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CoachPhilosophy.entries) { phil ->
                        val act = selectedPhil == phil
                        Text(
                            text = phil.shortLabel,
                            color = if (act) Color(0xFF060A13) else Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (act) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated).clickable { selectedPhil = phil }.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                Text(selectedPhil.description, color = StadiumPalette.ElectricBlue, fontSize = 10.sp)
                Button(onClick = { onUpdate(CoachEngine.updateCoachIdentity(state, nameInput, selectedPhil)) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))) {
                    Text("SAVE COACH PROFILE", fontWeight = FontWeight.Black)
                }
            }
        }

        // MANAGER JOB MARKET (Move to another Franchise / National Team!)
        item { Text("HEAD COACH JOB MARKET", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black) }
        items(state.jobOffers) { offer ->
            val unlocked = coach.reputation >= offer.requiredReputation
            Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardSurface).border(1.dp, if (unlocked) StadiumPalette.StadiumEmerald.copy(alpha = 0.6f) else StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp)).padding(11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${offer.teamName} (${offer.leagueId.seasonLabel})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Goal: ${offer.objective} • Purse ₹${offer.budgetCr.toInt()}Cr • Req Rep ${offer.requiredReputation}", color = StadiumPalette.TextMuted, fontSize = 9.sp)
                }
                Button(onClick = { onUpdate(CoachEngine.acceptJobOffer(state, offer)) }, enabled = unlocked, colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)) {
                    Text(if (unlocked) "TAKE JOB" else "LOCKED", fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        // Coach Career Timeline & SQLite Archive
        if (state.coachTimelineLog.isNotEmpty()) {
            item {
                Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StadiumPalette.CardSurface).padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("MANAGER TIMELINE", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    state.coachTimelineLog.take(6).forEach { line ->
                        Text("• $line", color = Color.White, fontSize = 10.sp)
                    }
                }
            }
        }
        item {
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.ElectricBlue.copy(alpha = 0.5f), RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("NATIVE ENGINE & SQLITE ARCHIVE", color = StadiumPalette.ElectricBlue, fontSize = 10.sp, fontWeight = FontWeight.Black)
                Text("Engine: ${NativePhysicsBridge.engineBadge}", color = StadiumPalette.NeonTurf, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("SQLite: $archivedMatchesCount matches • $loggedBallsCount balls logged", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                matchHistory.take(6).forEach { h ->
                    Text("S${h.seasonNumber} ${h.leagueLabel}: ${h.homeCode} ${h.userRuns}/${h.userWickets} vs ${h.awayCode} ${h.oppRuns}/${h.oppWickets} • ${if (h.won) "W" else "L"}", color = if (h.won) Color.White else StadiumPalette.TextMuted, fontSize = 9.sp)
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun CoachTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier.clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp)).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = StadiumPalette.TextMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Text(value, color = color, fontSize = 16.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun BadgeBar(label: String, value: Int, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White, fontSize = 11.sp)
            Text("$value/99", color = color, fontSize = 11.sp, fontWeight = FontWeight.Black)
        }
        LinearProgressIndicator(progress = { (value / 99f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)), color = color, trackColor = StadiumPalette.CardElevated)
    }
}
