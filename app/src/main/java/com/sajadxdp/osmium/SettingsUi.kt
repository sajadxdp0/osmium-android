package com.sajadxdp.osmium

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun SettingsPanel(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    val engines = listOf("DuckDuckGo", "Kagi", "Brave Search", "Startpage")
    val sliderState = rememberSliderState(value = state.textSize, trackRange = 0.85f..1.5f)
    LaunchedEffect(state.textSize) { sliderState.value = state.textSize }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        PanelHeader("Settings", "Make Osmium yours", onBack = { dispatch("close_panel", null) })
        LazyColumn(contentPadding = PaddingValues(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SectionLabel("APPEARANCE")
                Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        ChoiceRow("Follow system", state.theme == "system", { dispatch("theme", "system") }, "Match your device")
                        ChoiceRow("Light", state.theme == "light", { dispatch("theme", "light") })
                        ChoiceRow("Dark", state.theme == "dark", { dispatch("theme", "dark") })
                    }
                }
            }
            item {
                Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Page text size", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("Adjust text across all websites", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${(sliderState.value * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            state = sliderState,
                            onValueChange = { sliderState.value = it },
                            modifier = Modifier.semantics { this.contentDescription = "Page text size" },
                            onValueChangeFinished = { dispatch("text_size", sliderState.value.toString()) },
                        )
                        Row(Modifier.fillMaxWidth()) {
                            Text("Smaller", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.weight(1f))
                            Text("Larger", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                SectionLabel("ACCESSIBILITY")
                SettingSwitch(
                    "Full web accessibility tree",
                    "Expose all webpage controls to Android screen readers. May use more memory on complex pages.",
                    state.fullAccessibilityTree,
                ) { dispatch("full_accessibility_tree", it.toString()) }
            }
            item {
                SectionLabel("SEARCH")
                Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        engines.forEach { engine ->
                            ChoiceRow(engine, state.searchEngine == engine, { dispatch("search_engine", engine) })
                        }
                    }
                }
            }
            item {
                SectionLabel("PRIVACY & DATA")
                SettingSwitch(
                    "Tracking protection",
                    "Block known trackers, cryptominers, and fingerprinting.",
                    state.trackingProtection,
                ) { dispatch("tracking_protection", it.toString()) }
                SettingTile(OsmiumIcons.History, "Clear history", "Remove local visits; keep tabs and bookmarks") { dispatch("clear_history", null) }
                SettingTile(OsmiumIcons.Trash, "Clear browsing data", "History, cookies, cache, and site data") { dispatch("clear_data", null) }
                SettingTile(OsmiumIcons.Shield, "Privacy details", "Protections, permissions, and limitations") { dispatch("privacy", null) }
            }
            item {
                SectionLabel("OSMIUM")
                SettingTile(
                    OsmiumIcons.Update,
                    "Check for updates",
                    state.updateStatus.ifBlank { "See what’s new" },
                    onClick = { dispatch("check_updates", null) },
                    enabled = !state.checkingUpdates,
                )
                SettingTile(OsmiumIcons.Info, "About Osmium", "Version ${state.version}") { dispatch("about", null) }
            }
        }
    }
}

@Composable
internal fun AboutPanel(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        PanelHeader("About Osmium", "A quieter way to browse", onBack = { dispatch("close_panel", null) })
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.extraLarge) {
                    Column(Modifier.fillMaxWidth().padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        OsmiumBrandMark(82.dp, contentDescription = "Osmium")
                        Spacer(Modifier.padding(top = 16.dp))
                        Text("Osmium", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Version ${state.version}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.padding(top = 8.dp))
                        Text("Rust browser core · GeckoView engine", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                SettingTile(OsmiumIcons.Update, "Updates", state.updateStatus.ifBlank { "Check for the latest release" }, enabled = !state.checkingUpdates) { dispatch("check_updates", null) }
            }
            item { SettingTile(OsmiumIcons.Article, "Release notes", "See the latest changes") { dispatch("open_release", null) } }
            item { SettingTile(OsmiumIcons.Code, "Project repository", "Source, issues, and releases") { dispatch("open_repository", null) } }
            item { SettingTile(OsmiumIcons.Shield, "Privacy", "How Osmium handles your data") { dispatch("privacy", null) } }
        }
    }
}

@Composable
internal fun PrivacyPanel(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        PanelHeader("Privacy", "Clear protections, clear limits", onBack = { dispatch("close_panel", null) })
        LazyColumn(contentPadding = PaddingValues(bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
                    Column(Modifier.padding(22.dp)) {
                        Icon(OsmiumIcons.Shield, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.padding(top = 12.dp))
                        Text("On-device controls", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.padding(top = 6.dp))
                        Text(
                            "History and bookmarks stay in this app’s local storage. There is no account or cloud sync.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                SectionLabel("PROTECTIONS")
                SettingSwitch(
                    "Tracking protection",
                    "Known trackers, cryptomining, and fingerprinting protection.",
                    state.trackingProtection,
                ) { dispatch("tracking_protection", it.toString()) }
                SettingTile(OsmiumIcons.Lock, "Global Privacy Control", "Asks websites not to sell or share your data")
                SettingTile(OsmiumIcons.Shield, "Permissions", "Camera, microphone, and location are denied by default")
            }
            item {
                SectionLabel("WHAT OSMIUM DOESN’T DO")
                Text(
                    "Osmium is not an incognito or VPN browser. Websites still receive the requests needed to load. Searches are sent to ${state.searchEngine}. Extensions, private tabs, and per-site permission controls are not available.",
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                SectionLabel("YOUR DATA")
                SettingTile(OsmiumIcons.Bookmark, "Bookmarks", "${state.bookmarks.size} saved on this device") { dispatch("bookmarks", null) }
                SettingTile(OsmiumIcons.History, "Clear history", "Remove visits without closing tabs") { dispatch("clear_history", null) }
                SettingTile(OsmiumIcons.Trash, "Clear browsing data", "Closes tabs and removes history and site data") { dispatch("clear_data", null) }
            }
        }
    }
}
