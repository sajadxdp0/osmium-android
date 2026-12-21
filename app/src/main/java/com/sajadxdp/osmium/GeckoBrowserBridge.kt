package com.sajadxdp.osmium

import android.content.Context
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.widget.Toast
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ExperimentalGeckoViewApi
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.PageExtractionController
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/** Narrow JNI boundary for GeckoView's Java-only Android View and session API. */
internal class GeckoBrowserBridge(private val activity: MainActivity) {
    private var textSize = 1f
    private var colorScheme = GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
    // A blank start page, Library and Settings don't need to start the engine.
    private val engine = lazy(LazyThreadSafetyMode.NONE) {
        (activity.application as OsmiumApplication).runtime.also {
            it.settings.setFontSizeFactor(textSize)
            it.settings.setPreferredColorScheme(colorScheme)
        }
    }
    private val runtime by engine
    private val sessions = LinkedHashMap<String, GeckoSession>()
    private val views = LinkedHashMap<String, GeckoView>()
    private val loadProgress = mutableMapOf<String, MutableIntState>()
    private var trackingProtection = activity.currentTrackingProtection()
    private var fullAccessibilityTree = activity.currentFullAccessibilityTree()
    private val desktopModes = mutableMapOf<String, Boolean>()
    private val tabUrls = mutableMapOf<String, String>()
    private val finderRequests = mutableMapOf<String, FindRequest>()
    private val connections = mutableMapOf<String, Connection>()
    private var activeId: String? = null

    private class FindRequest(val query: String)

    private class Connection(val origin: Uri, val secure: Boolean)

    // A security callback may precede a redirect's location callback. Never lend
    // the previous origin's lock to the address currently shown in the toolbar.
    fun connectionFor(tabId: String, url: String): Boolean? {
        val connection = connections[tabId] ?: return null
        val page = Uri.parse(url)
        if (!page.scheme.equals(connection.origin.scheme, ignoreCase = true) ||
            !page.host.equals(connection.origin.host, ignoreCase = true) ||
            page.port != connection.origin.port
        ) return null
        return connection.secure
    }

    fun pageProgress(tabId: String): Float = (loadProgress[tabId]?.intValue ?: 0) / 100f

    fun view(tabId: String): GeckoView {
        views[tabId]?.let { return it }
        // A session owns page history, not its SurfaceView. Don't hold a detached
        // view tree per background tab, but reuse the live one after panel visits.
        discardDetachedViews()
        val session = sessions[tabId]?.takeIf { it.isOpen } ?: reopenSession(tabId)
        val view = GeckoView(activity).apply { setSession(session) }
        views[tabId] = view
        if (activeId == tabId) session.apply { setActive(true); setFocused(true) }
        return view
    }

    // Detached SurfaceViews miss window resizes and can reattach with their old buffer
    // dimensions. Keep the live page and its scroll position, not the stale view.
    fun discardDetachedViews() {
        val iterator = views.values.iterator()
        while (iterator.hasNext()) {
            val view = iterator.next()
            if (!view.isAttachedToWindow) {
                view.releaseSession()
                iterator.remove()
            }
        }
    }

    private fun createSession(tabId: String): GeckoSession {
        val session = GeckoSession()
        session.settings.apply {
            setUseTrackingProtection(trackingProtection)
            setFullAccessibilityTree(fullAccessibilityTree)
            setSuspendMediaWhenInactive(true)
            applyDesktopMode(desktopModes[tabId] == true)
        }
        sessions[tabId] = session
        val progress = loadProgress.getOrPut(tabId) { mutableIntStateOf(0) }
        progress.intValue = 0
        attachDelegates(tabId, session, progress)
        return session
    }

    private fun reopenSession(tabId: String): GeckoSession {
        val previous = sessions.remove(tabId)
        connections.remove(tabId)
        views[tabId]?.releaseSession()
        previous?.let { session ->
            session.setFocused(false)
            session.setActive(false)
            runCatching { session.close() }
        }
        val replacement = createSession(tabId)
        replacement.open(runtime)
        views[tabId]?.setSession(replacement)
        if (activeId == tabId) replacement.apply { setActive(true); setFocused(true) }
        return replacement
    }


