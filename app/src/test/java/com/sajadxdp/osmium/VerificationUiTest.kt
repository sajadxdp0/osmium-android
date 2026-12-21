package com.sajadxdp.osmium

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerificationUiTest {
    @Test
    fun reportDoesNotLeakChallengeDataOrMisstateFailedConnection() {
        val url = "https://private.test/check?token=personal-code"
        val state = OsmiumUiState(
            activeTabId = "child",
            url = url,
            title = "Personal draft",
            error = "Failed at $url",
            rendered = true,
            secureConnection = true,
            tabs = listOf(OsmiumTab("child", "Personal draft", url, true, returnTo = "parent")),
        )
        val report = verificationReport(state, 36)
        assertTrue(report.contains("linked"))
        assertTrue(report.contains("load failed"))
        assertFalse(report.contains("secure connection"))
        assertFalse(report.contains("private.test"))
        assertFalse(report.contains("personal", ignoreCase = true))
    }
}
