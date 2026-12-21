package com.cricketmanager.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cricketmanager.model.FallOfWicket
import com.cricketmanager.model.OverSummary
import com.cricketmanager.ui.theme.StadiumPalette

@Composable
fun MatchAnalyticsPanel(
    overHistoryInn1: List<OverSummary>,
    overHistoryInn2: List<OverSummary>,
    currentInningsOvers: List<OverSummary>,
    partnershipRuns: Int,
    partnershipBalls: Int,
    fallOfWickets: List<FallOfWicket>,
    homeColor: Color,
    awayColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StadiumPalette.CardSurface)
            .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Partnership Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "CURRENT PARTNERSHIP",
                color = StadiumPalette.BroadcastGold,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                text = "$partnershipRuns runs ($partnershipBalls balls)",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Worm Run-Comparison Line Graph
        Text("WORM GRAPH (INN 1 vs INN 2)", color = StadiumPalette.ElectricBlue, fontSize = 9.sp, fontWeight = FontWeight.Black)
        val allPoints = overHistoryInn1 + overHistoryInn2
        val maxRuns = (allPoints.maxOfOrNull { it.cumulativeRuns } ?: 40).coerceAtLeast(20)
        val maxOvers = (maxOf(overHistoryInn1.size, overHistoryInn2.size)).coerceAtLeast(5)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF070C17))
                .padding(8.dp)
        ) {
            val w = size.width
            val h = size.height
            if (w < 2f || h < 2f) return@Canvas

            // Subtle horizontal grid
            for (g in 1..3) {
                val gy = h * (g / 4f)
                drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
            }

            fun drawWorm(series: List<OverSummary>, lineColor: Color) {
                if (series.isEmpty()) return
                val path = Path().apply { moveTo(0f, h) }
                series.forEach { ov ->
                    val x = (ov.overNumber.toFloat() / maxOvers) * w
                    val y = h - (ov.cumulativeRuns.toFloat() / maxRuns) * h
                    path.lineTo(x, y)
                }
                drawPath(path, lineColor, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
                series.filter { it.wicketsInOver > 0 }.forEach { ov ->
                    val x = (ov.overNumber.toFloat() / maxOvers) * w
                    val y = h - (ov.cumulativeRuns.toFloat() / maxRuns) * h
                    drawCircle(StadiumPalette.LiveRed, radius = 4.2f, center = Offset(x, y))
                }
            }

            drawWorm(overHistoryInn1, StadiumPalette.BroadcastGold)
            drawWorm(overHistoryInn2, StadiumPalette.ElectricBlue)
        }

        // Manhattan Runs-Per-Over Bar Chart
        Text("MANHATTAN (RUNS / OVER • RED DOT = WICKET)", color = StadiumPalette.NeonTurf, fontSize = 9.sp, fontWeight = FontWeight.Black)
        val bars = if (currentInningsOvers.isNotEmpty()) currentInningsOvers else overHistoryInn1
        val maxOverRuns = (bars.maxOfOrNull { it.runsInOver } ?: 12).coerceAtLeast(10)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF070C17))
                .padding(8.dp)
        ) {
            if (bars.isEmpty()) {
                Text("Complete an over to plot Manhattan bars!", color = StadiumPalette.TextMuted, fontSize = 10.sp)
            } else {
                Canvas(modifier = Modifier.fillMaxWidth().height(66.dp)) {
                    val w = size.width
                    val h = size.height
                    if (w < 2f || h < 2f) return@Canvas
                    val count = bars.size.coerceAtLeast(1)
                    val slotW = w / count
                    val barW = (slotW * 0.66f).coerceIn(8f, 34f)
                    bars.forEachIndexed { idx, ov ->
                        val ratio = (ov.runsInOver.toFloat() / maxOverRuns).coerceIn(0.06f, 1f)
                        val bh = ratio * (h - 10f)
                        val bx = idx * slotW + (slotW - barW) / 2f
                        val by = h - bh
                        val barColor = when {
                            ov.runsInOver >= 14 -> StadiumPalette.BroadcastGold
                            ov.runsInOver >= 9 -> homeColor
                            else -> awayColor
                        }
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(bx, by),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                        if (ov.wicketsInOver > 0) {
                            drawCircle(StadiumPalette.LiveRed, radius = 4f, center = Offset(bx + barW / 2f, (by - 5f).coerceAtLeast(4f)))
                        }
                    }
                }
            }
        }

        // Fall of Wickets Chips
        if (fallOfWickets.isNotEmpty()) {
            Text("FALL OF WICKETS", color = StadiumPalette.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Black)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(fallOfWickets) { fw ->
                    Text(
                        text = "${fw.wicketNumber}-${fw.runs} (${fw.batterName.substringAfterLast(" ")}, ${fw.overText})",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF28121A))
                            .border(1.dp, StadiumPalette.LiveRed.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
