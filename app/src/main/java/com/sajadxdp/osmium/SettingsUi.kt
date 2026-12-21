package com.sajadxdp.osmium

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val themes = listOf("system" to "System", "light" to "Light", "dark" to "Dark")
private val searchEngines = listOf("DuckDuckGo", "Kagi", "Brave Search", "Startpage")

@Composable
internal fun SettingsPanel(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    SettingsPage("Settings", onBack = { dispatch("close_panel", null) }, flexible = true) {
        item {
            SettingsSection("Appearance") {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        ThemePicker(state.theme) { dispatch("theme", it) }
                        PageTextSize(state.textSize) { dispatch("text_size", it.toString()) }
                    }
                }
                SettingSwitch(
                    "Full web accessibility tree",
                    "Expose all page controls to Android screen readers. Complex pages may use more memory.",
                    state.fullAccessibilityTree,
                ) { dispatch("full_accessibility_tree", it.toString()) }
            }
        }
        item {
            SettingsSection("Search") {
                Column(
                    Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    val colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    searchEngines.forEachIndexed { index, engine ->
                        val current = engine == state.searchEngine
                        SegmentedListItem(
                            selected = current,
                            onClick = { if (!current) dispatch("search_engine", engine) },
                            shapes = ListItemDefaults.segmentedShapes(index, searchEngines.size),
                            colors = colors,
                            leadingContent = { RadioButton(selected = current, onClick = null) },
                        ) { Text(engine) }
                    }
                }
            }
        }
        item {
            SettingsSection("Privacy and data") {
                TrackingProtection(state, dispatch)
                SettingTile(OsmiumIcons.Shield, "Privacy details", "Protections, permissions and limits") {
                    dispatch("privacy", null)
                }
                ClearOptions(dispatch)
            }
        }
        item {
            SettingsSection("About") {
                SettingTile(OsmiumIcons.Info, "About Osmium", "Version ${state.version}") { dispatch("about", null) }
                UpdateTile(state, dispatch)
            }
        }
    }
}

