package com.razyntha.creepass.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val DeepNavy = Color(0xFF0D1B2A)
val NavyDark = Color(0xFF1B2A3B)
val VividPurple = Color(0xFF7B2FBE)
val PurpleLight = Color(0xFF9B59F0)
val CyanAccent = Color(0xFF00D4FF)
val CyanDim = Color(0xFF0099BB)
val SurfaceVariantDark = Color(0xFF243447)
val OnSurface = Color(0xFFE8EDF2)
val OnSurfaceVariant = Color(0xFF8899AA)
val ErrorRed = Color(0xFFFF5252)
val Warning = Color(0xFFFFB300)
val Success = Color(0xFF4CAF50)

object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
}

private val CreePassColors = darkColorScheme(
    primary = PurpleLight,
    onPrimary = Color.White,
    primaryContainer = VividPurple,
    onPrimaryContainer = Color.White,
    secondary = CyanAccent,
    onSecondary = DeepNavy,
    secondaryContainer = CyanDim,
    onSecondaryContainer = Color.White,
    background = DeepNavy,
    onBackground = OnSurface,
    surface = NavyDark,
    onSurface = OnSurface,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariant,
    error = ErrorRed,
    onError = Color.White,
    outline = Color(0xFF42566C)
)

private val CreePassTypography = Typography(
    displayLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
)

private val CreePassShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun CreePassTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CreePassColors,
        typography = CreePassTypography,
        shapes = CreePassShapes,
        content = content
    )
}
