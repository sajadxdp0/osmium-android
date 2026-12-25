package com.sajadxdp.osmium

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// System changes brightness, never the brand. Keep the launch window's surface
// and accent in res/values/colors.xml in sync with these two tonal palettes.
private val lightPrimary = Color(0xFFB42138)
private val darkPrimary = Color(0xFFFF93A1)

private val OsmiumLightScheme = lightColorScheme(
    primary = lightPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDDE1),
    onPrimaryContainer = Color(0xFF580C1A),
    inversePrimary = darkPrimary,
    secondary = Color(0xFF76565D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF2DCE0),
    onSecondaryContainer = Color(0xFF2B151A),
    tertiary = Color(0xFF82515C),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFADDE3),
    onTertiaryContainer = Color(0xFF34121B),
    background = Color(0xFFFFF9F8),
    onBackground = Color(0xFF241F20),
    surface = Color(0xFFFFF9F8),
    onSurface = Color(0xFF241F20),
    surfaceVariant = Color(0xFFF2E5E6),
    onSurfaceVariant = Color(0xFF55474A),
    surfaceTint = lightPrimary,
    inverseSurface = Color(0xFF392D2E),
    inverseOnSurface = Color(0xFFF8E2E3),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF857375),
    outlineVariant = Color(0xFFD8C2C4),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFF9F8),
    surfaceDim = Color(0xFFE2D9DA),
    surfaceContainer = Color(0xFFF7EFEE),
    surfaceContainerHigh = Color(0xFFF1E9E9),
    surfaceContainerHighest = Color(0xFFEBE3E3),
    surfaceContainerLow = Color(0xFFFCF4F4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    primaryFixed = Color(0xFFFFDADC),
    primaryFixedDim = Color(0xFFFFB2BB),
    onPrimaryFixed = Color(0xFF40000D),
    onPrimaryFixedVariant = Color(0xFF8F1528),
    secondaryFixed = Color(0xFFF2DCE0),
    secondaryFixedDim = Color(0xFFE6BDC3),
    onSecondaryFixed = Color(0xFF2B151A),
    onSecondaryFixedVariant = Color(0xFF5C4247),
    tertiaryFixed = Color(0xFFFADDE3),
    tertiaryFixedDim = Color(0xFFEBB8C2),
    onTertiaryFixed = Color(0xFF34121B),
    onTertiaryFixedVariant = Color(0xFF613640),
)

private val OsmiumDarkScheme = darkColorScheme(
    primary = darkPrimary,
    onPrimary = Color(0xFF530D19),
    primaryContainer = Color(0xFF761A2A),
    onPrimaryContainer = Color(0xFFFFDDE1),
    inversePrimary = lightPrimary,
    secondary = Color(0xFFE6BDC3),
    onSecondary = Color(0xFF442C31),
    secondaryContainer = Color(0xFF5C4247),
    onSecondaryContainer = Color(0xFFFFDADC),
    tertiary = Color(0xFFEBB8C2),
    onTertiary = Color(0xFF48232D),
    tertiaryContainer = Color(0xFF613640),
    onTertiaryContainer = Color(0xFFFADDE3),
    background = Color(0xFF181617),
    onBackground = Color(0xFFF6EFF0),
    surface = Color(0xFF181617),
    onSurface = Color(0xFFF6EFF0),
    surfaceVariant = Color(0xFF51484A),
    onSurfaceVariant = Color(0xFFD8CACC),
    surfaceTint = darkPrimary,
    inverseSurface = Color(0xFFF0DEDF),
    inverseOnSurface = Color(0xFF392D2E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFFA08C8E),
    outlineVariant = Color(0xFF524345),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF403B3C),
    surfaceDim = Color(0xFF181617),
    surfaceContainer = Color(0xFF252223),
    surfaceContainerHigh = Color(0xFF302C2D),
    surfaceContainerHighest = Color(0xFF3B3637),
    surfaceContainerLow = Color(0xFF201D1E),
    surfaceContainerLowest = Color(0xFF100E0F),
    primaryFixed = Color(0xFFFFDADC),
    primaryFixedDim = Color(0xFFFFB2BB),
    onPrimaryFixed = Color(0xFF40000D),
    onPrimaryFixedVariant = Color(0xFF8F1528),
    secondaryFixed = Color(0xFFF2DCE0),
    secondaryFixedDim = Color(0xFFE6BDC3),
    onSecondaryFixed = Color(0xFF2B151A),
    onSecondaryFixedVariant = Color(0xFF5C4247),
    tertiaryFixed = Color(0xFFFADDE3),
    tertiaryFixedDim = Color(0xFFEBB8C2),
    onTertiaryFixed = Color(0xFF34121B),
    onTertiaryFixedVariant = Color(0xFF613640),
)

// Retain Android's system sans and script fallbacks. Use the same hierarchy for
// components that consume standard type tokens and explicitly emphasized text.
private val OsmiumTypography = Typography().run {
    val large = headlineLargeEmphasized.copy(
        fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight(650),
    )
    val medium = headlineMediumEmphasized.copy(
        fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold,
    )
    val title = titleLargeEmphasized.copy(
        fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold,
    )
    copy(
        displaySmall = displaySmallEmphasized,
        headlineLarge = large,
        headlineLargeEmphasized = large,
        headlineMedium = medium,
        headlineMediumEmphasized = medium,
        headlineSmall = headlineSmallEmphasized,
        titleLarge = title,
        titleLargeEmphasized = title,
        bodyLarge = bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
    )
}

// Soft, generous geometry with restrained corner growth. Expressive motion is
// supplied by Material 3 without introducing a second animation convention.
private val OsmiumShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
    largeIncreased = RoundedCornerShape(36.dp),
    extraLargeIncreased = RoundedCornerShape(44.dp),
    extraExtraLarge = RoundedCornerShape(52.dp),
)

@Composable
fun OsmiumTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) OsmiumDarkScheme else OsmiumLightScheme
    val panes = remember(darkTheme) { GlassPalette(darkTheme, colors) }
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        shapes = OsmiumShapes,
        typography = OsmiumTypography,
        content = {
            CompositionLocalProvider(LocalGlass provides panes, content = content)
        },
    )
}
