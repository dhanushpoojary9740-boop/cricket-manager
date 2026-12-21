package com.cricketmanager

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cricketmanager.audio.StadiumAudioEngine
import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.data.SaveRepository
import com.cricketmanager.model.GameState
import com.cricketmanager.ui.screens.CareerScreen
import com.cricketmanager.ui.screens.FranchiseAuctionScreen
import com.cricketmanager.ui.screens.MatchCenterScreen
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.ui.screens.StudioEditorScreen
import com.cricketmanager.ui.screens.TournamentScreen
import com.cricketmanager.ui.theme.StadiumPalette
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val activeRefreshHz = unlockHighRefreshRate()
        val repo = SaveRepository(this)
        val audioEngine = StadiumAudioEngine(applicationContext)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = StadiumPalette.BroadcastGold,
                    secondary = StadiumPalette.StadiumEmerald,
                    background = StadiumPalette.DeepObsidian,
                    surface = StadiumPalette.CardSurface
                )
            ) {
                CricketProApp(
                    repo = repo,
                    audioEngine = audioEngine,
                    activeRefreshHz = activeRefreshHz
                )
            }
        }
    }

    private fun unlockHighRefreshRate(): Int {
        var detectedHz = 90
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val modes = display?.supportedModes ?: return@runCatching
                val preferredMode = modes.filter { it.refreshRate >= 89f }
                    .maxByOrNull { it.refreshRate }
                    ?: modes.maxByOrNull { it.refreshRate }

                if (preferredMode != null) {
                    val params = window.attributes
                    params.preferredDisplayModeId = preferredMode.modeId
                    window.attributes = params
                    detectedHz = preferredMode.refreshRate.toInt()
                }
            }
        }
        return detectedHz
    }
}

@Composable
private fun CricketProApp(
    repo: SaveRepository,
    audioEngine: StadiumAudioEngine,
    activeRefreshHz: Int
) {
    var gameState by remember { mutableStateOf(repo.load()) }
    var selectedTab by remember { mutableIntStateOf(0) }

    fun updateState(next: GameState) {
        gameState = next
        repo.save(next)
    }

    val activeClub = RealCricketDatabase.getTeamById(gameState.selectedTeamId)
    val activeKit = MatchEngine.resolveTeamKit(gameState, activeClub.id)

    Scaffold(
        containerColor = StadiumPalette.DeepObsidian,
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A1120))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = activeClub.name,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "${gameState.activeLeague.seasonLabel} • S${gameState.seasonNumber} • ₹${String.format(Locale.US, "%.1f", gameState.purseCrores)} Cr • ${gameState.wins}W/${gameState.matchesPlayed}M",
                            color = StadiumPalette.TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(activeKit.primaryHex).copy(alpha = 0.28f))
                            .border(1.dp, Color(activeKit.trimHex), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = activeClub.shortCode,
                            color = StadiumPalette.BroadcastGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF0A1120),
                tonalElevation = 8.dp
            ) {
                val tabs = listOf(
                    "LIVE" to "Match",
                    "CUP" to "Season",
                    "BID" to "Auction",
                    "EDIT" to "Studio",
                    "PRO" to "Career"
                )
                tabs.forEachIndexed { index, (badge, title) ->
                    val isSelected = selectedTab == index
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { selectedTab = index },
                        icon = {
                            Text(
                                text = badge,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isSelected) Color(0xFF060A13) else StadiumPalette.TextMuted
                            )
                        },
                        label = {
                            Text(
                                text = title,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFF060A13),
                            selectedTextColor = StadiumPalette.BroadcastGold,
                            indicatorColor = StadiumPalette.BroadcastGold,
                            unselectedTextColor = StadiumPalette.TextMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(StadiumPalette.BackgroundBrush)
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            when (selectedTab) {
                0 -> MatchCenterScreen(
                    state = gameState,
                    activeRefreshHz = activeRefreshHz,
                    onUpdate = ::updateState,
                    onBallPlayed = { runs, isWicket, wonFinal ->
                        audioEngine.playBallOutcome(
                            runs = runs,
                            isWicket = isWicket,
                            soundEnabled = gameState.soundEnabled,
                            hapticsEnabled = gameState.hapticsEnabled
                        )
                        if (wonFinal) {
                            audioEngine.playTrophyFanfare(
                                soundEnabled = gameState.soundEnabled,
                                hapticsEnabled = gameState.hapticsEnabled
                            )
                        }
                    }
                )
                1 -> TournamentScreen(
                    state = gameState,
                    onUpdate = ::updateState,
                    onJumpToMatch = { selectedTab = 0 }
                )
                2 -> FranchiseAuctionScreen(
                    state = gameState,
                    onUpdate = ::updateState,
                    onGavelSound = { isSold ->
                        audioEngine.playGavelSlam(
                            soundEnabled = gameState.soundEnabled,
                            hapticsEnabled = gameState.hapticsEnabled,
                            isSold = isSold
                        )
                    },
                    onReset = { updateState(repo.reset()) }
                )
                3 -> StudioEditorScreen(
                    state = gameState,
                    hasBackup = repo.hasBackupSlot(),
                    onExportJson = { repo.exportJson(gameState) },
                    onImportJson = { raw ->
                        val restored = repo.importJson(raw)
                        if (restored != null) {
                            gameState = restored
                            true
                        } else false
                    },
                    onSaveBackup = { repo.saveBackupSlot(gameState) },
                    onRestoreBackup = {
                        val restored = repo.loadBackupSlot()
                        if (restored != null) {
                            gameState = restored
                            true
                        } else false
                    },
                    onUpdate = ::updateState
                )
                else -> CareerScreen(gameState, ::updateState)
            }
        }
    }
}
