package com.sajadxdp.osmium

import android.net.Uri
import android.system.Os
import android.system.OsConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.mozilla.geckoview.GeckoView

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BrowserContent(
    state: OsmiumUiState,
    dispatch: (String, String?) -> Unit,
    browserView: (String) -> GeckoView,
    pageProgress: (String) -> Float,
    openMenu: () -> Unit,
    openSiteInfo: () -> Unit,
    fullScreen: Boolean = false,
    onAddressEditingChange: (Boolean) -> Unit = {},
    tabletopHeight: Dp = 0.dp,
) {
    val tabletop = !fullScreen && tabletopHeight > 0.dp
    val dockOnTop = !tabletop && (LocalPaneWidth.current >= 600.dp || LocalWindowInfo.current.containerDpSize.height < 480.dp)
    val ime = WindowInsets.ime.exclude(WindowInsets.systemBars)
    val imeTarget = WindowInsets.imeAnimationTarget.exclude(WindowInsets.systemBars)
    val hingeGap = LocalHingeGap.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val editingChanged by rememberUpdatedState(onAddressEditingChange)
    val finding = state.findVisible && state.url.isNotBlank() && state.readerContent == null
    var editing by rememberSaveable(state.activeTabId, fullScreen, finding) { mutableStateOf(false) }
    // There is one draft per editing session. Redirects, IME insets and posture changes must
    // never replace the draft or reset its selection/composition while the user is typing.
    val address = if (editing) {
        // Programmatic select-all shouldn't open two floating handle windows while
        // the IME is moving. The value-based field shows handles on touch selection.
        rememberSaveable(stateSaver = TextFieldValue.Saver) {
            mutableStateOf(TextFieldValue(state.url, TextRange(0, state.url.length)))
        }
    } else null
    val cancel = {
        keyboard?.hide()
        focusManager.clearFocus()
        editing = false
    }
    val submit: (String, String) -> Unit = { action, input ->
        if (input.isNotBlank()) {
            cancel()
            dispatch(action, input)
        }
    }
    if (editing) {
        DisposableEffect(Unit) {
            editingChanged(true)
            onDispose { editingChanged(false) }
        }
    }
    BackHandler(enabled = editing, onBack = cancel)

    // Keep a single composition slot for both the editor and GeckoView. Moving the dock is
    // placement, not reparenting; neither suggestions nor progress resize the live page.
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            Box(contentAlignment = Alignment.Center) {
                if (!fullScreen) {
                    if (finding) FindBar(state, dispatch)
                    else AddressDock(
                        state, address, openMenu, openSiteInfo, dispatch,
                        startEditing = { editing = true },
                        cancel = cancel,
                        go = { submit("navigate", it) },
                    )
                }
            }
            Box {
                BrowserViewport(state, dispatch, browserView, pageProgress, fullScreen, dockOnTop, editing)
                if (editing) {
                    Box(
                        Modifier.matchParentSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.16f))
                            .clearAndSetSemantics {}
                            .clickable(interactionSource = null, indication = null, onClick = cancel),
                    )
                }
            }
            Box(contentAlignment = Alignment.Center) {
                if (address != null) AddressSuggestions(address.value.text.trim(), state, dockOnTop, submit)
            }
        },
    ) { (controls, viewport, suggestions), constraints ->
        val width = constraints.maxWidth
        val keyboardHeight = if (editing) ime.getBottom(this) else 0
        val height = (constraints.maxHeight - keyboardHeight).coerceAtLeast(0)
        val dock = controls.measure(Constraints.fixedWidth(width).copy(maxHeight = height))
        val aboveHinge = tabletopHeight.roundToPx()
        val belowHinge = aboveHinge + hingeGap.roundToPx()
        // A software keyboard can cover the entire lower screen in tabletop posture.
        val split = tabletop && height - belowHinge >= dock.height
        val usableHeight = if (tabletop && !split) minOf(height, aboveHinge) else height
        val dockY = if (dockOnTop) 0 else usableHeight - dock.height
        val pageHeight = if (split) aboveHinge else (usableHeight - dock.height).coerceAtLeast(0)
        val viewportHeight = if (editing && !tabletop) (constraints.maxHeight - dock.height).coerceAtLeast(0) else pageHeight
        val page = viewport.measure(Constraints.fixed(width, viewportHeight))
        // Measure suggestions against the settled keyboard height while it rises.
        // Only their position needs to follow each frame of the inset animation.
        val available = when {
            split -> dockY - belowHinge
            editing && !tabletop -> pageHeight - (imeTarget.getBottom(this) - keyboardHeight).coerceAtLeast(0)
            else -> pageHeight
        }
        // In compact landscape the IME can leave less than one row plus list insets.
        // Keep the editor usable; the list returns as soon as the keyboard retracts.
        val results = if (editing && available >= 80.dp.roundToPx()) {
            suggestions.measure(Constraints.fixedWidth(width).copy(maxHeight = available))
        } else null
        layout(width, constraints.maxHeight) {
            page.placeRelative(0, if (dockOnTop) dock.height else 0)
            dock.placeRelative(0, dockY)
            results?.placeRelative(0, if (dockOnTop) dock.height else dockY - results.height)
        }
    }
}

