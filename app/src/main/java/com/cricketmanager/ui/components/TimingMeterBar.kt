package com.cricketmanager.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cricketmanager.engine.MatchEngine
import com.cricketmanager.ui.theme.StadiumPalette
import kotlin.math.abs

@Composable
fun TimingMeterBar(
    title: String,
    actionButtonLabel: String,
    speedMultiplier: Float,
    accentColor: Color,
    enabled: Boolean,
    onTrigger: (Float) -> Unit
) {
    // 90fps / 120fps smooth triangle wave oscillator (0f -> 1f -> 0f)
    var phase by remember { mutableFloatStateOf(0.25f) }
    var lastLockedGrade by remember { mutableStateOf("") }

    LaunchedEffect(enabled, speedMultiplier) {
        if (!enabled) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phase = (phase + dt * 1.15f * speedMultiplier) % 2f
                }
                lastNanos = now
            }
        }
    }

    val cursorPos = if (phase <= 1f) phase else 2f - phase

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StadiumPalette.CardSurface)
            .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = StadiumPalette.BroadcastGold,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp
            )
            if (lastLockedGrade.isNotEmpty()) {
                val gradeColor = when {
                    lastLockedGrade.contains("PERFECT") -> StadiumPalette.BroadcastGold
                    lastLockedGrade.contains("GOOD") -> StadiumPalette.NeonTurf
                    else -> StadiumPalette.LiveRed
                }
                Text(
                    text = lastLockedGrade,
                    color = gradeColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }

        // Live 90fps Timing Track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF060A13))
                .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(12.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w < 16f || h < 4f) return@Canvas

                // Outer edge (Red) -> Early/Late (Amber) -> Good (Emerald) -> Center Sweet Spot (Gold)
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        0.00f to Color(0xFF991B1B),
                        0.18f to Color(0xFFD97706),
                        0.32f to Color(0xFF10B981),
                        0.44f to Color(0xFFF5C451),
                        0.50f to Color(0xFFFEF08A),
                        0.56f to Color(0xFFF5C451),
                        0.68f to Color(0xFF10B981),
                        0.82f to Color(0xFFD97706),
                        1.00f to Color(0xFF991B1B)
                    ),
                    cornerRadius = CornerRadius(10f, 10f)
                )

                // Sweet-spot bracket markers
                val sweetLeft = w * 0.415f
                val sweetRight = w * 0.585f
                drawLine(Color.White.copy(alpha = 0.7f), Offset(sweetLeft, 0f), Offset(sweetLeft, h), strokeWidth = 2f)
                drawLine(Color.White.copy(alpha = 0.7f), Offset(sweetRight, 0f), Offset(sweetRight, h), strokeWidth = 2f)

                // Moving cursor bar with glow
                val cx = (cursorPos * w).coerceIn(8f, w - 8f)
                val inSweetSpot = abs(cursorPos - 0.5f) <= 0.085f
                drawRoundRect(
                    color = if (inSweetSpot) Color.White else Color(0xFFE2E8F0),
                    topLeft = Offset(cx - 4.5f, 2f),
                    size = Size(9f, h - 4f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }

        Button(
            onClick = {
                val grade = MatchEngine.evaluateTiming(cursorPos)
                lastLockedGrade = grade.label
                onTrigger(cursorPos)
            },
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accentColor)
        ) {
            Text(
                text = actionButtonLabel,
                color = if (accentColor == StadiumPalette.BroadcastGold) Color(0xFF060A13) else Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp
            )
        }
    }
}
