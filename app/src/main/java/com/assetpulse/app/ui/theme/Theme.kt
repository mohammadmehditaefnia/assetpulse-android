package com.assetpulse.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AssetPulseColors {
    val Background = Color(0xFF0D0F12)
    val CardSurface = Color(0xFF161A20)
    val CardSurfaceElevated = Color(0xFF1C212A)
    val HairlineBorder = Color(0x18FFFFFF)
    val TextPrimary = Color(0xFFF5F7FA)
    val TextSecondary = Color(0xFF8E98A8)
    val TextMuted = Color(0xFF5D6675)
    val GoldAccent = Color(0xFFD4AF37)
    val EmeraldAccent = Color(0xFF34D399)
    val DangerAccent = Color(0xFFEF4444)

    // Source 1..5 dot indicators
    fun sourceDotColor(sourceIndex: Int): Color = when (sourceIndex) {
        1 -> Color(0xFF34D399) // Emerald (Primary source)
        2 -> Color(0xFF38BDF8) // Sky Blue (Fallback 2)
        3 -> Color(0xFFFBBF24) // Amber (Fallback 3)
        4 -> Color(0xFFA78BFA) // Violet (Fallback 4)
        else -> Color(0xFFD4AF37) // Muted Gold (Source 5 / Calc Engine)
    }
}

private val DarkPalette = darkColorScheme(
    primary = AssetPulseColors.GoldAccent,
    secondary = AssetPulseColors.EmeraldAccent,
    background = AssetPulseColors.Background,
    surface = AssetPulseColors.CardSurface,
    surfaceVariant = AssetPulseColors.CardSurfaceElevated,
    onPrimary = Color(0xFF0D0F12),
    onSecondary = Color(0xFF0D0F12),
    onBackground = AssetPulseColors.TextPrimary,
    onSurface = AssetPulseColors.TextPrimary,
    onSurfaceVariant = AssetPulseColors.TextSecondary,
    error = AssetPulseColors.DangerAccent
)

private val AssetPulseTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 34.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.8).sp,
        color = AssetPulseColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        color = AssetPulseColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = AssetPulseColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        color = AssetPulseColors.TextSecondary
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp,
        color = AssetPulseColors.TextMuted
    )
)

@Composable
fun AssetPulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        typography = AssetPulseTypography,
        content = content
    )
}
