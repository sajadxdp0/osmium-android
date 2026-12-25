package com.sajadxdp.osmium

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

private val navigationShadow = Shadow(radius = 8.dp, color = Color.Black.copy(alpha = .10f), offset = DpOffset(0.dp, 3.dp))

// Only the floating bar and rail use glass. They sit over the native canvas,
// never over page pixels. Address fields, menus and suggestions are opaque.
@Composable
internal fun Modifier.navigationGlass(shape: Shape): Modifier {
    val colors = MaterialTheme.colorScheme
    val fill = remember(colors) {
        Brush.verticalGradient(
            listOf(colors.surfaceContainerLow, colors.surfaceContainerLow.copy(alpha = .86f)),
        )
    }
    return dropShadow(shape, navigationShadow)
        .background(fill, shape)
        .border(1.dp, colors.outlineVariant.copy(alpha = .62f), shape)
}