@Composable
private fun BrowserViewport(
    state: OsmiumUiState,
    dispatch: (String, String?) -> Unit,
    browserView: (String) -> GeckoView,
    pageProgress: (String) -> Float,
    fullScreen: Boolean,
    dockOnTop: Boolean,
    editing: Boolean,
) {
    val viewport = if (editing) Modifier.clearAndSetSemantics {} else Modifier
    Box(viewport.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (state.url.isBlank()) {
            HomeContent(state, dispatch)
        } else if (state.activeTabId.isNotEmpty()) {
            key(state.activeTabId) {
                // Keep the same view, session and scroll offset through Reader. Invisible
                // pages keep their bounds but don't compete for input or TalkBack focus.
                val covered = state.readerContent != null || state.error.isNotBlank()
                AndroidView(
                    factory = { browserView(state.activeTabId) },
                    modifier = Modifier.fillMaxSize(),
                    update = { it.visibility = if (covered) View.INVISIBLE else View.VISIBLE },
                )
                if (state.readerContent != null) {
                    ReaderPage(state.title, state.url, state.readerContent) { dispatch("reader_close", null) }
                } else if (state.error.isNotBlank()) {
                    PageError(state, dispatch)
                } else if (!fullScreen && state.loading) {
                    PageProgress(
                        rendered = state.rendered,
                        modifier = Modifier.align(if (dockOnTop) Alignment.TopCenter else Alignment.BottomCenter),
                        progress = { pageProgress(state.activeTabId) },
                    )
                } else if (!fullScreen && !state.rendered) {
                    // A stopped request can finish without a first paint or an error.
                    var stopped by remember(state.url) { mutableStateOf(false) }
                    LaunchedEffect(state.url) { delay(500); stopped = true }
                    if (stopped) TextButton(onClick = { dispatch("reload", null) }) { Text("Retry loading") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PageProgress(rendered: Boolean, modifier: Modifier, progress: () -> Float) {
    val started by remember(progress) { derivedStateOf { progress() > 0f } }
    if (started) {
        LinearProgressIndicator(
            progress = progress,
            // Mask a single measured bar rather than interpolating four fake stages.
            // TalkBack and the fill still follow Gecko's exact progress.
            modifier = modifier.fillMaxWidth().height(4.dp).drawWithCache {
                val gap = 4.dp.toPx()
                val width = (size.width - 3 * gap) / 4
                val mask = Path()
                repeat(4) { index ->
                    val x = index * (width + gap)
                    mask.addRoundRect(RoundRect(x, 0f, x + width, size.height, size.height / 2, size.height / 2))
                }
                onDrawWithContent { clipPath(mask) { this@onDrawWithContent.drawContent() } }
            },
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            gapSize = 4.dp,
            drawStopIndicator = {},
        )
    } else if (!rendered) {
        var waiting by remember { mutableStateOf(false) }
        var animate by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(400)
            animate = coroutineContext[MotionDurationScale]?.scaleFactor != 0f
            waiting = true
        }
        if (waiting) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (animate) {
                        LoadingIndicator(Modifier.size(40.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Loading page…", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ReaderPage(title: String, url: String, content: String, close: () -> Unit) {
    Column(Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Reader mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(
                    urlHost(url), style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = close) { Text("Done") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
            Text(title.ifBlank { "Article" }, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMediumEmphasized)
            Spacer(Modifier.height(24.dp))
            SelectionContainer {
                Text(content, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 30.sp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AddressDock(
    state: OsmiumUiState,
    address: MutableState<TextFieldValue>?,
    openMenu: () -> Unit,
    openSiteInfo: () -> Unit,
    dispatch: (String, String?) -> Unit,
    startEditing: () -> Unit,
    cancel: () -> Unit,
    go: (String) -> Unit,
) {
    val editing = address != null
    val hasPage = state.url.isNotBlank()
    val compact = !editing && hasPage && WindowInsets.isImeVisible
    val height = if (compact) 48.dp else SearchBarDefaults.InputFieldHeight
    val colors = MaterialTheme.colorScheme
    val fieldColor by animateColorAsState(
        if (editing) colors.surfaceContainerLow else colors.surfaceContainerHigh,
        MaterialTheme.motionScheme.fastEffectsSpec(), label = "Address focus",
    )
    // While typing the keyboard moves this row over the viewport, not just over our canvas.
    Surface(color = if (editing) colors.surface else Color.Transparent, contentColor = colors.onSurface) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = if (compact) 0.dp else 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (editing || hasPage || state.canGoBack) {
                    IconButton(
                        onClick = {
                            when {
                                editing -> cancel()
                                state.readerContent != null -> dispatch("reader_close", null)
                                else -> dispatch("back", null)
                            }
                        },
                        modifier = Modifier.size(48.dp),
                    ) { Icon(OsmiumIcons.Back, if (editing) "Cancel editing" else "Back") }
                }
                val shape = SearchBarDefaults.inputFieldShape
                Surface(
                    modifier = Modifier.weight(1f).padding(end = if (editing) 0.dp else 48.dp)
                        .heightIn(min = height),
                    shape = shape,
                    color = fieldColor,
                    contentColor = colors.onSurface,
                    border = if (editing) BorderStroke(2.dp, colors.primary) else null,
                ) {
                    if (address != null) {
                        AddressEditor(address, go)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (hasPage) SiteInfoButton(state.secureConnection, openSiteInfo)
                            Row(
                                Modifier.weight(1f).heightIn(min = height)
                                    .clickable(role = Role.Button, onClickLabel = "Edit address", onClick = startEditing)
                                    .padding(end = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (!hasPage) {
                                    Icon(OsmiumIcons.Search, null, Modifier.padding(horizontal = 12.dp), tint = colors.onSurfaceVariant)
                                }
                                val origin = remember(state.url) {
                                    Uri.parse(state.url).encodedAuthority?.substringAfterLast('@')?.ifBlank { null } ?: state.url
                                }
                                Text(
                                    if (hasPage) origin else "Search or enter address",
                                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                                    color = if (hasPage) colors.onSurface else colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = if (hasPage) TextOverflow.StartEllipsis else TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            if (!editing) {
                IconButton(
                    onClick = openMenu,
                    modifier = Modifier.align(Alignment.CenterEnd).size(48.dp),
                ) {
                    Icon(OsmiumIcons.Menu, "More")
                }
            }
        }
    }
}

@Composable
private fun SiteInfoButton(secure: Boolean?, openSiteInfo: () -> Unit) {
    val description = when (secure) {
        true -> "Site information, secure connection"
        false -> "Site information, connection not secure"
        null -> "Site information, connection security unknown"
    }
    IconButton(onClick = openSiteInfo, modifier = Modifier.size(48.dp)) {
        Icon(
            when (secure) {
                true -> OsmiumIcons.Lock
                false -> OsmiumIcons.Info
                null -> OsmiumIcons.Globe
            },
            description,
            tint = if (secure == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AddressEditor(address: MutableState<TextFieldValue>, go: (String) -> Unit) {
    var draft by address
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(address) {
        if (focusRequester.requestFocus()) keyboard?.show()
    }
    Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            value = draft,
            onValueChange = { draft = it },
            modifier = Modifier.weight(1f).focusRequester(focusRequester)
                .semantics { contentDescription = "Search or enter address" },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface, textDirection = TextDirection.Ltr,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { go(draft.text) }),
            decorationBox = { inner ->
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                    if (draft.text.isEmpty()) {
                        Text(
                            "Search or enter address", style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (draft.text.isNotEmpty()) {
            IconButton(onClick = { draft = TextFieldValue() }, modifier = Modifier.size(48.dp)) {
                Icon(OsmiumIcons.Close, "Clear address")
            }
        }
    }
}

// This is a display hint only. The Go key always uses Rust's resolver, including local
// addresses and !bangs; Search deliberately bypasses address resolution.
private fun looksLikeAddress(query: String): Boolean {
    if (query.startsWith("https://", true) || query.startsWith("http://", true) || query.startsWith("about:", true)) return true
    if ('.' in query && query.none { it.isWhitespace() }) return true
    if (query.startsWith("localhost", true) && (query.length == 9 || query[9] in ":/?#")) return true
    // Only numeric, local IP literals get an implicit HTTP scheme. Never resolve a host
    // (or send any part of an unfinished query off device) to generate a suggestion.
    if (query.startsWith('[')) {
        val end = query.indexOf(']')
        if (end < 2) return false
        val address = Os.inet_pton(OsConstants.AF_INET6, query.substring(1, end)) ?: return false
        return address.isLoopbackAddress || address.isLinkLocalAddress || (address.address[0].toInt() and 0xfe) == 0xfc
    }
    if (!query.first().isDigit() || '.' !in query) return false
    val host = query.takeWhile { it !in ":/?#" }
    val address = Os.inet_pton(OsConstants.AF_INET, host) ?: return false
    return address.isLoopbackAddress || address.isLinkLocalAddress || address.isSiteLocalAddress
}

private val shortcut = Regex("(?:^|\\s)(!wiki|!w|!youtube|!yt|!github|!gh|!reddit|!r|!mdn|!stackoverflow|!so)(?=\\s|$)", RegexOption.IGNORE_CASE)

@Composable
private fun AddressSuggestions(
    query: String,
    state: OsmiumUiState,
    dockOnTop: Boolean,
    submit: (String, String) -> Unit,
) {
    if (query.isEmpty()) return
    val direct = remember(query) { looksLikeAddress(query) }
    val bang = remember(query) { shortcut.find(query)?.groupValues?.get(1)?.takeUnless { it == query } }
    val matches = remember(query, state.bookmarks, state.history) {
        buildList<Pair<OsmiumEntry, Boolean>>(5) {
            for (source in 0..1) {
                val saved = source == 0
                for (entry in if (saved) state.bookmarks else state.history) {
                    if ((entry.title.contains(query, true) || entry.url.contains(query, true)) && none { it.first.url == entry.url }) {
                        add(entry to saved)
                        if (size == 5) return@buildList
                    }
                }
            }
        }
    }
    Surface(
        modifier = Modifier.widthIn(max = 800.dp).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 3.dp,
    ) {
        val listState = rememberLazyListState()
        LaunchedEffect(query) {
            if (listState.canScrollBackward) listState.scrollToItem(0)
        }
        LazyColumn(state = listState, reverseLayout = !dockOnTop, contentPadding = PaddingValues(vertical = 8.dp)) {
            if (direct) item {
                SuggestionRow(OsmiumIcons.Globe, "Go to address", query) { submit("navigate", query) }
            }
            item {
                val label = if (bang != null) "Search using $bang" else "Search with ${state.searchEngine}"
                SuggestionRow(OsmiumIcons.Search, label, query) { submit("search", query) }
            }
            items(matches, key = { it.first.url }) { (entry, saved) ->
                SuggestionRow(
                    if (saved) OsmiumIcons.Bookmark else OsmiumIcons.History,
                    if (saved) "Bookmark" else "History",
                    entry.url, entry.title,
                ) { submit("open_entry", entry.url) }
            }
        }
    }
}

@Composable
private fun SuggestionRow(icon: ImageVector, label: String, value: String, title: String = "", onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (title.isBlank()) label else "$label · $title", style = MaterialTheme.typography.titleSmall,
                maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
            )
            Text(
                value, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
            )
        }
    }
}

@Composable
private fun FindBar(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    val search = rememberTextFieldState(state.findQuery)
    val latestDispatch by rememberUpdatedState(dispatch)
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(search, windowInfo) {
        // Wait for the menu window to release focus without delaying input dispatch.
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        if (focusRequester.requestFocus()) keyboard?.show()
    }
    LaunchedEffect(search) {
        var lastSent = state.findQuery
        snapshotFlow { search.text.toString() }.collect { query ->
            if (query != lastSent) {
                lastSent = query
                latestDispatch("find_query", query)
            }
        }
    }
    val wide = LocalPaneWidth.current >= 520.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Surface(color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OsmiumSearchField(
                    state = search, placeholder = "Find on page", modifier = Modifier.weight(1f),
                    leadingIcon = OsmiumIcons.Find, focusRequester = focusRequester,
                )
                if (wide) FindControls(search, state, dispatch)
                IconButton(
                    onClick = {
                        keyboard?.hide()
                        focusManager.clearFocus()
                        dispatch("find_close", null)
                    },
                    modifier = Modifier.size(48.dp),
                ) { Icon(OsmiumIcons.Close, "Close find") }
            }
            if (!wide) FindControls(search, state, dispatch, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun FindControls(
    search: TextFieldState,
    state: OsmiumUiState,
    dispatch: (String, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settled = search.text.isNotEmpty() && search.text.contentEquals(state.findQuery) && state.findTotal >= 0
    val count = when {
        !settled -> ""
        state.findTotal == 0 -> "No matches"
        state.findActive < 1 -> "${state.findTotal} matches"
        else -> "${state.findActive} of ${state.findTotal}"
    }
    var announcement by remember { mutableStateOf("") }
    LaunchedEffect(state.findQuery, count) {
        if (count.isNotEmpty()) delay(350)
        announcement = count
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
        Text(
            count, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp).clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = announcement
            },
        )
        val canStep = settled && state.findTotal > 0
        IconButton(onClick = { dispatch("find_next", "back") }, enabled = canStep, modifier = Modifier.size(48.dp)) {
            Icon(OsmiumIcons.Back, "Previous match")
        }
        IconButton(onClick = { dispatch("find_next", "forward") }, enabled = canStep, modifier = Modifier.size(48.dp)) {
            Icon(OsmiumIcons.Forward, "Next match")
        }
    }
}

@Composable
private fun PageError(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    val certificate = state.error.contains("certificate", ignoreCase = true)
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(20.dp)) {
                    Icon(if (certificate) OsmiumIcons.Info else OsmiumIcons.Globe, null, Modifier.padding(16.dp).size(32.dp))
                }
                Text(
                    if (certificate) "This connection isn’t private" else "Couldn’t open this page",
                    Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMediumEmphasized,
                )
                Text(
                    urlHost(state.url), style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(state.error, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (certificate) Text("Check the address and your device’s date and time before trying again.")
                Button(onClick = { dispatch("reload", null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(OsmiumIcons.Reload, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Retry")
                }
                TextButton(onClick = { dispatch("home", null) }) { Text("Back to home") }
            }
        }
    }
}

@Composable
internal fun HomeContent(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    val width = LocalPaneWidth.current
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val columns = ((minOf(width, 800.dp) - 24.dp) / (104.dp * fontScale + 8.dp)).toInt().coerceIn(1, 6)
    val compactHeading = width < 96.dp + 136.dp * fontScale
    val empty = state.bookmarks.isEmpty() && state.history.isEmpty()
    LazyColumn(
        modifier = Modifier.widthIn(max = 800.dp).fillMaxSize().preferredFrameRate(FrameRateCategory.High),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, if (empty) Alignment.CenterVertically else Alignment.Top),
    ) {
        item {
            val heading = if (compactHeading) MaterialTheme.typography.headlineSmallEmphasized else MaterialTheme.typography.headlineLargeEmphasized
            if (empty) {
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    OsmiumBrandMark(80.dp)
                    Spacer(Modifier.height(16.dp))
                    Text("Osmium", Modifier.semantics { heading() }, style = heading)
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OsmiumBrandMark(40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Osmium", Modifier.semantics { heading() }, style = heading)
                }
            }
        }
        if (state.bookmarks.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Surface(
                        onClick = { dispatch("bookmarks", null) },
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Row(
                            Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(OsmiumIcons.Bookmark, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "Bookmark a page to keep it here.", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        } else {
            item { HomeSection("Saved sites") { dispatch("bookmarks", null) } }
            items((minOf(6, state.bookmarks.size) + columns - 1) / columns) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(columns) { column ->
                        val index = row * columns + column
                        if (index < minOf(6, state.bookmarks.size)) {
                            val entry = state.bookmarks[index]
                            val label = entryLabel(entry)
                            Surface(
                                modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.extraLarge,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                onClick = { dispatch("open_entry", entry.url) },
                            ) {
                                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    SiteGlyph(label, 48)
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                                    )
                                }
                            }
                        } else Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (state.history.isNotEmpty()) {
            item { HomeSection("Recent visits") { dispatch("history", null) } }
            item {
                val count = minOf(3, state.history.size)
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    repeat(count) { index ->
                        val entry = state.history[index]
                        val label = entryLabel(entry)
                        CollectionRow(
                            index = index, count = count, label = label, summary = urlHost(entry.url),
                            leading = { SiteGlyph(label) },
                            trailing = { Icon(OsmiumIcons.ChevronRight, null) },
                            onClick = { dispatch("open_entry", entry.url) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSection(title: String, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMediumEmphasized)
        TextButton(onClick = open) {
            Text("See all", Modifier.clearAndSetSemantics { contentDescription = "See all $title" })
        }
    }
}
