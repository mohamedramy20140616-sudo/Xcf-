package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = EmeraldSoft,
    onPrimaryContainer = EmeraldOnSoft,
    secondary = AmberRich,
    onSecondary = Color.White,
    secondaryContainer = AmberSoft,
    onSecondaryContainer = AmberOnSoft,
    tertiary = SlateTeal,
    onTertiary = Color.White,
    tertiaryContainer = SlateTealSoft,
    onTertiaryContainer = InkPrimary,
    background = ParchmentBg,
    onBackground = InkPrimary,
    surface = ParchmentBg,
    onSurface = InkPrimary,
    surfaceVariant = ParchmentMuted,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF6F3EC),
    surfaceContainer = ParchmentMuted,
    surfaceContainerHigh = Color(0xFFEBE4D9),
    surfaceContainerHighest = Color(0xFFE2DAD0),
    outline = ParchmentOutline,
    outlineVariant = Color(0xFFE6DFD5),
    error = ErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = MintGlow,
    onPrimary = Color(0xFF003731),
    primaryContainer = MintDarkContainer,
    onPrimaryContainer = EmeraldSoft,
    secondary = AmberNight,
    onSecondary = Color(0xFF422C00),
    secondaryContainer = AmberNightContainer,
    onSecondaryContainer = AmberSoft,
    tertiary = Color(0xFF83CDD5),
    onTertiary = Color(0xFF00363C),
    background = NightPineBg,
    onBackground = TextLight,
    surface = NightPineBg,
    onSurface = TextLight,
    surfaceVariant = NightPineCard,
    onSurfaceVariant = TextLightMuted,
    surfaceContainerLowest = Color(0xFF07100E),
    surfaceContainerLow = NightPineSurface,
    surfaceContainer = NightPineCard,
    surfaceContainerHigh = Color(0xFF203A35),
    surfaceContainerHighest = Color(0xFF27453F),
    outline = NightOutline,
    outlineVariant = Color(0xFF1E3530)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StudyQBankTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
