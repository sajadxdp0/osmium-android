package com.sajadxdp.osmium

/** Primary destinations are peers. Only secondary screens have a parent to return to. */
data class BrowserNavigation(
    val panel: String = "browser",
    val library: String = "bookmarks",
    private val parent: String = "browser",
) {
    val inLibrary: Boolean get() = panel == library
    val isPrimary: Boolean get() = panel == "browser" || panel == "tabs" || inLibrary

    fun navigate(action: String): BrowserNavigation? = when (action) {
        "browser", "tabs" -> BrowserNavigation(action, library)
        "bookmarks", "history", "media" -> BrowserNavigation(action, action)
        "settings" -> BrowserNavigation(action, library)
        "privacy", "about" -> BrowserNavigation(action, library, if (panel == "settings") panel else "browser")
        "close_panel" -> BrowserNavigation(parent, library)
        "system_back" -> if (panel == "browser") null else BrowserNavigation(parent, library)
        else -> null
    }
}
