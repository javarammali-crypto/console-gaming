package com.consolegaming.admin.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Same palette as the website: white + soft grey, one blue accent. */
object C {
    val Bg = Color(0xFFF5F6F8)
    val Surface = Color.White
    val Surface2 = Color(0xFFF0F2F5)
    val Line = Color(0xFFE5E8ED)
    val Ink = Color(0xFF0E1116)
    val Text = Color(0xFF1D2330)
    val Muted = Color(0xFF5D6676)
    val Dim = Color(0xFF8A93A3)
    val Blue = Color(0xFF0B5FD6)
    val BlueSoft = Color(0xFFEAF1FD)
    val Green = Color(0xFF12924A)
    val GreenSoft = Color(0xFFE8F6EE)
    val Red = Color(0xFFD92D20)
    val RedSoft = Color(0xFFFDECEA)
    val Amber = Color(0xFFB25E09)
    val AmberSoft = Color(0xFFFFF4E0)
    val Purple = Color(0xFF6D3FD6)
    val PurpleSoft = Color(0xFFF1ECFD)
    val Sun = Color(0xFFFF4D6D)
}

private val colors = lightColorScheme(
    primary = C.Blue, onPrimary = Color.White, primaryContainer = C.BlueSoft, onPrimaryContainer = C.Blue,
    secondary = C.Ink, onSecondary = Color.White,
    background = C.Bg, onBackground = C.Text, surface = C.Surface, onSurface = C.Text,
    surfaceVariant = C.Surface2, onSurfaceVariant = C.Muted, outline = C.Line, outlineVariant = C.Line,
    error = C.Red, surfaceContainerLow = C.Surface, surfaceContainer = C.Surface, surfaceContainerHigh = C.Surface,
    surfaceContainerHighest = C.Surface2, surfaceContainerLowest = C.Surface,
)

private val type = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = C.Ink),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = C.Ink),
    bodyLarge = TextStyle(fontSize = 16.sp, color = C.Text),
    bodyMedium = TextStyle(fontSize = 14.5.sp, color = C.Text),
    bodySmall = TextStyle(fontSize = 12.5.sp, color = C.Muted),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold),
    labelMedium = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = C.Muted),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun CGTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colors, typography = type,
        shapes = Shapes(small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(20.dp)),
        content = content,
    )
}

/** Subtle springy press feedback used on cards and buttons. */
fun Modifier.pressScale(interaction: MutableInteractionSource, pressed: Float = 0.97f): Modifier = this.then(
    Modifier.graphicsLayerPress(interaction, pressed)
)

@Composable
private fun pressValue(interaction: MutableInteractionSource, pressedScale: Float): Float {
    val isPressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (isPressed) pressedScale else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "press",
    )
    return s
}

private fun Modifier.graphicsLayerPress(interaction: MutableInteractionSource, pressed: Float): Modifier =
    androidx.compose.ui.composed {
        val s = pressValue(interaction, pressed)
        this.graphicsLayer { scaleX = s; scaleY = s }
    }
