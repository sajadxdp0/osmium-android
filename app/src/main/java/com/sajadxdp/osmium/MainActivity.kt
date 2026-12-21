package com.sajadxdp.osmium

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.content.res.Configuration
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.FileProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.ExperimentalGeckoViewApi
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {
    @JvmField
    var nativeHandle: Long = 0

    private val gecko by lazy { GeckoBrowserBridge(this) }
    private var uiState by mutableStateOf(OsmiumUiState())
    private var fullScreen by mutableStateOf(false)
    private val checkingUpdates = AtomicBoolean(false)
    private var mediaRefresh: Job? = null
    private val windowInsetsController by lazy {
        WindowInsetsControllerCompat(window, window.decorView)
    }

    external fun nativeOnCreate(version: String): String
    external fun nativeOnResume()
    external fun nativeOnPause()
    external fun nativeOnDestroy()
    external fun nativeOnAction(action: String, payload: String?): String
    external fun nativeOnPageEvent(tabId: String, event: Int, value: String?, number: Int, flag: Boolean): String
    external fun nativeOnClearDataComplete(success: Boolean): String
    external fun nativeOnUpdateResult(tag: String?, url: String?, error: String?): String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RustBrowserCore.ensureLoaded()
        applySnapshot(nativeOnCreate(BuildConfig.VERSION_NAME))
        // AndroidX reapplies this style from the decor view after each configuration
        // change, including rotations and font changes. Respect the in-app override.
        val bars = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) {
            darkChrome(it.configuration)
        }
        enableEdgeToEdge(bars, bars)
        gecko.applyBrowserPreferences(
            uiState.trackingProtection,
            uiState.textSize,
            uiState.theme,
            uiState.fullAccessibilityTree,
        )
        // An incoming link may open a new tab. Don't also load the previous page
        // in the background; its session can be restored when the user selects it.
        val restored = uiState
        if (savedInstanceState == null) handleViewIntent(intent)
        if (restored.activeTabId == uiState.activeTabId && restored.url.isNotBlank()) {
            gecko.setDesktopModeGecko(restored.activeTabId, restored.desktopMode)
            gecko.activate(restored.activeTabId, restored.url)
        }
        setContent {
            OsmiumApp(
                state = uiState,
                dispatch = ::dispatch,
                browserView = gecko::view,
                pageProgress = gecko::pageProgress,
                fullScreen = fullScreen,
            )
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        gecko.discardDetachedViews()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleViewIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        gecko.resume()
        nativeOnResume()
    }

    override fun onPause() {
        nativeOnPause()
        gecko.pause()
        super.onPause()
    }

    override fun onDestroy() {
        gecko.dispose()
        nativeOnDestroy()
        super.onDestroy()
    }

    private fun dispatch(action: String, payload: String?) {
        if (action == "exit_fullscreen") {
            exitFullScreen()
            return
        }
        if (action == "reader_close") {
            uiState = uiState.copy(readerContent = null)
            return
        }
        val navigation = uiState.navigation
        navigation.navigate(action)?.let { next ->
            if (next.panel == "media" && navigation.panel != "media") refreshMediaLibrary()
            uiState = uiState.copy(navigation = next)
            return
        }
        when (action) {
            "media_open" -> {
                openStoredMedia(payload, share = false)
                return
            }
            "media_share" -> {
                openStoredMedia(payload, share = true)
                return
            }
            "media_delete" -> {
                deleteStoredMedia(payload)
                return
            }
        }
        when (action) {
            "navigate", "search", "open_entry", "open_link", "open_link_new_tab", "home", "clear_data" ->
                uiState = uiState.copy(navigation = BrowserNavigation(library = navigation.library), readerContent = null)
            "new_tab", "select_tab" ->
                uiState = uiState.copy(navigation = BrowserNavigation(library = navigation.library))
            "back", "forward", "reload" -> uiState = uiState.copy(readerContent = null)
        }
        applySnapshot(nativeOnAction(action, payload))
    }

    fun onPageEvent(tabId: String, event: Int, value: String?, number: Int, flag: Boolean) {
        applySnapshot(nativeOnPageEvent(tabId, event, value, number, flag))
    }

    internal fun onConnectionChanged(tabId: String) {
        if (uiState.activeTabId == tabId) {
            uiState = uiState.copy(secureConnection = gecko.connectionFor(tabId, uiState.url))
        }
    }

    fun onClearDataComplete(success: Boolean) {
        applySnapshot(nativeOnClearDataComplete(success))
    }

    private fun applySnapshot(snapshot: String) {
        if (snapshot.isBlank()) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread {
                if (!isFinishing && !isDestroyed) applySnapshot(snapshot)
            }
            return
        }
        val current = uiState
        val next = runCatching { parseSnapshot(snapshot, current) }.getOrNull() ?: return
        if (next == current) return
        uiState = next
        if (next.theme != current.theme) updateSystemBarAppearance()
    }

    private fun parseSnapshot(snapshot: String, current: OsmiumUiState): OsmiumUiState {
        val root = JSONObject(snapshot)
        val textSize = root.optDouble("textSize", current.textSize.toDouble())
            .toFloat()
            .takeIf { it.isFinite() }
            ?: current.textSize
        val activeTabId = root.optString("activeTabId", current.activeTabId)
        val url = root.optString("url", current.url)
        val readerContent = current.readerContent.takeIf {
            activeTabId == current.activeTabId && url == current.url
        }
        return OsmiumUiState(
            navigation = current.navigation,
            secureConnection = gecko.connectionFor(activeTabId, url),
            activeTabId = activeTabId,
            url = url,
            title = root.optString("title", current.title),
            loading = root.optBoolean("loading", current.loading),
            canGoBack = root.optBoolean("canGoBack", current.canGoBack),
            canGoForward = root.optBoolean("canGoForward", current.canGoForward),
            bookmarked = root.optBoolean("bookmarked", current.bookmarked),
            tabs = if (root.has("tabs")) root.optJSONArray("tabs").toTabList() else current.tabs,
            bookmarks = if (root.has("bookmarks")) root.optJSONArray("bookmarks").toEntryList() else current.bookmarks,
            history = if (root.has("history")) root.optJSONArray("history").toEntryList() else current.history,
            searchEngine = root.optString("searchEngine", current.searchEngine),
            updateStatus = root.optString("updateStatus", current.updateStatus),
            version = root.optString("version", current.version),
            error = root.optString("error", current.error),
            rendered = root.optBoolean("rendered", current.rendered),
            desktopMode = root.optBoolean("desktopMode", current.desktopMode),
            trackingProtection = root.optBoolean("trackingProtection", current.trackingProtection),
            fullAccessibilityTree = root.optBoolean("fullAccessibilityTree", current.fullAccessibilityTree),
            textSize = textSize,
            theme = root.optString("theme", current.theme),
            findVisible = root.optBoolean("findVisible", current.findVisible),
            findQuery = root.optString("findQuery", current.findQuery),
            findActive = root.optInt("findActive", current.findActive),
            findTotal = root.optInt("findTotal", current.findTotal),
            checkingUpdates = root.optBoolean("checkingUpdates", current.checkingUpdates),
            readerContent = readerContent,
            media = current.media,
        )
    }

    private fun JSONArray?.toTabList(): List<OsmiumTab> = buildList {
        val array = this@toTabList ?: return@buildList
        for (index in 0 until array.length()) {
            val tab = array.optJSONObject(index) ?: continue
            add(
                OsmiumTab(
                    id = tab.optString("id"),
                    title = tab.optString("title"),
                    url = tab.optString("url"),
                    active = tab.optBoolean("active"),
                    loading = tab.optBoolean("loading"),
                    desktopMode = tab.optBoolean("desktopMode"),
                    groupName = tab.optString("groupName").takeIf { it.isNotBlank() },
                    returnTo = tab.optString("returnTo").takeIf { it.isNotEmpty() },
                ),
            )
        }
    }

    private fun JSONArray?.toEntryList(): List<OsmiumEntry> = buildList {
        val array = this@toEntryList ?: return@buildList
        for (index in 0 until array.length()) {
            val entry = array.optJSONObject(index) ?: continue
            add(OsmiumEntry(entry.optString("title"), entry.optString("url")))
        }
    }


    internal fun currentTrackingProtection(): Boolean = uiState.trackingProtection
    internal fun currentFullAccessibilityTree(): Boolean = uiState.fullAccessibilityTree


    fun activateGeckoTab(tabId: String?) = gecko.activate(tabId)
    fun ensureGeckoTab(tabId: String, url: String) = gecko.activate(tabId, url)
    fun navigateGecko(tabId: String, url: String) = gecko.navigate(tabId, url)
    fun backGecko(tabId: String) = gecko.goBack(tabId)
    fun forwardGecko(tabId: String) = gecko.goForward(tabId)
    fun reloadGecko(tabId: String) = gecko.reload(tabId)
    fun stopGecko(tabId: String) = gecko.stop(tabId)
    fun closeGeckoTab(tabId: String) = gecko.close(tabId)
    fun clearGeckoData() = gecko.clearBrowsingData()
    fun setDesktopModeGecko(tabId: String, enabled: Boolean) = gecko.setDesktopModeGecko(tabId, enabled)
    fun findGecko(tabId: String, query: String) = gecko.findGecko(tabId, query)
    fun findNextGecko(tabId: String, forward: Boolean) = gecko.findNextGecko(tabId, forward)
    fun clearGeckoFinder(tabId: String) = gecko.clearGeckoFinder(tabId)
    fun setTrackingProtectionGecko(enabled: Boolean) = gecko.setTrackingProtectionGecko(enabled)
    fun setFullAccessibilityTreeGecko(enabled: Boolean) = gecko.setFullAccessibilityTreeGecko(enabled)
    fun setTextSizeGecko(factor: Float) = gecko.setTextSizeGecko(factor)
    fun setWebThemeGecko(theme: String) = gecko.setWebThemeGecko(theme)
    fun applyBrowserPreferences(
        trackingProtection: Boolean?,
        textSize: Float?,
        theme: String?,
        fullAccessibilityTree: Boolean?,
    ) = gecko.applyBrowserPreferences(trackingProtection, textSize, theme, fullAccessibilityTree)
    fun exitFullScreen() = gecko.exitFullScreen()

    fun updateFullScreen(enabled: Boolean) {
        if (fullScreen != enabled) {
            fullScreen = enabled
            if (enabled) {
                windowInsetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                windowInsetsController.show(WindowInsetsCompat.Type.systemBars())
            }
            updateSystemBarAppearance()
        }
    }

    private fun darkChrome(configuration: Configuration): Boolean = when (uiState.theme) {
        "light" -> false
        "dark" -> true
        else -> configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }

    private fun updateSystemBarAppearance() {
        val dark = darkChrome(resources.configuration)
        windowInsetsController.isAppearanceLightStatusBars = !dark
        windowInsetsController.isAppearanceLightNavigationBars = !dark
    }

    internal fun reserveWindow(parentId: String, uri: String): String? {
        if (uiState.activeTabId != parentId || uiState.panel != "browser" || isFinishing || isDestroyed) return null
        if (fullScreen) exitFullScreen()
        applySnapshot(nativeOnAction("open_window", uri))
        return uiState.activeTabId.takeUnless { it == parentId }
    }

    fun openLink(url: String) {
        if (fullScreen) exitFullScreen()
        dispatch("open_link", url)
    }

    @ExperimentalGeckoViewApi
    fun openReaderModeGecko(tabId: String, url: String) = gecko.openReaderMode(tabId, url)

    fun onReaderModeResult(tabId: String, url: String, readerable: Boolean) {
        runOnUiThread {
            if (uiState.activeTabId != tabId || uiState.url != url) return@runOnUiThread
            if (!readerable) showToast("Reader mode is unavailable for this page")
        }
    }

    fun onReaderModeContent(tabId: String, url: String, content: String) {
        runOnUiThread {
            if (uiState.activeTabId != tabId || uiState.url != url) return@runOnUiThread
            if (content.isBlank()) {
                showToast("Reader mode could not extract this page")
                return@runOnUiThread
            }
            uiState = uiState.copy(readerContent = content)
        }
    }

    fun onMediaSaved() {
        if (uiState.panel == "media") refreshMediaLibrary()
    }

    private fun refreshMediaLibrary() {
        if (isFinishing || isDestroyed) return
        mediaRefresh?.cancel()
        mediaRefresh = lifecycleScope.launch {
            val media = withContext(Dispatchers.IO) {
                MediaStorage.list(MediaStorage.root(this@MainActivity)).map { item ->
                    OsmiumMedia(item.id, item.name, item.mimeType, item.kind, item.sizeBytes, item.modifiedAt)
                }
            }
            uiState = uiState.copy(media = media)
        }
    }

    private fun deleteStoredMedia(id: String?) {
        if (id.isNullOrBlank()) return
        lifecycleScope.launch {
            val deleted = withContext(Dispatchers.IO) {
                MediaStorage.delete(MediaStorage.root(this@MainActivity), id)
            }
            refreshMediaLibrary()
            showToast(if (deleted) "Media removed" else "Could not remove this media")
        }
    }

    private fun openStoredMedia(id: String?, share: Boolean) {
        val item = uiState.media.firstOrNull { it.id == id }
        val file = id?.let { MediaStorage.resolve(MediaStorage.root(this), it) }
        if (item == null || file == null) {
            showToast("This media file is no longer available")
            refreshMediaLibrary()
            return
        }
        val uri = runCatching {
            FileProvider.getUriForFile(this, "$packageName.files", file)
        }.getOrNull() ?: run {
            showToast("Could not open this media")
            return
        }
        val intent = if (share) {
            Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = android.content.ClipData.newUri(contentResolver, item.name, uri)
            }
        } else {
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, item.mimeType)
        }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(Intent.createChooser(intent, if (share) "Share media" else "Open media"))
        } catch (_: ActivityNotFoundException) {
            showToast("No app can open this media")
        } catch (_: SecurityException) {
            showToast("This media cannot be opened safely")
        }
    }

    fun showToast(message: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        } else if (!isFinishing && !isDestroyed) {
            runOnUiThread {
                if (!isFinishing && !isDestroyed) Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (error: ActivityNotFoundException) {
            showToast("No app can open this link")
        } catch (error: SecurityException) {
            showToast("This link cannot be opened safely")
        }
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = runCatching { intent.data }.getOrNull() ?: return
        val scheme = uri.scheme?.lowercase().orEmpty()
        if ((scheme != "http" && scheme != "https") || uri.host.isNullOrBlank()) {
            showToast("This link is not supported")
            return
        }
        openLink(uri.toString())
    }

    fun shareAddress(url: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        try {
            startActivity(Intent.createChooser(send, "Share page"))
        } catch (error: ActivityNotFoundException) {
            showToast("No app can share this page")
        }
    }

    fun checkForUpdates() {
        if (!checkingUpdates.compareAndSet(false, true)) return
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val connection = URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection
                        try {
                            connection.connectTimeout = 8_000
                            connection.readTimeout = 8_000
                            connection.setRequestProperty("Accept", "application/vnd.github+json")
                            connection.setRequestProperty("User-Agent", "Osmium-Android")
                            check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                                "GitHub returned HTTP ${connection.responseCode}"
                            }
                            val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                            Triple(
                                release.getString("tag_name"),
                                release.optString("html_url").ifBlank { LATEST_RELEASE },
                                null,
                            )
                        } finally {
                            connection.disconnect()
                        }
                    }
                }
                result.onSuccess { applySnapshot(nativeOnUpdateResult(it.first, it.second, null)) }
                    .onFailure {
                        applySnapshot(nativeOnUpdateResult(null, null, "Could not reach GitHub. Try again."))
                    }
            } finally {
                checkingUpdates.set(false)
            }
        }
    }


    private companion object {
        const val PROJECT_REPOSITORY = "https://github.com/sajadxdp0/osmium-android"
        const val LATEST_RELEASE = "$PROJECT_REPOSITORY/releases/latest"
        const val LATEST_RELEASE_API = "https://api.github.com/repos/sajadxdp0/osmium-android/releases/latest"
    }
}
