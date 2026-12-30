package com.example.browser

import android.graphics.Bitmap
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val isPrivate: Boolean = false,
    var url: String = "",
    var title: String = "Home",
    var progress: Int = 0,
    var isLoading: Boolean = false,
    var isDesktopSite: Boolean = false,
    var blockedTrackersCount: Int = 0,
    var favicon: Bitmap? = null,
    var preview: Bitmap? = null,
    var lastActiveAt: Long = System.currentTimeMillis()
) {
    val isHome: Boolean
        get() = url.isBlank()
}
