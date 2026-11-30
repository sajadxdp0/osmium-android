package com.sajadxdp.osmium

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

class OsmiumApplication : Application() {

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun launchDownload(block: suspend () -> Unit) {
        downloadScope.launch { block() }
    }
    val runtime: GeckoRuntime by lazy {
        val contentBlocking = ContentBlocking.Settings.Builder()
            .antiTracking(
                ContentBlocking.AntiTracking.DEFAULT or
                    ContentBlocking.AntiTracking.CRYPTOMINING or
                    ContentBlocking.AntiTracking.FINGERPRINTING,
            )
            .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
            .build()

        GeckoRuntime.create(
            this,
            GeckoRuntimeSettings.Builder()
                .contentBlocking(contentBlocking)
                .globalPrivacyControlEnabled(true)
                .allowInsecureConnections(GeckoRuntimeSettings.ALLOW_ALL)
                .automaticFontSizeAdjustment(false)
                .forceUserScalableEnabled(true)
                .build(),
        )
    }
}
