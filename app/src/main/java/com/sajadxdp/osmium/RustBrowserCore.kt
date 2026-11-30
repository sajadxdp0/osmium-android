package com.sajadxdp.osmium

internal object RustBrowserCore {
    const val PAGE_START = 1
    const val PAGE_PROGRESS = 2
    const val PAGE_STOP = 3
    const val PAGE_TITLE = 4
    const val PAGE_CAN_GO_BACK = 5
    const val PAGE_CAN_GO_FORWARD = 6
    const val PAGE_LOCATION = 7
    const val PAGE_CLOSE = 8
    const val PAGE_ERROR = 9
    const val PAGE_FIRST_COMPOSITE = 10
    const val PAGE_FINDER_RESULT = 11
    const val PAGE_CRASH = 12

    init {
        System.loadLibrary("osmium_core")
    }

    fun ensureLoaded() = Unit
}
