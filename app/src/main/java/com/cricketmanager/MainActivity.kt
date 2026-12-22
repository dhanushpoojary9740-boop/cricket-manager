package com.cricketmanager

import android.content.Context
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cricketmanager.audio.StadiumAudioEngine
import com.cricketmanager.data.RealCricketDatabase
import com.cricketmanager.data.SaveRepository
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.model.GameState
import com.cricketmanager.ui.screens.CareerScreen
import com.cricketmanager.ui.screens.FranchiseAuctionScreen
import com.cricketmanager.ui.screens.MatchCenterScreen
import com.cricketmanager.ui.screens.StudioEditorScreen
import com.cricketmanager.ui.screens.TournamentScreen
import com.cricketmanager.ui.theme.StadiumPalette
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installCrashRecorder()
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }

        val activeRefreshHz = unlockHighRefreshRate()
        val diagPrefs = getSharedPreferences("cricket_manager_diag", Context.MODE_PRIVATE)
        val previousCrash = diagPrefs.getString("last_crash_trace", null)

        val repo = SaveRepository(this)
        val initialState = runCatching { repo.load() }.getOrElse { MatchEngine.createNewGame() }
        val audioEngine = runCatching { StadiumAudioEngine(applicationContext) }.getOrNull()

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = StadiumPalette.BroadcastGold,
                    secondary = StadiumPalette.StadiumEmerald,
                    background = StadiumPalette.DeepObsidian,
                    surface = StadiumPalette.CardSurface
                )
            ) {
                var pendingCrash by remember { mutableStateOf(previousCrash) }
                if (!pendingCrash.isNullOrBlank()) {
                    CrashDiagnosticScreen(
                        trace = pendingCrash.orEmpty(),
                        onDismiss = {
                            diagPrefs.edit().remove("last_crash_trace").apply()
                            pendingCrash = null
                        },
                        onResetAndOpen = {
                            diagPrefs.edit().remove("last_crash_trace").apply()
                            repo.reset()
                            pendingCrash = null
                        }
                    )
                } else {
                    CricketProApp(
                        repo = repo,
                        initialState = initialState,
                        audioEngine = audioEngine,
                        activeRefreshHz = activeRefreshHz
                    )
                }
            }
        }
    }

    private fun installCrashRecorder() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val shortTrace = sw.toString().lines().take(26).joinToString("\n")
                getSharedPreferences("cricket_manager_diag", Context.MODE_PRIVATE)
                    .edit()
                    .putString("last_crash_trace", shortTrace)
                    .commit()
            }
            previousHandler?.uncaughtException(thread, throwable)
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
private fun CrashDiagnosticScreen(
    trace: String,
    onDismiss: () -> Unit,
    onResetAndOpen: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StadiumPalette.DeepObsidian)
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Previous Crash Detected",
            color = StadiumPalette.LiveRed,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            text = "Old save data from an earlier build may have triggered this error. Copy the log below if needed, then reset save or continue.",
            color = StadiumPalette.TextMuted,
            fontSize = 12.sp
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0B1220))
                .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp))
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            Text(
                text = trace,
                color = Color(0xFFFCA5A5),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { clipboard.setText(AnnotatedString(trace)) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.ElectricBlue, contentColor = Color(0xFF060A13))
            ) {
                Text("COPY LOG", fontWeight = FontWeight.Black, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            ) {
                Text("CONTINUE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
        Button(
            onClick = onResetAndOpen,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = StadiumPalette.BroadcastGold, contentColor = Color(0xFF060A13))
        ) {
            Text("RESET SAVE & OPEN GAME", fontWeight = FontWeight.Black)
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun CricketProApp(
    repo: SaveRepository,
    initialState: GameState,
    audioEngine: StadiumAudioEngine?,
    activeRefreshHz: Int
) {
    var gameState by remember { mutableStateOf(initialState) }
    var selectedTab by remember { mutableIntStateOf(0) }

    fun updateState(next: GameState) {
        val prev = gameState
        gameState = next
        repo.save(next)
        val ev = next.activeMatch.lastEvent
        if (ev != null && next.activeMatch.animationSeq != prev.activeMatch.animationSeq) {
            repo.recordBallLogged(
                matchRef = "S${next.seasonNumber}_${next.activeMatch.homeTeamId}_${next.activeMatch.awayTeamId}",
                ev = ev
            )
        }
        if (!prev.activeMatch.isFinished && next.activeMatch.isFinished) {
            repo.recordMatchCompleted(next)
        }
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
                            text = "Coach ${gameState.coach.name.substringAfterLast(" ")} • Board ${gameState.coach.boardConfidence}% • ₹${String.format(Locale.US, "%.1f", gameState.purseCrores)}Cr • ${gameState.wins}W/${gameState.matchesPlayed}M",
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
                    "XI" to "Squad",
                    "EDIT" to "Studio",
                    "BOSS" to "Coach"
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
                        audioEngine?.playBallOutcome(
                            runs = runs,
                            isWicket = isWicket,
                            soundEnabled = gameState.soundEnabled,
                            hapticsEnabled = gameState.hapticsEnabled
                        )
                        if (wonFinal) {
                            audioEngine?.playTrophyFanfare(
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
                        audioEngine?.playGavelSlam(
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
                else -> CareerScreen(
                    state = gameState,
                    matchHistory = remember(gameState.matchesPlayed, selectedTab) { repo.recentHistory(10) },
                    archivedMatchesCount = remember(gameState.matchesPlayed, selectedTab) { repo.archivedMatchCount() },
                    loggedBallsCount = remember(gameState.activeMatch.animationSeq, selectedTab) { repo.loggedBallCount() },
                    onUpdate = ::updateState
                )
            }
        }
    }
}
