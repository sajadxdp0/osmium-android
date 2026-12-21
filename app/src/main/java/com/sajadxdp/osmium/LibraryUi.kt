package com.sajadxdp.osmium

import android.text.format.Formatter
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private enum class LibrarySection(val action: String, val label: String, val removeAction: String, val removeLabel: String) {
    Bookmarks("bookmarks", "Bookmarks", "remove_bookmark", "Remove bookmark"),
    History("history", "History", "remove_history", "Remove from history"),
    Media("media", "Media", "media_delete", "Delete");

    val openAction: String get() = if (this == Media) "media_open" else "open_entry"
    val shareAction: String get() = if (this == Media) "media_share" else "share"
}

@Composable
internal fun LibraryPanel(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    val section = LibrarySection.entries.first { it.action == state.panel }
    val sections = rememberSaveableStateHolder()
    val firstPane = LocalFirstPaneWidth.current
    val width = if (firstPane > 0.dp) firstPane else LocalPaneWidth.current
    Column(Modifier.fillMaxSize()) {
        LibraryTabs(section, width, dispatch)
        sections.SaveableStateProvider(section.action) {
            when (section) {
                LibrarySection.Bookmarks -> if (state.bookmarks.isEmpty()) {
                    Box(Modifier.width(width)) {
                        EmptyState(OsmiumIcons.Bookmark, "No bookmarks yet", "Use the browser menu to bookmark a page and find it here later.")
                    }
                } else {
                    PageCollection(section, state.bookmarks, dispatch)
                }
                LibrarySection.History -> if (state.history.isEmpty()) {
                    Box(Modifier.width(width)) {
                        EmptyState(OsmiumIcons.History, "No browsing history", "Pages you visit on this device will appear here.")
                    }
                } else {
                    PageCollection(section, state.history, dispatch)
                }
                LibrarySection.Media -> if (state.media.isEmpty()) {
                    Box(Modifier.width(width)) {
                        EmptyState(OsmiumIcons.Download, "No saved media yet", "Images, videos and audio you download are stored on this device for offline use.")
                    }
                } else {
                    MediaCollection(state.media, dispatch)
                }
            }
        }
    }
}

@Composable
private fun LibraryTabs(section: LibrarySection, width: Dp, dispatch: (String, String?) -> Unit) {
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val labelWidth = remember(measurer, style) {
        LibrarySection.entries.maxOf { measurer.measure(it.label, style).size.width }
    }
    val tabs: @Composable () -> Unit = {
        LibrarySection.entries.forEach { tab ->
            Tab(
                selected = section == tab,
                onClick = { dispatch(tab.action, null) },
                modifier = Modifier.heightIn(min = 48.dp),
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Text(tab.label, modifier = Modifier.padding(8.dp), style = style, maxLines = 1)
            }
        }
    }
    // Keep every label intact on narrow folds and at large accessibility font scales.
    val tabWidth = with(LocalDensity.current) { labelWidth.toDp() } + 16.dp
    if (width / LibrarySection.entries.size >= tabWidth) {
        SecondaryTabRow(section.ordinal, modifier = Modifier.width(width), tabs = tabs)
    } else {
        SecondaryScrollableTabRow(section.ordinal, modifier = Modifier.width(width), edgePadding = 8.dp, tabs = tabs)
    }
}

@Composable
private fun PageCollection(section: LibrarySection, entries: List<OsmiumEntry>, dispatch: (String, String?) -> Unit) {
    val search = rememberTextFieldState()
    val query = search.text.toString().trim()
    val matches = remember(entries, query) {
        if (query.isEmpty()) entries else entries.filter { it.title.contains(query, true) || it.url.contains(query, true) }
    }
    var clearHistory by rememberSaveable { mutableStateOf(false) }
    LibraryCollection(
        section = section,
        items = matches,
        id = OsmiumEntry::url,
        title = ::entryLabel,
        summary = OsmiumEntry::url,
        clearLabel = "Clear search",
        onClear = { search.setTextAndPlaceCursorAtEnd("") },
        dispatch = dispatch,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OsmiumSearchField(
                state = search,
                placeholder = "Search ${section.label.lowercase()}",
                leadingIcon = OsmiumIcons.Search,
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            )
            if (section == LibrarySection.History) {
                IconButton(onClick = { clearHistory = true }, modifier = Modifier.size(48.dp)) {
                    Icon(OsmiumIcons.Trash, "Clear history")
                }
            }
        }
    }
    if (clearHistory) {
        ConfirmRemoval(
            title = "Clear all history?",
            message = "This removes all browsing history on this device, including visits outside the current search. Open tabs, bookmarks, saved media and site data are kept.",
            confirmLabel = "Clear history",
            onDismiss = { clearHistory = false },
            onConfirm = { clearHistory = false; dispatch("clear_history", null) },
        )
    }
}

