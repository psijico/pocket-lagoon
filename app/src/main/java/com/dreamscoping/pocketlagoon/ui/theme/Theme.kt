package com.dreamscoping.pocketlagoon.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dreamscoping.pocketlagoon.data.Rarity

val DeepWater = Color(0xFF0E2A36)
val SurfaceSlate = Color(0xFF153847)
val SurfaceCard = Color(0xFF1B4454)
val WarmSand = Color(0xFFF4E4C8)
val SunsetGold = Color(0xFFF4B860)
val CoralBobber = Color(0xFFE65C3B)
val MintRipple = Color(0xFF7BE0C3)
val CedarBrown = Color(0xFF6B3E26)

private val CozyColorScheme = darkColorScheme(
    primary = SunsetGold,
    onPrimary = Color(0xFF1E170B),
    primaryContainer = Color(0xFF473415),
    onPrimaryContainer = WarmSand,
    secondary = MintRipple,
    onSecondary = Color(0xFF0A241E),
    secondaryContainer = Color(0xFF1A4B45),
    onSecondaryContainer = Color(0xFFD5FAF0),
    tertiary = CoralBobber,
    onTertiary = Color.White,
    background = DeepWater,
    onBackground = Color(0xFFF3F8FA),
    surface = SurfaceSlate,
    onSurface = Color(0xFFF3F8FA),
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = Color(0xFFBBD3DC),
    outline = Color(0xFF3A6778)
)

private val CozyTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

fun rarityColor(rarity: Rarity): Color = when (rarity) {
    Rarity.COMMON -> Color(0xFFD4E2E8)
    Rarity.UNCOMMON -> Color(0xFF75DF9E)
    Rarity.RARE -> Color(0xFF72C2FF)
    Rarity.TROPHY -> Color(0xFFF8C64E)
}

@Composable
fun PocketLagoonTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CozyColorScheme,
        typography = CozyTypography,
        content = content
    )
}
