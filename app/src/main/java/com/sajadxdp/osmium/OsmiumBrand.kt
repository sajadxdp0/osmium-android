package com.sajadxdp.osmium

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp

/** The launcher and browser share one silhouette; only the launcher needs a tile. */
@Composable
fun OsmiumBrandMark(
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Icon(
        painter = painterResource(R.drawable.ic_osmium_mark),
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.tertiary,
        modifier = modifier.size(size),
    )
}
