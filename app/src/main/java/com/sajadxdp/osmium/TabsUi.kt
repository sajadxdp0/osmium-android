@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.sajadxdp.osmium

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import org.json.JSONObject

// Group names are nonblank. Null shows all tabs, the empty string only ungrouped tabs.
private const val Ungrouped = ""

@Composable
internal fun TabsPanel(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    val search = rememberTextFieldState()
    val query = search.text.toString().trim()
    val grid = rememberLazyGridState()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var organizeId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmCloseAll by rememberSaveable { mutableStateOf(false) }
    var focusAfterClose by remember { mutableStateOf<Int?>(null) }
    val groups = remember(state.tabs) { state.tabs.mapNotNull { it.groupName }.distinct() }
    LaunchedEffect(groups) {
        if (groups.isEmpty() || (filter != Ungrouped && filter !in groups)) filter = null
    }
    val tabs = remember(query, state.tabs, filter) {
        if (query.isEmpty() && filter == null) state.tabs else state.tabs.filter { tab ->
            (filter == null || tab.groupName.orEmpty() == filter) &&
                (query.isEmpty() || tab.title.contains(query, true) || tab.url.contains(query, true))
        }
    }
    fun clearFilters() {
        search.setTextAndPlaceCursorAtEnd("")
        filter = null
    }

    // Keep the same grid position on close, falling back to the preceding card at the end.
    val focusIndex = focusAfterClose?.coerceAtMost(tabs.lastIndex)?.takeIf { it >= 0 }
    LaunchedEffect(focusIndex) {
        if (focusIndex != null && grid.layoutInfo.visibleItemsInfo.none { it.key == tabs[focusIndex].id }) {
            grid.scrollToItem(focusIndex + 1) // The controls occupy the first full-width item.
        }
    }

    val firstPane = LocalFirstPaneWidth.current
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .then(if (firstPane > 0.dp) Modifier.width(firstPane) else Modifier.fillMaxWidth())
                .fillMaxHeight()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                state = grid,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                                Text("Tabs", style = MaterialTheme.typography.headlineMedium)
                                Text(
                                    "${state.tabs.size} open",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (state.tabs.size > 1) {
                                TextButton(onClick = { confirmCloseAll = true }) { Text("Close all") }
                            }
                        }
                        OsmiumSearchField(search, "Search tabs", leadingIcon = OsmiumIcons.Search)
                        if (groups.isNotEmpty()) {
                            TabGroupFilters(groups, filter) { filter = it }
                        }
                    }
                }
                if (tabs.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                when {
                                    query.isNotEmpty() -> "No matching tabs"
                                    filter == Ungrouped -> "No ungrouped tabs"
                                    else -> "Nothing open yet"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center,
                            )
                            if (query.isNotEmpty() || filter != null) {
                                TextButton(onClick = ::clearFilters) { Text("Show all tabs") }
                            }
                        }
                    }
                }
                itemsIndexed(tabs, key = { _, tab -> tab.id }) { index, tab ->
                    val focusModifier = if (index == focusIndex) {
                        val requester = remember { FocusRequester() }
                        LaunchedEffect(Unit) {
                            requester.requestFocus()
                            focusAfterClose = null
                        }
                        Modifier.focusRequester(requester)
                    } else Modifier
                    TabCard(
                        tab = tab,
                        modifier = Modifier.animateItem(
                            fadeInSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                            fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                        ).then(focusModifier),
                        onClick = { dispatch("select_tab", tab.id) },
                        onClose = {
                            if (tabs.size == 1) clearFilters()
                            focusAfterClose = index
                            dispatch("close_tab", tab.id)
                        },
                        onOrganize = { organizeId = tab.id },
                    )
                }
            }
            NewTabButton(groups) { group -> dispatch("new_tab", group) }
        }
    }

    organizeId?.let { id -> state.tabs.firstOrNull { it.id == id } }?.let { tab ->
        OrganizeTabDialog(
            tab = tab,
            groups = groups,
            onDismiss = { organizeId = null },
            onSetGroup = { name ->
                organizeId = null
                dispatch(
                    "set_tab_group",
                    JSONObject().put("tabId", tab.id).put("groupName", name ?: JSONObject.NULL).toString(),
                )
            },
        )
    }
    if (confirmCloseAll) {
        AlertDialog(
            onDismissRequest = { confirmCloseAll = false },
            icon = { Icon(OsmiumIcons.Tabs, null) },
            title = { Text("Close all tabs?") },
            text = { Text("Your bookmarks and history stay on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmCloseAll = false
                    clearFilters()
                    focusAfterClose = 0
                    dispatch("close_all_tabs", null)
                }) { Text("Close all") }
            },
            dismissButton = { TextButton(onClick = { confirmCloseAll = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun TabGroupFilters(groups: List<String>, filter: String?, onFilter: (String?) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { GroupChip("All", filter == null) { onFilter(null) } }
        item { GroupChip("Ungrouped", filter == Ungrouped) { onFilter(Ungrouped) } }
        items(groups, key = { it }) { name -> GroupChip(name, filter == name) { onFilter(name) } }
    }
}

@Composable
private fun GroupChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.widthIn(max = 240.dp).heightIn(min = 48.dp),
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = if (selected) ({ Icon(OsmiumIcons.Check, null, Modifier.size(16.dp)) }) else null,
    )
}

@Composable
private fun TabCard(
    tab: OsmiumTab,
    modifier: Modifier,
    onClick: () -> Unit,
    onClose: () -> Unit,
    onOrganize: () -> Unit,
) {
    val host = remember(tab.url) { urlHost(tab.url) }
    val title = tab.title.ifBlank { host.ifBlank { "New tab" } }
    val colors = MaterialTheme.colorScheme
    val contentColor = if (tab.active) colors.onPrimaryContainer else colors.onSurface
    Card(
        onClick = onClick,
        modifier = modifier.semantics { selected = tab.active },
        shape = MaterialTheme.shapes.extraLarge,
        border = if (tab.active) BorderStroke(2.dp, colors.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (tab.active) colors.primaryContainer else colors.surfaceContainer,
            contentColor = contentColor,
        ),
    ) {
        Column(Modifier.fillMaxWidth().padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TabGlyph(host.ifBlank { title }, tab.active, tab.loading)
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(OsmiumIcons.Close, "Close $title")
                }
            }
            Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        host,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tab.active) contentColor else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (tab.desktopMode) Icon(OsmiumIcons.Desktop, "Desktop site", Modifier.size(16.dp))
                }
            }
            TextButton(
                onClick = onOrganize,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                    contentDescription = "Organize $title" + (tab.groupName?.let { ", group $it" } ?: "")
                },
                colors = ButtonDefaults.textButtonColors(contentColor = if (tab.active) contentColor else colors.primary),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Icon(OsmiumIcons.Tabs, null, Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(tab.groupName ?: "Group", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private val tabGlyphMorph by lazy { Morph(MaterialShapes.Circle, MaterialShapes.Square) }

@Composable
private fun TabGlyph(label: String, active: Boolean, loading: Boolean) {
    val progress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "Active tab glyph",
    )
    val colors = MaterialTheme.colorScheme
    val background = if (active) colors.primary else colors.secondaryContainer
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(40.dp).drawWithCache {
                val path = Path()
                onDrawBehind {
                    scale(size.width, size.height, pivot = Offset.Zero) {
                        drawPath(tabGlyphMorph.toPath(progress.coerceIn(0f, 1f), path), background)
                    }
                }
            }.clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label.first().uppercaseChar().toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (active) colors.onPrimary else colors.onSecondaryContainer,
            )
        }
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.fillMaxSize().semantics { contentDescription = "Loading" },
                strokeWidth = 2.dp,
            )
        }
        if (active) {
            Icon(
                OsmiumIcons.Check,
                contentDescription = null,
                modifier = Modifier.align(Alignment.BottomEnd).size(20.dp)
                    .background(colors.onPrimary, CircleShape).padding(2.dp),
                tint = colors.primary,
            )
        }
    }
}

