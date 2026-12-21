package com.cricketmanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cricketmanager.model.BallEvent
import com.cricketmanager.model.HawkEyeDelivery
import com.cricketmanager.model.JerseyKit
import com.cricketmanager.model.WagonShot
import com.cricketmanager.ui.theme.StadiumPalette
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class SparkParticle(
    val angleRad: Float,
    val speed: Float,
    val radius: Float,
    val color: Color
)

@Composable
fun LivePitchArena(
    lastEvent: BallEvent?,
    animationSeq: Long,
    wagonShots: List<WagonShot>,
    hawkEyeHistory: List<HawkEyeDelivery>,
    battingKit: JerseyKit,
    bowlingKit: JerseyKit,
    stadiumLabel: String,
    activeRefreshHz: Int,
    modifier: Modifier = Modifier
) {
    var ambientPhase by remember { mutableFloatStateOf(0f) }
    var ballProgress by remember { mutableFloatStateOf(1f) }
    var showBanner by remember { mutableStateOf(false) }
    var hawkEyeMode by remember { mutableStateOf(false) }

    val particles = remember(animationSeq) {
        val burstColor = when {
            lastEvent == null -> StadiumPalette.BroadcastGold
            lastEvent.isWicket -> StadiumPalette.LiveRed
            lastEvent.runsScored == 6 -> StadiumPalette.BroadcastGold
            lastEvent.runsScored == 4 -> StadiumPalette.StadiumEmerald
            else -> Color.White
        }
        List(32) {
            SparkParticle(
                angleRad = (it * (2f * PI.toFloat() / 32f)) + Random.nextFloat() * 0.25f,
                speed = 0.45f + Random.nextFloat() * 0.95f,
                radius = 2.5f + Random.nextFloat() * 4.5f,
                color = if (it % 2 == 0) burstColor else Color.White
            )
        }
    }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    ambientPhase = (ambientPhase + dt * 1.4f) % (2f * PI.toFloat())
                    if (ballProgress < 1f) {
                        ballProgress = (ballProgress + dt * 1.05f).coerceAtMost(1f)
                    }
                }
                lastNanos = now
            }
        }
    }

    LaunchedEffect(animationSeq) {
        if (animationSeq > 0L) {
            ballProgress = 0f
            showBanner = true
        }
    }

    val bannerText = when {
        lastEvent == null -> ""
        lastEvent.isWicket -> "OUT! WICKET"
        lastEvent.runsScored == 6 -> "MAXIMUM SIX!"
        lastEvent.runsScored == 4 -> "CRACKING FOUR!"
        else -> ""
    }

    val bannerColor = when {
        lastEvent?.isWicket == true -> StadiumPalette.LiveRed
        lastEvent?.runsScored == 6 -> StadiumPalette.BroadcastGold
        else -> StadiumPalette.StadiumEmerald
    }

    val latestHawk = hawkEyeHistory.lastOrNull()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF07131D))
            .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(20.dp))
    ) {
        if (!hawkEyeMode) {
            // ==================== 90FPS LIVE STADIUM ARENA ====================
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w * 0.5f
                val cy = h * 0.53f

                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF071120), Color(0xFF0B2219), Color(0xFF07140F))
                    )
                )

                val beamAlpha = 0.07f + 0.03f * sin(ambientPhase)
                listOf(Offset(0f, 0f), Offset(w, 0f), Offset(0f, h), Offset(w, h)).forEach { corner ->
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFE0F2FE).copy(alpha = beamAlpha * 2.1f), Color.Transparent),
                            center = corner,
                            radius = w * 0.42f
                        ),
                        radius = w * 0.42f,
                        center = corner
                    )
                }

                val rx = w * 0.43f
                val ry = h * 0.42f
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF16803C), Color(0xFF116330), Color(0xFF0A4020)),
                        center = Offset(cx, cy),
                        radius = rx * 1.1f
                    ),
                    topLeft = Offset(cx - rx, cy - ry),
                    size = Size(rx * 2f, ry * 2f)
                )

                drawOval(
                    color = Color(0xFF1E9B4B).copy(alpha = 0.22f),
                    topLeft = Offset(cx - rx * 0.76f, cy - ry * 0.76f),
                    size = Size(rx * 1.52f, ry * 1.52f),
                    style = Stroke(width = rx * 0.14f)
                )

                val ropeColor = if (lastEvent != null && ballProgress > 0.58f && (lastEvent.runsScored == 4 || lastEvent.runsScored == 6)) {
                    if (lastEvent.runsScored == 6) StadiumPalette.BroadcastGold else StadiumPalette.NeonTurf
                } else {
                    Color.White.copy(alpha = 0.8f)
                }
                drawOval(
                    color = ropeColor,
                    topLeft = Offset(cx - rx, cy - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = 3.2f)
                )

                drawOval(
                    color = Color.White.copy(alpha = 0.35f),
                    topLeft = Offset(cx - rx * 0.56f, cy - ry * 0.56f),
                    size = Size(rx * 1.12f, ry * 1.12f),
                    style = Stroke(
                        width = 1.6f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), ambientPhase * 6f)
                    )
                )

                wagonShots.forEach { shot ->
                    val rad = (shot.angleDegrees * PI / 180.0).toFloat()
                    val endX = cx + cos(rad) * rx * shot.distanceRatio
                    val endY = cy + sin(rad) * ry * shot.distanceRatio
                    val shotColor = when {
                        shot.isWicket -> StadiumPalette.LiveRed.copy(alpha = 0.45f)
                        shot.runs == 6 -> StadiumPalette.BroadcastGold.copy(alpha = 0.55f)
                        shot.runs == 4 -> StadiumPalette.ElectricBlue.copy(alpha = 0.50f)
                        else -> Color.White.copy(alpha = 0.16f)
                    }
                    drawLine(
                        color = shotColor,
                        start = Offset(cx, cy + ry * 0.16f),
                        end = Offset(endX, endY),
                        strokeWidth = if (shot.runs >= 4) 2.4f else 1.2f,
                        cap = StrokeCap.Round
                    )
                }

                val pitchW = w * 0.085f
                val pitchH = h * 0.34f
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFD6B98C), Color(0xFFC4A273), Color(0xFFD6B98C))
                    ),
                    topLeft = Offset(cx - pitchW / 2f, cy - pitchH / 2f),
                    size = Size(pitchW, pitchH),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                val topCreaseY = cy - pitchH * 0.38f
                val bottomCreaseY = cy + pitchH * 0.38f
                drawLine(Color.White, Offset(cx - pitchW * 0.65f, topCreaseY), Offset(cx + pitchW * 0.65f, topCreaseY), strokeWidth = 2f)
                drawLine(Color.White, Offset(cx - pitchW * 0.65f, bottomCreaseY), Offset(cx + pitchW * 0.65f, bottomCreaseY), strokeWidth = 2f)

                val wicketFlash = lastEvent?.isWicket == true && ballProgress > 0.45f
                val stumpColor = if (wicketFlash) StadiumPalette.LiveRed else Color(0xFFFDE68A)
                for (s in -1..1) {
                    val sx = cx + s * 5.5f
                    drawLine(stumpColor, Offset(sx, topCreaseY - 10f), Offset(sx, topCreaseY), strokeWidth = 2.4f)
                    val tilt = if (wicketFlash) s * 10f * ((ballProgress - 0.45f) * 1.8f).coerceAtMost(1f) else 0f
                    drawLine(stumpColor, Offset(sx + tilt, bottomCreaseY), Offset(sx, bottomCreaseY + 12f), strokeWidth = 2.6f)
                }

                val runUpOffset = if (ballProgress < 0.25f) (1f - ballProgress / 0.25f) * 24f else 0f
                val bowlerPos = Offset(cx, topCreaseY - 18f - runUpOffset)
                val batterPos = Offset(cx + 12f, bottomCreaseY + 2f)

                drawCircle(Color(bowlingKit.primaryHex), radius = 7.5f, center = bowlerPos)
                drawCircle(Color(bowlingKit.trimHex), radius = 7.5f, center = bowlerPos, style = Stroke(width = 2f))

                drawCircle(Color(battingKit.primaryHex), radius = 8.5f, center = batterPos)
                drawCircle(Color(battingKit.trimHex), radius = 8.5f, center = batterPos, style = Stroke(width = 2f))

                val batSwing = if (ballProgress in 0.40f..0.62f) {
                    ((ballProgress - 0.40f) / 0.22f) * 1.4f
                } else 0f
                val batTip = Offset(
                    batterPos.x - 10f - sin(batSwing) * 12f,
                    batterPos.y + 8f - cos(batSwing) * 12f
                )
                drawLine(Color(0xFFF5D0A9), batterPos, batTip, strokeWidth = 3.5f, cap = StrokeCap.Round)

                if (lastEvent != null && ballProgress < 0.99f) {
                    val deliveryPhase = (ballProgress / 0.46f).coerceIn(0f, 1f)
                    if (ballProgress <= 0.46f) {
                        val curve = lastEvent.swingOffsetNorm * 42f
                        val bx = cx + sin(deliveryPhase * PI.toFloat()) * curve
                        val by = topCreaseY + (bottomCreaseY - topCreaseY) * deliveryPhase
                        drawLine(
                            color = if (lastEvent.isPace) Color(0xFFF97316).copy(alpha = 0.72f) else StadiumPalette.ElectricBlue.copy(alpha = 0.78f),
                            start = Offset(cx, topCreaseY),
                            end = Offset(bx, by),
                            strokeWidth = 3.2f,
                            cap = StrokeCap.Round
                        )
                        if (deliveryPhase > 0.62f) {
                            drawCircle(
                                color = StadiumPalette.BroadcastGold.copy(alpha = 0.65f),
                                radius = 6f + (deliveryPhase - 0.62f) * 18f,
                                center = Offset(cx + curve * 0.7f, cy + pitchH * 0.14f),
                                style = Stroke(width = 2f)
                            )
                        }
                        drawCircle(Color.White, radius = 5f, center = Offset(bx, by))
                    } else {
                        val shotPhase = ((ballProgress - 0.46f) / 0.54f).coerceIn(0f, 1f)
                        val rad = (lastEvent.shotAngleDeg * PI / 180.0).toFloat()
                        val targetX = cx + cos(rad) * rx * (if (lastEvent.runsScored == 6) 1.08f else lastEvent.shotDistance)
                        val targetY = cy + sin(rad) * ry * (if (lastEvent.runsScored == 6) 1.08f else lastEvent.shotDistance)
                        val arcLift = if (lastEvent.runsScored == 6) sin(shotPhase * PI.toFloat()) * 42f else sin(shotPhase * PI.toFloat()) * 14f

                        val curX = cx + (targetX - cx) * shotPhase
                        val curY = bottomCreaseY + (targetY - bottomCreaseY) * shotPhase - arcLift

                        val trailColor = when {
                            lastEvent.isWicket -> StadiumPalette.LiveRed
                            lastEvent.runsScored == 6 -> StadiumPalette.BroadcastGold
                            lastEvent.runsScored == 4 -> StadiumPalette.NeonTurf
                            else -> Color.White
                        }

                        drawLine(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, trailColor),
                                start = Offset(cx, bottomCreaseY),
                                end = Offset(curX, curY)
                            ),
                            start = Offset(cx, bottomCreaseY),
                            end = Offset(curX, curY),
                            strokeWidth = if (lastEvent.runsScored >= 4) 4.5f else 2.5f,
                            cap = StrokeCap.Round
                        )
                        drawCircle(trailColor, radius = 6.5f, center = Offset(curX, curY))
                        drawCircle(Color.White, radius = 3.2f, center = Offset(curX, curY))

                        if (lastEvent.runsScored >= 4 || lastEvent.isWicket) {
                            val origin = if (lastEvent.isWicket) Offset(cx, bottomCreaseY) else Offset(curX, curY)
                            val burstAlpha = (1f - shotPhase).coerceIn(0f, 1f)
                            particles.forEach { sp ->
                                val dist = shotPhase * 68f * sp.speed
                                val px = origin.x + cos(sp.angleRad) * dist
                                val py = origin.y + sin(sp.angleRad) * dist
                                drawCircle(
                                    color = sp.color.copy(alpha = burstAlpha),
                                    radius = sp.radius * burstAlpha,
                                    center = Offset(px, py)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // ==================== HAWK-EYE 3D PITCH MAP & BOUNCE REPLAY ====================
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w * 0.5f

                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF040914), Color(0xFF0A192F), Color(0xFF06101E))
                    )
                )

                // Perspective trapezoid cricket pitch
                val topY = h * 0.22f
                val botY = h * 0.86f
                val topHalfW = w * 0.14f
                val botHalfW = w * 0.34f

                val pitchPath = Path().apply {
                    moveTo(cx - topHalfW, topY)
                    lineTo(cx + topHalfW, topY)
                    lineTo(cx + botHalfW, botY)
                    lineTo(cx - botHalfW, botY)
                    close()
                }
                drawPath(
                    path = pitchPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF8C7352), Color(0xFFCBB189), Color(0xFFD9C39D)),
                        startY = topY,
                        endY = botY
                    )
                )

                // Length Zone Bands: Short (25..46%), Good (46..74%), Full/Yorker (74..95%)
                fun band(y1: Float, y2: Float, color: Color) {
                    val py1 = topY + (botY - topY) * y1
                    val py2 = topY + (botY - topY) * y2
                    val hw1 = topHalfW + (botHalfW - topHalfW) * y1
                    val hw2 = topHalfW + (botHalfW - topHalfW) * y2
                    val bandPath = Path().apply {
                        moveTo(cx - hw1, py1)
                        lineTo(cx + hw1, py1)
                        lineTo(cx + hw2, py2)
                        lineTo(cx - hw2, py2)
                        close()
                    }
                    drawPath(bandPath, color = color)
                }

                band(0.25f, 0.48f, Color(0xFFEF4444).copy(alpha = 0.20f)) // Short/Bouncer
                band(0.48f, 0.74f, Color(0xFF22C55E).copy(alpha = 0.22f)) // Good Length
                band(0.74f, 0.94f, Color(0xFF38BDF8).copy(alpha = 0.24f)) // Full / Yorker

                // Stump Corridor (dashed projection lines)
                val stumpTopSpan = topHalfW * 0.28f
                val stumpBotSpan = botHalfW * 0.28f
                val dashed = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                drawLine(Color.White.copy(alpha = 0.45f), Offset(cx - stumpTopSpan, topY), Offset(cx - stumpBotSpan, botY), strokeWidth = 1.6f, pathEffect = dashed)
                drawLine(Color.White.copy(alpha = 0.45f), Offset(cx + stumpTopSpan, topY), Offset(cx + stumpBotSpan, botY), strokeWidth = 1.6f, pathEffect = dashed)

                // Batter Stumps at bottom of perspective pitch
                for (s in -1..1) {
                    val sx = cx + s * (stumpBotSpan * 0.85f)
                    drawLine(StadiumPalette.BroadcastGold, Offset(sx, botY - 26f), Offset(sx, botY + 4f), strokeWidth = 3.5f, cap = StrokeCap.Round)
                }
                drawLine(StadiumPalette.LiveRed, Offset(cx - stumpBotSpan, botY - 26f), Offset(cx + stumpBotSpan, botY - 26f), strokeWidth = 3f)

                // Plot Historical Bounce Dots
                hawkEyeHistory.forEachIndexed { idx, hDel ->
                    val py = topY + (botY - topY) * hDel.pitchYNorm
                    val hw = topHalfW + (botHalfW - topHalfW) * hDel.pitchYNorm
                    val px = cx + hDel.pitchXNorm * hw * 0.78f
                    val dotColor = when {
                        hDel.isWicket -> StadiumPalette.LiveRed
                        hDel.runs == 6 -> StadiumPalette.BroadcastGold
                        hDel.runs == 4 -> StadiumPalette.NeonTurf
                        else -> Color.White.copy(alpha = 0.72f)
                    }
                    val isLatest = idx == hawkEyeHistory.lastIndex
                    drawCircle(
                        color = dotColor,
                        radius = if (isLatest) 7.5f else 4.5f,
                        center = Offset(px, py)
                    )
                    if (isLatest) {
                        // Draw Hawk-Eye delivery arc -> bounce -> swing/spin deviation to stumps
                        val release = Offset(cx - topHalfW * 0.2f, topY - 12f)
                        val bounce = Offset(px, py)
                        val endX = px + hDel.swingOffsetNorm * botHalfW * 0.65f
                        val impact = Offset(endX, botY - 12f)

                        drawLine(
                            color = StadiumPalette.ElectricBlue,
                            start = release,
                            end = bounce,
                            strokeWidth = 3.4f,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = if (hDel.isWicket) StadiumPalette.LiveRed else StadiumPalette.BroadcastGold,
                            start = bounce,
                            end = impact,
                            strokeWidth = 3.8f,
                            cap = StrokeCap.Round
                        )
                        // Animated pulse ring at pitch bounce point
                        val pulseR = 9f + sin(ambientPhase * 2f) * 4f
                        drawCircle(dotColor.copy(alpha = 0.6f), radius = pulseR, center = bounce, style = Stroke(width = 2.2f))
                    }
                }
            }
        }

        // Top HUD Strip: Live Hz badge + Stadium / Hawk-Eye Switcher + Speedometer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xBB060A13))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .height(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(StadiumPalette.LiveRed)
                        .padding(horizontal = 3.5.dp)
                )
                Text(
                    text = "LIVE ${activeRefreshHz}Hz",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            // STADIUM / HAWK-EYE View Switcher
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xCC060A13))
                    .border(1.dp, StadiumPalette.BorderSubtle, RoundedCornerShape(50))
                    .padding(2.dp)
            ) {
                Text(
                    text = "STADIUM",
                    color = if (!hawkEyeMode) Color(0xFF060A13) else StadiumPalette.TextMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (!hawkEyeMode) StadiumPalette.BroadcastGold else Color.Transparent)
                        .clickable { hawkEyeMode = false }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
                Text(
                    text = "HAWK-EYE",
                    color = if (hawkEyeMode) Color(0xFF060A13) else StadiumPalette.TextMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (hawkEyeMode) StadiumPalette.ElectricBlue else Color.Transparent)
                        .clickable { hawkEyeMode = true }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            if (lastEvent != null) {
                Text(
                    text = "${String.format(Locale.US, "%.1f", lastEvent.speedKmh)} km/h",
                    color = StadiumPalette.BroadcastGold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xBB060A13))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Bottom Location or Hawk-Eye Readout
        val bottomNote = if (hawkEyeMode && latestHawk != null) {
            "HAWK-EYE: ${latestHawk.deliveryLabel.uppercase()} • ${latestHawk.impactNote}"
        } else {
            stadiumLabel
        }
        Text(
            text = bottomNote,
            color = if (hawkEyeMode) StadiumPalette.ElectricBlue else Color.White.copy(alpha = 0.85f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 7.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xAA060A13))
                .padding(horizontal = 12.dp, vertical = 3.dp)
        )

        // Broadcast Impact Banner
        AnimatedVisibility(
            visible = !hawkEyeMode && showBanner && bannerText.isNotEmpty() && ballProgress in 0.42f..0.96f,
            enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xDD060A13))
                    .border(2.dp, bannerColor, RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(
                    text = bannerText,
                    color = bannerColor,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.2.sp
                )
            }
        }
    }
}
