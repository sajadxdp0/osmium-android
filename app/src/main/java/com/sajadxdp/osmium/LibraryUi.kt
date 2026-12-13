package com.sajadxdp.osmium

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.vector.ImageVector
import org.json.JSONObject

@Composable
internal fun TabsPanel(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    var query by remember { mutableStateOf("") }
    var closeAllConfirm by remember { mutableStateOf(false) }
    var groupTarget by remember { mutableStateOf<OsmiumTab?>(null) }
    var groupName by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf<String?>(null) }
    var showUngrouped by remember { mutableStateOf(false) }
    val groupNames = remember(state.tabs) { state.tabs.mapNotNull { it.groupName }.distinct() }
    val tabs = remember(query, state.tabs, selectedGroup, showUngrouped) {
        state.tabs.filter { tab ->
            val matchesQuery = query.isBlank() || tab.title.contains(query, true) || tab.url.contains(query, true)
            val matchesGroup = when {
                showUngrouped -> tab.groupName == null
                selectedGroup != null -> tab.groupName == selectedGroup
                else -> true
            }
            matchesQuery && matchesGroup
        }
    }
    val setGroup: (OsmiumTab, String?) -> Unit = { tab, name ->
        dispatch(
            "set_tab_group",
            JSONObject()
                .put("tabId", tab.id)
                .put("groupName", name ?: JSONObject.NULL)
                .toString(),
        )
        groupTarget = null
        groupName = ""
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        PanelHeader(
            "Tabs",
            "${state.tabs.size} open",
            onBack = { dispatch("close_panel", null) },
            trailing = {
                if (state.tabs.size > 1) {
                    TextButton(onClick = { closeAllConfirm = true }) { Text("Close all") }
                }
                FilledTonalIconButton(onClick = { dispatch("new_tab", null) }, modifier = Modifier.size(48.dp)) {
                    Icon(OsmiumIcons.Add, "New tab")
                }
            },
        )
        OsmiumSearchField(query, { query = it }, "Search tabs", leadingIcon = OsmiumIcons.Search)
        if (groupNames.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = selectedGroup == null && !showUngrouped,
                        onClick = { selectedGroup = null; showUngrouped = false },
                        label = { Text("All") },
                    )
                }
                item {
                    FilterChip(
                        selected = showUngrouped,
                        onClick = { selectedGroup = null; showUngrouped = true },
                        label = { Text("Ungrouped") },
                    )
                }
                items(groupNames, key = { it }) { name ->
                    FilterChip(
                        selected = selectedGroup == name,
                        onClick = { selectedGroup = name; showUngrouped = false },
                        label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }
        Spacer(Modifier.padding(top = 14.dp))
        if (tabs.isEmpty()) {
            Box(Modifier.weight(1f)) {
                EmptyState(
                    if (query.isBlank()) OsmiumIcons.Tabs else OsmiumIcons.Search,
                    when {
                        query.isNotBlank() -> "No matching tabs"
                        showUngrouped -> "No ungrouped tabs"
                        selectedGroup != null -> "No tabs in this group"
                        else -> "Nothing open yet"
                    },
                    when {
                        query.isNotBlank() -> "Try a title or web address."
                        showUngrouped || selectedGroup != null -> "Choose another group or show all tabs."
                        else -> "Open a new tab to get started."
                    },
                    actionLabel = if (query.isBlank() && selectedGroup == null && !showUngrouped) "New tab" else null,
                    onAction = if (query.isBlank() && selectedGroup == null && !showUngrouped) ({ dispatch("new_tab", null) }) else null,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(tabs, key = { it.id }) { tab ->
                    TabCard(
                        tab,
                        onClick = { dispatch("select_tab", tab.id) },
                        onClose = { dispatch("close_tab", tab.id) },
                        onManageGroup = { groupTarget = tab; groupName = "" },
                    )
                }
            }
        }
    }
    if (groupTarget != null) {
        val tab = groupTarget!!
        AlertDialog(
            onDismissRequest = { groupTarget = null; groupName = "" },
            icon = { Icon(OsmiumIcons.Tabs, null) },
            title = { Text("Organize tab") },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        tab.title.ifBlank { tab.url.ifBlank { "New tab" } },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (groupNames.isNotEmpty()) {
                        Spacer(Modifier.padding(top = 12.dp))
                        Text("Move to group", style = MaterialTheme.typography.titleSmall)
                        groupNames.forEach { name ->
                            TextButton(
                                onClick = { setGroup(tab, name) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (tab.groupName == name) "$name · current" else name,
                                    modifier = Modifier.fillMaxWidth(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (tab.groupName != null) {
                        TextButton(
                            onClick = { setGroup(tab, null) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Remove from group") }
                    }
                    Spacer(Modifier.padding(top = 8.dp))
                    Text("Create group", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it.take(24) },
                        label = { Text("Group name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { setGroup(tab, groupName) },
                    enabled = groupName.isNotBlank(),
                ) { Text("Create group") }
            },
            dismissButton = {
                TextButton(onClick = { groupTarget = null; groupName = "" }) { Text("Cancel") }
            },
        )
    }
    if (closeAllConfirm) {
        AlertDialog(
            onDismissRequest = { closeAllConfirm = false },
            icon = { Icon(OsmiumIcons.Tabs, null) },
            title = { Text("Close all tabs?") },
            text = { Text("Your bookmarks and history stay on this device.") },
            confirmButton = { TextButton(onClick = { closeAllConfirm = false; dispatch("close_all_tabs", null) }) { Text("Close all") } },
            dismissButton = { TextButton(onClick = { closeAllConfirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun TabCard(
    tab: OsmiumTab,
    onClick: () -> Unit,
    onClose: () -> Unit,
    onManageGroup: () -> Unit,
) {
    Card(
        modifier = Modifier.semantics { selected = tab.active },
        shape = RoundedCornerShape(24.dp),
        border = if (tab.active) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(containerColor = if (tab.active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SiteGlyph(tab.title.ifBlank { urlHost(tab.url) }, tab.url, 40)
                Spacer(Modifier.weight(1f))
                if (tab.loading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                IconButton(onClick = onManageGroup, modifier = Modifier.size(48.dp)) {
                    Icon(OsmiumIcons.Tabs, "Organize tab group", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(OsmiumIcons.Close, "Close ${tab.title.ifBlank { "tab" }}", modifier = Modifier.size(18.dp))
                }
            }
            Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
                Spacer(Modifier.padding(top = 10.dp))
                Text(
                    tab.title.ifBlank { if (tab.url.isBlank()) "New tab" else urlHost(tab.url) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!tab.groupName.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.padding(top = 5.dp),
                    ) {
                        Text(
                            tab.groupName,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.padding(top = 3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (tab.url.isBlank()) "Ready when you are" else urlHost(tab.url),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (tab.desktopMode) Icon(OsmiumIcons.Desktop, "Desktop site", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun EntriesPanel(
    title: String,
    subtitle: String,
    entries: List<OsmiumEntry>,
    icon: ImageVector,
    dispatch: (String, String?) -> Unit,
    action: String = "bookmarks",
) {
    var query by remember { mutableStateOf("") }
    var clearHistoryConfirm by remember { mutableStateOf(false) }
    val filtered = remember(query, entries) {
        if (query.isBlank()) entries
        else entries.filter { it.title.contains(query, true) || it.url.contains(query, true) }
    }
    val removeAction = if (action == "history") "remove_history" else "remove_bookmark"
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        PanelHeader(
            title,
            subtitle,
            onBack = { dispatch("close_panel", null) },
            trailing = {
                if (action == "history" && entries.isNotEmpty()) {
                    IconButton(onClick = { clearHistoryConfirm = true }, modifier = Modifier.size(48.dp)) {
                        Icon(OsmiumIcons.Trash, "Clear history")
                    }
                }
            },
        )
        if (entries.isNotEmpty()) OsmiumSearchField(query, { query = it }, "Search $title", leadingIcon = OsmiumIcons.Search)
        Spacer(Modifier.padding(top = 10.dp))
        if (filtered.isEmpty()) {
            Box(Modifier.weight(1f)) {
                EmptyState(
                    if (query.isBlank()) icon else OsmiumIcons.Search,
                    if (query.isBlank()) "Nothing here yet" else "No matching pages",
                    when {
                        query.isBlank() && action == "history" -> "Pages you visit will appear here."
                        query.isBlank() -> "Use the browser menu to save a page."
                        else -> "Try another title or web address."
                    },
                )
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(filtered, key = { index, entry -> "$action:$index:${entry.url}" }) { _, entry ->
                    EntryRow(
                        entry = entry,
                        onClick = { dispatch("open_entry", entry.url) },
                        onOpenNew = { dispatch("open_link_new_tab", entry.url) },
                        onShare = { dispatch("share", entry.url) },
                        onRemove = { dispatch(removeAction, entry.url) },
                        removeLabel = if (action == "history") "Remove from history" else "Remove bookmark",
                    )
                }
            }
        }
    }
    if (clearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { clearHistoryConfirm = false },
            title = { Text("Clear history?") },
            text = { Text("This removes local browsing history. Open tabs and bookmarks are not affected.") },
            confirmButton = { TextButton(onClick = { clearHistoryConfirm = false; dispatch("clear_history", null) }) { Text("Clear history") } },
            dismissButton = { TextButton(onClick = { clearHistoryConfirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun EntryRow(
    entry: OsmiumEntry,
    onClick: () -> Unit,
    onOpenNew: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit,
    removeLabel: String,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 8.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SiteGlyph(entryLabel(entry), entry.url, 44)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entryLabel(entry), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.padding(top = 2.dp))
            Text(entry.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) { Icon(OsmiumIcons.Menu, "Actions for ${entryLabel(entry)}") }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text("Open in new tab") }, leadingIcon = { Icon(OsmiumIcons.External, null) }, onClick = { menuOpen = false; onOpenNew() })
                DropdownMenuItem(text = { Text("Share") }, leadingIcon = { Icon(OsmiumIcons.Share, null) }, onClick = { menuOpen = false; onShare() })
                DropdownMenuItem(text = { Text(removeLabel) }, leadingIcon = { Icon(OsmiumIcons.Trash, null) }, onClick = { menuOpen = false; onRemove() })
            }
        }
    }
}