private enum class MediaSize(val label: String) {
    AnySize("Any size"), Small("Under 1 MB"), Medium("1–10 MB"), Large("Over 10 MB");

    fun includes(bytes: Long): Boolean = when (this) {
        AnySize -> true
        Small -> bytes < 1_000_000L
        Medium -> bytes in 1_000_000L..10_000_000L
        Large -> bytes > 10_000_000L
    }
}

@Composable
private fun MediaCollection(media: List<OsmiumMedia>, dispatch: (String, String?) -> Unit) {
    val search = rememberTextFieldState()
    val query = search.text.toString().trim()
    var kind by rememberSaveable { mutableStateOf<MediaKind?>(null) }
    var size by rememberSaveable { mutableStateOf(MediaSize.AnySize) }
    val filtered = kind != null || size != MediaSize.AnySize
    val matches = remember(media, kind, size, query) {
        if (!filtered && query.isEmpty()) media else media.filter {
            (kind == null || it.kind == kind) && size.includes(it.sizeBytes) && it.name.contains(query, true)
        }
    }
    val context = LocalContext.current
    LibraryCollection(
        section = LibrarySection.Media,
        items = matches,
        id = OsmiumMedia::id,
        title = OsmiumMedia::name,
        summary = { "${it.kind.label} · ${Formatter.formatFileSize(context, it.sizeBytes)}" },
        clearLabel = when {
            !filtered -> "Clear search"
            query.isEmpty() -> "Clear filters"
            else -> "Clear search and filters"
        },
        onClear = {
            search.setTextAndPlaceCursorAtEnd("")
            kind = null
            size = MediaSize.AnySize
        },
        dispatch = dispatch,
    ) {
        Column {
            OsmiumSearchField(search, "Search media", Modifier.heightIn(min = 56.dp), leadingIcon = OsmiumIcons.Search)
            Text(
                "${media.size} saved on this device",
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MediaFilter("All", kind == null) { kind = null }
                MediaKind.entries.forEach { option ->
                    MediaFilter(option.label, kind == option) { kind = option }
                }
            }
            Row(
                Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MediaSize.entries.forEach { option ->
                    MediaFilter(option.label, size == option) { size = option }
                }
            }
        }
    }
}

@Composable
private fun MediaFilter(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        modifier = Modifier.heightIn(min = 48.dp),
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(OsmiumIcons.Check, null, modifier = Modifier.size(16.dp)) }
        } else null,
    )
}

