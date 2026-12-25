package com.sajadxdp.osmium

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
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
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The canvas, raised content and input wells are separate neutral levels. Only
// actions and selection use steel blue. Tertiary is reserved for the Osmium mark.
private fun lightPalette(surface: Color, accent: Color, inverse: Color, brand: Color) = lightColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDAEAF8),
    onPrimaryContainer = Color(0xFF133F63),
    inversePrimary = inverse,
    secondary = Color(0xFF4C5D6C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E7EF),
    onSecondaryContainer = Color(0xFF223746),
    tertiary = brand,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE2E4),
    onTertiaryContainer = Color(0xFF54131E),
    background = surface,
    onBackground = Color(0xFF191D22),
    surface = surface,
    onSurface = Color(0xFF191D22),
    surfaceVariant = Color(0xFFE5E9ED),
    onSurfaceVariant = Color(0xFF535D67),
    surfaceTint = Color(0xFF525A62),
    inverseSurface = Color(0xFF30353B),
    inverseOnSurface = Color(0xFFF4F6F8),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD4),
    onErrorContainer = Color(0xFF490800),
    outline = Color(0xFF737C86),
    outlineVariant = Color(0xFFD5DAE0),
    scrim = Color.Black,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFDBDFE3),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEDF0F3),
    surfaceContainerHigh = Color(0xFFE6EAEE),
    surfaceContainerHighest = Color(0xFFDDE2E7),
    primaryFixed = Color(0xFFDAEAF8),
    primaryFixedDim = inverse,
    onPrimaryFixed = Color(0xFF0B293F),
    onPrimaryFixedVariant = Color(0xFF204E73),
    secondaryFixed = Color(0xFFE0E7EF),
    secondaryFixedDim = Color(0xFFB9C8D6),
    onSecondaryFixed = Color(0xFF182835),
    onSecondaryFixedVariant = Color(0xFF354958),
    tertiaryFixed = Color(0xFFFFE2E4),
    tertiaryFixedDim = Color(0xFFFFAFB6),
    onTertiaryFixed = Color(0xFF54131E),
    onTertiaryFixedVariant = Color(0xFF862D3C),
)

private fun darkPalette(surface: Color, accent: Color, inverse: Color, brand: Color) = darkColorScheme(
    primary = accent,
    onPrimary = Color(0xFF0B2B45),
    primaryContainer = Color(0xFF233E56),
    onPrimaryContainer = Color(0xFFD2E8FC),
    inversePrimary = inverse,
    secondary = Color(0xFFB9C8D6),
    onSecondary = Color(0xFF1F313F),
    secondaryContainer = Color(0xFF35424E),
    onSecondaryContainer = Color(0xFFE5EFF8),
    tertiary = brand,
    onTertiary = Color(0xFF340B10),
    tertiaryContainer = Color(0xFF62232C),
    onTertiaryContainer = Color(0xFFFFE2E4),
    background = surface,
    onBackground = Color(0xFFF1F3F5),
    surface = surface,
    onSurface = Color(0xFFF1F3F5),
    surfaceVariant = Color(0xFF3D444C),
    onSurfaceVariant = Color(0xFFB8C0C9),
    surfaceTint = Color(0xFFBEC5CD),
    inverseSurface = Color(0xFFE2E6EB),
    inverseOnSurface = Color(0xFF282D34),
    error = Color(0xFFFFB4A7),
    onError = Color(0xFF5F1109),
    errorContainer = Color(0xFF75251A),
    onErrorContainer = Color(0xFFFFDAD4),
    outline = Color(0xFF8C959F),
    outlineVariant = Color(0xFF40464E),
    scrim = Color.Black,
    surfaceBright = Color(0xFF393E45),
    surfaceDim = surface,
    surfaceContainerLowest = Color(0xFF0E1012),
    surfaceContainerLow = Color(0xFF212429),
    surfaceContainer = Color(0xFF282C31),
    surfaceContainerHigh = Color(0xFF30353B),
    surfaceContainerHighest = Color(0xFF393F47),
    primaryFixed = Color(0xFFDAEAF8),
    primaryFixedDim = accent,
    onPrimaryFixed = Color(0xFF0B293F),
    onPrimaryFixedVariant = Color(0xFF204E73),
    secondaryFixed = Color(0xFFE0E7EF),
    secondaryFixedDim = Color(0xFFB9C8D6),
    onSecondaryFixed = Color(0xFF182835),
    onSecondaryFixedVariant = Color(0xFF354958),
    tertiaryFixed = Color(0xFFFFE2E4),
    tertiaryFixedDim = Color(0xFFFFAFB6),
    onTertiaryFixed = Color(0xFF54131E),
    onTertiaryFixedVariant = Color(0xFF862D3C),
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
    val surface = colorResource(if (darkTheme) R.color.osmium_surface_dark else R.color.osmium_surface_light)
    val brand = colorResource(if (darkTheme) R.color.osmium_brand_dark else R.color.osmium_brand)
    val lightAccent = colorResource(R.color.osmium_primary_light)
    val darkAccent = colorResource(R.color.osmium_primary_dark)
    val colors = remember(darkTheme, surface, brand, lightAccent, darkAccent) {
        if (darkTheme) darkPalette(surface, darkAccent, lightAccent, brand)
        else lightPalette(surface, lightAccent, darkAccent, brand)
    }
    val selection = remember(colors) {
        TextSelectionColors(handleColor = colors.primary, backgroundColor = colors.primary.copy(alpha = .22f))
    }
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        shapes = OsmiumShapes,
        typography = OsmiumTypography,
        content = {
            CompositionLocalProvider(LocalTextSelectionColors provides selection, content = content)
        },
    )
}
