package com.sajadxdp.osmium

import android.animation.ValueAnimator
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationItemIconPosition
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.HingeInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal val LocalPaneWidth = compositionLocalOf { 0.dp }
internal val LocalFirstPaneWidth = compositionLocalOf { 0.dp }
internal val LocalHingeGap = compositionLocalOf { 0.dp }

private val navigationShadow = Shadow(radius = 8.dp, color = Color.Black.copy(alpha = .12f), offset = DpOffset(0.dp, 3.dp))

private enum class Destination(val label: String, val icon: ImageVector) {
    Browse("Browse", OsmiumIcons.Globe),
    Tabs("Tabs", OsmiumIcons.Tabs),
    Library("Library", OsmiumIcons.Bookmark),
}

@Composable
private fun Destinations(
    navigation: BrowserNavigation,
    count: Int,
    rail: Boolean,
    horizontal: Boolean,
    onSelect: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val pane = Modifier.dropShadow(shape, navigationShadow).glassPane(shape, glass.chrome)
    val content: @Composable () -> Unit = {
        for (item in Destination.entries) {
            val route = when (item) {
                Destination.Browse -> "browser"
                Destination.Tabs -> "tabs"
                Destination.Library -> navigation.library
            }
            val selected = navigation.panel == route
            val onClick = { if (!selected) onSelect(route) }
            val label: @Composable () -> Unit = {
                Text(item.label, style = MaterialTheme.typography.labelMedium)
            }
            val modifier = if (item == Destination.Tabs) Modifier.semantics {
                stateDescription = if (count == 1) "1 open tab" else "$count open tabs"
            } else Modifier
            val icon: @Composable () -> Unit = {
                if (item == Destination.Tabs) {
                    // The count must not take space from the icon's centerline.
                    BadgedBox(badge = {
                        Badge(
                            modifier = Modifier.offset(x = 4.dp).clearAndSetSemantics {},
                            containerColor = colors.primary,
                        ) {
                            // The accessible count is on the destination itself. Keep
                            // the decorative counter inside the 48dp icon target.
                            val badgeSize = with(LocalDensity.current) { 11.dp.toSp() }
                            Text(if (count > 99) "99+" else count.toString(), fontSize = badgeSize, lineHeight = badgeSize, maxLines = 1)
                        }
                    }) { Icon(item.icon, null) }
                } else {
                    Icon(if (selected && item == Destination.Library) OsmiumIcons.BookmarkFilled else item.icon, null)
                }
            }
            if (rail) {
                NavigationRailItem(
                    selected, onClick, icon, modifier = modifier, label = label,
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = colors.onPrimaryContainer,
                        selectedTextColor = colors.primary,
                        indicatorColor = colors.primaryContainer,
                    ),
                )
            } else {
                ShortNavigationBarItem(
                    selected, onClick, icon, label, modifier = modifier,
                    iconPosition = if (horizontal) NavigationItemIconPosition.Start else NavigationItemIconPosition.Top,
                    colors = ShortNavigationBarItemDefaults.colors(
                        selectedIconColor = colors.onPrimaryContainer,
                        selectedIndicatorColor = colors.primaryContainer,
                        selectedTextColorTopIconPosition = colors.primary,
                        selectedTextColorStartIconPosition = colors.onPrimaryContainer,
                    ),
                )
            }
        }
    }
    val noInsets = WindowInsets(0, 0, 0, 0)
    if (rail) {
        NavigationRail(
            modifier = Modifier.width(88.dp).fillMaxHeight().padding(horizontal = 4.dp, vertical = 8.dp).then(pane),
            containerColor = Color.Transparent,
            windowInsets = noInsets,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { content() }
        }
    } else {
        ShortNavigationBar(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).then(pane),
            containerColor = Color.Transparent,
            windowInsets = noInsets,
            content = content,
        )
    }
}

@Immutable
internal data class PaneLayout(
    val start: Dp = 0.dp,
    val end: Dp = 0.dp,
    val bottom: Dp = 0.dp,
    val firstWidth: Dp = 0.dp,
    val gap: Dp = 0.dp,
    val tabletopHeight: Dp = 0.dp,
)

/** Bounds arrive in physical, window-relative pixels. Return start-relative, inset-safe dp. */
internal fun layoutForHinge(
    hinge: HingeInfo?, width: Dp, height: Dp, density: Float, left: Dp, top: Dp,
    rtl: Boolean, library: Boolean, browse: Boolean,
): PaneLayout {
    if (hinge == null || !(hinge.isOccluding || hinge.isSeparating)) return PaneLayout()
    val bounds = hinge.bounds
    if (hinge.isVertical) {
        val before = (bounds.left / density).dp - left
        val after = width - ((bounds.right / density).dp - left)
        if (before <= 0.dp || after <= 0.dp) return PaneLayout()
        val first = if (rtl) after else before
        val second = if (rtl) before else after
        if (library && first >= 408.dp && second >= 320.dp) {
            return PaneLayout(firstWidth = first, gap = (bounds.width / density).dp)
        }
        return if (first >= second) PaneLayout(end = width - first) else PaneLayout(start = width - second)
    }
    val upper = (bounds.top / density).dp - top
    val lower = height - ((bounds.bottom / density).dp - top)
    if (upper <= 0.dp || lower <= 0.dp) return PaneLayout()
    if (browse && upper >= 200.dp && lower >= 200.dp) {
        return PaneLayout(tabletopHeight = upper, gap = (bounds.height / density).dp)
    }
    return PaneLayout(bottom = height - upper)
}