@Composable
private fun <T : Any> LibraryCollection(
    section: LibrarySection,
    items: List<T>,
    id: (T) -> String,
    title: (T) -> String,
    summary: (T) -> String,
    clearLabel: String,
    onClear: () -> Unit,
    dispatch: (String, String?) -> Unit,
    controls: @Composable () -> Unit,
) {
    val width = LocalPaneWidth.current
    val firstPane = LocalFirstPaneWidth.current
    val expanded = firstPane > 0.dp || width >= 840.dp
    val listWidth = when {
        firstPane > 0.dp -> firstPane
        expanded -> (width * 0.45f).coerceAtMost(520.dp)
        else -> width
    }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var removalId by rememberSaveable { mutableStateOf<String?>(null) }
    val selection = if (expanded) {
        selectedId?.let { selected -> items.firstOrNull { id(it) == selected } } ?: items.firstOrNull()
    } else null
    val media = section == LibrarySection.Media
    Row(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.width(listWidth).fillMaxHeight(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item {
                Box(Modifier.fillMaxWidth().padding(bottom = 8.dp)) { controls() }
            }
            if (items.isEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(if (media) "No matching media" else "No matching pages", style = MaterialTheme.typography.titleLarge)
                        FilledTonalButton(onClick = onClear, modifier = Modifier.heightIn(min = 48.dp)) { Text(clearLabel) }
                    }
                }
            }
            itemsIndexed(items, key = { _, item -> id(item) }) { index, item ->
                val itemId = id(item)
                val label = title(item)
                val shapes = ListItemDefaults.segmentedShapes(index, items.size)
                val leading: @Composable () -> Unit = { LibraryGlyph(media, itemId, label) }
                val headline: @Composable () -> Unit = {
                    Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val supporting: @Composable () -> Unit = {
                    Text(
                        remember(item, summary) { summary(item) },
                        maxLines = if (media) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (expanded) {
                    SegmentedListItem(
                        selected = item == selection,
                        onClick = { selectedId = itemId },
                        shapes = shapes,
                        modifier = Modifier.heightIn(min = 56.dp),
                        leadingContent = leading,
                        supportingContent = supporting,
                        content = headline,
                    )
                } else {
                    SegmentedListItem(
                        onClick = { dispatch(section.openAction, itemId) },
                        shapes = shapes,
                        modifier = Modifier.heightIn(min = 56.dp),
                        leadingContent = leading,
                        supportingContent = supporting,
                        trailingContent = {
                            LibraryMenu(section, itemId, label, dispatch, onRemove = { removalId = itemId })
                        },
                        content = headline,
                    )
                }
            }
        }
        if (selection != null) {
            Spacer(Modifier.width(LocalHingeGap.current))
            val itemId = id(selection)
            key(itemId) {
                LibraryDetail(
                    section = section,
                    id = itemId,
                    title = title(selection),
                    summary = remember(selection, summary) { summary(selection) },
                    mimeType = (selection as? OsmiumMedia)?.mimeType,
                    modifier = Modifier.weight(1f).fillMaxHeight().padding(16.dp),
                    dispatch = dispatch,
                    onRemove = { removalId = itemId },
                )
            }
        }
    }
    removalId?.let { target ->
        val item = items.firstOrNull { id(it) == target } ?: return@let
        val label = title(item)
        val address = if (!media && target != label) "\n\n$target" else ""
        ConfirmRemoval(
            title = if (media) "Delete media?" else "${section.removeLabel}?",
            message = when (section) {
                LibrarySection.Bookmarks -> "“$label” will be removed from your bookmarks.$address"
                LibrarySection.History -> "“$label” will be removed from your browsing history.$address"
                LibrarySection.Media -> "“$label” will be deleted from this device."
            },
            confirmLabel = if (media) "Delete" else "Remove",
            onDismiss = { removalId = null },
            onConfirm = { removalId = null; dispatch(section.removeAction, target) },
        )
    }
}

@Composable
private fun LibraryGlyph(media: Boolean, id: String, title: String) {
    Box(Modifier.clearAndSetSemantics {}) {
        if (media) {
            Surface(
                modifier = Modifier.size(40.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = MaterialTheme.shapes.medium,
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(OsmiumIcons.Download, null) }
            }
        } else {
            SiteGlyph(title, id, 40)
        }
    }
}

@Composable
private fun LibraryMenu(
    section: LibrarySection,
    id: String,
    title: String,
    dispatch: (String, String?) -> Unit,
    onRemove: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            Icon(OsmiumIcons.Menu, "Actions for $title")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            LibraryActions(section, id, dispatch, onRemove, dismissMenu = { open = false })
        }
    }
}

@Composable
private fun LibraryDetail(
    section: LibrarySection,
    id: String,
    title: String,
    summary: String,
    mimeType: String?,
    modifier: Modifier,
    dispatch: (String, String?) -> Unit,
    onRemove: () -> Unit,
) {
    Surface(modifier, shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibraryGlyph(section == LibrarySection.Media, id, title)
            Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            Text(summary, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (mimeType != null) Text(mimeType, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.size(8.dp))
            LibraryActions(section, id, dispatch, onRemove)
        }
    }
}

@Composable
private fun LibraryActions(
    section: LibrarySection,
    id: String,
    dispatch: (String, String?) -> Unit,
    onRemove: () -> Unit,
    dismissMenu: (() -> Unit)? = null,
) {
    @Composable
    fun Action(label: String, icon: ImageVector, primary: Boolean = false, onClick: () -> Unit) {
        if (dismissMenu != null) {
            DropdownMenuItem(
                text = { Text(label) },
                leadingIcon = { Icon(icon, null) },
                onClick = { dismissMenu(); onClick() },
            )
        } else {
            val content: @Composable RowScope.() -> Unit = {
                Icon(icon, null)
                Spacer(Modifier.width(8.dp))
                Text(label)
            }
            val modifier = Modifier.heightIn(min = 48.dp)
            if (primary) {
                Button(onClick = onClick, modifier = modifier, content = content)
            } else {
                TextButton(onClick = onClick, modifier = modifier, content = content)
            }
        }
    }

    Action("Open", OsmiumIcons.External, primary = true) { dispatch(section.openAction, id) }
    // Rust validates new-tab links as web URLs; internal about: pages can only open in place.
    if (section != LibrarySection.Media && (id.startsWith("https://", true) || id.startsWith("http://", true))) {
        Action("Open in new tab", OsmiumIcons.Tabs) { dispatch("open_link_new_tab", id) }
    }
    Action("Share", OsmiumIcons.Share) { dispatch(section.shareAction, id) }
    Action(section.removeLabel, OsmiumIcons.Trash, onClick = onRemove)
}

@Composable
private fun ConfirmRemoval(title: String, message: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
