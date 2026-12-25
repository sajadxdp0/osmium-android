package com.sajadxdp.osmium

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

// The light is part of the native canvas, never a capture of a web page. The same
// translucent material works on API 28 and on devices with window blur disabled.
internal class GlassPalette(dark: Boolean, colors: ColorScheme, wallpaper: Boolean) {
    private val base = colors.surface
    private val tint = colors.primaryContainer
    private val shade = when {
        wallpaper -> colors.tertiaryContainer
        dark -> Color(0xFF453365)
        else -> Color(0xFFD5CFFC)
    }
    val canvas = Brush.linearGradient(
        listOf(lerp(base, tint, if (dark) .28f else .68f), base, lerp(base, shade, .54f)),
    )
    val blush = when {
        wallpaper -> colors.primary.copy(alpha = .12f)
        dark -> Color(0xAA93314E)
        else -> Color(0xB5FF9FAD)
    }
    val iris = when {
        wallpaper -> colors.tertiary.copy(alpha = .12f)
        dark -> Color(0x995D4784)
        else -> Color(0xA9B6ACFA)
    }
    val glow = Color.White.copy(alpha = if (dark) .14f else .70f)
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
    val edge = if (dark) {
        Brush.linearGradient(listOf(Color(0x79FFFFFF), Color(0x20FFFFFF), Color(0x16FFFFFF), Color(0x49FFDFEB)))
    } else {
        Brush.linearGradient(listOf(Color.White, Color(0xBDFFFFFF), Color(0x26836580), Color(0x93FFFFFF)))
    }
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
        val radius = size.minDimension * .88f
        val rose = Offset(size.width * .94f, size.height * .14f)
        val violet = Offset(size.width * .04f, size.height * .86f)
        val warmth = Brush.radialGradient(listOf(palette.blush, Color.Transparent), rose, radius)
        val cool = Brush.radialGradient(listOf(palette.iris, Color.Transparent), violet, radius)
        // A pair of soft, cropped arcs carries the O-ring motif behind the panes.
        val lens = Brush.radialGradient(
            .78f to Color.Transparent, .98f to palette.glow.copy(alpha = palette.glow.alpha * .42f),
            1f to palette.glow, center = rose, radius = radius * .73f,
        )
        val reflection = Brush.radialGradient(
            .84f to Color.Transparent, 1f to palette.glow,
            center = violet, radius = radius * .84f,
        )
        onDrawBehind {
            drawCircle(warmth, radius, rose)
            drawCircle(cool, radius, violet)
            drawCircle(lens, radius * .73f, rose)
            drawCircle(reflection, radius * .84f, violet, alpha = .43f)
        }
    }
}

@Composable
internal fun GlassBrandMark() {
    val palette = glass
    val shape = RoundedCornerShape(38.dp)
    Box(
        Modifier.size(112.dp).glassPane(shape).drawWithCache {
            val highlight = Brush.sweepGradient(listOf(palette.blush, palette.iris, Color.White, palette.blush))
            val stroke = Stroke(1.dp.toPx())
            val inset = 8.dp.toPx()
            val corner = CornerRadius(30.dp.toPx())
            val bounds = Size(size.width - 2 * inset, size.height - 2 * inset)
            onDrawBehind { drawRoundRect(highlight, Offset(inset, inset), bounds, corner, style = stroke) }
        },
        contentAlignment = Alignment.Center,
    ) { OsmiumBrandMark(80.dp) }
}
