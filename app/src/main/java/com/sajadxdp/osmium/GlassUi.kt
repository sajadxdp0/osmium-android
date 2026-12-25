package com.sajadxdp.osmium

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

// The light is part of the native canvas, never a capture of a web page. The same
// translucent material works on API 28 and on devices with window blur disabled.
internal class GlassPalette(dark: Boolean, colors: ColorScheme) {
    private val base = colors.surface
    private val tint = colors.primaryContainer
    private val shade = colors.surfaceContainerHigh
    val canvas = Brush.linearGradient(
        listOf(lerp(base, tint, if (dark) .19f else .42f), base, shade),
    )
    val glow = colors.primary.copy(alpha = if (dark) .12f else .09f)
    val row = if (dark) colors.surfaceContainerHighest.copy(alpha = .58f) else Color.White.copy(alpha = .66f)
    private val highlight = if (dark) lerp(base, Color.White, .22f) else Color.White
    private val frost = if (dark) colors.surfaceContainerHigh else Color.White
    val panel = Brush.linearGradient(
        listOf(highlight.copy(alpha = .73f), frost.copy(alpha = .48f), base.copy(alpha = .65f)),
    )
    val chrome = Brush.linearGradient(
        listOf(highlight.copy(alpha = .90f), frost.copy(alpha = .73f), base.copy(alpha = .87f)),
    )
    // Keep all site-provided pixels separate from browser controls and origin text.
    val sheet = colors.surfaceContainer
    val overlay = Brush.linearGradient(listOf(lerp(base, tint, .30f), base, lerp(base, shade, .26f)))
    val edge = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (dark) .28f else .96f),
            colors.outline.copy(alpha = .16f),
            Color.White.copy(alpha = if (dark) .10f else .52f),
        ),
    )
}

internal val LocalGlass = staticCompositionLocalOf<GlassPalette> { error("OsmiumTheme required") }

internal val glass: GlassPalette
    @Composable @ReadOnlyComposable get() = LocalGlass.current

@Composable
internal fun Modifier.glassPane(shape: Shape, fill: Brush = glass.panel): Modifier =
    background(fill, shape).border(1.dp, glass.edge, shape)

@Composable
internal fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    fill: Brush = glass.panel,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val pane = modifier.glassPane(shape, fill)
    val ink = MaterialTheme.colorScheme.onSurface
    if (onClick == null) {
        Surface(modifier = pane, shape = shape, color = Color.Transparent, contentColor = ink, content = content)
    } else {
        Surface(onClick = onClick, modifier = pane, shape = shape, color = Color.Transparent, contentColor = ink, content = content)
    }
}

@Composable
internal fun Modifier.glassBackdrop(webPage: Boolean): Modifier {
    val palette = glass
    val base = background(palette.canvas)
    // The page covers the canvas except at the toolbars. Skip the decorative layers.
    if (webPage) return base
    return base.drawWithCache {
        val radius = size.minDimension * .94f
        val center = Offset(size.width * .94f, size.height * .12f)
        val glow = Brush.radialGradient(
            listOf(palette.glow, palette.glow.copy(alpha = 0f)), center, radius,
        )
        onDrawBehind { drawCircle(glow, radius, center) }
    }
}