/** A modal sheet owns a separate window and cannot inherit the page's hinge padding. */
@Composable
internal fun Modifier.sheetPane(): Modifier {
    val hinge = currentWindowAdaptiveInfoV2().windowPosture.hingeList
        .firstOrNull { it.isSeparating || it.isOccluding } ?: return this
    val window = LocalWindowInfo.current.containerDpSize
    val density = LocalDensity.current.density
    if (!hinge.isVertical) {
        val lower = window.height - (hinge.bounds.bottom / density).dp
        if (lower >= 200.dp) return heightIn(max = lower)
    }
    val pane = layoutForHinge(
        hinge, window.width, window.height, density, 0.dp, 0.dp,
        LocalLayoutDirection.current == LayoutDirection.Rtl, library = false, browse = false,
    )
    return padding(start = pane.start, end = pane.end, bottom = pane.bottom)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdaptiveShell(
    state: OsmiumUiState,
    fullScreen: Boolean,
    editing: Boolean,
    onSelect: (String) -> Unit,
    content: @Composable (Dp) -> Unit,
) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // Address editing overlays the live page. Only the dock follows the keyboard;
    // resizing Gecko on every IME animation frame would force continuous page reflow.
    val safe = if (editing) WindowInsets.systemBars.union(WindowInsets.displayCutout) else WindowInsets.safeDrawing
    val posture = currentWindowAdaptiveInfoV2().windowPosture
    val hinge = posture.hingeList.firstOrNull { it.isSeparating || it.isOccluding }
    val imeVisible = WindowInsets.isImeVisible
    val navigation = state.navigation
    val canvas = if (fullScreen) Modifier.fillMaxSize() else Modifier.fillMaxSize()
        .glassBackdrop(webPage = navigation.panel == "browser" && state.url.isNotBlank())
        .windowInsetsPadding(safe)
    BoxWithConstraints(canvas) {
        val layout = layoutForHinge(
            hinge, maxWidth, maxHeight, density.density,
            with(density) { if (fullScreen) 0.dp else safe.getLeft(this, direction).toDp() },
            with(density) { if (fullScreen) 0.dp else safe.getTop(this).toDp() },
            direction == LayoutDirection.Rtl, navigation.inLibrary,
            navigation.panel == "browser" && !fullScreen && !imeVisible,
        )
        val usableWidth = maxWidth - layout.start - layout.end
        val rail = navigation.isPrimary && !fullScreen && (usableWidth >= 840.dp || layout.firstWidth > 0.dp)
        val showBar = navigation.isPrimary && !rail && !fullScreen && !editing && !imeVisible
        val railWidth = if (rail) 88.dp else 0.dp
        val firstWidth = (layout.firstWidth - railWidth).coerceAtLeast(0.dp)
        Row(Modifier.fillMaxSize().padding(start = layout.start, end = layout.end, bottom = layout.bottom)) {
            if (rail) Destinations(navigation, state.tabs.size, rail = true, horizontal = false, onSelect)
            Column(Modifier.weight(1f)) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    CompositionLocalProvider(
                        LocalPaneWidth provides (usableWidth - railWidth),
                        LocalHingeGap provides layout.gap,
                        LocalFirstPaneWidth provides firstWidth,
                    ) {
                        content(layout.tabletopHeight)
                    }
                }
                if (showBar) {
                    Destinations(navigation, state.tabs.size, rail = false, horizontal = usableWidth >= 600.dp, onSelect)
                }
            }
        }
    }
}

/** Only transform native panels. Gecko history and session ownership change at commit, never on drag. */
@Composable
internal fun BackPreview(panel: String, onCommit: () -> Unit, content: @Composable () -> Unit) {
    val offset = remember(panel) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val settle = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    PredictiveBackHandler(enabled = panel != "browser") { events ->
        val animate = ValueAnimator.areAnimatorsEnabled()
        try {
            events.collect { event ->
                if (animate) {
                    val sign = if (event.swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                    offset.snapTo(sign * event.progress)
                }
            }
            onCommit()
        } catch (cancelled: CancellationException) {
            scope.launch { offset.animateTo(0f, settle) }
            throw cancelled
        }
    }
    // Vote for smooth native panel motion when drawing, never for the Gecko surface.
    val preview = if (panel == "browser") Modifier else Modifier.preferredFrameRate(FrameRateCategory.High).graphicsLayer {
        val fraction = kotlin.math.abs(offset.value)
        translationX = size.width * .08f * offset.value
        scaleX = 1f - .04f * fraction
        scaleY = scaleX
        alpha = 1f - .12f * fraction
    }
    Box(Modifier.fillMaxSize().then(preview)) { content() }
}
