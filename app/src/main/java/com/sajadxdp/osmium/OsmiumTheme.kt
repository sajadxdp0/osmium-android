package com.sajadxdp.osmium

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Tonal palettes derived from the canonical #C83D4F Osmium brand seed.
// Explicit Light and Dark keep the brand palette, as do pre-Android 12 devices.
// Small primary labels sit directly on the rose and violet highlights.
private val lightPrimary = Color(0xFF9F1329)

private val OsmiumLightScheme = lightColorScheme(
    primary = lightPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDADC),
    onPrimaryContainer = Color(0xFF40000D),
    inversePrimary = Color(0xFFFFB2BB),
    secondary = Color(0xFF76565D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF2DCE0),
    onSecondaryContainer = Color(0xFF2B151A),
    tertiary = Color(0xFF775A2D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDFA8),
    onTertiaryContainer = Color(0xFF291800),
    background = Color(0xFFFFF8F7),
    onBackground = Color(0xFF24191A),
    surface = Color(0xFFFFF8F7),
    onSurface = Color(0xFF24191A),
    surfaceVariant = Color(0xFFF4DDDF),
    onSurfaceVariant = Color(0xFF524345),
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
    surfaceBright = Color(0xFFFFF8F7),
    surfaceDim = Color(0xFFE2D6D5),
    surfaceContainer = Color(0xFFFCEAE9),
    surfaceContainerHigh = Color(0xFFF6E4E3),
    surfaceContainerHighest = Color(0xFFF0DEDD),
    surfaceContainerLow = Color(0xFFFFF0EF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    primaryFixed = Color(0xFFFFDADC),
    primaryFixedDim = Color(0xFFFFB2BB),
    onPrimaryFixed = Color(0xFF40000D),
    onPrimaryFixedVariant = Color(0xFF8F1528),
    secondaryFixed = Color(0xFFF2DCE0),
    secondaryFixedDim = Color(0xFFE6BDC3),
    onSecondaryFixed = Color(0xFF2B151A),
    onSecondaryFixedVariant = Color(0xFF5C4247),
    tertiaryFixed = Color(0xFFFFDFA8),
    tertiaryFixedDim = Color(0xFFE6C18D),
    onTertiaryFixed = Color(0xFF291800),
    onTertiaryFixedVariant = Color(0xFF5E410D),
)

private val OsmiumDarkScheme = darkColorScheme(
    primary = Color(0xFFFFB2BB),
    onPrimary = Color(0xFF67001A),
    primaryContainer = Color(0xFF8F1528),
    onPrimaryContainer = Color(0xFFFFDADC),
    inversePrimary = lightPrimary,
    secondary = Color(0xFFE6BDC3),
    onSecondary = Color(0xFF442C31),
    secondaryContainer = Color(0xFF5C4247),
    onSecondaryContainer = Color(0xFFFFDADC),
    tertiary = Color(0xFFE6C18D),
    onTertiary = Color(0xFF432C00),
    tertiaryContainer = Color(0xFF5E410D),
    onTertiaryContainer = Color(0xFFFFDFA8),
    background = Color(0xFF1A1112),
    onBackground = Color(0xFFF0DEDF),
    surface = Color(0xFF1A1112),
    onSurface = Color(0xFFF0DEDF),
    surfaceVariant = Color(0xFF524345),
    onSurfaceVariant = Color(0xFFD8C2C4),
    surfaceTint = Color(0xFFFFB2BB),
    inverseSurface = Color(0xFFF0DEDF),
    inverseOnSurface = Color(0xFF392D2E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFFA08C8E),
    outlineVariant = Color(0xFF524345),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF423738),
    surfaceDim = Color(0xFF1A1112),
    surfaceContainer = Color(0xFF271E1F),
    surfaceContainerHigh = Color(0xFF322829),
    surfaceContainerHighest = Color(0xFF3D3233),
    surfaceContainerLow = Color(0xFF221A1B),
    surfaceContainerLowest = Color(0xFF140C0D),
    primaryFixed = Color(0xFFFFDADC),
    primaryFixedDim = Color(0xFFFFB2BB),
    onPrimaryFixed = Color(0xFF40000D),
    onPrimaryFixedVariant = Color(0xFF8F1528),
    secondaryFixed = Color(0xFFF2DCE0),
    secondaryFixedDim = Color(0xFFE6BDC3),
    onSecondaryFixed = Color(0xFF2B151A),
    onSecondaryFixedVariant = Color(0xFF5C4247),
    tertiaryFixed = Color(0xFFFFDFA8),
    tertiaryFixedDim = Color(0xFFE6C18D),
    onTertiaryFixed = Color(0xFF291800),
    onTertiaryFixedVariant = Color(0xFF5E410D),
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
    followSystem: Boolean = true,
    content: @Composable () -> Unit,
) {
    val dynamic = followSystem && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colors = if (dynamic) {
        val context = LocalContext.current
        remember(context, LocalConfiguration.current, darkTheme) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
    } else if (darkTheme) OsmiumDarkScheme else OsmiumLightScheme
    val panes = remember(colors, darkTheme, dynamic) { GlassPalette(darkTheme, colors, dynamic) }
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
