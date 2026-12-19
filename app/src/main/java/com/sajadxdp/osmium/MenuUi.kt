package com.sajadxdp.osmium

import android.widget.Toast
import android.content.ClipData
import androidx.compose.foundation.clickable
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
internal fun MenuSheet(
    state: OsmiumUiState,
    dismiss: () -> Unit,
    dispatch: (String, String?) -> Unit,
    confirmClear: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val hasPage = state.url.isNotBlank()
    val canOpenReader = state.rendered && state.error.isBlank() &&
        (state.url.startsWith("http://", ignoreCase = true) || state.url.startsWith("https://", ignoreCase = true))
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
    ) {
        Text("Osmium", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            state.title.ifBlank { state.url.ifBlank { "Ready to explore" } },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.padding(top = 16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            MenuAction(if (state.bookmarked) OsmiumIcons.BookmarkFilled else OsmiumIcons.Bookmark, if (state.bookmarked) "Saved" else "Bookmark", Modifier.weight(1f), hasPage) { dispatch("toggle_bookmark", null) }
            MenuAction(OsmiumIcons.Share, "Share", Modifier.weight(1f), hasPage) { dispatch("share", state.url) }
            MenuAction(OsmiumIcons.Find, "Find", Modifier.weight(1f), hasPage) { dispatch("find", null) }
            MenuAction(if (state.desktopMode) OsmiumIcons.Mobile else OsmiumIcons.Desktop, if (state.desktopMode) "Mobile" else "Desktop", Modifier.weight(1f), hasPage) { dispatch("desktop_mode", (!state.desktopMode).toString()) }
        }
        Spacer(Modifier.padding(top = 12.dp))
        MenuRow(OsmiumIcons.Add, "New tab") { dispatch("new_tab", null) }
        MenuRow(if (state.loading) OsmiumIcons.Stop else OsmiumIcons.Reload, if (state.loading) "Stop loading" else "Reload page", enabled = hasPage) { dispatch("reload", null) }
        MenuRow(OsmiumIcons.Copy, "Copy link", enabled = hasPage) {
            clipboard?.setPrimaryClip(ClipData.newPlainText("Link", state.url))
            Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
        }
        MenuRow(OsmiumIcons.Find, "Open in reader", enabled = canOpenReader) { dispatch("reader_mode", null) }
        HorizontalDivider(Modifier.padding(vertical = 7.dp), color = MaterialTheme.colorScheme.outlineVariant)
        MenuRow(OsmiumIcons.Tabs, "Tabs", value = state.tabs.size.toString()) { dispatch("tabs", null) }
        MenuRow(OsmiumIcons.Bookmark, "Bookmarks") { dispatch("bookmarks", null) }
        MenuRow(OsmiumIcons.Download, "Media", value = state.media.size.takeIf { it > 0 }?.toString()) { dispatch("media", null) }
        MenuRow(OsmiumIcons.History, "History") { dispatch("history", null) }
        MenuRow(OsmiumIcons.Settings, "Settings") { dispatch("settings", null) }
        MenuRow(OsmiumIcons.Shield, "Privacy") { dispatch("privacy", null) }
        MenuRow(OsmiumIcons.Trash, "Clear browsing data") { confirmClear() }
        MenuRow(OsmiumIcons.Info, "About Osmium") { dispatch("about", null) }
        TextButton(onClick = dismiss, modifier = Modifier.align(Alignment.End).padding(top = 4.dp)) { Text("Done") }
    }
}

@Composable
private fun MenuAction(icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 66.dp),
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, null, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, value: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(14.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (value != null) Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