@Composable
internal fun PrivacyPanel(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    SettingsPage("Privacy", onBack = { dispatch("close_panel", null) }) {
        item {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(OsmiumIcons.Shield, contentDescription = null, modifier = Modifier.size(32.dp))
                    Text("On this device", style = MaterialTheme.typography.titleLargeEmphasized)
                    Text("Osmium stores your history and bookmarks locally. There’s no account or cloud sync.")
                }
            }
        }
        item {
            SettingsSection("Protections") {
                TrackingProtection(state, dispatch)
                SettingTile(OsmiumIcons.Lock, "Global Privacy Control", "Asks sites not to sell or share your data.")
                SettingTile(OsmiumIcons.Shield, "Site permissions", "Camera, microphone and location are denied by default.")
            }
        }
        item {
            SettingsSection("Your data") {
                SettingTile(OsmiumIcons.Bookmark, "Bookmarks", "${state.bookmarks.size} saved on this device") {
                    dispatch("bookmarks", null)
                }
                ClearOptions(dispatch)
            }
        }
        item {
            SettingsSection("What sites can see") {
                Text(
                    "Sites receive the requests needed to load pages. Searches go to ${state.searchEngine}. " +
                        "Osmium doesn’t provide private tabs, a VPN, extensions or per-site permission controls.",
                    modifier = Modifier.padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun AboutPanel(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    SettingsPage("About", onBack = { dispatch("close_panel", null) }) {
        item {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OsmiumBrandMark(80.dp)
                    Text("Osmium", style = MaterialTheme.typography.headlineMediumEmphasized)
                    Text("Version ${state.version}", textAlign = TextAlign.Center)
                    Text(
                        "Rust browser core · GeckoView engine",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UpdateTile(state, dispatch)
                SettingTile(OsmiumIcons.Article, "Release notes", "See the latest changes on GitHub") {
                    dispatch("open_release", null)
                }
                SettingTile(OsmiumIcons.Code, "Project repository", "Source, issues and releases on GitHub") {
                    dispatch("open_repository", null)
                }
                SettingTile(OsmiumIcons.Shield, "Privacy", "How Osmium handles your data") { dispatch("privacy", null) }
            }
        }
    }
}

@Composable
private fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    flexible: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val scroll = if (flexible) {
        TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    } else {
        TopAppBarDefaults.pinnedScrollBehavior()
    }
    val titleContent: @Composable () -> Unit = { Text(title, Modifier.semantics { heading() }) }
    val back: @Composable () -> Unit = {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) { Icon(OsmiumIcons.Back, "Back") }
    }
    // The shell owns system insets and supplies a single unobstructed pane.
    val insets = WindowInsets(0, 0, 0, 0)
    Column(Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection), horizontalAlignment = Alignment.CenterHorizontally) {
        if (flexible) {
            LargeFlexibleTopAppBar(title = titleContent, navigationIcon = back, windowInsets = insets, scrollBehavior = scroll)
        } else {
            TopAppBar(title = titleContent, navigationIcon = back, windowInsets = insets, scrollBehavior = scroll)
        }
        LazyColumn(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            content = content,
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            Modifier.padding(horizontal = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.primary,
        )
        content()
    }
}

@Composable
private fun ThemePicker(theme: String, onSelect: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        // Reserve space for the longest label, the check and button padding. At
        // large type sizes use full-width choices instead of shrinking the text.
        val labelSize = MaterialTheme.typography.labelLarge.fontSize
        val minButtonWidth = with(LocalDensity.current) { labelSize.toDp() * 4 } + 40.dp
        val gap = ButtonGroupDefaults.ConnectedSpaceBetween
        if (maxWidth < minButtonWidth * themes.size + gap * (themes.size - 1)) {
            Column {
                themes.forEach { (value, label) ->
                    ChoiceRow(label, value == theme, onClick = { onSelect(value) })
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                themes.forEachIndexed { index, (value, label) ->
                    val active = value == theme
                    ToggleButton(
                        checked = active,
                        onCheckedChange = { if (it) onSelect(value) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                            role = Role.RadioButton
                            selected = active
                        },
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            themes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        if (active) Icon(OsmiumIcons.Check, null, Modifier.padding(end = 4.dp).size(16.dp))
                        Text(label)
                    }
                }
            }
        }
    }
}

@Composable
private fun PageTextSize(size: Float, onChange: (Float) -> Unit) {
    val slider = rememberSliderState(value = size, trackRange = 0.85f..1.5f)
    LaunchedEffect(size) { slider.value = size }
    val percent = "${(slider.value * 100).roundToInt()}%"
    Column {
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Page text size", Modifier.weight(1f), style = MaterialTheme.typography.bodyLargeEmphasized)
            Text(percent, style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            state = slider,
            onValueChange = { slider.value = it },
            onValueChangeFinished = { onChange(slider.value) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
                contentDescription = "Page text size"
                stateDescription = percent
            },
        )
    }
}

@Composable
private fun TrackingProtection(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    SettingSwitch(
        "Tracking protection",
        "Block known trackers, cryptominers and fingerprinting scripts.",
        state.trackingProtection,
    ) { dispatch("tracking_protection", it.toString()) }
}

@Composable
private fun UpdateTile(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        SettingTile(
            OsmiumIcons.Update,
            "Check for updates",
            state.updateStatus.ifBlank { "Check GitHub for the latest release" },
            enabled = !state.checkingUpdates,
        ) { dispatch("check_updates", null) }
    }
}

@Composable
private fun ClearOptions(dispatch: (String, String?) -> Unit) {
    var confirmHistory by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        SegmentedListItem(
            onClick = { confirmHistory = true },
            shapes = ListItemDefaults.segmentedShapes(0, 2),
            colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.semantics { role = Role.Button },
            leadingContent = { Icon(OsmiumIcons.History, null) },
            supportingContent = { Text("Remove visits only. Keep tabs, bookmarks and site data.") },
        ) { Text("Clear history") }
        SegmentedListItem(
            onClick = { dispatch("clear_data", null) },
            shapes = ListItemDefaults.segmentedShapes(1, 2),
            colors = ListItemDefaults.segmentedColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                leadingContentColor = MaterialTheme.colorScheme.error,
            ),
            modifier = Modifier.semantics { role = Role.Button },
            leadingContent = { Icon(OsmiumIcons.Trash, null) },
            supportingContent = { Text("Close tabs and remove history, cookies, cache and site data. Keep bookmarks and downloads.") },
        ) { Text("Clear browsing data") }
    }
    if (confirmHistory) {
        AlertDialog(
            onDismissRequest = { confirmHistory = false },
            modifier = Modifier.verticalScroll(rememberScrollState()),
            shape = MaterialTheme.shapes.large,
            // Scroll the entire prompt in short windows. AlertDialog's separate
            // text slot is weighted and needs a bounded height.
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Clear history?", Modifier.semantics { heading() })
                    Text(
                        "This removes all visits from Osmium’s history on this device. Open tabs, bookmarks, " +
                            "downloads, cookies and other site data stay. You can’t undo this.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmHistory = false
                        dispatch("clear_history", null)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("Clear history") }
            },
            dismissButton = { TextButton(onClick = { confirmHistory = false }) { Text("Cancel") } },
        )
    }
}
