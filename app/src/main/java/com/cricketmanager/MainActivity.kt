package com.cricketmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cricketmanager.data.SaveRepository
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.model.GameState
import com.cricketmanager.model.ShotAggression

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = SaveRepository(this)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF22C55E))) {
                CricketManagerApp(repo)
            }
        }
    }
}

@Composable
private fun CricketManagerApp(repo: SaveRepository) {
    var gameState by remember { mutableStateOf(repo.load()) }
    var selectedTab by remember { mutableIntStateOf(0) }

    fun updateState(next: GameState) {
        gameState = next
        repo.save(next)
    }

    Scaffold(
        topBar = {
            Surface(color = Color(0xFF0F172A), tonalElevation = 4.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = gameState.franchise.name,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Season ${gameState.season} • Purse ₹${gameState.franchise.purseLakhs}L • Record ${gameState.wins}W/${gameState.matchesPlayed}M",
                        fontSize = 13.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar {
                val tabs = listOf("Match", "Career", "Franchise")
                tabs.forEachIndexed { index, title ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Text(title.take(1), fontWeight = FontWeight.Bold) },
                        label = { Text(title) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            when (selectedTab) {
                0 -> MatchCenterTab(gameState, ::updateState)
                1 -> CareerTab(gameState, ::updateState)
                else -> FranchiseTab(gameState) { updateState(repo.reset()) }
            }
        }
    }
}

@Composable
private fun MatchCenterTab(state: GameState, onUpdate: (GameState) -> Unit) {
    val match = state.activeMatch
    val runsNeeded = (match.target - match.runs).coerceAtLeast(0)
    val ballsLeft = (match.maxOvers * 6 - match.ballsBowled).coerceAtLeast(0)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("vs ${match.opponentName} (${match.pitch.label})", fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${match.runs}/${match.wickets} (${match.oversDisplay} / ${match.maxOvers}.0 ov)",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (match.isFinished) match.resultText else "Need $runsNeeded runs off $ballsLeft balls",
                    color = if (match.isFinished) Color(0xFF22C55E) else Color(0xFFFBBF24),
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (match.isFinished) {
            Button(
                onClick = { onUpdate(state.copy(activeMatch = MatchEngine.createFreshMatch())) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Start Next Match")
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShotAggression.entries.forEach { mode ->
                    Button(
                        onClick = { onUpdate(MatchEngine.playNextBall(state, mode)) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(mode.label, fontSize = 13.sp)
                    }
                }
            }
        }

        Text("Live Commentary", fontWeight = FontWeight.Bold, fontSize = 15.sp)

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(match.log) { event ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (event.isWicket) "W" else "${event.runsScored}",
                            fontWeight = FontWeight.ExtraBold,
                            color = if (event.isWicket) Color(0xFFEF4444) else Color(0xFF22C55E),
                            fontSize = 18.sp
                        )
                        Column {
                            Text("Over ${event.overText}", fontSize = 11.sp, color = Color(0xFF94A3B8))
                            Text(event.commentary, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CareerTab(state: GameState, onUpdate: (GameState) -> Unit) {
    val p = state.careerPlayer
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${p.name} (${p.role.label})", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Age: ${p.age} • Career Runs: ${p.careerRuns} • Wickets: ${p.careerWickets}")
                Text("Batting Rating: ${p.batting}/99")
                Text("Bowling Rating: ${p.bowling}/99")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { onUpdate(MatchEngine.trainSkill(state, trainBatting = true)) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Train Batting (₹25L)")
            }
            Button(
                onClick = { onUpdate(MatchEngine.trainSkill(state, trainBatting = false)) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Train Bowling (₹25L)")
            }
        }
    }
}

@Composable
private fun FranchiseTab(state: GameState, onReset: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(state.franchise.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Remaining Purse: ₹${state.franchise.purseLakhs} Lakhs")
                Text("Fan Base: ${state.franchise.fanBase}")
            }
        }
        Text("Active Squad", fontWeight = FontWeight.Bold)
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.franchise.squad) { player ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(player.name, fontWeight = FontWeight.SemiBold)
                            Text(player.role.label, fontSize = 12.sp, color = Color(0xFF94A3B8))
                        }
                        Text("BAT ${player.batting} | BWL ${player.bowling}", fontSize = 13.sp)
                    }
                }
            }
        }
        OutlinedButton(onClick = onReset, modifier = Modifier.fillMaxWidth()) {
            Text("Reset Save Data")
        }
    }
}
