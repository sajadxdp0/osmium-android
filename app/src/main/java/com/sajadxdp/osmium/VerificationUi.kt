package com.sajadxdp.osmium

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// Only browser-owned values. A verification URL, title or error can contain a one-time token.
internal fun verificationReport(state: OsmiumUiState, api: Int): String = buildString {
    appendLine("Osmium ${state.version} · Android API $api")
    appendLine("Page mode: ${if (state.desktopMode) "desktop" else "mobile"}")
    appendLine("Tracking protection: ${if (state.trackingProtection) "on" else "off"}")
    appendLine("Window: ${if (state.tabs.any { it.id == state.activeTabId && it.returnTo != null }) "linked" else "regular"}")
    append("Page: ")
    append(when {
        state.error.isNotBlank() -> "load failed"
        state.loading -> "loading"
        state.secureConnection == true && state.rendered -> "secure connection"
        else -> "connection not verified"
    })
}

@Composable
internal fun VerificationSheet(state: OsmiumUiState, dismiss: () -> Unit, select: (String) -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val parentId = state.tabs.firstOrNull { it.id == state.activeTabId }?.returnTo
    val linked = if (parentId != null) state.tabs.firstOrNull { it.id == parentId }
        else state.tabs.lastOrNull { it.returnTo == state.activeTabId }
    val secure = state.secureConnection == true && state.error.isEmpty() && state.rendered
    var copied by remember(state.activeTabId, state.url) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
            .padding(horizontal = 24.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Verification help", Modifier.weight(1f).semantics { heading() }, style = type.titleLargeEmphasized)
            IconButton(onClick = dismiss, modifier = Modifier.size(48.dp)) {
                Icon(OsmiumIcons.Close, "Close verification help")
            }
        }
        Surface(shape = MaterialTheme.shapes.large, color = if (secure) colors.secondaryContainer else colors.surfaceContainerHigh) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (secure) OsmiumIcons.Lock else OsmiumIcons.Info, null)
                Column(Modifier.weight(1f)) {
                    Text(urlHost(state.url), style = type.titleMediumEmphasized.copy(textDirection = TextDirection.Ltr), maxLines = 1, overflow = TextOverflow.StartEllipsis)
                    Text(if (secure) "Secure connection" else "Connection not verified. Don’t enter sensitive information.", style = type.bodyMedium)
                }
            }
        }
        if (linked != null) {
            SettingTile(OsmiumIcons.Tabs, if (parentId != null) "Show original tab" else "Show linked tab", urlHost(linked.url)) {
                select(linked.id)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Keep the original tab open", style = type.titleMediumEmphasized)
            Text("Complete the site’s check yourself. If it opens a second tab, finish there before returning. Reloading can lose your work.", style = type.bodyMedium, color = colors.onSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Still being asked?", style = type.titleMediumEmphasized)
            Text("Pause and follow the site’s retry time. Only the site can lift a restriction. Its support team may ask for browser details.", style = type.bodyMedium, color = colors.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Button(onClick = dismiss, modifier = Modifier.fillMaxWidth()) { Text("Return to page") }
            TextButton(onClick = {
                val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return@TextButton
                clipboard.setPrimaryClip(ClipData.newPlainText("Browser details", verificationReport(state, Build.VERSION.SDK_INT)))
                copied = true
            }) {
                Text(if (copied) "Browser details copied" else "Copy browser details", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            Text("No URLs, cookies or page content included.", style = type.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}
