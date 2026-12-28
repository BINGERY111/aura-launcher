package com.auralauncher.ai.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Hoisted static brushes: ZERO allocations per recomposition/frame!
private val DefaultGlassBorderBrush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.28f),
        Color.White.copy(alpha = 0.08f),
        AuraCyan.copy(alpha = 0.20f)
    )
)

private val DefaultAiGlowBorderBrush = Brush.horizontalGradient(
    colors = listOf(
        AuraCyan.copy(alpha = 0.72f),
        AuraBlue.copy(alpha = 0.75f),
        AuraViolet.copy(alpha = 0.72f)
    )
)

private val DefaultAiGlowBgBrush = Brush.horizontalGradient(
    colors = listOf(
        Color(0xCC0D162B),
        Color(0xCC131E3A),
        Color(0xCC161B36)
    )
)

/**
 * High-performance translucent glass surface designed to stay razor-sharp & 120Hz over live wallpaper.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = Color(0x9A0E1528),
    borderWidth: Dp = 0.8.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(tint)
            .border(BorderStroke(borderWidth, DefaultGlassBorderBrush), shape),
        content = content
    )
}

@Composable
fun AiGlowPillSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(DefaultAiGlowBgBrush)
            .border(BorderStroke(1.1.dp, DefaultAiGlowBorderBrush), shape),
        content = content
    )
}
