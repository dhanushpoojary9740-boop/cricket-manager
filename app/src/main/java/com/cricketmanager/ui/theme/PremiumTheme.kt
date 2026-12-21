package com.cricketmanager.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object StadiumPalette {
    val DeepObsidian = Color(0xFF060A13)
    val CardSurface = Color(0xFF101829)
    val CardElevated = Color(0xFF17233B)
    val BorderSubtle = Color(0xFF253553)
    val BroadcastGold = Color(0xFFF5C451)
    val StadiumEmerald = Color(0xFF10B981)
    val NeonTurf = Color(0xFF22C55E)
    val LiveRed = Color(0xFFEF4444)
    val ElectricBlue = Color(0xFF38BDF8)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextMuted = Color(0xFF94A3B8)

    val BackgroundBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF0A1224), Color(0xFF060A13), Color(0xFF04070D))
    )

    val GoldHeaderBrush = Brush.horizontalGradient(
        colors = listOf(Color(0xFFF5C451), Color(0xFFFDE68A), Color(0xFFD97706))
    )
}