    fun navigate(tabId: String, url: String) {
        if (url.isBlank()) return
        tabUrls[tabId] = url
        connections.remove(tabId)
        val session = sessions[tabId]?.takeIf { it.isOpen } ?: reopenSession(tabId)
        loadProgress[tabId]?.intValue = 0
        runCatching { session.loadUri(url) }.onFailure {
            activity.showToast("Could not open this link")
        }
    }

    @ExperimentalGeckoViewApi
    fun openReaderMode(tabId: String, url: String) {
        val session = sessions[tabId]?.takeIf { it.isOpen }
        if (session == null) {
            activity.onReaderModeResult(tabId, url, false)
            return
        }
        runCatching { session.sessionPageExtractor.getPageMetadata() }
            .onSuccess { result ->
                result.accept(
                    { metadata ->
                        if (sessions[tabId] === session) {
                            if (metadata?.isReaderable == true) {
                                extractReaderContent(session, tabId, url)
                            } else {
                                activity.onReaderModeResult(tabId, url, false)
                            }
                        }
                    },
                    {
                        if (sessions[tabId] === session) {
                            activity.onReaderModeResult(tabId, url, false)
                        }
                    },
                )
            }
            .onFailure { activity.onReaderModeResult(tabId, url, false) }
    }

    @ExperimentalGeckoViewApi
    private fun extractReaderContent(session: GeckoSession, tabId: String, url: String) {
        runCatching {
            session.sessionPageExtractor.getPageContent(PageExtractionController.ContentParams(true, true))
        }
            .onSuccess { result ->
                result.accept(
                    { content ->
                        if (sessions[tabId] === session) {
                            if (content != null) {
                                activity.onReaderModeContent(tabId, url, content)
                            } else {
                                activity.onReaderModeResult(tabId, url, false)
                            }
                        }
                    },
                    {
                        if (sessions[tabId] === session) {
                            activity.onReaderModeResult(tabId, url, false)
                        }
                    },
                )
            }
            .onFailure { activity.onReaderModeResult(tabId, url, false) }
    }

    fun activate(tabId: String?, url: String? = null) {
        val previous = activeId
        if (previous != tabId) {
            previous?.let { sessions[it]?.apply { setFocused(false); setActive(false) } }
        }
        activeId = tabId
        if (tabId == null) return
        val existing = sessions[tabId]?.takeIf { it.isOpen }
        if (existing != null) {
            if (previous != tabId) existing.apply { setActive(true); setFocused(true) }
        } else if (!url.isNullOrBlank()) {
            navigate(tabId, url)
        }
    }

    fun goBack(tabId: String) { runCatching { sessions[tabId]?.goBack() } }
    fun goForward(tabId: String) { runCatching { sessions[tabId]?.goForward() } }

    fun reload(tabId: String) {
        val url = tabUrls[tabId]?.takeIf { it.isNotBlank() } ?: return
        val session = sessions[tabId]
        if (session == null || !session.isOpen) {
            runCatching { reopenSession(tabId).loadUri(url) }.onFailure {
                activity.showToast("Could not reload this page")
            }
        } else {
            runCatching { session.reload() }.onFailure {
                activity.showToast("Could not reload this page")
            }
        }
    }

    fun stop(tabId: String) { runCatching { sessions[tabId]?.stop() } }

    fun close(tabId: String) {
        if (activeId == tabId) activeId = null
        desktopModes.remove(tabId)
        tabUrls.remove(tabId)
        finderRequests.remove(tabId)
        loadProgress.remove(tabId)
        connections.remove(tabId)
        val session = sessions.remove(tabId)
        val view = views.remove(tabId)
        if (session == null && view == null) return
        session?.apply { runCatching { setFocused(false); setActive(false) } }
        view?.let {
            it.releaseSession()
            (it.parent as? android.view.ViewGroup)?.removeView(it)
        }
        session?.let { runCatching { it.close() } }
    }

