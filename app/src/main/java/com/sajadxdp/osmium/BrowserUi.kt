package com.sajadxdp.osmium

import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.flow.collect
import org.mozilla.geckoview.GeckoView

@Composable
internal fun BrowserContent(
    state: OsmiumUiState,
    dispatch: (String, String?) -> Unit,
    browserView: (String) -> GeckoView,
    openMenu: () -> Unit,
    openSiteInfo: () -> Unit,
    fullScreen: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler(enabled = state.findVisible && state.url.isNotBlank()) {
        dispatch("find_close", null)
    }
    Column(Modifier.fillMaxSize()) {
        if (!fullScreen) {
            AddressBar(
                state = state,
                onSubmit = { input ->
                    if (input.isNotBlank()) {
                        keyboard?.hide()
                        focusManager.clearFocus()
                        dispatch("navigate", input)
                    }
                },
                openMenu = openMenu,
                openSiteInfo = openSiteInfo,
                dispatch = dispatch,
            )
            AnimatedVisibility(state.loading) {
                LinearProgressIndicator(
                    progress = { state.progress.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    trackColor = MaterialTheme.colorScheme.surfaceContainer,
                )
            }
            AnimatedVisibility(state.findVisible && state.url.isNotBlank()) {
                FindBar(state, dispatch)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.readerContent != null) {
                ReaderPage(state.title, state.url, state.readerContent) {
                    dispatch("reader_close", null)
                }
            } else if (state.url.isBlank()) {
                HomeContent(state, dispatch)
            } else if (state.activeTabId.isNotEmpty()) {
                androidx.compose.runtime.key(state.activeTabId) {
                    AndroidView(
                        factory = { browserView(state.activeTabId) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (state.error.isNotBlank()) {
                PageError(state, dispatch)
            } else if (state.url.isNotBlank() && !state.rendered) {
                PageLoading(state, dispatch)
            }
        }
    }
}

@Composable
private fun ReaderPage(title: String, url: String, content: String, close: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Reader mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(urlHost(url), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = close) { Text("Done") }
        }
        Text(
            title.ifBlank { "Article" },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        SelectionContainer {
            Text(
                content,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 30.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AddressBar(
    state: OsmiumUiState,
    onSubmit: (String) -> Unit,
    openMenu: () -> Unit,
    openSiteInfo: () -> Unit,
    dispatch: (String, String?) -> Unit,
) {
    val addressState = rememberTextFieldState(initialText = urlHost(state.url))
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    var query by remember { mutableStateOf(addressState.text.toString()) }
    var userEdited by remember { mutableStateOf(false) }
    var lastSyncedText by remember { mutableStateOf(urlHost(state.url)) }
    var lastTabId by remember { mutableStateOf(state.activeTabId) }

    LaunchedEffect(addressState, interactionSource) {
        snapshotFlow { addressState.text.toString() }.collect { text ->
            query = text
        }
    }
    LaunchedEffect(focused, state.url, state.activeTabId) {
        if (state.activeTabId != lastTabId) {
            lastTabId = state.activeTabId
            userEdited = false
        }
        if (!focused) {
            userEdited = false
        } else if (addressState.text.toString() != lastSyncedText) {
            userEdited = true
        }
        if (userEdited) return@LaunchedEffect
        val desired = if (focused) state.url else urlHost(state.url)
        lastSyncedText = desired
        if (addressState.text.toString() != desired) addressState.setTextAndPlaceCursorAtEnd(desired)
    }
    val submit: (String) -> Unit = {
        userEdited = false
        onSubmit(it)
    }
    val matches = remember(query, state.bookmarks, state.history) {
        if (query.isBlank()) emptyList()
        else (state.bookmarks + state.history)
            .distinctBy { it.url }
            .filter { it.title.contains(query, ignoreCase = true) || it.url.contains(query, ignoreCase = true) }
            .take(5)
    }
    val showSuggestions = focused && query.isNotBlank() && query != state.url

    Column {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.weight(1f).heightIn(min = 54.dp),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(Modifier.padding(start = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val secure = urlScheme(state.url) == "https"
                    val insecure = urlScheme(state.url) == "http"
                    IconButton(onClick = openSiteInfo, modifier = Modifier.size(48.dp)) {
                        Icon(
                            if (state.url.isBlank()) OsmiumIcons.Search else if (secure || insecure) OsmiumIcons.Lock else OsmiumIcons.Globe,
                            contentDescription = when {
                                secure -> "HTTPS connection information"
                                insecure -> "Insecure connection information"
                                else -> "Site information"
                            },
                            tint = if (insecure) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    BasicTextField(
                        state = addressState,
                        modifier = Modifier.weight(1f).focusRequester(focusRequester).semantics { contentDescription = "Search or enter address" },
                        interactionSource = interactionSource,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = MaterialTheme.typography.bodyLarge.fontSize),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                        onKeyboardAction = { submit(addressState.text.toString()) },
                        decorator = { inner ->
                            Box {
                                if (addressState.text.isEmpty()) {
                                    Text("Search or enter address", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                                }
                                inner()
                            }
                        },
                    )
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                userEdited = true
                                lastSyncedText = ""
                                addressState.setTextAndPlaceCursorAtEnd("")
                                focusRequester.requestFocus()
                            },
                            modifier = Modifier.size(48.dp),
                        ) { Icon(OsmiumIcons.Close, "Clear address", modifier = Modifier.size(18.dp)) }
                    }
                }
            }
            IconButton(onClick = openMenu, modifier = Modifier.size(52.dp)) {
                Icon(OsmiumIcons.Menu, "Browser options")
            }
        }
        AnimatedVisibility(showSuggestions) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                LazyColumn(modifier = Modifier.heightIn(max = 310.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                    item {
                        SuggestionRow(
                            icon = OsmiumIcons.Search,
                            title = query,
                            subtitle = if (query.trimStart().startsWith("!")) {
                                "Local shortcuts: !w, !yt, !gh, !r, !mdn, !so"
                            } else {
                                "Search with ${state.searchEngine}"
                            },
                            onClick = {
                                userEdited = false
                                keyboard?.hide()
                                focusManager.clearFocus()
                                dispatch("search", query)
                            },
                        )
                    }
                    items(matches, key = { it.url }) { entry ->
                        SuggestionRow(
                            icon = if (state.bookmarks.any { it.url == entry.url }) OsmiumIcons.Bookmark else OsmiumIcons.History,
                            title = entryLabel(entry),
                            subtitle = entry.url,
                            onClick = { submit(entry.url) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FindBar(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(state.findVisible) { if (state.findVisible) focusRequester.requestFocus() }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 5.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OsmiumSearchField(
                    value = state.findQuery,
                    onValueChange = { dispatch("find_query", it) },
                    placeholder = "Find on page",
                    modifier = Modifier.weight(1f),
                    leadingIcon = OsmiumIcons.Find,
                    description = "Find on page",
                    focusRequester = focusRequester,
                )
                IconButton(
                    onClick = {
                        keyboard?.hide()
                        focusManager.clearFocus()
                        dispatch("find_close", null)
                    },
                    modifier = Modifier.size(48.dp),
                ) { Icon(OsmiumIcons.Close, "Close find") }
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                val count = if (state.findQuery.isBlank()) "" else if (state.findTotal == 0) "No matches" else "${state.findActive.coerceAtLeast(0)}/${state.findTotal}"
                Text(count, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 6.dp), maxLines = 1)
                IconButton(onClick = { dispatch("find_next", "back") }, modifier = Modifier.size(48.dp)) {
                    Icon(OsmiumIcons.Back, "Previous match", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { dispatch("find_next", "forward") }, modifier = Modifier.size(48.dp)) {
                    Icon(OsmiumIcons.Forward, "Next match", modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun PageLoading(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            OsmiumBrandMark(64.dp, contentDescription = null)
            Spacer(Modifier.height(22.dp))
            Text("Opening ${urlHost(state.url).ifBlank { "page" }}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(if (urlScheme(state.url) == "https") "Loading encrypted content" else "Loading page content", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 3.dp)
            if (state.loading) TextButton(onClick = { dispatch("reload", null) }) { Text("Stop") }
            else TextButton(onClick = { dispatch("reload", null) }) { Text("Try again") }
        }
    }
}

@Composable
private fun PageError(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = CircleShape, modifier = Modifier.size(72.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(OsmiumIcons.Globe, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("This page couldn’t load", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(state.error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(urlHost(state.url), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(22.dp))
            FilledTonalButton(onClick = { dispatch("reload", null) }) {
                Icon(OsmiumIcons.Reload, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Try again")
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = { dispatch("home", null) }) { Text("Back to home") }
        }
    }
}

@Composable
internal fun HomeContent(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OsmiumBrandMark(56.dp, contentDescription = "Osmium")
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Osmium", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("A quieter way to browse", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(26.dp)) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(OsmiumIcons.Shield, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(25.dp))
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Your library stays on this device", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    IconButton(onClick = { dispatch("privacy", null) }, modifier = Modifier.size(48.dp)) {
                        Icon(OsmiumIcons.ChevronRight, "Privacy details", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Saved sites", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    if (state.bookmarks.isNotEmpty()) TextButton(onClick = { dispatch("bookmarks", null) }) { Text("See all") }
                }
                if (state.bookmarks.isEmpty()) {
                    Text("Bookmark a page to keep it one tap away.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                        items(state.bookmarks.take(6), key = { it.url }) { entry ->
                            Column(
                                modifier = Modifier.width(78.dp).clickable(onClick = { dispatch("open_entry", entry.url) }).padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                SiteGlyph(entryLabel(entry), entry.url, 50)
                                Spacer(Modifier.height(7.dp))
                                Text(entryLabel(entry), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
        if (state.history.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Pick up where you left off", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { dispatch("history", null) }) { Text("History") }
                }
            }
            items(state.history.take(3), key = { it.url }) { entry ->
                Row(Modifier.fillMaxWidth().clickable(onClick = { dispatch("open_entry", entry.url) }).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    SiteGlyph(entryLabel(entry), entry.url, 40)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entryLabel(entry), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(urlHost(entry.url), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(OsmiumIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun BottomBar(state: OsmiumUiState, dispatch: (String, String?) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { dispatch("back", null) }, enabled = state.canGoBack, modifier = Modifier.size(52.dp)) { Icon(OsmiumIcons.Back, "Back") }
            IconButton(onClick = { dispatch("forward", null) }, enabled = state.canGoForward, modifier = Modifier.size(52.dp)) { Icon(OsmiumIcons.Forward, "Forward") }
            FilledTonalIconButton(onClick = { dispatch("home", null) }, modifier = Modifier.size(54.dp)) { Icon(OsmiumIcons.Home, "Home") }
            IconButton(onClick = { dispatch("tabs", null) }, modifier = Modifier.size(52.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(OsmiumIcons.Tabs, "Tabs")
                    val count = if (state.tabs.size > 99) "99+" else state.tabs.size.toString()
                    Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape, modifier = Modifier.align(Alignment.TopEnd).heightIn(min = 17.dp).padding(start = 2.dp)) {
                        Text(count, color = MaterialTheme.colorScheme.onPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                    }
                }
            }
            IconButton(onClick = { dispatch("new_tab", null) }, modifier = Modifier.size(52.dp)) { Icon(OsmiumIcons.Add, "New tab") }
        }
    }
}
