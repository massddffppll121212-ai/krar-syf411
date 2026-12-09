package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = DeepTealPrimary,
    onPrimary = OnPrimaryWhite,
    primaryContainer = PrimaryContainerSoft,
    onPrimaryContainer = OnPrimaryContainerDeep,
    secondary = WarmOchreSecondary,
    onSecondary = OnSecondaryWhite,
    secondaryContainer = SecondaryContainerWarm,
    onSecondaryContainer = OnSecondaryContainerDeep,
    tertiary = ForestTertiary,
    onTertiary = OnTertiaryWhite,
    tertiaryContainer = TertiaryContainerMint,
    onTertiaryContainer = OnTertiaryContainerDeep,
    background = WarmPaperBackground,
    onBackground = InkPrimaryText,
    surface = SoftCreamSurface,
    onSurface = InkPrimaryText,
    surfaceVariant = SoftStoneVariant,
    onSurfaceVariant = InkSecondaryText,
    outline = SubtleBorderOutline,
    error = ErrorBrickRed,
    errorContainer = ErrorContainerSoft,
    onErrorContainer = OnErrorContainerDeep
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkTealPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = PrimaryContainerSoft,
    secondary = WarmOchreSecondary,
    onSecondary = OnSecondaryWhite,
    background = DarkBackground,
    onBackground = DarkInkText,
    surface = DarkSurface,
    onSurface = DarkInkText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkSecondaryInk,
    outline = InkSecondaryText
)

val YemenShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun YemenCurriculumTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = YemenTypography,
            shapes = YemenShapes,
            content = content
        )
    }
}
