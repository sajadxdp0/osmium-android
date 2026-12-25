package com.sajadxdp.osmium

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun MenuSheet(
    state: OsmiumUiState,
    dismiss: () -> Unit,
    dispatch: (String, String?) -> Unit,
) {
    val context = LocalContext.current
    val hasPage = state.url.isNotBlank()
    val reading = state.readerContent != null
    val hasContent = state.rendered && state.error.isBlank()
    val canOpenReader = hasContent && (state.url.startsWith("http://", true) || state.url.startsWith("https://", true))
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
            .padding(horizontal = 16.dp).padding(bottom = 24.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (hasPage) "Page tools" else "Osmium", Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLargeEmphasized,
                )
                if (hasPage) {
                    Text(
                        urlHost(state.url), style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.StartEllipsis,
                    )
                }
            }
            IconButton(onClick = dismiss, modifier = Modifier.size(48.dp)) { Icon(OsmiumIcons.Close, "Close menu") }
        }
        if (hasPage) {
            PageActions(state, dispatch)
            MenuRow(OsmiumIcons.Find, "Find on page", enabled = hasContent && !reading) { dispatch("find", null) }
            MenuRow(OsmiumIcons.Article, if (reading) "Exit reader" else "Open in reader", enabled = reading || canOpenReader) {
                dispatch(if (reading) "reader_close" else "reader_mode", null)
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp))
                    .toggleable(value = state.desktopMode, role = Role.Switch) { dispatch("desktop_mode", it.toString()) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(OsmiumIcons.Desktop, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Desktop site", Modifier.weight(1f).padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = state.desktopMode, onCheckedChange = null)
            }
            MenuRow(OsmiumIcons.Info, "Site information") { dispatch("site_info", null) }
            MenuRow(OsmiumIcons.Shield, "Verification help") { dispatch("verification_help", null) }
            MenuRow(OsmiumIcons.Copy, "Copy link") {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("Link", state.url))
                if (clipboard != null && Build.VERSION.SDK_INT < 33) {
                    Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                }
                dismiss()
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
        }
        MenuRow(OsmiumIcons.Add, "New tab") { dispatch("new_tab", null) }
        if (hasPage) MenuRow(OsmiumIcons.Home, "Home") { dispatch("home", null) }
        MenuRow(OsmiumIcons.Settings, "Settings") { dispatch("settings", null) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PageActions(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        val stacked = maxWidth < 288.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = if (stacked) 2 else 4,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MenuAction(OsmiumIcons.Forward, "Forward", Modifier.weight(1f), enabled = state.canGoForward) {
                dispatch("forward", null)
            }
            MenuAction(
                if (state.loading) OsmiumIcons.Stop else OsmiumIcons.Reload,
                if (state.loading) "Stop" else "Reload", Modifier.weight(1f),
            ) { dispatch("reload", null) }
            MenuAction(
                if (state.bookmarked) OsmiumIcons.BookmarkFilled else OsmiumIcons.Bookmark,
                if (state.bookmarked) "Saved" else "Bookmark",
                Modifier.weight(1f).semantics {
                    contentDescription = if (state.bookmarked) "Remove bookmark" else "Add bookmark"
                },
            ) { dispatch("toggle_bookmark", null) }
            MenuAction(OsmiumIcons.Share, "Share", Modifier.weight(1f)) { dispatch("share", state.url) }
        }
    }
}

@Composable
private fun MenuAction(icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    FilledTonalButton(
        onClick = onClick, modifier = modifier.heightIn(min = 72.dp).glassPane(shape), enabled = enabled,
        shape = shape, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, null)
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val disabled = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        Icon(icon, null, tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else disabled)
        Spacer(Modifier.width(16.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else disabled)
    }
}
