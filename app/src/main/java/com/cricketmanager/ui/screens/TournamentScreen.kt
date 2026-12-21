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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.cricketmanager.ui.components.CricketJerseyView
import com.cricketmanager.ui.theme.StadiumPalette
import java.util.Locale

@Composable
fun TournamentScreen(
    state: GameState,
    onUpdate: (GameState) -> Unit
) {
    val leagueTeams = RealCricketDatabase.teamsForLeague(state.activeLeague)
    val oversOptions = listOf(5, 10, 20)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "REAL LEAGUES & WORLD TOURNAMENTS",
                    color = StadiumPalette.BroadcastGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(LeagueId.entries) { league ->
                        val selected = league == state.activeLeague
                        val accent = Color(league.accentHex)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) accent.copy(alpha = 0.22f) else StadiumPalette.CardSurface)
                                .border(
                                    width = if (selected) 1.8.dp else 1.dp,
                                    color = if (selected) accent else StadiumPalette.BorderSubtle,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    val firstTeam = RealCricketDatabase.teamsForLeague(league).first()
                                    onUpdate(MatchEngine.switchLeagueOrTeam(state, league, firstTeam.id))
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Column {
                                Text(league.seasonLabel, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                Text(league.shortName, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                                Text(league.formatLabel, color = StadiumPalette.TextMuted, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        // Match Overs Selector
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StadiumPalette.CardSurface)
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("MATCH FORMAT", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("${state.selectedOversPerMatch}-Over Chases", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    oversOptions.forEach { ov ->
                        val active = state.selectedOversPerMatch == ov
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated)
                                .clickable {
                                    onUpdate(
                                        MatchEngine.switchLeagueOrTeam(
                                            current = state,
                                            leagueId = state.activeLeague,
                                            teamId = state.selectedTeamId,
                                            oversPerMatch = ov
                                        )
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${ov} OV",
                                color = if (active) Color(0xFF060A13) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // Real Team & Jersey Selector
        item {
            Text(
                text = "SELECT YOUR FRANCHISE / NATIONAL TEAM",
                color = StadiumPalette.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
        }

        items(leagueTeams) { team ->
            val isSelected = team.id == state.selectedTeamId
            val captain = team.squad.firstOrNull { it.isCaptain } ?: team.squad.first()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isSelected) Color(team.jersey.primaryHex).copy(alpha = 0.25f) else StadiumPalette.CardSurface
                    )
                    .border(
                        width = if (isSelected) 1.8.dp else 1.dp,
                        color = if (isSelected) Color(team.jersey.trimHex) else StadiumPalette.BorderSubtle,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable {
                        onUpdate(MatchEngine.switchLeagueOrTeam(state, state.activeLeague, team.id))
                    }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CricketJerseyView(
                    kit = team.jersey,
                    jerseyNumber = captain.jerseyNumber,
                    teamCode = team.shortCode,
                    size = 54.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = team.name,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Capt: ${captain.name} • ${team.homeGround}",
                        color = StadiumPalette.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "OVR ${team.teamRating} • Titles: ${team.titlesWon}",
                        color = StadiumPalette.BroadcastGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) StadiumPalette.StadiumEmerald else StadiumPalette.CardElevated)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isSelected) "ACTIVE" else "MANAGE",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }

        // Live Points Table
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(StadiumPalette.CardSurface)
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${state.activeLeague.seasonLabel} POINTS TABLE",
                    color = StadiumPalette.BroadcastGold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text("#", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.4f))
                    Text("TEAM", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(2.2f))
                    Text("P", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.5f))
                    Text("W", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.5f))
                    Text("NRR", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.9f))
                    Text("PTS", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.6f))
                }
                HorizontalDivider(color = StadiumPalette.BorderSubtle)
                state.standings.forEachIndexed { idx, row ->
                    val highlight = row.teamId == state.selectedTeamId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (highlight) StadiumPalette.StadiumEmerald.copy(alpha = 0.16f) else Color.Transparent)
                            .padding(vertical = 5.dp, horizontal = 4.dp)
                    ) {
                        Text("${idx + 1}", color = if (idx < 4) StadiumPalette.NeonTurf else StadiumPalette.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.4f))
                        Text(row.shortCode, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(2.2f))
                        Text("${row.played}", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(0.5f))
                        Text("${row.won}", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(0.5f))
                        Text(String.format(Locale.US, "%+.2f", row.netRunRate), color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.9f))
                        Text("${row.points}", color = StadiumPalette.BroadcastGold, fontSize = 12.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(0.6f))
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