    fun pause() { activeId?.let { runCatching { sessions[it]?.apply { setFocused(false); setActive(false) } } } }
    fun resume() { activeId?.let { runCatching { sessions[it]?.apply { setActive(true); setFocused(true) } } } }

    fun setDesktopModeGecko(tabId: String, enabled: Boolean) {
        val session = sessions[tabId]
        val settings = session?.settings
        val agent = if (enabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        val viewport = if (enabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
        else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        val changed = desktopModes[tabId] != enabled ||
            (settings != null && (settings.userAgentMode != agent || settings.viewportMode != viewport))
        desktopModes[tabId] = enabled
        if (!changed || session == null) return
        session.settings.applyDesktopMode(enabled)
        if (session.isOpen) runCatching { session.reload() }.onFailure {
            activity.showToast("Could not switch desktop mode")
        }
    }

    fun findGecko(tabId: String, query: String) {
        val session = sessions[tabId] ?: return
        find(session, tabId, query, GeckoSession.FINDER_FIND_FORWARD)
    }

    fun findNextGecko(tabId: String, forward: Boolean) {
        val session = sessions[tabId] ?: return
        val query = finderRequests[tabId]?.query ?: return
        val flags = if (forward) GeckoSession.FINDER_FIND_FORWARD
        else GeckoSession.FINDER_FIND_BACKWARDS
        find(session, tabId, query, flags)
    }

    fun clearGeckoFinder(tabId: String) {
        finderRequests.remove(tabId)
        runCatching { sessions[tabId]?.finder?.clear() }
    }

    fun setTrackingProtectionGecko(enabled: Boolean) {
        trackingProtection = enabled
        sessions.values.forEach { runCatching { it.settings.setUseTrackingProtection(enabled) } }
    }

    fun setFullAccessibilityTreeGecko(enabled: Boolean) {
        fullAccessibilityTree = enabled
        sessions.values.forEach { runCatching { it.settings.setFullAccessibilityTree(enabled) } }
    }

    fun setTextSizeGecko(factor: Float) {
        if (!factor.isFinite()) return
        textSize = factor.coerceIn(0.75f, 2f)
        if (engine.isInitialized()) runtime.settings.setFontSizeFactor(textSize)
    }

    fun setWebThemeGecko(theme: String) {
        colorScheme = when (theme.lowercase()) {
            "light" -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            "dark" -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
            else -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
        }
        if (engine.isInitialized()) runtime.settings.setPreferredColorScheme(colorScheme)
    }

    fun applyBrowserPreferences(
        trackingProtection: Boolean?,
        textSize: Float?,
        theme: String?,
        fullAccessibilityTree: Boolean?,
    ) {
        trackingProtection?.let(::setTrackingProtectionGecko)
        fullAccessibilityTree?.let(::setFullAccessibilityTreeGecko)
        textSize?.let(::setTextSizeGecko)
        theme?.let(::setWebThemeGecko)
    }

    fun exitFullScreen() {
        activeId?.let { sessions[it]?.exitFullScreen() }
        activity.updateFullScreen(false)
    }

    fun clearBrowsingData() {
        closeAll()
        runtime.storageController.clearData(StorageController.ClearFlags.ALL).accept(
            { activity.runOnUiThread { activity.onClearDataComplete(true) } },
            { activity.runOnUiThread { activity.onClearDataComplete(false) } },
        )
    }

    fun closeAll() {
        val ids = sessions.keys + views.keys + desktopModes.keys + tabUrls.keys
        ids.toList().forEach(::close)
        activeId = null
    }

    fun dispose() {
        closeAll()
    }

    private fun GeckoSessionSettings.applyDesktopMode(enabled: Boolean) {
        val agent = if (enabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        val viewport = if (enabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
        else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        setUserAgentMode(agent)
        setViewportMode(viewport)
    }

    private fun find(session: GeckoSession, tabId: String, query: String, flags: Int) {
        val request = FindRequest(query)
        finderRequests[tabId] = request
        fun isCurrent() = sessions[tabId] === session && finderRequests[tabId] === request
        fun reportFailure() {
            if (isCurrent()) {
                activity.onPageEvent(tabId, RustBrowserCore.PAGE_FINDER_RESULT, null, 0, false)
            }
        }
        runCatching { session.finder.find(query, flags) }.onSuccess { result ->
            result.accept(
                { found ->
                    if (isCurrent()) {
                        activity.onPageEvent(
                            tabId,
                            RustBrowserCore.PAGE_FINDER_RESULT,
                            found?.current?.toString() ?: "-1",
                            found?.total?.coerceAtLeast(0) ?: 0,
                            found?.found ?: false,
                        )
                    }
                },
                { reportFailure() },
            )
        }.onFailure {
            activity.window.decorView.post { reportFailure() }
        }
    }

    private fun rememberUrl(tabId: String, url: String?) {
        if (url.isNullOrBlank()) return
        if (url != "about:blank" || tabUrls[tabId].isNullOrBlank()) tabUrls[tabId] = url
    }

    private fun attachDelegates(tabId: String, session: GeckoSession, load: MutableIntState) {
        session.setProgressDelegate(object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (sessions[tabId] !== session) return
                load.intValue = 0
                connections.remove(tabId)
                rememberUrl(tabId, url)
                clearGeckoFinder(tabId)
                activity.onPageEvent(tabId, RustBrowserCore.PAGE_START, url, 0, false)
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation,
            ) {
                if (sessions[tabId] !== session) return
                val origin = securityInfo.origin?.let(Uri::parse)
                if (origin == null || origin.host.isNullOrEmpty()) {
                    connections.remove(tabId)
                } else {
                    val verified = securityInfo.isSecure && !securityInfo.isException &&
                        securityInfo.mixedModeActive != GeckoSession.ProgressDelegate.SecurityInformation.CONTENT_LOADED &&
                        securityInfo.mixedModePassive != GeckoSession.ProgressDelegate.SecurityInformation.CONTENT_LOADED
                    connections[tabId] = Connection(origin, verified)
                }
                activity.onConnectionChanged(tabId)
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                if (sessions[tabId] === session) load.intValue = progress.coerceIn(0, 100)
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                if (sessions[tabId] !== session) return
                activity.onPageEvent(tabId, RustBrowserCore.PAGE_STOP, null, 0, success)
            }
        })
        session.setContentDelegate(object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (sessions[tabId] !== session) return
                activity.onPageEvent(tabId, RustBrowserCore.PAGE_TITLE, title, 0, false)
            }

            override fun onCloseRequest(session: GeckoSession) {
                if (sessions[tabId] !== session) return
                activity.onPageEvent(tabId, RustBrowserCore.PAGE_CLOSE, null, 0, false)
            }

            override fun onFirstComposite(session: GeckoSession) {
                if (sessions[tabId] !== session) return
                activity.onPageEvent(tabId, RustBrowserCore.PAGE_FIRST_COMPOSITE, null, 0, true)
            }

            override fun onFirstContentfulPaint(session: GeckoSession) {
                if (sessions[tabId] !== session) return
                activity.onPageEvent(tabId, RustBrowserCore.PAGE_FIRST_COMPOSITE, null, 0, true)
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                if (sessions[tabId] === session && tabId == activeId) activity.updateFullScreen(fullScreen)
            }

            override fun onCrash(session: GeckoSession) {
                if (sessions[tabId] !== session) return
                activity.onPageEvent(
                    tabId,
                    RustBrowserCore.PAGE_CRASH,
                    "This page crashed. Reload to try again.",
                    0,
                    false,
                )
            }

            override fun onKill(session: GeckoSession) {
                if (sessions[tabId] !== session) return
                activity.onPageEvent(
                    tabId,
                    RustBrowserCore.PAGE_CRASH,
                    "Android stopped this page to save memory. Reopen the tab to continue.",
                    0,
                    false,
                )
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                download(response)
            }
        })
        session.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest,
            ): GeckoResult<AllowOrDeny> {
                if (sessions[tabId] !== session) return GeckoResult.deny()
                val uri = runCatching { Uri.parse(request.uri) }.getOrNull()
                    ?: return GeckoResult.deny()
                val scheme = uri.scheme?.lowercase().orEmpty()
                if (request.target == GeckoSession.NavigationDelegate.TARGET_WINDOW_NEW) {
                    if (!request.hasUserGesture || tabId != activeId) return GeckoResult.deny()
                    if (request.uri == "about:blank") return GeckoResult.allow()
                    if (uri.host.isNullOrBlank() || uri.userInfo != null) return GeckoResult.deny()
                }
                if (scheme == "http" || scheme == "https") return GeckoResult.allow()
                if (scheme == "about") return GeckoResult.allow()
                if (scheme.isEmpty() || scheme == "javascript" || scheme == "file") {
                    return GeckoResult.deny()
                }
                if (request.hasUserGesture) activity.openExternal(uri.toString())
                return GeckoResult.deny()
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                if (sessions[tabId] !== session || activeId != tabId) return null
                val childId = activity.reserveWindow(tabId, uri) ?: return null
                // Gecko opens this fresh session itself, preserving POST, postMessage,
                // target names and the site's own noopener policy.
                rememberUrl(childId, uri)
                return GeckoResult.fromValue(createSession(childId))
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError,
            ): GeckoResult<String?> {
                if (sessions[tabId] !== session) return GeckoResult.fromValue(null)
                connections.remove(tabId)
                activity.onPageEvent(tabId, RustBrowserCore.PAGE_ERROR, loadErrorMessage(error.code), 0, false)
                return GeckoResult.fromValue(null)
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                if (sessions[tabId] !== session) return
                activity.onPageEvent(tabId, RustBrowserCore.PAGE_CAN_GO_BACK, null, 0, canGoBack)
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                if (sessions[tabId] !== session) return
                activity.onPageEvent(tabId, RustBrowserCore.PAGE_CAN_GO_FORWARD, null, 0, canGoForward)
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean,
            ) {
                if (sessions[tabId] !== session) return
                rememberUrl(tabId, url)
                activity.onPageEvent(tabId, RustBrowserCore.PAGE_LOCATION, url, 0, false)
            }
        })
        session.setPermissionDelegate(object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission,
            ): GeckoResult<Int> = GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)

            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<String>?,
                callback: GeckoSession.PermissionDelegate.Callback,
            ) = callback.reject()

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback,
            ) = callback.reject()
        })
    }

    private fun download(response: WebResponse) {
        val uri = runCatching { Uri.parse(response.uri) }.getOrNull()
        if (uri == null || uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) {
            runCatching { response.body?.close() }
            activity.showToast("This download link is not supported")
            return
        }
        if (response.statusCode !in 200..299) {
            runCatching { response.body?.close() }
            activity.showToast("Download failed: server returned HTTP ${response.statusCode}")
            return
        }
        val disposition = response.header("Content-Disposition")
        val mime = response.header("Content-Type")?.substringBefore(';')?.trim()
            ?.takeIf { it.contains('/') && !it.any(Char::isISOControl) }
        val guessed = URLUtil.guessFileName(response.uri, disposition, mime)
        val name = DownloadFiles.sanitizeFilename(guessed)
        val extensionMime = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
        val downloadType = mime
            ?.takeUnless { it.equals("application/octet-stream", ignoreCase = true) }
            ?: extensionMime
            ?: mime
            ?: "application/octet-stream"
        val body = response.body ?: run {
            activity.showToast("Download failed: response body is unavailable")
            return
        }
        val mediaKind = MediaKind.fromMimeType(downloadType)
        val app = activity.application as OsmiumApplication
        val context = app.applicationContext
        app.launchDownload {
            val saved = try {
                withContext(Dispatchers.IO) {
                    if (mediaKind != null) {
                        MediaStorage.save(context, name, downloadType, body) != null
                    } else {
                        writeDownload(context, body, name, downloadType)
                    }
                }
            } finally {
                runCatching { body.close() }
            }
            if (saved && mediaKind != null) activity.onMediaSaved()
            val message = when {
                !saved -> "Could not download $name"
                mediaKind != null -> "Saved $name to Media"
                else -> "Downloaded $name"
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun writeDownload(context: Context, body: InputStream, name: String, mime: String): Boolean = body.use { input ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            var destination: Uri? = null
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val inserted = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@use false
                destination = inserted
                val output = resolver.openOutputStream(inserted)
                if (output == null) {
                    resolver.delete(inserted, null, null)
                    return@use false
                }
                output.use { stream -> input.copyTo(stream) }
                val complete = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                if (resolver.update(inserted, complete, null, null) == 0) {
                    resolver.delete(inserted, null, null)
                    false
                } else {
                    true
                }
            } catch (error: Exception) {
                destination?.let { resolver.delete(it, null, null) }
                false
            }
        } else {
            var file: File? = null
            try {
                val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: return@use false
                file = DownloadFiles.create(directory, name) ?: return@use false
                file.outputStream().use { stream -> input.copyTo(stream) }
                true
            } catch (error: Exception) {
                file?.delete()
                false
            }
        }
    }


    private fun WebResponse.header(name: String): String? = headers.entries
        .firstOrNull { it.key.equals(name, ignoreCase = true) }
        ?.value
        ?.trim()

    private fun sanitizeFilename(name: String?): String {
        val cleaned = name.orEmpty()
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .trimStart('.')
            .take(120)
            .trimEnd('.', ' ')
        return cleaned.ifBlank { "download" }
    }

    private fun loadErrorMessage(code: Int): String = when (code) {
        WebRequestError.ERROR_OFFLINE -> "You're offline. Check your connection and try again."
        WebRequestError.ERROR_NET_TIMEOUT -> "The site took too long to respond."
        WebRequestError.ERROR_UNKNOWN_HOST -> "Could not find this website. Check the address."
        WebRequestError.ERROR_CONNECTION_REFUSED -> "The website refused the connection."
        WebRequestError.ERROR_NET_RESET, WebRequestError.ERROR_NET_INTERRUPT -> "The connection was interrupted."
        WebRequestError.ERROR_REDIRECT_LOOP -> "The website redirected too many times."
        WebRequestError.ERROR_SECURITY_SSL, WebRequestError.ERROR_SECURITY_BAD_CERT,
        WebRequestError.ERROR_BAD_HSTS_CERT -> "The website's security certificate is not valid."
        WebRequestError.ERROR_HTTPS_ONLY -> "This site is only available over HTTPS."
        WebRequestError.ERROR_PORT_BLOCKED -> "This website uses a blocked port."
        WebRequestError.ERROR_MALFORMED_URI -> "The website address is invalid."
        WebRequestError.ERROR_UNKNOWN_PROTOCOL -> "This link uses an unsupported protocol."
        WebRequestError.ERROR_FILE_NOT_FOUND -> "The requested file could not be found."
        WebRequestError.ERROR_FILE_ACCESS_DENIED -> "Access to this file was denied."
        WebRequestError.ERROR_PROXY_CONNECTION_REFUSED -> "The proxy refused the connection."
        WebRequestError.ERROR_UNKNOWN_PROXY_HOST -> "Could not find the proxy server."
        WebRequestError.ERROR_SAFEBROWSING_MALWARE_URI -> "This site was blocked because it may contain malware."
        WebRequestError.ERROR_SAFEBROWSING_UNWANTED_URI -> "This site was blocked as unwanted software."
        WebRequestError.ERROR_SAFEBROWSING_HARMFUL_URI,
        WebRequestError.ERROR_SAFEBROWSING_PHISHING_URI -> "This site was blocked as deceptive or harmful."
        WebRequestError.ERROR_CONTENT_CRASHED -> "The page content crashed. Reload to try again."
        WebRequestError.ERROR_CORRUPTED_CONTENT, WebRequestError.ERROR_INVALID_CONTENT_ENCODING -> "The page content is damaged or unsupported."
        else -> "Could not load this page. Try again."
    }

}
