package com.sajadxdp.osmium

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import org.mozilla.geckoview.GeckoView

@Immutable
data class OsmiumUiState(
    val navigation: BrowserNavigation = BrowserNavigation(),
    val secureConnection: Boolean? = null,
    val activeTabId: String = "",
    val url: String = "",
    val title: String = "",
    val loading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val bookmarked: Boolean = false,
    val tabs: List<OsmiumTab> = emptyList(),
    val bookmarks: List<OsmiumEntry> = emptyList(),
    val history: List<OsmiumEntry> = emptyList(),
    val searchEngine: String = "DuckDuckGo",
    val updateStatus: String = "",
    val version: String = BuildConfig.VERSION_NAME,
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
) {
    val panel: String get() = navigation.panel
}

@Immutable
data class OsmiumTab(
    val id: String,
    val title: String,
    val url: String,
    val active: Boolean,
    val loading: Boolean = false,
    val desktopMode: Boolean = false,
    val groupName: String? = null,
    val returnTo: String? = null,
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

private enum class PageSheet { Menu, SiteInfo, Verification }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OsmiumApp(
    state: OsmiumUiState,
    dispatch: (String, String?) -> Unit,
    browserView: (String) -> GeckoView,
    pageProgress: (String) -> Float,
    fullScreen: Boolean = false,
) {
    val systemDark = LocalConfiguration.current.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val dark = when (state.theme) {
        "light" -> false
        "dark" -> true
        else -> systemDark
    }
    var clearConfirm by remember { mutableStateOf(false) }
    var sheet by remember(state.activeTabId, state.panel) { mutableStateOf<PageSheet?>(null) }
    var editing by remember { mutableStateOf(false) }
    val panels = rememberSaveableStateHolder()
    val uiDispatch: (String, String?) -> Unit = { action, payload ->
        when (action) {
            "clear_data" -> clearConfirm = true
            "site_info" -> sheet = PageSheet.SiteInfo
            "verification_help" -> sheet = PageSheet.Verification
            else -> dispatch(action, payload)
        }
    }
    val browsing = state.panel == "browser"
    BackHandler(
        enabled = fullScreen || (browsing && (state.readerContent != null || state.findVisible ||
            state.canGoBack || state.url.isNotBlank() || state.tabs.size > 1)),
    ) {
        val action = when {
            fullScreen -> "exit_fullscreen"
            state.readerContent != null -> "reader_close"
            else -> "system_back"
        }
        dispatch(action, null)
    }

    OsmiumTheme(darkTheme = dark) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            AdaptiveShell(state, fullScreen, browsing && editing, onSelect = { dispatch(it, null) }) { tabletop ->
                BackPreview(state.panel, onCommit = { dispatch("close_panel", null) }) {
                    if (browsing) {
                        BrowserContent(
                            state, uiDispatch, browserView, pageProgress,
                            openMenu = { sheet = PageSheet.Menu },
                            openSiteInfo = { sheet = PageSheet.SiteInfo },
                            fullScreen = fullScreen,
                            onAddressEditingChange = { editing = it },
                            tabletopHeight = tabletop,
                        )
                    } else {
                        val destination = if (state.navigation.inLibrary) "library" else state.panel
                        panels.SaveableStateProvider(destination) {
                            when (destination) {
                                "tabs" -> TabsPanel(state, uiDispatch)
                                "library" -> LibraryPanel(state, uiDispatch)
                                "settings" -> SettingsPanel(state, uiDispatch)
                                "about" -> AboutPanel(state, uiDispatch)
                                "privacy" -> PrivacyPanel(state, uiDispatch)
                            }
                        }
                    }
                }
            }

            sheet?.let { current ->
                val dismiss = { sheet = null }
                val sheetState = rememberBottomSheetState(
                    initialValue = SheetValue.Hidden,
                    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
                )
                // The outer modifier precedes Material's drag offset. Let the moving
                // sheet own its backing so controls never slide over exposed page text.
                ModalBottomSheet(
                    onDismissRequest = dismiss,
                    sheetState = sheetState,
                    shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
                    modifier = Modifier.sheetPane(),
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    when (current) {
                        PageSheet.Menu -> MenuSheet(state, dismiss) { action, payload ->
                            dismiss()
                            uiDispatch(action, payload)
                        }
                        PageSheet.SiteInfo -> SiteInfoSheet(state, uiDispatch, dismiss)
                        PageSheet.Verification -> VerificationSheet(state, dismiss) { tabId ->
                            dismiss()
                            dispatch("select_tab", tabId)
                        }
                    }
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
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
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
        Text("Site information", style = MaterialTheme.typography.titleLargeEmphasized)
        Text(
            text = android.net.Uri.parse(state.url).authority.orEmpty().substringAfterLast('@'),
            style = MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.padding(top = 16.dp))
        val verified = state.secureConnection == true && state.error.isBlank() && state.rendered
        SettingTile(
            if (verified) OsmiumIcons.Lock else OsmiumIcons.Info,
            "Connection",
            when {
                verified -> "Gecko verified the encrypted connection to this site."
                state.error.isNotBlank() -> state.error
                state.secureConnection == false || urlScheme(state.url) == "http" ->
                    "Not secure. Avoid sending sensitive information."
                else -> "Connection security has not been confirmed."
            },
        )
        Spacer(Modifier.padding(top = 8.dp))
        SettingSwitch(
            OsmiumIcons.Shield, "Tracking protection for all sites",
            if (state.trackingProtection) "Blocks known trackers, cryptominers, and fingerprinting." else "Disabled for all browsing sessions.",
            state.trackingProtection,
        ) { dispatch("tracking_protection", it.toString()) }
        Text(
            "Camera, microphone, location, and other site permissions are denied by default. Search queries go to ${state.searchEngine}.",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SettingTile(OsmiumIcons.Shield, "Verification help", "Find a linked tab or get help with repeated checks.") {
            dispatch("verification_help", null)
        }
        TextButton(onClick = dismiss) { Text("Done") }
    }
}
