package com.cricketmanager.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.model.GameState
import com.cricketmanager.model.JerseyKit
import com.cricketmanager.model.JerseyPattern
import com.cricketmanager.ui.components.CricketJerseyView
import com.cricketmanager.ui.theme.StadiumPalette

private val StudioColors = listOf(
    0xFFB91C1C, 0xFF004BA0, 0xFFFACC15, 0xFF3B1D73, 0xFFEA580C,
    0xFFDB2777, 0xFF15803D, 0xFF0E7490, 0xFF0F172A, 0xFFFFFFFF,
    0xFFF5C451, 0xFF38BDF8
)

@Composable
fun StudioEditorScreen(
    state: GameState,
    hasBackup: Boolean,
    onExportJson: () -> String,
    onImportJson: (String) -> Boolean,
    onSaveBackup: () -> Unit,
    onRestoreBackup: () -> Boolean,
    onUpdate: (GameState) -> Unit
) {
    var modeTab by remember { mutableIntStateOf(0) }
    var statusBanner by remember { mutableStateOf("") }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("STUDIO EDITOR & CLOUD BACKUP", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Kit Editor", "Player Editor", "Backup JSON").forEachIndexed { idx, label ->
                        val active = modeTab == idx
                        Box(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (active) StadiumPalette.BroadcastGold else StadiumPalette.CardSurface).border(1.dp, if (active) StadiumPalette.BroadcastGold else StadiumPalette.BorderSubtle, RoundedCornerShape(10.dp)).clickable {
                                modeTab = idx
                                statusBanner = ""
                            }.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label.uppercase(), color = if (active) Color(0xFF060A13) else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        if (statusBanner.isNotEmpty()) {
            item {
                Text(
                    text = statusBanner,
                    color = StadiumPalette.NeonTurf,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF0E2A1E)).border(1.dp, StadiumPalette.StadiumEmerald, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        when (modeTab) {
            // ==================== TAB 1: LIVE JERSEY & KIT STUDIO ====================
            0 -> {
                item {
                    var selectedTeamId by remember(state.selectedTeamId) { mutableStateOf(state.selectedTeamId) }
                    val targetTeam = RealCricketDatabase.getTeamById(selectedTeamId)
                    val initialKit = MatchEngine.resolveTeamKit(state, selectedTeamId)

                    var primaryHex by remember(selectedTeamId, initialKit) { mutableLongStateOf(initialKit.primaryHex) }
                    var secondaryHex by remember(selectedTeamId, initialKit) { mutableLongStateOf(initialKit.secondaryHex) }
                    var trimHex by remember(selectedTeamId, initialKit) { mutableLongStateOf(initialKit.trimHex) }
                    var pattern by remember(selectedTeamId, initialKit) { mutableStateOf(initialKit.pattern) }

                    val previewKit = JerseyKit(
                        primaryHex = primaryHex,
                        secondaryHex = secondaryHex,
                        trimHex = trimHex,
                        numberHex = if (primaryHex == 0xFFFACC15L || primaryHex == 0xFFFFFFFFL) 0xFF0F172AL else 0xFFFFFFFFL,
                        pattern = pattern,
                        sponsorTag = targetTeam.shortCode
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(18.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("SELECT TEAM TO CUSTOMIZE", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(RealCricketDatabase.allTeams) { t ->
                                val active = t.id == selectedTeamId
                                Text(
                                    text = t.shortCode,
                                    color = if (active) Color(0xFF060A13) else Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (active) StadiumPalette.BroadcastGold else StadiumPalette.CardElevated).clickable { selectedTeamId = t.id }.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Live Jersey Preview
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF070C17)).padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            CricketJerseyView(previewKit, 18, teamCode = targetTeam.shortCode, size = 96.dp)
                            CricketJerseyView(previewKit, 18, playerLastName = "CAPTAIN", size = 96.dp, showBackName = true)
                        }

                        ColorSwatchRow("PRIMARY FABRIC COLOR", primaryHex) { primaryHex = it }
                        ColorSwatchRow("SECONDARY GRADIENT COLOR", secondaryHex) { secondaryHex = it }
                        ColorSwatchRow("COLLAR & STRIPE TRIM", trimHex) { trimHex = it }

                        Text("JERSEY PATTERN STYLE", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(JerseyPattern.entries) { pat ->
                                val active = pattern == pat
                                Text(
                                    text = pat.name.replace("_", " "),
                                    color = if (active) Color(0xFF060A13) else Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (active) StadiumPalette.ElectricBlue else StadiumPalette.CardElevated).clickable { pattern = pat }.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onUpdate(MatchEngine.saveCustomKit(state, selectedTeamId, previewKit))
                                    statusBanner = "Saved custom ${targetTeam.shortCode} kit live across all matches!"
                                },
                                modifier = Modifier.weight(1.4f),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                            ) { Text("SAVE KIT", fontWeight = FontWeight.Black) }
                            OutlinedButton(
                                onClick = {
                                    onUpdate(MatchEngine.resetCustomKit(state, selectedTeamId))
                                    statusBanner = "Reset ${targetTeam.shortCode} kit to official colors."
                                },
                                modifier = Modifier.weight(0.9f)
                            ) { Text("RESET", color = StadiumPalette.LiveRed, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            // ==================== TAB 2: IN-APP PLAYER STAT EDITOR ====================
            1 -> {
                item {
                    val squad = MatchEngine.activeBattingOrder(state)
                    var selectedPlayerId by remember(squad) { mutableStateOf(squad.first().id) }
                    val player = squad.firstOrNull { it.id == selectedPlayerId } ?: squad.first()

                    var pName by remember(player.id) { mutableStateOf(player.name) }
                    var pNum by remember(player.id) { mutableStateOf(player.jerseyNumber.toString()) }
                    var pBat by remember(player.id) { mutableIntStateOf(player.batting) }
                    var pBwl by remember(player.id) { mutableIntStateOf(player.bowling) }
                    var pFld by remember(player.id) { mutableIntStateOf(player.fielding) }

                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(18.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("SELECT SQUAD PLAYER TO EDIT", color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(squad) { pl ->
                                val active = pl.id == selectedPlayerId
                                Text(
                                    text = "${pl.name.substringAfterLast(" ")} #${pl.jerseyNumber}",
                                    color = if (active) Color(0xFF060A13) else Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (active) StadiumPalette.StadiumEmerald else StadiumPalette.CardElevated).clickable { selectedPlayerId = pl.id }.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = pName,
                                onValueChange = { pName = it },
                                label = { Text("Player Name") },
                                singleLine = true,
                                modifier = Modifier.weight(2f)
                            )
                            OutlinedTextField(
                                value = pNum,
                                onValueChange = { pNum = it.filter { c -> c.isDigit() }.take(3) },
                                label = { Text("#") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                        }

                        StatStepperRow("Batting Rating", pBat, StadiumPalette.StadiumEmerald) { pBat = it }
                        StatStepperRow("Bowling Rating", pBwl, StadiumPalette.ElectricBlue) { pBwl = it }
                        StatStepperRow("Fielding Rating", pFld, StadiumPalette.BroadcastGold) { pFld = it }

                        Button(
                            onClick = {
                                val updated = player.copy(
                                    name = pName.trim().ifEmpty { player.name },
                                    jerseyNumber = (pNum.toIntOrNull() ?: player.jerseyNumber).coerceIn(1, 999),
                                    batting = pBat.coerceIn(15, 99),
                                    bowling = pBwl.coerceIn(15, 99),
                                    fielding = pFld.coerceIn(15, 99)
                                )
                                onUpdate(MatchEngine.saveEditedPlayer(state, updated))
                                statusBanner = "Saved ${updated.name} (BAT ${updated.batting} / BWL ${updated.bowling} / FLD ${updated.fielding})!"
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                        ) { Text("SAVE PLAYER EDITS", fontWeight = FontWeight.Black) }
                    }
                }
            }

            // ==================== TAB 3: JSON EXPORT / IMPORT & BACKUP SLOT ====================
            else -> {
                item {
                    var importText by remember { mutableStateOf("") }
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(StadiumPalette.CardSurface).border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(18.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("LOCAL BACKUP SLOT PROTECTION", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onSaveBackup()
                                    statusBanner = "Career backup saved safely to Backup Slot!"
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.StadiumEmerald)
                            ) { Text("SAVE BACKUP", fontSize = 11.sp, fontWeight = FontWeight.Black) }
                            OutlinedButton(
                                onClick = {
                                    statusBanner = if (onRestoreBackup()) "Backup Slot restored successfully!" else "No backup slot found yet."
                                },
                                enabled = hasBackup,
                                modifier = Modifier.weight(1f)
                            ) { Text("RESTORE", color = StadiumPalette.BroadcastGold, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text("PORTABLE CLOUD JSON EXPORT", color = StadiumPalette.ElectricBlue, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val json = onExportJson()
                                    clipboard.setText(AnnotatedString(json))
                                    statusBanner = "Copied full Career JSON (${json.length} chars) to Clipboard!"
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.ElectricBlue, contentColor = Color(0xFF060A13))
                            ) { Text("COPY JSON", fontSize = 11.sp, fontWeight = FontWeight.Black) }
                            Button(
                                onClick = {
                                    val json = onExportJson()
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        putExtra(Intent.EXTRA_TEXT, json)
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Save Career JSON Backup"))
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.CardElevated)
                            ) { Text("SHARE FILE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black) }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text("IMPORT CAREER JSON", color = StadiumPalette.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        OutlinedTextField(
                            value = importText,
                            onValueChange = { importText = it },
                            label = { Text("Paste exported JSON here") },
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val ok = onImportJson(importText)
                                statusBanner = if (ok) "Career JSON imported & restored successfully!" else "Invalid JSON backup string. Please check and retry."
                                if (ok) importText = ""
                            },
                            enabled = importText.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
                        ) { Text("RESTORE FROM JSON", fontWeight = FontWeight.Black) }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ColorSwatchRow(label: String, selectedHex: Long, onPick: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = StadiumPalette.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(StudioColors) { hex ->
                val active = hex == selectedHex
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(if (active) 3.dp else 1.dp, if (active) StadiumPalette.BroadcastGold else Color.White.copy(alpha = 0.3f), CircleShape)
                        .clickable { onPick(hex) }
                )
            }
        }
    }
}

@Composable
private fun StatStepperRow(label: String, value: Int, color: Color, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            StepChip("-5") { onChange((value - 5).coerceIn(15, 99)) }
            StepChip("-1") { onChange((value - 1).coerceIn(15, 99)) }
            Text("$value", color = color, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Clip)
            StepChip("+1") { onChange((value + 1).coerceIn(15, 99)) }
            StepChip("+5") { onChange((value + 5).coerceIn(15, 99)) }
        }
    }
}

@Composable
private fun StepChip(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Black,
        modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(StadiumPalette.CardElevated).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 4.dp)
    )
}