@Composable
private fun NewTabButton(groups: List<String>, onNewTab: (String?) -> Unit) {
    val modifier = Modifier.padding(vertical = 8.dp).widthIn(max = 360.dp).fillMaxWidth().heightIn(min = 56.dp)
    if (groups.isEmpty()) {
        Button(onClick = { onNewTab(null) }, modifier = modifier) { NewTabLabel() }
        return
    }
    var expanded by remember { mutableStateOf(false) }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val angle by animateFloatAsState(
        targetValue = (if (expanded) -90f else 90f) * direction,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "Tab group menu",
    )
    SplitButtonLayout(
        modifier = modifier,
        leadingButton = {
            SplitButtonDefaults.LeadingButton(
                onClick = { onNewTab(null) },
                modifier = Modifier.fillMaxWidth(),
                shapes = SplitButtonDefaults.leadingButtonShapesFor(56.dp),
            ) { NewTabLabel() }
        },
        trailingButton = {
            SplitButtonDefaults.TrailingButton(
                checked = expanded,
                onCheckedChange = { expanded = it },
                modifier = Modifier.widthIn(min = 56.dp).semantics {
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                },
                shapes = SplitButtonDefaults.trailingButtonShapesFor(56.dp),
            ) {
                Icon(
                    OsmiumIcons.ChevronRight,
                    contentDescription = "New tab in group",
                    modifier = Modifier.graphicsLayer { rotationZ = angle },
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                groups.forEach { group ->
                    DropdownMenuItem(
                        text = { Text(group) },
                        leadingIcon = { Icon(OsmiumIcons.Tabs, null) },
                        onClick = { expanded = false; onNewTab(group) },
                    )
                }
            }
        },
    )
}

@Composable
private fun NewTabLabel() {
    Icon(OsmiumIcons.Add, null)
    Spacer(Modifier.width(8.dp))
    Text("New tab", style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun OrganizeTabDialog(
    tab: OsmiumTab,
    groups: List<String>,
    onDismiss: () -> Unit,
    onSetGroup: (String?) -> Unit,
) {
    var groupName by rememberSaveable(tab.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(OsmiumIcons.Tabs, null) },
        title = { Text("Organize tab") },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Text(
                    tab.title.ifBlank { tab.url.ifBlank { "New tab" } },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (groups.isNotEmpty()) {
                    Text("Move to group", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleSmall)
                    groups.forEach { name ->
                        TextButton(onClick = { onSetGroup(name) }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (tab.groupName == name) "$name · current" else name,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                if (tab.groupName != null) {
                    TextButton(onClick = { onSetGroup(null) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Remove from group")
                    }
                }
                Text("Create group", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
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
            TextButton(onClick = { onSetGroup(groupName.trim()) }, enabled = groupName.isNotBlank()) {
                Text("Create group")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
