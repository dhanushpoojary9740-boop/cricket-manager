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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.model.GameState
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.PlayoffStage
import com.cricketmanager.ui.components.CricketJerseyView
import com.cricketmanager.ui.theme.StadiumPalette
import java.util.Locale

@Composable
fun TournamentScreen(
    state: GameState,
    onUpdate: (GameState) -> Unit,
    onJumpToMatch: () -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) }
    val leagueTeams = RealCricketDatabase.teamsForLeague(state.activeLeague)
    val oversOptions = listOf(5, 10, 20)

    val orangeCapTop = state.seasonStats.filter { it.runs > 0 }.sortedByDescending { it.runs }.take(6)
    val purpleCapTop = state.seasonStats.filter { it.wickets > 0 }.sortedByDescending { it.wickets }.take(6)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // League Selector Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "REAL LEAGUES & WORLD TOURNAMENTS",
                    color = StadiumPalette.BroadcastGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(LeagueId.entries) { league ->
                        val selected = league == state.activeLeague
                        val accent = Color(league.accentHex)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) accent.copy(alpha = 0.22f) else StadiumPalette.CardSurface)
                                .border(if (selected) 1.8.dp else 1.dp, if (selected) accent else StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
                                .clickable {
                                    val firstTeam = RealCricketDatabase.teamsForLeague(league).first()
                                    onUpdate(MatchEngine.switchLeagueOrTeam(state, league, firstTeam.id))
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column {
                                Text(league.seasonLabel, color = accent, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                Text(league.shortName, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                                Text(league.formatLabel, color = StadiumPalette.TextMuted, fontSize = 9.sp)
                            }
                        }
                    }
                }
            }
        }

        // Sub-Tab Switcher (Schedule & Playoffs / Points Table / Orange & Purple Caps / Teams)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val tabs = listOf("Schedule", "Table", "Caps", "Teams")
                tabs.forEachIndexed { idx, label ->
                    val active = subTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) StadiumPalette.BroadcastGold else StadiumPalette.CardSurface)
                            .border(1.dp, if (active) StadiumPalette.BroadcastGold else StadiumPalette.BorderSubtle, RoundedCornerShape(10.dp))
                            .clickable { subTab = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label.uppercase(),
                            color = if (active) Color(0xFF060A13) else Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }

        // Overs Format Selector
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StadiumPalette.CardSurface)
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SEASON ${state.seasonNumber} • FORMAT", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    oversOptions.forEach { ov ->
                        val active = state.selectedOversPerMatch == ov
                        Text(
                            text = "${ov} OV",
                            color = if (active) Color(0xFF060A13) else Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated)
                                .clickable {
                                    onUpdate(MatchEngine.switchLeagueOrTeam(state, state.activeLeague, state.selectedTeamId, ov))
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        when (subTab) {
            // ==================== SCHEDULE & PLAYOFFS ====================
            0 -> {
                if (state.lastChampionBanner.isNotEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x33F5C451))
                                .border(1.5.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("SEASON ${state.seasonNumber} RESULT", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            Text(state.lastChampionBanner, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                            Button(
                                onClick = { onUpdate(MatchEngine.startNextSeason(state)) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                            ) {
                                Text("LAUNCH SEASON ${state.seasonNumber + 1}", fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                items(state.fixtures) { fx ->
                    val hTeam = RealCricketDatabase.getTeamById(fx.homeTeamId)
                    val aTeam = RealCricketDatabase.getTeamById(fx.awayTeamId)
                    val isPlayoff = fx.stage != PlayoffStage.LEAGUE
                    val isUserMatch = fx.homeTeamId == state.selectedTeamId || fx.awayTeamId == state.selectedTeamId

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isPlayoff) Color(0x28F5C451) else StadiumPalette.CardSurface)
                            .border(1.dp, if (isPlayoff) StadiumPalette.BroadcastGold else StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${fx.stage.label.uppercase()} • ROUND ${fx.roundNumber}",
                                color = if (isPlayoff) StadiumPalette.BroadcastGold else StadiumPalette.ElectricBlue,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "${hTeam.shortCode} vs ${aTeam.shortCode}",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (fx.isCompleted) fx.summary else "${hTeam.homeGround}, ${hTeam.city}",
                                color = if (fx.isCompleted) StadiumPalette.NeonTurf else StadiumPalette.TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!fx.isCompleted && isUserMatch) {
                            Button(
                                onClick = {
                                    val oppId = if (fx.homeTeamId == state.selectedTeamId) fx.awayTeamId else fx.homeTeamId
                                    onUpdate(
                                        state.copy(
                                            activeMatch = MatchEngine.createFreshMatch(
                                                state = state,
                                                forcedOpponentId = oppId,
                                                fixtureId = fx.id,
                                                stage = fx.stage,
                                                userBatsFirst = true
                                            )
                                        )
                                    )
                                    onJumpToMatch()
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)
                            ) {
                                Text("PLAY", fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        } else if (fx.isCompleted) {
                            Text("DONE", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            // ==================== LIVE POINTS TABLE ====================
            1 -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(StadiumPalette.CardSurface)
                            .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("${state.activeLeague.seasonLabel} POINTS TABLE (TOP 4 -> PLAYOFFS)", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text("#", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.4f))
                            Text("TEAM", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(2.0f))
                            Text("P", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.45f))
                            Text("W", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.45f))
                            Text("L", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.45f))
                            Text("NRR", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.95f))
                            Text("PTS", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.55f))
                        }
                        HorizontalDivider(color = StadiumPalette.BorderSubtle)
                        state.standings.forEachIndexed { idx, row ->
                            val highlight = row.teamId == state.selectedTeamId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (highlight) StadiumPalette.StadiumEmerald.copy(alpha = 0.18f) else Color.Transparent)
                                    .padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text("${idx + 1}", color = if (idx < 4) StadiumPalette.NeonTurf else StadiumPalette.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.4f))
                                Text(row.shortCode, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(2.0f))
                                Text("${row.played}", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(0.45f))
                                Text("${row.won}", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(0.45f))
                                Text("${row.lost}", color = StadiumPalette.TextMuted, fontSize = 12.sp, modifier = Modifier.weight(0.45f))
                                Text(String.format(Locale.US, "%+.2f", row.netRunRate), color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.95f))
                                Text("${row.points}", color = StadiumPalette.BroadcastGold, fontSize = 12.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(0.55f))
                            }
                            if (idx == 3 && state.standings.size > 4) {
                                HorizontalDivider(color = StadiumPalette.NeonTurf.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }

            // ==================== ORANGE & PURPLE CAP LEADERBOARDS ====================
            2 -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(StadiumPalette.CardSurface)
                            .border(1.2.dp, Color(0xFFF97316).copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("ORANGE CAP — TOP RUN SCORERS", color = Color(0xFFFB923C), fontSize = 12.sp, fontWeight = FontWeight.Black)
                        if (orangeCapTop.isEmpty()) {
                            Text("Play matches this season to populate live Orange Cap standings!", color = StadiumPalette.TextMuted, fontSize = 12.sp)
                        } else {
                            orangeCapTop.forEachIndexed { i, stat ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${i + 1}. ${stat.playerName} (${stat.teamShortCode})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("${stat.runs} runs (SR ${String.format(Locale.US, "%.0f", stat.strikeRate)})", color = Color(0xFFFB923C), fontSize = 12.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }

                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(StadiumPalette.CardSurface)
                            .border(1.2.dp, Color(0xFFA855F7).copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("PURPLE CAP — TOP WICKET TAKERS", color = Color(0xFFC084FC), fontSize = 12.sp, fontWeight = FontWeight.Black)
                        if (purpleCapTop.isEmpty()) {
                            Text("Take wickets in live matches to climb the Purple Cap race!", color = StadiumPalette.TextMuted, fontSize = 12.sp)
                        } else {
                            purpleCapTop.forEachIndexed { i, stat ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${i + 1}. ${stat.playerName} (${stat.teamShortCode})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("${stat.wickets} wkts (Eco ${String.format(Locale.US, "%.1f", stat.economy)})", color = Color(0xFFC084FC), fontSize = 12.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
            }

            // ==================== REAL TEAM & JERSEY SELECTOR ====================
            else -> {
                items(leagueTeams) { team ->
                    val isSelected = team.id == state.selectedTeamId
                    val captain = team.squad.firstOrNull { it.isCaptain } ?: team.squad.first()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSelected) Color(team.jersey.primaryHex).copy(alpha = 0.25f) else StadiumPalette.CardSurface)
                            .border(if (isSelected) 1.8.dp else 1.dp, if (isSelected) Color(team.jersey.trimHex) else StadiumPalette.BorderSubtle, RoundedCornerShape(16.dp))
                            .clickable { onUpdate(MatchEngine.switchLeagueOrTeam(state, state.activeLeague, team.id)) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CricketJerseyView(kit = team.jersey, jerseyNumber = captain.jerseyNumber, teamCode = team.shortCode, size = 54.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(team.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Capt: ${captain.name} • ${team.homeGround}", color = StadiumPalette.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("OVR ${team.teamRating} • Titles: ${team.titlesWon}", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) StadiumPalette.StadiumEmerald else StadiumPalette.CardElevated)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(if (isSelected) "ACTIVE" else "MANAGE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
