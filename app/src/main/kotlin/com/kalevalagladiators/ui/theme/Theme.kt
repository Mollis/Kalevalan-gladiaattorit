package com.kalevalagladiators.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Epic Kalevala Color Palette — forged iron, burnished bronze/gold, northern twilight & rune cyan
object KalevalaColors {
    val DeepNight = Color(0xFF0D1117)
    val ForgedIron = Color(0xFF171D26)
    val SlatePanel = Color(0xFF202937)
    val BirchBark = Color(0xFF2E2620)
    val BurnishedGold = Color(0xFFD9A441)
    val BrightGold = Color(0xFFF3CA6E)
    val RuneCyan = Color(0xFF5CE1E6)
    val EmberOrange = Color(0xFFE86A33)
    val HearthRed = Color(0xFFC9443A)
    val ForestEmerald = Color(0xFF47A86A)
    val ParchmentText = Color(0xFFECE6D8)
    val MutedAsh = Color(0xFF9AA4B2)
    val PlayerTeamBlue = Color(0xFF4DA3FF)
    val EnemyTeamCrimson = Color(0xFFE8564A)
}

private val KalevalaDarkColorScheme = darkColorScheme(
    primary = KalevalaColors.BurnishedGold,
    onPrimary = Color(0xFF1A140B),
    secondary = KalevalaColors.RuneCyan,
    onSecondary = Color(0xFF071E22),
    tertiary = KalevalaColors.EmberOrange,
    background = KalevalaColors.DeepNight,
    onBackground = KalevalaColors.ParchmentText,
    surface = KalevalaColors.ForgedIron,
    onSurface = KalevalaColors.ParchmentText,
    surfaceVariant = KalevalaColors.SlatePanel,
    onSurfaceVariant = KalevalaColors.MutedAsh,
    error = KalevalaColors.HearthRed
)

@Composable
fun KalevalaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KalevalaDarkColorScheme,
        content = content
    )
}
