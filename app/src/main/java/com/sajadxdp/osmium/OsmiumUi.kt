package com.sajadxdp.osmium

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.mozilla.geckoview.GeckoView

@Immutable
data class OsmiumUiState(
    val panel: String = "browser",
    val activeTabId: String = "",
    val url: String = "",
    val title: String = "",
    val loading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val bookmarked: Boolean = false,
    val tabs: List<OsmiumTab> = emptyList(),
    val bookmarks: List<OsmiumEntry> = emptyList(),
    val history: List<OsmiumEntry> = emptyList(),
    val searchEngine: String = "DuckDuckGo",
    val updateStatus: String = "",
    val version: String = "0.7.2",
    val error: String = "",
    val rendered: Boolean = false,
    val desktopMode: Boolean = false,
    val trackingProtection: Boolean = true,
    val fullAccessibilityTree: Boolean = false,
    val textSize: Float = 1f,
    val theme: String = "system",
    val findVisible: Boolean = false,
    val findQuery: String = "",
    val findActive: Int = 0,
    val findTotal: Int = 0,
    val checkingUpdates: Boolean = false,
    val readerContent: String? = null,
    val media: List<OsmiumMedia> = emptyList(),
)

@Immutable
data class OsmiumTab(
    val id: String,
    val title: String,
    val url: String,
    val active: Boolean,
    val loading: Boolean = false,
    val desktopMode: Boolean = false,
    val groupName: String? = null,
)

@Immutable
data class OsmiumEntry(val title: String, val url: String)

@Immutable
data class OsmiumMedia(
    val id: String,
    val name: String,
    val mimeType: String,
    val kind: MediaKind,
    val sizeBytes: Long,
    val modifiedAt: Long,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OsmiumApp(
    state: OsmiumUiState,
    dispatch: (String, String?) -> Unit,
    browserView: (String) -> GeckoView,
    fullScreen: Boolean = false,
) {
    val systemDark = LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val dark = when (state.theme) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }
    var clearConfirm by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var siteInfoOpen by remember { mutableStateOf(false) }
    val uiDispatch: (String, String?) -> Unit = { action, payload ->
        if (action == "clear_data") clearConfirm = true else dispatch(action, payload)
    }
    BackHandler { dispatch(if (fullScreen) "exit_fullscreen" else "system_back", null) }
    BackHandler(enabled = state.readerContent != null && state.panel == "browser") {
        dispatch("reader_close", null)
    }
    BackHandler(enabled = menuOpen || siteInfoOpen || clearConfirm) {
        menuOpen = false
        siteInfoOpen = false
        clearConfirm = false
    }

    OsmiumTheme(darkTheme = dark) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            val insets = WindowInsets.safeDrawing.asPaddingValues()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (fullScreen) Modifier else Modifier.padding(insets)),
            ) {
                AnimatedContent(
                    targetState = state.panel,
                    label = "browser panel",
                    modifier = Modifier.weight(1f),
                ) { panel ->
                    when (panel) {
                        "browser" -> BrowserContent(state, uiDispatch, browserView, { menuOpen = true }, { siteInfoOpen = true }, fullScreen)
                        "tabs" -> TabsPanel(state, uiDispatch)
                        "bookmarks" -> EntriesPanel("Bookmarks", "Saved on this device", state.bookmarks, OsmiumIcons.Bookmark, uiDispatch)
                        "history" -> EntriesPanel("History", "Your recent visits", state.history, OsmiumIcons.History, uiDispatch, action = "history")
                        "media" -> MediaPanel(state.media, uiDispatch)
                        "settings" -> SettingsPanel(state, uiDispatch)
                        "about" -> AboutPanel(state, uiDispatch)
                        "privacy" -> PrivacyPanel(state, uiDispatch)
                        else -> BrowserContent(state, uiDispatch, browserView, { menuOpen = true }, { siteInfoOpen = true }, fullScreen)
                    }
                }
                AnimatedVisibility(
                    visible = state.panel == "browser" && !fullScreen,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    BottomBar(state, uiDispatch)
                }
            }

            if (menuOpen) {
                val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
                ModalBottomSheet(
                    onDismissRequest = { menuOpen = false },
                    sheetState = sheetState,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    MenuSheet(
                        state = state,
                        dismiss = { menuOpen = false },
                        dispatch = { action, payload -> menuOpen = false; uiDispatch(action, payload) },
                        confirmClear = { menuOpen = false; clearConfirm = true },
                    )
                }
            }
            if (siteInfoOpen) {
                val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
                ModalBottomSheet(
                    onDismissRequest = { siteInfoOpen = false },
                    sheetState = sheetState,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    SiteInfoSheet(state, uiDispatch) { siteInfoOpen = false }
                }
            }
            if (clearConfirm) {
                AlertDialog(
                    onDismissRequest = { clearConfirm = false },
                    icon = { Icon(OsmiumIcons.Trash, null, tint = MaterialTheme.colorScheme.error) },
                    title = { Text("Clear browsing data?") },
                    text = { Text("This removes local history, cookies, cache, and site data. Open tabs will close. Bookmarks and downloaded media stay on this device.") },
                    confirmButton = {
                        Button(
                            onClick = { clearConfirm = false; dispatch("clear_data", null) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        ) { Text("Clear data") }
                    },
                    dismissButton = { TextButton(onClick = { clearConfirm = false }) { Text("Cancel") } },
                )
            }
        }
    }
}

@Composable
private fun SiteInfoSheet(state: OsmiumUiState, dispatch: (String, String?) -> Unit, dismiss: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 24.dp).padding(bottom = 28.dp)) {
        Text("Site information", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(urlHost(state.url).ifBlank { "No site open" }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.padding(top = 20.dp))
        SettingSwitch(
            "Tracking protection",
            if (state.trackingProtection) "Blocks known trackers, cryptominers, and fingerprinting." else "Disabled for new and active browsing sessions.",
            state.trackingProtection,
        ) { dispatch("tracking_protection", it.toString()) }
        Spacer(Modifier.padding(top = 10.dp))
        SettingTile(
            OsmiumIcons.Lock,
            "Connection",
            when {
                state.url.isBlank() -> "Enter an address to visit a site"
                !state.rendered || state.error.isNotBlank() -> when (urlScheme(state.url)) {
                    "https" -> "HTTPS requested; connection security is not confirmed"
                    "http" -> "HTTP requested; the page did not finish loading"
                    else -> "Connection security is not confirmed"
                }
                urlScheme(state.url) == "https" -> "Encrypted with HTTPS"
                urlScheme(state.url) == "http" -> "Not encrypted — avoid sending sensitive information"
                else -> "Internal browser page"
            },
        )
        Text(
            "Camera, microphone, location, and other site permissions are denied by default. Search queries go to ${state.searchEngine}.",
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 18.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = dismiss, modifier = Modifier.padding(start = 6.dp)) { Text("Done") }
    }
}
