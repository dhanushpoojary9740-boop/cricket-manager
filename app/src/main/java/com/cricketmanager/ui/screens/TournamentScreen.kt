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
import com.cricketmanager.model.MatchFormat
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
    val orangeCapTop = state.seasonStats.filter { it.runs > 0 }.sortedByDescending { it.runs }.take(6)
    val purpleCapTop = state.seasonStats.filter { it.wickets > 0 }.sortedByDescending { it.wickets }.take(6)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("REAL LEAGUES & WORLD TOURNAMENTS", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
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
                                    onUpdate(MatchEngine.switchLeagueOrTeam(state, league, firstTeam.id, state.selectedOversPerMatch, state.selectedFormat))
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

        // Sub-Tab Switcher
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Fix", "Tbl", "Cap", "Rnk", "Rec", "XI").forEachIndexed { idx, label ->
                    val active = subTab == idx
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (active) StadiumPalette.BroadcastGold else StadiumPalette.CardSurface).border(1.dp, if (active) StadiumPalette.BroadcastGold else StadiumPalette.BorderSubtle, RoundedCornerShape(10.dp)).clickable { subTab = idx }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label.uppercase(), color = if (active) Color(0xFF060A13) else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        // Multi-Format Selector (T20 5/10/20, ODI 50, TEST)
        item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("SEASON ${state.seasonNumber} • MULTI-FORMAT SELECTOR", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MatchFormat.entries) { fmt ->
                        val active = state.selectedFormat == fmt
                        Text(
                            text = fmt.label,
                            color = if (active) Color(0xFF060A13) else Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (active) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated).clickable {
                                onUpdate(MatchEngine.switchLeagueOrTeam(state, state.activeLeague, state.selectedTeamId, fmt.overs, fmt))
                            }.padding(horizontal = 11.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        when (subTab) {
            0 -> {
                if (state.lastChampionBanner.isNotEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x33F5C451)).border(1.5.dp, StadiumPalette.BroadcastGold, RoundedCornerShape(16.dp)).padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("SEASON ${state.seasonNumber} RESULT", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            Text(state.lastChampionBanner, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                            Button(
                                onClick = { onUpdate(MatchEngine.startNextSeason(state)) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                            ) { Text("LAUNCH SEASON ${state.seasonNumber + 1}", fontWeight = FontWeight.Black) }
                        }
                    }
                }

                // Latest C++20 Full-Season AI Match Results Card
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(StadiumPalette.CardSurface)
                            .border(1.dp, StadiumPalette.ElectricBlue.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "AI ROUND ${state.latestAiRoundNumber.coerceAtLeast(1)} RESULTS (REAL STATS SIM)",
                                color = StadiumPalette.ElectricBlue,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "SIM ROUND",
                                color = Color(0xFF060A13),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(StadiumPalette.ElectricBlue)
                                    .clickable { onUpdate(MatchEngine.simulateAiRoundStandalone(state)) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (state.latestAiResults.isEmpty()) {
                            Text(
                                text = "Play a match or tap SIM ROUND to run full 11-player C++20 AI fixtures (feeds Orange/Purple Caps & NRR).",
                                color = StadiumPalette.TextMuted,
                                fontSize = 10.sp
                            )
                        } else {
                            state.latestAiResults.forEach { resLine ->
                                Text("• $resLine", color = Color.White, fontSize = 10.sp)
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
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (isPlayoff) Color(0x28F5C451) else StadiumPalette.CardSurface).border(1.dp, if (isPlayoff) StadiumPalette.BroadcastGold else StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${fx.stage.label.uppercase()} • ROUND ${fx.roundNumber}", color = if (isPlayoff) StadiumPalette.BroadcastGold else StadiumPalette.ElectricBlue, fontSize = 9.sp, fontWeight = FontWeight.Black)
                            Text("${hTeam.shortCode} vs ${aTeam.shortCode}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            Text(if (fx.isCompleted) fx.summary else "${hTeam.homeGround}, ${hTeam.city}", color = if (fx.isCompleted) StadiumPalette.NeonTurf else StadiumPalette.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (!fx.isCompleted && isUserMatch) {
                            Button(
                                onClick = {
                                    val oppId = if (fx.homeTeamId == state.selectedTeamId) fx.awayTeamId else fx.homeTeamId
                                    onUpdate(state.copy(activeMatch = MatchEngine.createFreshMatch(state, oppId, fx.id, fx.stage, true)))
                                    onJumpToMatch()
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)
                            ) { Text("PLAY", fontSize = 11.sp, fontWeight = FontWeight.Black) }
                        } else if (fx.isCompleted) {
                            Text("DONE", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            1 -> {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("${state.activeLeague.seasonLabel} TABLE (${if (state.activeLeague == LeagueId.SA20) "4W + 1BP >=1.25x RR" else "2W / 1T"})", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text("#", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.4f))
                            Text("TEAM", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(2.0f))
                            Text("P", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.45f))
                            Text("W", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.45f))
                            Text("L", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.45f))
                            Text("NRR", color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.95f))
                            if (state.activeLeague == LeagueId.SA20) Text("BP", color = StadiumPalette.NeonTurf, fontSize = 10.sp, modifier = Modifier.weight(0.45f))
                            Text("PTS", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.55f))
                        }
                        HorizontalDivider(color = StadiumPalette.BorderSubtle)
                        state.standings.forEachIndexed { idx, row ->
                            val highlight = row.teamId == state.selectedTeamId
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (highlight) StadiumPalette.StadiumEmerald.copy(alpha = 0.18f) else Color.Transparent).padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text("${idx + 1}", color = if (idx < 4) StadiumPalette.NeonTurf else StadiumPalette.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.4f))
                                Text(row.shortCode, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(2.0f))
                                Text("${row.played}", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(0.45f))
                                Text("${row.won}", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(0.45f))
                                Text("${row.lost}", color = StadiumPalette.TextMuted, fontSize = 12.sp, modifier = Modifier.weight(0.45f))
                                Text(String.format(Locale.US, "%+.2f", row.netRunRate), color = StadiumPalette.TextMuted, fontSize = 11.sp, modifier = Modifier.weight(0.95f))
                                if (state.activeLeague == LeagueId.SA20) Text("${row.bonusPoints}", color = StadiumPalette.NeonTurf, fontSize = 11.sp, modifier = Modifier.weight(0.45f))
                                Text("${row.points}", color = StadiumPalette.BroadcastGold, fontSize = 12.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(0.55f))
                            }
                            if (idx == 3 && state.standings.size > 4) {
                                HorizontalDivider(color = StadiumPalette.NeonTurf.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }

            2 -> {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.2.dp, Color(0xFFF97316).copy(alpha = 0.7f), RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("ORANGE CAP — TOP RUN SCORERS", color = Color(0xFFFB923C), fontSize = 12.sp, fontWeight = FontWeight.Black)
                        if (orangeCapTop.isEmpty()) {
                            Text("Play matches to populate Orange Cap leaders!", color = StadiumPalette.TextMuted, fontSize = 12.sp)
                        } else {
                            orangeCapTop.forEachIndexed { i, stat ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${i + 1}. ${stat.playerName} (${stat.teamShortCode})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("${stat.runs} (SR ${String.format(Locale.US, "%.0f", stat.strikeRate)})", color = Color(0xFFFB923C), fontSize = 12.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.2.dp, Color(0xFFA855F7).copy(alpha = 0.7f), RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("PURPLE CAP — TOP WICKET TAKERS", color = Color(0xFFC084FC), fontSize = 12.sp, fontWeight = FontWeight.Black)
                        if (purpleCapTop.isEmpty()) {
                            Text("Take wickets to climb the Purple Cap race!", color = StadiumPalette.TextMuted, fontSize = 12.sp)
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

            3 -> {
                val teamRanks = MatchEngine.effectiveTeamRankings(state)
                val (batRanks, bwlRanks, arRanks) = MatchEngine.topPlayerRankings(state)
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.65f), RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("ICC & WORLD TEAM RANKINGS", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        teamRanks.take(10).forEachIndexed { i, r ->
                            val isUser = r.teamId == state.selectedTeamId
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (isUser) StadiumPalette.StadiumEmerald.copy(alpha = 0.16f) else Color.Transparent).padding(vertical = 3.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${i + 1}. ${r.shortCode} — ${r.teamName}", color = Color.White, fontSize = 11.sp, fontWeight = if (isUser) FontWeight.Black else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${r.ratingPoints} pts", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
                item {
                    RankBox("TOP RANKED BATTERS", batRanks, StadiumPalette.StadiumEmerald)
                }
                item {
                    RankBox("TOP RANKED BOWLERS", bwlRanks, StadiumPalette.ElectricBlue)
                }
                item {
                    RankBox("TOP ALL-ROUNDERS", arRanks, Color(0xFFC084FC))
                }
            }

            4 -> {
                val rec = state.records
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.2.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.7f), RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text("ALL-TIME RECORDS BOOK", color = StadiumPalette.BroadcastGold, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        Text("Highest Team Total: ${rec.highestTotalScore} (${rec.highestTotalTeam}, ${rec.highestTotalSeason})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (rec.fastestFiftyBalls < 999) "Fastest 50: ${rec.fastestFiftyBalls} balls (${rec.fastestFiftyHolder})" else "Fastest 50: Not set yet",
                            color = StadiumPalette.NeonTurf,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (rec.bestBowlingWkts > 0) "Best Bowling: ${rec.bestBowlingWkts}/${rec.bestBowlingRuns} (${rec.bestBowlingHolder})" else "Best Bowling: Not set yet",
                            color = StadiumPalette.ElectricBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("HEAD-TO-HEAD RIVALRIES", color = StadiumPalette.ElectricBlue, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        if (rec.headToHead.isEmpty()) {
                            Text("Complete matches to build your rivalry ledger!", color = StadiumPalette.TextMuted, fontSize = 11.sp)
                        } else {
                            rec.headToHead.forEach { h ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("vs ${h.opponentCode}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("P:${h.played}  W:${h.won}  L:${h.lost}", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.dp, Color(0xFFA855F7).copy(alpha = 0.6f), RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("CHAMPIONS HALL OF FAME", color = Color(0xFFC084FC), fontSize = 11.sp, fontWeight = FontWeight.Black)
                        if (rec.hallOfFame.isEmpty()) {
                            Text("Win a Grand Final to etch your club into history!", color = StadiumPalette.TextMuted, fontSize = 11.sp)
                        } else {
                            rec.hallOfFame.forEach { hof ->
                                Text("S${hof.season} ${hof.leagueLabel}: ${hof.championName} | 🧢 ${hof.orangeCap} | 🎯 ${hof.purpleCap}", color = Color.White, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }

            else -> {
                items(leagueTeams) { team ->
                    val isSelected = team.id == state.selectedTeamId
                    val captain = team.squad.firstOrNull { it.isCaptain } ?: team.squad.first()
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (isSelected) Color(team.jersey.primaryHex).copy(alpha = 0.25f) else StadiumPalette.CardSurface).border(if (isSelected) 1.8.dp else 1.dp, if (isSelected) Color(team.jersey.trimHex) else StadiumPalette.BorderSubtle, RoundedCornerShape(16.dp)).clickable { onUpdate(MatchEngine.switchLeagueOrTeam(state, state.activeLeague, team.id, state.selectedOversPerMatch, state.selectedFormat)) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CricketJerseyView(MatchEngine.resolveTeamKit(state, team.id), captain.jerseyNumber, teamCode = team.shortCode, size = 54.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(team.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Capt: ${captain.name} • ${team.homeGround}", color = StadiumPalette.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("OVR ${team.teamRating} • Titles: ${team.titlesWon}", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (isSelected) StadiumPalette.StadiumEmerald else StadiumPalette.CardElevated).padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(if (isSelected) "ACTIVE" else "MANAGE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun RankBox(title: String, rows: List<com.cricketmanager.model.PlayerRankingRow>, color: Color) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(title, color = color, fontSize = 11.sp, fontWeight = FontWeight.Black)
        rows.forEachIndexed { i, row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${i + 1}. ${row.playerName} (${row.teamCode})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${row.ratingPoints} rtg", color = color, fontSize = 11.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}
