package com.sajadxdp.osmium

import androidx.compose.material3.adaptive.HingeInfo
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrowserNavigationTest {
    @Test
    fun backDoesNotReplayPrimaryTabsOrLibrarySections() {
        val media = BrowserNavigation().navigate("tabs")!!.navigate("history")!!.navigate("media")!!
        val browsing = media.navigate("system_back")!!
        assertEquals("browser", browsing.panel)
        assertEquals("media", browsing.library)
        assertNull(browsing.navigate("system_back"))
        assertEquals("browser", media.navigate("tabs")!!.navigate("system_back")!!.panel)
    }

    @Test
    fun secondaryBackReturnsToTheActualParent() {
        val browser = BrowserNavigation()
        val settings = browser.navigate("settings")!!
        for (child in listOf("privacy", "about")) {
            assertEquals(settings, settings.navigate(child)!!.navigate("system_back"))
            assertEquals(browser, browser.navigate(child)!!.navigate("close_panel"))
        }
    }

    @Test
    fun separatingFoldSplitsLibraryButNeverBisectsThePageOrItsToolbar() {
        val crease = HingeInfo(Rect(924f, 0f, 964f, 1800f), false, true, true, true)
        fun panes(rtl: Boolean, library: Boolean) = layoutForHinge(
            crease, 1000.dp, 880.dp, 2f, 12.dp, 20.dp, rtl, library, !library,
        )
        assertEquals(PaneLayout(firstWidth = 450.dp, gap = 20.dp), panes(false, true))
        assertEquals(PaneLayout(firstWidth = 530.dp, gap = 20.dp), panes(true, true))
        assertEquals(PaneLayout(start = 470.dp), panes(false, false))
        assertEquals(PaneLayout(end = 470.dp), panes(true, false))
    }

    @Test
    fun tabletopDoesNotPlaceControlsBehindTheHingeOrInAShortLowerPane() {
        val hinge = HingeInfo(Rect(0f, 840f, 1200f, 860f), false, false, true, true)
        fun panes(height: Int) = layoutForHinge(
            hinge, 600.dp, height.dp, 2f, 0.dp, 20.dp, false, false, true,
        )
        assertEquals(PaneLayout(tabletopHeight = 400.dp, gap = 10.dp), panes(810))
        assertEquals(PaneLayout(bottom = 150.dp), panes(550))
        assertEquals(PaneLayout(), panes(360))
    }
}
