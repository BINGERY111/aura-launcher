package com.auralauncher.ai.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val AuraCyan = Color(0xFF56CCF2)
val AuraBlue = Color(0xFF4F8CFF)
val AuraViolet = Color(0xFF9B7BFF)
val AuraMint = Color(0xFF5EEAD4)
val AuraCoral = Color(0xFFFF6B81)
val AuraAmber = Color(0xFFFFC857)
val AuraDeepBg = Color(0xFF0A0E1A)
val AuraCardBg = Color(0xFF141B2D)

private val AuraDarkColors = darkColorScheme(
    primary = AuraBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1C2D52),
    onPrimaryContainer = Color(0xFFDCE8FF),
    secondary = AuraCyan,
    onSecondary = Color(0xFF05202E),
    tertiary = AuraViolet,
    background = AuraDeepBg,
    onBackground = Color(0xFFF2F6FF),
    surface = Color(0xFF111828),
    onSurface = Color(0xFFF2F6FF),
    surfaceVariant = Color(0xFF1C253B),
    onSurfaceVariant = Color(0xFFB5C2DC),
    outline = Color(0xFF33415C)
)

private val AuraLightColors = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF0F2A6B),
    secondary = Color(0xFF0284C7),
    tertiary = Color(0xFF7C3AED),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE9EFF8),
    onSurfaceVariant = Color(0xFF475569)
)

private val AuraTypography = Typography(
    displayLarge = TextStyle(fontSize = 54.sp, fontWeight = FontWeight.Light, letterSpacing = (-1.5).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 13.5.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun AuraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    forceDark: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDark = forceDark || darkTheme
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> AuraDarkColors
        else -> AuraLightColors
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AuraTypography,
        content = content
    )
}
