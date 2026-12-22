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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.cricketmanager.engine.CoachEngine
import com.cricketmanager.model.GameState
import com.cricketmanager.model.LeagueId
import com.cricketmanager.model.TrainingFocus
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
    var statusMsg by remember { mutableStateOf("") }
    var swapOutId by remember { mutableStateOf("") }

    val activeTeam = RealCricketDatabase.getTeamById(state.selectedTeamId)
    val activeKit = CoachEngine.resolveTeamKit(state, activeTeam.id)
    val xi = CoachEngine.resolvePlayingXI(state)
    val bench = CoachEngine.resolveBench(state)
    val squad = CoachEngine.resolveSquad(state)
    val overseasInXi = xi.count { it.isOverseas }
    val auc = state.liveAuction
    val biz = state.business
    val latestState by rememberUpdatedState(state)

    LaunchedEffect(auc.isActive, auc.awaitRtmDecision) {
        while (latestState.liveAuction.isActive && !latestState.liveAuction.awaitRtmDecision) {
            delay(1000L)
            val prev = latestState
            val next = CoachEngine.tickAuctionSecond(prev)
            onUpdate(next)
            if (prev.liveAuction.isActive && !next.liveAuction.isActive) onGavelSound(true)
            else if (next.liveAuction.currentBidCrores > prev.liveAuction.currentBidCrores) onGavelSound(false)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        // Club Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(activeKit.primaryHex).copy(alpha = 0.28f)).border(1.2.dp, Color(activeKit.trimHex).copy(alpha = 0.7f), RoundedCornerShape(16.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CricketJerseyView(activeKit, xi.firstOrNull()?.jerseyNumber ?: 18, teamCode = activeTeam.shortCode, size = 56.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(activeTeam.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                    Text("Purse ₹${String.format(Locale.US, "%.2f", state.purseCrores)} Cr • XI OS: $overseasInXi/${if (state.activeLeague == LeagueId.IPL) 4 else 11} • Squad ${squad.size}", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("Board: ${state.coach.boardConfidence}% • Mentor: ${biz.activeMentorName.ifEmpty { "None" }}", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                }
            }
        }

        // 4 Sub-Tabs: XI & Order | Training | Auction | Business
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("XI & Order", "Training", "Auction", "Business").forEachIndexed { idx, label ->
                    val act = subTab == idx
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (act) StadiumPalette.BroadcastGold else StadiumPalette.CardSurface).border(1.dp, if (act) StadiumPalette.BroadcastGold else StadiumPalette.BorderSubtle, RoundedCornerShape(9.dp)).clickable { subTab = idx; statusMsg = "" }.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(label.uppercase(), color = if (act) Color(0xFF060A13) else Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black) }
                }
            }
        }

        if (statusMsg.isNotEmpty()) {
            item {
                Text(statusMsg, color = StadiumPalette.NeonTurf, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(Color(0xFF0E2A1E)).border(1.dp, StadiumPalette.StadiumEmerald, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }

        when (subTab) {
            // ==================== TAB 0: REAL PLAYING XI & BATTING ORDER MANAGER ====================
            0 -> {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("STARTING XI & BATTING ORDER (#1–#11)", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Text(
                            text = "AUTO BEST XI",
                            color = Color(0xFF060A13),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(StadiumPalette.StadiumEmerald).clickable {
                                onUpdate(CoachEngine.autoPickBestXI(state))
                                swapOutId = ""
                                statusMsg = "Auto-selected best balanced XI respecting league rules!"
                            }.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                itemsIndexed(xi) { idx, pl ->
                    val isCap = state.designatedCaptainId == pl.id
                    val isWk = state.designatedKeeperId == pl.id
                    val isSwapTarget = swapOutId == pl.id
                    val morale = state.squadMorale[pl.id] ?: 74
                    val inj = biz.injuredPlayerDays[pl.id] ?: 0
                    val age = state.playerAges[pl.id] ?: pl.age

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSwapTarget) Color(0xFF282008) else StadiumPalette.CardSurface)
                            .border(1.dp, if (isSwapTarget) StadiumPalette.BroadcastGold else if (inj > 0) StadiumPalette.LiveRed else StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp))
                            .clickable { swapOutId = if (isSwapTarget) "" else pl.id }
                            .padding(9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("#${idx + 1}", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        CricketJerseyView(activeKit, pl.jerseyNumber, pl.name.substringAfterLast(" "), size = 38.dp, showBackName = true)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name + (if (isCap) " (C)" else "") + (if (isWk) " (WK)" else ""),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Age $age • ${pl.role.badge}${if (pl.isOverseas) " • OS" else ""} • BAT ${pl.batting}/BWL ${pl.bowling} • MOR $morale%${if (inj > 0) " • INJ(${inj}m)" else ""}",
                                color = if (inj > 0) StadiumPalette.LiveRed else StadiumPalette.TextMuted,
                                fontSize = 9.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                SmallBtn("▲") { onUpdate(CoachEngine.moveBatterInOrder(state, pl.id, -1)) }
                                SmallBtn("▼") { onUpdate(CoachEngine.moveBatterInOrder(state, pl.id, 1)) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                SmallBtn("C", isCap) { onUpdate(CoachEngine.assignCaptain(state, pl.id)); statusMsg = "${pl.name} named Captain!" }
                                SmallBtn("WK", isWk) { onUpdate(CoachEngine.assignKeeper(state, pl.id)); statusMsg = "${pl.name} set as Wicket-Keeper!" }
                            }
                        }
                    }
                }

                // Bench Reserves (Tap XI player -> tap Bench player to swap!)
                item {
                    Text(
                        text = if (swapOutId.isEmpty()) "BENCH RESERVES (Tap an XI player above to swap)" else "TAP A BENCH PLAYER TO SWAP IN:",
                        color = if (swapOutId.isEmpty()) StadiumPalette.TextMuted else StadiumPalette.ElectricBlue,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                if (bench.isEmpty()) {
                    item { Text("No bench reserves yet — sign stars in Auction or promote Youth Regens!", color = StadiumPalette.TextMuted, fontSize = 10.sp) }
                } else {
                    items(bench) { pl ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardElevated).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp)).padding(9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.name + if (pl.isOverseas) " (OS)" else "", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("${pl.role.badge} • OVR ${pl.overallRating} • BAT ${pl.batting} | BWL ${pl.bowling}", color = StadiumPalette.TextMuted, fontSize = 9.sp)
                            }
                            Button(
                                onClick = {
                                    if (swapOutId.isNotEmpty()) {
                                        val (next, msg) = CoachEngine.swapIntoPlayingXI(state, pl.id, swapOutId)
                                        onUpdate(next); statusMsg = msg; swapOutId = ""
                                    } else {
                                        statusMsg = "First tap a Starting XI player above to replace."
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.ElectricBlue, contentColor = Color(0xFF060A13))
                            ) { Text("SWAP IN", fontSize = 9.sp, fontWeight = FontWeight.Black) }
                        }
                    }
                }
            }

            // ==================== TAB 1: SQUAD TRAINING SCHEDULE ====================
            1 -> {
                item {
                    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.6f), RoundedCornerShape(15.dp)).padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("HEAD COACH TRAINING SCHEDULE (${state.coach.trainingCampsUsedThisSeason}/8 THIS SEASON)", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Text("Active Focus: ${state.trainingFocus.label} — ${state.trainingFocus.desc}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Button(
                            onClick = {
                                val (next, msg) = CoachEngine.runWeeklyTrainingCamp(state)
                                onUpdate(next); statusMsg = msg
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                        ) { Text("RUN SQUAD TRAINING CAMP (₹1.5 Cr)", fontWeight = FontWeight.Black) }
                    }
                }
                items(TrainingFocus.entries) { focus ->
                    val active = state.trainingFocus == focus
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (active) StadiumPalette.StadiumEmerald.copy(alpha = 0.22f) else StadiumPalette.CardSurface).border(1.dp, if (active) StadiumPalette.StadiumEmerald else StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp)).clickable { onUpdate(CoachEngine.setTrainingFocus(state, focus)) }.padding(11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(focus.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(focus.desc, color = StadiumPalette.TextMuted, fontSize = 10.sp)
                        }
                        Text(if (active) "ACTIVE" else "SELECT", color = if (active) StadiumPalette.NeonTurf else StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                }
            }

            // ==================== TAB 2: LIVE AUCTION PODIUM ====================
            2 -> {
                item {
                    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1A223A), StadiumPalette.CardSurface))).border(1.5.dp, StadiumPalette.BroadcastGold.copy(alpha = 0.7f), RoundedCornerShape(16.dp)).padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("LIVE AUCTION PODIUM", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            if (auc.isActive) Text(if (auc.awaitRtmDecision) "RTM!" else "${auc.countdownSec}s", color = StadiumPalette.LiveRed, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                        if (state.activeLeague == LeagueId.IPL) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SmallBtn("MEGA (RTM)", !auc.isMiniAuctionNoRtm) { onUpdate(CoachEngine.toggleMiniAuctionMode(state, false)) }
                                SmallBtn("MINI (NO RTM)", auc.isMiniAuctionNoRtm) { onUpdate(CoachEngine.toggleMiniAuctionMode(state, true)) }
                            }
                        }
                        val lot = auc.currentPlayer
                        if (lot != null && auc.isActive) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(lot.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                                    Text("${lot.country} • ${lot.role.label} • OVR ${lot.overallRating}", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("₹${String.format(Locale.US, "%.1f", auc.currentBidCrores)} Cr", color = StadiumPalette.BroadcastGold, fontSize = 19.sp, fontWeight = FontWeight.Black)
                                    Text("Lead: ${auc.highestBidderCode}", color = StadiumPalette.NeonTurf, fontSize = 10.sp)
                                }
                            }
                            Text(auc.gavelStatus, color = Color.White, fontSize = 10.sp)
                            if (auc.awaitRtmDecision) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onUpdate(CoachEngine.exerciseRtmCard(state)); onGavelSound(true) }, modifier = Modifier.weight(1.4f), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))) { Text("USE RTM", fontWeight = FontWeight.Black) }
                                    OutlinedButton(onClick = { onUpdate(CoachEngine.passOrDeclineRtm(state)) }, modifier = Modifier.weight(0.8f)) { Text("DECLINE", color = StadiumPalette.LiveRed) }
                                }
                            } else {
                                val nextVal = auc.currentBidCrores + if (auc.currentBidCrores >= 10.0) 1.0 else 0.5
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onUpdate(CoachEngine.userRaiseBid(state)); onGavelSound(false) }, enabled = auc.highestBidderTeamId != state.selectedTeamId && state.purseCrores >= nextVal, modifier = Modifier.weight(1.5f), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)) {
                                        Text(if (auc.highestBidderTeamId == state.selectedTeamId) "LEADING" else "BID ₹${String.format(Locale.US, "%.1f", nextVal)}Cr", fontWeight = FontWeight.Black, fontSize = 11.sp)
                                    }
                                    OutlinedButton(onClick = { onUpdate(CoachEngine.passOrDeclineRtm(state)) }, modifier = Modifier.weight(0.7f)) { Text("PASS", color = StadiumPalette.TextMuted) }
                                }
                            }
                        } else {
                            Text(auc.gavelStatus, color = StadiumPalette.TextMuted, fontSize = 11.sp)
                            if (auc.soldBanner.isNotEmpty()) Text(auc.soldBanner, color = StadiumPalette.NeonTurf, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
                items(state.auctionPool.take(8)) { star ->
                    val owned = squad.any { it.name == star.name }
                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(StadiumPalette.CardSurface).padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${star.overallRating}", color = StadiumPalette.BroadcastGold, fontSize = 14.sp, fontWeight = FontWeight.Black)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(star.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${star.country}${if (star.isOverseas) " • OS" else ""} • ${star.role.badge} • BAT ${star.batting}/BWL ${star.bowling}", color = StadiumPalette.TextMuted, fontSize = 9.sp)
                        }
                        Button(onClick = { onUpdate(CoachEngine.startAuctionLot(state, star)); onGavelSound(false) }, enabled = !auc.isActive && !owned, colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))) {
                            Text(if (owned) "IN CLUB" else "BID", fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            // ==================== TAB 3: BUSINESS, MENTORS, YOUTH REGENS & RESET ====================
            else -> {
                item {
                    Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StadiumPalette.CardSurface).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("FACILITIES & COACHING STAFF", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Text("Welfare Fund: ₹${String.format(Locale.US, "%.1f", biz.welfareFundCr)}Cr • Tickets: ₹${String.format(Locale.US, "%.1f", biz.totalTicketRevenueCr)}Cr", color = StadiumPalette.TextMuted, fontSize = 10.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { onUpdate(CoachEngine.upgradeStadium(state)) }, enabled = biz.stadiumLevel < 5, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)) { Text("STADIUM Lv.${biz.stadiumLevel}", fontSize = 10.sp, fontWeight = FontWeight.Black) }
                            Button(onClick = { onUpdate(CoachEngine.upgradePitchFacility(state)) }, enabled = biz.pitchLevel < 5, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.ElectricBlue, contentColor = Color(0xFF060A13))) { Text("PITCH Lv.${biz.pitchLevel}", fontSize = 10.sp, fontWeight = FontWeight.Black) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { onUpdate(CoachEngine.upgradeCoach(state, true)) }, enabled = biz.battingCoachLevel < 5, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.CardElevated)) { Text("BAT COACH Lv.${biz.battingCoachLevel}", color = Color.White, fontSize = 9.sp) }
                            Button(onClick = { onUpdate(CoachEngine.upgradeCoach(state, false)) }, enabled = biz.bowlingCoachLevel < 5, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.CardElevated)) { Text("BWL COACH Lv.${biz.bowlingCoachLevel}", color = Color.White, fontSize = 9.sp) }
                        }
                    }
                }
                item { Text("SPONSORS & MENTORS", color = StadiumPalette.BroadcastGold, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                items(RealCricketDatabase.sponsorOffers) { sp ->
                    val signed = biz.sponsorId == sp.id
                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(StadiumPalette.CardSurface).padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sp.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("Sign +₹${sp.signingFeeCr}Cr • Win +₹${sp.bonusPerWinCr}Cr", color = StadiumPalette.TextMuted, fontSize = 9.sp)
                        }
                        Button(onClick = { onUpdate(CoachEngine.signSponsorDeal(state, sp)) }, enabled = !signed, colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))) { Text(if (signed) "ACTIVE" else "SIGN", fontSize = 9.sp, fontWeight = FontWeight.Black) }
                    }
                }
                items(RealCricketDatabase.mentorsCatalog) { mentor ->
                    val active = biz.activeMentorId == mentor.id
                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(StadiumPalette.CardSurface).padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mentor.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("${mentor.specialty} (+${mentor.batBoost} BAT/+${mentor.bwlBoost} BWL)", color = StadiumPalette.NeonTurf, fontSize = 9.sp)
                        }
                        Button(onClick = { onUpdate(CoachEngine.hireMentor(state, mentor)) }, enabled = !active, colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)) { Text(if (active) "HIRED" else "₹${mentor.costCr}Cr", fontSize = 9.sp, fontWeight = FontWeight.Black) }
                    }
                }
                item { Text("YOUTH ACADEMY REGENS", color = StadiumPalette.NeonTurf, fontSize = 10.sp, fontWeight = FontWeight.Black) }
                items(biz.youthPool) { yp ->
                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(StadiumPalette.CardSurface).padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${yp.name} (Age ${yp.age})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("${yp.role.badge} • BAT ${yp.batting}/BWL ${yp.bowling} • POT ${yp.potential}", color = StadiumPalette.BroadcastGold, fontSize = 9.sp)
                        }
                        Button(onClick = { onUpdate(CoachEngine.signYouthProspect(state, yp)) }, colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)) { Text("₹${yp.costCr}Cr", fontSize = 9.sp, fontWeight = FontWeight.Black) }
                    }
                }
                item { OutlinedButton(onClick = onReset, modifier = Modifier.fillMaxWidth()) { Text("Reset Coach Career Save", color = StadiumPalette.LiveRed, fontWeight = FontWeight.Bold) } }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun SmallBtn(label: String, highlighted: Boolean = false, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (highlighted) Color(0xFF060A13) else Color.White,
        fontSize = 8.sp,
        fontWeight = FontWeight.Black,
        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(if (highlighted) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated).clickable { onClick() }.padding(horizontal = 6.dp, vertical = 3.dp)
    )
}
