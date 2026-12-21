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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.model.GameState
import com.cricketmanager.model.LeagueId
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
    var subTab by remember { mutableIntStateOf(0) }
    val activeTeam = RealCricketDatabase.getTeamById(state.selectedTeamId)
    val activeKit = MatchEngine.resolveTeamKit(state, activeTeam.id)
    val squad = MatchEngine.activeBattingOrder(state)
    val overseasCount = squad.count { it.isOverseas }
    val auc = state.liveAuction
    val biz = state.business
    val latestState by rememberUpdatedState(state)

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
        // Franchise Overview Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(activeKit.primaryHex).copy(alpha = 0.28f))
                    .border(1.2.dp, Color(activeKit.trimHex).copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                    .padding(13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CricketJerseyView(activeKit, state.careerPlayer.jerseyNumber, teamCode = activeTeam.shortCode, size = 60.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(activeTeam.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    Text(
                        text = "Purse: ₹${String.format(Locale.US, "%.2f", state.purseCrores)} Cr • RTM: ${auc.rtmCardsLeft} • OS: $overseasCount/8",
                        color = StadiumPalette.BroadcastGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Welfare Fund: ₹${String.format(Locale.US, "%.1f", biz.welfareFundCr)}Cr • Mentor: ${biz.activeMentorName.ifEmpty { "None" }}",
                        color = StadiumPalette.TextMuted,
                        fontSize = 10.sp
                    )
                }
            }
        }

        // Sub-Tab Switcher
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Auction", "Business", "Squad & Youth").forEachIndexed { idx, label ->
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

        when (subTab) {
            // ==================== TAB 0: LIVE AUCTION WITH ₹18 Cr OVERSEAS CAP ====================
            0 -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF1A223A), StadiumPalette.CardSurface)))
                            .border(1.5.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("LIVE MEGA AUCTION PODIUM", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            if (auc.isActive) {
                                Text(
                                    text = if (auc.awaitRtmDecision) "RTM CALL!" else "GAVEL: ${auc.countdownSec}s",
                                    color = if (auc.countdownSec <= 2) StadiumPalette.LiveRed else StadiumPalette.NeonTurf,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                        if (state.activeLeague == LeagueId.IPL) {
                            Text(
                                text = "IPL 2027 Rule: Overseas salary capped at ₹18 Cr (surplus -> Welfare Fund) • Max 4 Overseas in XI.",
                                color = StadiumPalette.ElectricBlue,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = if (!auc.isMiniAuctionNoRtm) "MEGA (RTM ON)" else "Mega (RTM)",
                                    color = if (!auc.isMiniAuctionNoRtm) Color(0xFF060A13) else Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (!auc.isMiniAuctionNoRtm) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated).clickable { onUpdate(MatchEngine.toggleMiniAuctionMode(state, false)) }.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                                Text(
                                    text = if (auc.isMiniAuctionNoRtm) "MINI 2027 (NO RTM)" else "Mini (No RTM)",
                                    color = if (auc.isMiniAuctionNoRtm) Color(0xFF060A13) else Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (auc.isMiniAuctionNoRtm) StadiumPalette.ElectricBlue else StadiumPalette.CardElevated).clickable { onUpdate(MatchEngine.toggleMiniAuctionMode(state, true)) }.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        val activeLot = auc.currentPlayer
                        if (activeLot != null && auc.isActive) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(activeLot.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                                    Text("${activeLot.country}${if (activeLot.isOverseas) " (OS)" else ""} • ${activeLot.role.label} • OVR ${activeLot.overallRating}", color = StadiumPalette.TextMuted, fontSize = 11.sp)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("₹${String.format(Locale.US, "%.1f", auc.currentBidCrores)} Cr", color = StadiumPalette.BroadcastGold, fontSize = 21.sp, fontWeight = FontWeight.Black)
                                    Text("Lead: ${auc.highestBidderCode}", color = StadiumPalette.NeonTurf, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(auc.gavelStatus, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

                            if (auc.awaitRtmDecision) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onUpdate(MatchEngine.exerciseRtmCard(state)); onGavelSound(true) },
                                        modifier = Modifier.weight(1.4f),
                                        colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                                    ) { Text("USE RTM (₹${String.format(Locale.US, "%.1f", auc.currentBidCrores)}Cr)", fontSize = 11.sp, fontWeight = FontWeight.Black) }
                                    OutlinedButton(onClick = { onUpdate(MatchEngine.passOrDeclineRtm(state)) }, modifier = Modifier.weight(0.8f)) {
                                        Text("DECLINE", color = StadiumPalette.LiveRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                val nextInc = if (auc.currentBidCrores >= 10.0) 1.0 else 0.5
                                val nextVal = auc.currentBidCrores + nextInc
                                val canRaise = auc.highestBidderTeamId != state.selectedTeamId && state.purseCrores >= nextVal
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onUpdate(MatchEngine.userRaiseBid(state)); onGavelSound(false) },
                                        enabled = canRaise,
                                        modifier = Modifier.weight(1.5f),
                                        colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)
                                    ) {
                                        Text(
                                            text = if (auc.highestBidderTeamId == state.selectedTeamId) "HIGHEST BIDDER" else "BID ₹${String.format(Locale.US, "%.1f", nextVal)}Cr",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                    OutlinedButton(onClick = { onUpdate(MatchEngine.passOrDeclineRtm(state)) }, modifier = Modifier.weight(0.7f)) {
                                        Text("PASS", color = StadiumPalette.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        } else {
                            Text(auc.gavelStatus, color = StadiumPalette.TextMuted, fontSize = 12.sp)
                            if (auc.soldBanner.isNotEmpty()) {
                                Text(auc.soldBanner, color = StadiumPalette.NeonTurf, fontSize = 12.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                items(state.auctionPool.take(8)) { star ->
                    val alreadyOwned = squad.any { it.name == star.name }
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp)).padding(11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(StadiumPalette.CardElevated).padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Text("${star.overallRating}", color = StadiumPalette.BroadcastGold, fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(star.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${star.country}${if (star.isOverseas) " • OS" else ""} • ${star.role.badge} • BAT ${star.batting} | BWL ${star.bowling}", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                        }
                        Button(
                            onClick = { onUpdate(MatchEngine.startAuctionLot(state, star)); onGavelSound(false) },
                            enabled = !auc.isActive && !alreadyOwned,
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                        ) { Text(if (alreadyOwned) "IN XI" else "BID", fontSize = 11.sp, fontWeight = FontWeight.Black) }
                    }
                }
            }

            // ==================== TAB 1: CLUB BUSINESS, MENTORS, COACHES & FINANCES ====================
            1 -> {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(16.dp)).padding(13.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("STADIUM, PITCH & COACHING STAFF", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        Text("Ticket Income Earned: ₹${String.format(Locale.US, "%.2f", biz.totalTicketRevenueCr)} Cr • Active Sponsor: ${biz.sponsorName} (+₹${biz.sponsorWinBonusCr}Cr/win)", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onUpdate(MatchEngine.upgradeStadium(state)) },
                                enabled = biz.stadiumLevel < 5 && state.purseCrores >= biz.stadiumLevel * 5.5,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)
                            ) { Text("STADIUM Lv.${biz.stadiumLevel}\n₹${String.format(Locale.US, "%.1f", biz.stadiumLevel * 5.5)}Cr", fontSize = 10.sp, fontWeight = FontWeight.Black) }
                            Button(
                                onClick = { onUpdate(MatchEngine.upgradePitchFacility(state)) },
                                enabled = biz.pitchLevel < 5 && state.purseCrores >= biz.pitchLevel * 4.0,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.ElectricBlue, contentColor = Color(0xFF060A13))
                            ) { Text("PITCH Lv.${biz.pitchLevel}\n₹${String.format(Locale.US, "%.1f", biz.pitchLevel * 4.0)}Cr", fontSize = 10.sp, fontWeight = FontWeight.Black) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onUpdate(MatchEngine.upgradeCoach(state, true)) },
                                enabled = biz.battingCoachLevel < 5 && state.purseCrores >= biz.battingCoachLevel * 3.0,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.CardElevated)
                            ) { Text("BAT COACH Lv.${biz.battingCoachLevel}\n₹${String.format(Locale.US, "%.1f", biz.battingCoachLevel * 3.0)}Cr", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                            Button(
                                onClick = { onUpdate(MatchEngine.upgradeCoach(state, false)) },
                                enabled = biz.bowlingCoachLevel < 5 && state.purseCrores >= biz.bowlingCoachLevel * 3.0,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.CardElevated)
                            ) { Text("BWL COACH Lv.${biz.bowlingCoachLevel}\n₹${String.format(Locale.US, "%.1f", biz.bowlingCoachLevel * 3.0)}Cr", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                        }
                    }
                }

                // Sponsorship Deals
                item {
                    Text("SPONSORSHIP OFFERS", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                items(RealCricketDatabase.sponsorOffers) { sp ->
                    val signed = biz.sponsorId == sp.id
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(StadiumPalette.CardSurface).border(1.dp, if (signed) StadiumPalette.NeonTurf else StadiumPalette.BorderSubtle, RoundedCornerShape(13.dp)).padding(11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sp.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${sp.category} • Signing +₹${sp.signingFeeCr}Cr • Win Bonus +₹${sp.bonusPerWinCr}Cr", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                        }
                        Button(
                            onClick = { onUpdate(MatchEngine.signSponsorDeal(state, sp)) },
                            enabled = !signed,
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                        ) { Text(if (signed) "ACTIVE" else "SIGN", fontSize = 10.sp, fontWeight = FontWeight.Black) }
                    }
                }

                // Club Mentors (incl. MS Dhoni for CSK!)
                item {
                    Text("CLUB MENTORS & ICONS (BOOSTS SQUAD LIVE)", color = StadiumPalette.ElectricBlue, fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                items(RealCricketDatabase.mentorsCatalog) { mentor ->
                    val active = biz.activeMentorId == mentor.id
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(StadiumPalette.CardSurface).border(1.dp, if (active) StadiumPalette.BroadcastGold else StadiumPalette.BorderSubtle, RoundedCornerShape(13.dp)).padding(11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mentor.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${mentor.specialty} • +${mentor.batBoost} BAT / +${mentor.bwlBoost} BWL", color = StadiumPalette.NeonTurf, fontSize = 10.sp)
                            Text(mentor.composureNote, color = StadiumPalette.TextMuted, fontSize = 9.sp)
                        }
                        Button(
                            onClick = { onUpdate(MatchEngine.hireMentor(state, mentor)) },
                            enabled = !active && state.purseCrores >= mentor.costCr,
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)
                        ) { Text(if (active) "HIRED" else "₹${mentor.costCr}Cr", fontSize = 10.sp, fontWeight = FontWeight.Black) }
                    }
                }

                // Finance Log
                if (biz.financeLog.isNotEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(StadiumPalette.CardSurface).padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text("RECENT FINANCE LEDGER", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            biz.financeLog.take(6).forEach { entry ->
                                Text("• $entry", color = Color.White, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }

            // ==================== TAB 2: YOUTH ACADEMY, INJURIES & SQUAD KIT ROOM ====================
            else -> {
                if (biz.injuredPlayerDays.isNotEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Color(0xFF28121A)).border(1.dp, StadiumPalette.LiveRed, RoundedCornerShape(13.dp)).padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("INJURY & REHAB ROOM", color = StadiumPalette.LiveRed, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            biz.injuredPlayerDays.forEach { (pid, days) ->
                                val name = squad.firstOrNull { it.id == pid }?.name ?: pid
                                Text("• $name — Rehab: $days match(es) remaining", color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                }

                item {
                    Text("YOUTH ACADEMY REGENS", color = StadiumPalette.NeonTurf, fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                items(biz.youthPool) { yp ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(13.dp)).padding(11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${yp.name} (Age ${yp.age}, ${yp.country})", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${yp.role.badge} • BAT ${yp.batting} | BWL ${yp.bowling} • POT ${yp.potential}", color = StadiumPalette.BroadcastGold, fontSize = 10.sp)
                        }
                        Button(
                            onClick = { onUpdate(MatchEngine.signYouthProspect(state, yp)) },
                            enabled = state.purseCrores >= yp.costCr,
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)
                        ) { Text("₹${yp.costCr}Cr", fontSize = 10.sp, fontWeight = FontWeight.Black) }
                    }
                }

                item {
                    Text("PLAYING XI & SQUAD KIT ROOM", color = StadiumPalette.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
                items(squad) { player ->
                    val injuredDays = biz.injuredPlayerDays[player.id] ?: 0
                    val ageDisp = state.playerAges[player.id] ?: player.age
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StadiumPalette.CardSurface).border(1.dp, if (injuredDays > 0) StadiumPalette.LiveRed else StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp)).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CricketJerseyView(activeKit, player.jerseyNumber, player.name.substringAfterLast(" "), size = 46.dp, showBackName = true)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(player.name + if (player.isCaptain) " (C)" else "", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("Age $ageDisp • ${player.country}${if (player.isOverseas) " • OS" else ""} • ${player.role.badge}${if (injuredDays > 0) " • INJ(${injuredDays}m)" else ""}", color = if (injuredDays > 0) StadiumPalette.LiveRed else StadiumPalette.TextMuted, fontSize = 10.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("OVR ${player.overallRating}", color = StadiumPalette.BroadcastGold, fontSize = 12.sp, fontWeight = FontWeight.Black)
                            Text("BAT ${player.batting} | BWL ${player.bowling}", color = StadiumPalette.TextMuted, fontSize = 9.sp)
                        }
                    }
                }

                item {
                    OutlinedButton(onClick = onReset, modifier = Modifier.fillMaxWidth()) {
                        Text("Reset Career Save", color = StadiumPalette.LiveRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
