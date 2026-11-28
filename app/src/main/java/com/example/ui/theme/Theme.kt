package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = OnTerracottaContainer,
    secondary = SageSecondary,
    onSecondary = Color.White,
    secondaryContainer = SageContainer,
    onSecondaryContainer = OnSageContainer,
    tertiary = MustardTertiary,
    onTertiary = Color.White,
    tertiaryContainer = MustardContainer,
    onTertiaryContainer = OnMustardContainer,
    background = IvoryBackground,
    onBackground = InkCharcoal,
    surface = CreamSurface,
    onSurface = InkCharcoal,
    surfaceVariant = SandSurfaceVariant,
    onSurfaceVariant = WarmSlate,
    outline = WarmBorder,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF5B120F)
)

private val DarkColorScheme = darkColorScheme(
    primary = TerracottaLight,
    onPrimary = Color(0xFF3A1205),
    primaryContainer = TerracottaContainerDark,
    onPrimaryContainer = Color(0xFFFFD8CC),
    secondary = SageLight,
    onSecondary = Color(0xFF0A2E1E),
    secondaryContainer = SageContainerDark,
    onSecondaryContainer = Color(0xFFC5F2DC),
    tertiary = MustardLight,
    onTertiary = Color(0xFF362200),
    tertiaryContainer = MustardContainerDark,
    onTertiaryContainer = Color(0xFFFFE4B5),
    background = EspressoBackground,
    onBackground = CreamText,
    surface = EspressoSurface,
    onSurface = CreamText,
    surfaceVariant = EspressoSurfaceVariant,
    onSurfaceVariant = WarmMutedText,
    outline = EspressoBorder,
    error = Color(0xFFFF897D),
    onError = Color(0xFF4F0E09),
    errorContainer = Color(0xFF5D1814),
    onErrorContainer = Color(0xFFFFDAD6)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun RangkaiKataTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
