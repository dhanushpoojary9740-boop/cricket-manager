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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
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
import com.cricketmanager.ui.components.CricketJerseyView
import com.cricketmanager.ui.theme.StadiumPalette
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun FranchiseAuctionScreen(
    state: GameState,
    onUpdate: (GameState) -> Unit,
    onGavelSound: (isSold: Boolean) -> Unit,
    onReset: () -> Unit
) {
    val activeTeam = RealCricketDatabase.getTeamById(state.selectedTeamId)
    val activeKit = MatchEngine.resolveTeamKit(state, activeTeam.id)
    val squad = MatchEngine.activeBattingOrder(state)
    val overseasCount = squad.count { it.isOverseas }
    val auc = state.liveAuction
    val latestState by rememberUpdatedState(state)

    // Real-time 1-second auction gavel & AI rival counter-bidding loop
    LaunchedEffect(auc.isActive, auc.awaitRtmDecision) {
        while (latestState.liveAuction.isActive && !latestState.liveAuction.awaitRtmDecision) {
            delay(1000L)
            val prev = latestState
            val next = MatchEngine.tickAuctionSecond(prev)
            onUpdate(next)
            if (prev.liveAuction.isActive && !next.liveAuction.isActive) {
                onGavelSound(true)
            } else if (next.liveAuction.currentBidCrores > prev.liveAuction.currentBidCrores) {
                onGavelSound(false)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Franchise Purse, Overseas Slots & RTM Card Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(activeKit.primaryHex).copy(alpha = 0.28f))
                    .border(1.2.dp, Color(activeKit.trimHex).copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CricketJerseyView(
                    kit = activeKit,
                    jerseyNumber = state.careerPlayer.jerseyNumber,
                    teamCode = activeTeam.shortCode,
                    size = 64.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(activeTeam.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    Text(
                        text = "Purse: ₹${String.format(Locale.US, "%.2f", state.purseCrores)} Cr • RTM Cards: ${auc.rtmCardsLeft}",
                        color = StadiumPalette.BroadcastGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Squad: ${squad.size} • Overseas: $overseasCount / 8 • Fans: ${state.fanBase / 1000}K",
                        color = StadiumPalette.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // ==================== LIVE IPL-STYLE MEGA AUCTION PODIUM ====================
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF1A223A), StadiumPalette.CardSurface)
                        )
                    )
                    .border(1.5.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("LIVE MEGA AUCTION PODIUM", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    if (auc.isActive) {
                        Text(
                            text = if (auc.awaitRtmDecision) "RTM CALL!" else "GAVEL: ${auc.countdownSec}s",
                            color = if (auc.countdownSec <= 2) StadiumPalette.LiveRed else StadiumPalette.NeonTurf,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                val activeLot = auc.currentPlayer
                if (activeLot != null && auc.isActive) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(activeLot.name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                            Text(
                                text = "${activeLot.country}${if (activeLot.isOverseas) " (OS)" else ""} • ${activeLot.role.label} • OVR ${activeLot.overallRating}",
                                color = StadiumPalette.TextMuted,
                                fontSize = 11.sp
                            )
                            Text(
                                text = "BAT ${activeLot.batting} | BWL ${activeLot.bowling} | FLD ${activeLot.fielding}",
                                color = StadiumPalette.ElectricBlue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("CURRENT BID", color = StadiumPalette.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "₹${String.format(Locale.US, "%.1f", auc.currentBidCrores)} Cr",
                                color = StadiumPalette.BroadcastGold,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text("Holder: ${auc.highestBidderCode}", color = StadiumPalette.NeonTurf, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text(auc.gavelStatus, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

                    // Live Paddle Raise Log
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xAA060A13))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        auc.bidLog.take(3).forEach { logLine ->
                            Text("• $logLine", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                        }
                    }

                    if (auc.awaitRtmDecision) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onUpdate(MatchEngine.exerciseRtmCard(state))
                                    onGavelSound(true)
                                },
                                modifier = Modifier.weight(1.4f),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                            ) {
                                Text("USE RTM CARD (₹${String.format(Locale.US, "%.1f", auc.currentBidCrores)}Cr)", fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                            OutlinedButton(
                                onClick = { onUpdate(MatchEngine.passOrDeclineRtm(state)) },
                                modifier = Modifier.weight(0.8f)
                            ) {
                                Text("DECLINE", color = StadiumPalette.LiveRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        val nextIncrement = if (auc.currentBidCrores >= 10.0) 1.0 else 0.5
                        val nextBidVal = auc.currentBidCrores + nextIncrement
                        val canRaise = auc.highestBidderTeamId != state.selectedTeamId && state.purseCrores >= nextBidVal
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onUpdate(MatchEngine.userRaiseBid(state))
                                    onGavelSound(false)
                                },
                                enabled = canRaise,
                                modifier = Modifier.weight(1.5f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StadiumPalette.StadiumEmerald,
                                    disabledContainerColor = StadiumPalette.CardElevated
                                )
                            ) {
                                Text(
                                    text = if (auc.highestBidderTeamId == state.selectedTeamId) {
                                        "YOU HOLD HIGHEST BID"
                                    } else {
                                        "RAISE PADDLE -> ₹${String.format(Locale.US, "%.1f", nextBidVal)}Cr"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            OutlinedButton(
                                onClick = { onUpdate(MatchEngine.passOrDeclineRtm(state)) },
                                modifier = Modifier.weight(0.7f)
                            ) {
                                Text("PASS", color = StadiumPalette.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Text(auc.gavelStatus, color = StadiumPalette.TextMuted, fontSize = 12.sp)
                    if (auc.soldBanner.isNotEmpty()) {
                        Text(auc.soldBanner, color = StadiumPalette.NeonTurf, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        // Upcoming Marquee Auction Lots
        item {
            Text(
                text = "UPCOMING MARQUEE LOTS (TAP TO BID)",
                color = StadiumPalette.BroadcastGold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
        }

        items(state.auctionPool.take(6)) { star ->
            val alreadyOwned = squad.any { it.name == star.name }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StadiumPalette.CardSurface)
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(StadiumPalette.CardElevated)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${star.overallRating}", color = StadiumPalette.BroadcastGold, fontSize = 15.sp, fontWeight = FontWeight.Black)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(star.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${star.country}${if (star.isOverseas) " • OS" else ""} • ${star.role.badge} • BAT ${star.batting} | BWL ${star.bowling}",
                        color = StadiumPalette.TextMuted,
                        fontSize = 10.sp
                    )
                }
                Button(
                    onClick = {
                        onUpdate(MatchEngine.startAuctionLot(state, star))
                        onGavelSound(false)
                    },
                    enabled = !auc.isActive && !alreadyOwned,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StadiumPalette.BroadcastGold,
                        contentColor = Color(0xFF060A13),
                        disabledContainerColor = StadiumPalette.CardElevated
                    )
                ) {
                    Text(if (alreadyOwned) "IN XI" else "BID", fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        // Squad Kit Room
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
                    kit = activeKit,
                    jerseyNumber = player.jerseyNumber,
                    playerLastName = lastName,
                    size = 46.dp,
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
                        text = "${player.country}${if (player.isOverseas) " • OS" else ""} • ${player.role.label} • #${player.jerseyNumber}",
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
