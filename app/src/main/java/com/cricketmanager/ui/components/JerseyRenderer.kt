package com.cricketmanager.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cricketmanager.model.JerseyKit
import com.cricketmanager.model.JerseyPattern

@Composable
fun CricketJerseyView(
    kit: JerseyKit,
    jerseyNumber: Int,
    playerLastName: String = "",
    teamCode: String = "",
    size: Dp = 74.dp,
    showBackName: Boolean = false
) {
    val primary = Color(kit.primaryHex)
    val secondary = Color(kit.secondaryHex)
    val trim = Color(kit.trimHex)
    val numColor = Color(kit.numberHex)

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = this.size.width
            val h = this.size.height

            val bodyPath = Path().apply {
                moveTo(w * 0.32f, h * 0.12f)
                lineTo(w * 0.14f, h * 0.22f)
                lineTo(w * 0.04f, h * 0.44f)
                lineTo(w * 0.19f, h * 0.50f)
                lineTo(w * 0.25f, h * 0.38f)
                lineTo(w * 0.24f, h * 0.92f)
                lineTo(w * 0.76f, h * 0.92f)
                lineTo(w * 0.75f, h * 0.38f)
                lineTo(w * 0.81f, h * 0.50f)
                lineTo(w * 0.96f, h * 0.44f)
                lineTo(w * 0.86f, h * 0.22f)
                lineTo(w * 0.68f, h * 0.12f)
                quadraticTo(w * 0.50f, h * 0.23f, w * 0.32f, h * 0.12f)
                close()
            }

            // Realistic fabric gradient fill
            drawPath(
                path = bodyPath,
                brush = Brush.verticalGradient(
                    colors = listOf(primary, primary, secondary),
                    startY = 0f,
                    endY = h
                )
            )

            // Pattern overlays authentic to each franchise/national jersey
            when (kit.pattern) {
                JerseyPattern.ROYAL_CHEVRON -> {
                    val chevron = Path().apply {
                        moveTo(w * 0.24f, h * 0.36f)
                        lineTo(w * 0.50f, h * 0.54f)
                        lineTo(w * 0.76f, h * 0.36f)
                        lineTo(w * 0.76f, h * 0.52f)
                        lineTo(w * 0.50f, h * 0.70f)
                        lineTo(w * 0.24f, h * 0.52f)
                        close()
                    }
                    drawPath(chevron, color = secondary.copy(alpha = 0.72f))
                    drawLine(trim, Offset(w * 0.24f, h * 0.36f), Offset(w * 0.50f, h * 0.54f), strokeWidth = w * 0.03f)
                    drawLine(trim, Offset(w * 0.76f, h * 0.36f), Offset(w * 0.50f, h * 0.54f), strokeWidth = w * 0.03f)
                }
                JerseyPattern.GOLD_STRIPES -> {
                    for (i in 0..2) {
                        val y = h * (0.28f + i * 0.11f)
                        drawLine(trim.copy(alpha = 0.85f), Offset(w * 0.25f, y), Offset(w * 0.38f, y + h * 0.06f), strokeWidth = w * 0.025f, cap = StrokeCap.Round)
                        drawLine(trim.copy(alpha = 0.85f), Offset(w * 0.75f, y), Offset(w * 0.62f, y + h * 0.06f), strokeWidth = w * 0.025f, cap = StrokeCap.Round)
                    }
                }
                JerseyPattern.FLAME_DIAGONAL -> {
                    val slash = Path().apply {
                        moveTo(w * 0.24f, h * 0.76f)
                        lineTo(w * 0.76f, h * 0.34f)
                        lineTo(w * 0.76f, h * 0.55f)
                        lineTo(w * 0.24f, h * 0.92f)
                        close()
                    }
                    drawPath(slash, color = secondary.copy(alpha = 0.75f))
                }
                JerseyPattern.CLASSIC_BAND -> {
                    drawLine(trim, Offset(w * 0.24f, h * 0.34f), Offset(w * 0.76f, h * 0.34f), strokeWidth = h * 0.065f)
                    drawLine(secondary.copy(alpha = 0.7f), Offset(w * 0.24f, h * 0.42f), Offset(w * 0.76f, h * 0.42f), strokeWidth = h * 0.035f)
                }
                JerseyPattern.LIGHTNING_V -> {
                    drawLine(trim, Offset(w * 0.30f, h * 0.16f), Offset(w * 0.50f, h * 0.42f), strokeWidth = w * 0.04f)
                    drawLine(trim, Offset(w * 0.70f, h * 0.16f), Offset(w * 0.50f, h * 0.42f), strokeWidth = w * 0.04f)
                }
                JerseyPattern.ROYAL_SASH -> {
                    val sash = Path().apply {
                        moveTo(w * 0.24f, h * 0.28f)
                        lineTo(w * 0.76f, h * 0.74f)
                        lineTo(w * 0.76f, h * 0.90f)
                        lineTo(w * 0.24f, h * 0.44f)
                        close()
                    }
                    drawPath(sash, color = secondary.copy(alpha = 0.65f))
                }
                JerseyPattern.TIGER_SLASH -> {
                    for (i in 0..3) {
                        val y = h * (0.28f + i * 0.13f)
                        drawLine(trim.copy(alpha = 0.48f), Offset(w * 0.25f, y), Offset(w * 0.75f, y - h * 0.06f), strokeWidth = w * 0.025f)
                    }
                }
                JerseyPattern.STAR_PANEL -> {
                    drawLine(trim, Offset(w * 0.28f, h * 0.22f), Offset(w * 0.28f, h * 0.90f), strokeWidth = w * 0.035f)
                    drawLine(trim, Offset(w * 0.72f, h * 0.22f), Offset(w * 0.72f, h * 0.90f), strokeWidth = w * 0.035f)
                }
            }

            // Sleeve cuff trims
            drawLine(trim, Offset(w * 0.04f, h * 0.44f), Offset(w * 0.19f, h * 0.50f), strokeWidth = w * 0.032f)
            drawLine(trim, Offset(w * 0.96f, h * 0.44f), Offset(w * 0.81f, h * 0.50f), strokeWidth = w * 0.032f)

            // V-neck collar trim
            val collar = Path().apply {
                moveTo(w * 0.32f, h * 0.12f)
                quadraticTo(w * 0.50f, h * 0.25f, w * 0.68f, h * 0.12f)
            }
            drawPath(collar, color = trim, style = Stroke(width = w * 0.038f))

            // Subtle outline + chest sheen
            drawPath(bodyPath, color = Color.White.copy(alpha = 0.22f), style = Stroke(width = 1.6f))
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = size * 0.14f)
        ) {
            if (showBackName && playerLastName.isNotBlank()) {
                Text(
                    text = playerLastName.uppercase(),
                    color = numColor,
                    fontSize = (size.value * 0.115f).coerceIn(7f, 13f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (teamCode.isNotBlank()) {
                Text(
                    text = teamCode,
                    color = numColor.copy(alpha = 0.88f),
                    fontSize = (size.value * 0.12f).coerceIn(7f, 12f).sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }
            Text(
                text = jerseyNumber.toString(),
                color = numColor,
                fontSize = (size.value * 0.26f).coerceIn(13f, 34f).sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}
