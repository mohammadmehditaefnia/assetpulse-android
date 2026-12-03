package com.assetpulse.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.assetpulse.app.ui.theme.AssetPulseColors
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    borderColor: Color = AssetPulseColors.HairlineBorder,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val glassBrush = Brush.linearGradient(
        colors = listOf(
            AssetPulseColors.CardSurfaceElevated.copy(alpha = 0.92f),
            AssetPulseColors.CardSurface.copy(alpha = 0.96f)
        )
    )

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Box(
                modifier = Modifier
                    .background(glassBrush)
                    .clip(shape),
                content = content
            )
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Box(
                modifier = Modifier
                    .background(glassBrush)
                    .clip(shape),
                content = content
            )
        }
    }
}

@Composable
fun SourceIndicatorDot(
    sourceIndex: Int,
    modifier: Modifier = Modifier,
    size: Dp = 7.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(AssetPulseColors.sourceDotColor(sourceIndex))
    )
}

object Formatters {
    private val integerFormatter = DecimalFormat("#,##0")
    private val twoDecimalFormatter = DecimalFormat("#,##0.00")
    private val timeFormatter = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateTimeFormatter = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())

    fun formatToman(value: Double): String {
        if (value <= 0.0 || !value.isFinite()) return "—"
        return "${integerFormatter.format(value)} T"
    }

    fun formatRial(value: Double): String {
        if (value <= 0.0 || !value.isFinite()) return "—"
        return "${integerFormatter.format(value)} IRR"
    }

    fun formatUsd(value: Double): String {
        if (value <= 0.0 || !value.isFinite()) return "—"
        return "$${twoDecimalFormatter.format(value)}"
    }

    fun formatQuantity(value: Double, unit: String): String {
        val formatted = if (value % 1.0 == 0.0) {
            integerFormatter.format(value)
        } else {
            twoDecimalFormatter.format(value)
        }
        return "$formatted $unit"
    }

    fun formatSyncTime(epochMs: Long): String {
        if (epochMs <= 0L) return "Not synced"
        val now = System.currentTimeMillis()
        val diffMin = (now - epochMs) / 60_000L
        return when {
            diffMin < 1 -> "Just now"
            diffMin < 60 -> "${diffMin}m ago"
            diffMin < 1440 -> timeFormatter.format(Date(epochMs))
            else -> dateTimeFormatter.format(Date(epochMs))
        }
    }
}
