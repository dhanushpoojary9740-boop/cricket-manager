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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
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
import com.cricketmanager.ui.components.CricketJerseyView
import com.cricketmanager.ui.theme.StadiumPalette
import java.util.Locale

@Composable
fun FranchiseAuctionScreen(
    state: GameState,
    onUpdate: (GameState) -> Unit,
    onReset: () -> Unit
) {
    val activeTeam = RealCricketDatabase.getTeamById(state.selectedTeamId)
    val squad = MatchEngine.activeBattingOrder(state)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Franchise Overview Banner
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(activeTeam.jersey.primaryHex).copy(alpha = 0.28f))
                    .border(1.2.dp, Color(activeTeam.jersey.trimHex).copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CricketJerseyView(
                    kit = activeTeam.jersey,
                    jerseyNumber = state.careerPlayer.jerseyNumber,
                    teamCode = activeTeam.shortCode,
                    size = 68.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(activeTeam.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                    Text(
                        text = "Auction Purse: ₹${String.format(Locale.US, "%.2f", state.purseCrores)} Cr",
                        color = StadiumPalette.BroadcastGold,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Fan Base: ${state.fanBase / 1000}K • Trophies: ${state.trophiesWon}",
                        color = StadiumPalette.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Live Mega Auction Market
        item {
            Text(
                text = "SUPERSTAR TRANSFER & AUCTION ROOM",
                color = StadiumPalette.BroadcastGold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
        }

        items(state.auctionPool.take(6)) { star ->
            val canAfford = state.purseCrores >= star.priceCrores && squad.none { it.name == star.name }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StadiumPalette.CardSurface)
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(StadiumPalette.CardElevated)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${star.overallRating}", color = StadiumPalette.BroadcastGold, fontSize = 15.sp, fontWeight = FontWeight.Black)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(star.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${star.country} • ${star.role.badge} • BAT ${star.batting} | BWL ${star.bowling}",
                        color = StadiumPalette.TextMuted,
                        fontSize = 11.sp
                    )
                }
                Button(
                    onClick = { onUpdate(MatchEngine.signAuctionPlayer(state, star)) },
                    enabled = canAfford,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StadiumPalette.StadiumEmerald,
                        disabledContainerColor = StadiumPalette.CardElevated
                    )
                ) {
                    Text("₹${star.priceCrores}Cr", fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        // Active Squad Kit Room
        item {
            Text(
                text = "PLAYING XI & SQUAD KIT ROOM",
                color = StadiumPalette.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
        }

        items(squad) { player ->
            val lastName = player.name.substringAfterLast(" ")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StadiumPalette.CardSurface)
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CricketJerseyView(
                    kit = activeTeam.jersey,
                    jerseyNumber = player.jerseyNumber,
                    playerLastName = lastName,
                    size = 48.dp,
                    showBackName = true
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = player.name + if (player.isCaptain) " (C)" else "",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${player.country} • ${player.role.label} • #${player.jerseyNumber}",
                        color = StadiumPalette.TextMuted,
                        fontSize = 11.sp
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("OVR ${player.overallRating}", color = StadiumPalette.BroadcastGold, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    Text("BAT ${player.batting} | BWL ${player.bowling}", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Reset Career Save", color = StadiumPalette.LiveRed, fontWeight = FontWeight.Bold)
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
