package dev.realitech.downloader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import dev.realitech.downloader.R

/**
 * Every app in the series shares these neutral surfaces; only the accent changes,
 * derived from the flavor's `brand_seed` colour.
 */
private fun scheme(seed: Color, dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = lerp(seed, Color.White, 0.30f),
        onPrimary = Color(0xFF0B0D12),
        primaryContainer = lerp(seed, Color(0xFF0D0F14), 0.60f),
        onPrimaryContainer = lerp(seed, Color.White, 0.82f),
        secondary = lerp(seed, Color.White, 0.55f),
        onSecondary = Color(0xFF0B0D12),
        secondaryContainer = lerp(seed, Color(0xFF171A21), 0.78f),
        onSecondaryContainer = lerp(seed, Color.White, 0.80f),
        tertiary = Color(0xFFF2C56B),
        onTertiary = Color(0xFF2B1F00),
        tertiaryContainer = Color(0xFF4A3A12),
        onTertiaryContainer = Color(0xFFFFE2A6),
        background = Color(0xFF0D0F14),
        onBackground = Color(0xFFE9EBF1),
        surface = Color(0xFF0D0F14),
        onSurface = Color(0xFFE9EBF1),
        surfaceVariant = Color(0xFF20242D),
        onSurfaceVariant = Color(0xFFA9AFBD),
        surfaceContainerLowest = Color(0xFF090A0E),
        surfaceContainerLow = Color(0xFF12151B),
        surfaceContainer = Color(0xFF171A21),
        surfaceContainerHigh = Color(0xFF1D2129),
        surfaceContainerHighest = Color(0xFF252A34),
        outline = Color(0xFF4A5160),
        outlineVariant = Color(0xFF2A2F3A),
        error = Color(0xFFFF8A80),
        onError = Color(0xFF3B0A06),
        errorContainer = Color(0xFF4A1612),
        onErrorContainer = Color(0xFFFFDAD5),
    )
} else {
    lightColorScheme(
        primary = lerp(seed, Color.Black, 0.12f),
        onPrimary = Color.White,
        primaryContainer = lerp(seed, Color.White, 0.84f),
        onPrimaryContainer = lerp(seed, Color.Black, 0.62f),
        secondary = lerp(seed, Color.Black, 0.35f),
        onSecondary = Color.White,
        secondaryContainer = lerp(seed, Color.White, 0.88f),
        onSecondaryContainer = lerp(seed, Color.Black, 0.60f),
        tertiary = Color(0xFF7A5900),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFE9B8),
        onTertiaryContainer = Color(0xFF3F2E00),
        background = Color(0xFFF6F7FB),
        onBackground = Color(0xFF14171D),
        surface = Color(0xFFF6F7FB),
        onSurface = Color(0xFF14171D),
        surfaceVariant = Color(0xFFE4E7EE),
        onSurfaceVariant = Color(0xFF545B69),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFBFBFD),
        surfaceContainer = Color.White,
        surfaceContainerHigh = Color(0xFFEEF0F5),
        surfaceContainerHighest = Color(0xFFE6E9F0),
        outline = Color(0xFF8A91A0),
        outlineVariant = Color(0xFFD5D9E2),
        error = Color(0xFFB3261E),
        onError = Color.White,
        errorContainer = Color(0xFFFCE4E1),
        onErrorContainer = Color(0xFF5C1410),
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val seed = colorResource(R.color.brand_seed)
    val dark = isSystemInDarkTheme()
    val colors = remember(seed, dark) { scheme(seed, dark) }
    MaterialTheme(colorScheme = colors, shapes = AppShapes, content = content)
}
