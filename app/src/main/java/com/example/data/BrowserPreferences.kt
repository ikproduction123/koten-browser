package com.example.data

import android.content.Context
import android.content.SharedPreferences

enum class SearchEngine(val displayName: String, val searchUrlPrefix: String, val badgeLetter: String, val colorHex: String) {
    GOOGLE("Google", "https://www.google.com/search?q=", "G", "#FF4285F4"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=", "D", "#FFDE5833"),
    BING("Bing", "https://www.bing.com/search?q=", "B", "#FF008373"),
    BRAVE("Brave Search", "https://search.brave.com/search?q=", "Br", "#FFFB542B"),
    WIKIPEDIA("Wikipedia", "https://en.wikipedia.org/wiki/Special:Search?search=", "W", "#FF4E505B")
}

enum class ToolbarPosition {
    BOTTOM,
    TOP
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

class BrowserPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("koten_browser_prefs", Context.MODE_PRIVATE)

    var searchEngine: SearchEngine
        get() = SearchEngine.entries.firstOrNull { it.name == prefs.getString(KEY_SEARCH_ENGINE, SearchEngine.GOOGLE.name) }
            ?: SearchEngine.GOOGLE
        set(value) = prefs.edit().putString(KEY_SEARCH_ENGINE, value.name).apply()

    var toolbarPosition: ToolbarPosition
        get() = ToolbarPosition.entries.firstOrNull { it.name == prefs.getString(KEY_TOOLBAR_POSITION, ToolbarPosition.BOTTOM.name) }
            ?: ToolbarPosition.BOTTOM
        set(value) = prefs.edit().putString(KEY_TOOLBAR_POSITION, value.name).apply()

    var themeMode: ThemeMode
        get() = ThemeMode.entries.firstOrNull { it.name == prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) }
            ?: ThemeMode.SYSTEM
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value.name).apply()

    var trackingProtectionEnabled: Boolean
        get() = prefs.getBoolean(KEY_TRACKING_PROTECTION, true)
        set(value) = prefs.edit().putBoolean(KEY_TRACKING_PROTECTION, value).apply()

    var javaScriptEnabled: Boolean
        get() = prefs.getBoolean(KEY_JAVASCRIPT, true)
        set(value) = prefs.edit().putBoolean(KEY_JAVASCRIPT, value).apply()

    var blockPopupsEnabled: Boolean
        get() = prefs.getBoolean(KEY_BLOCK_POPUPS, true)
        set(value) = prefs.edit().putBoolean(KEY_BLOCK_POPUPS, value).apply()

    companion object {
        private const val KEY_SEARCH_ENGINE = "search_engine"
        private const val KEY_TOOLBAR_POSITION = "toolbar_position"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_TRACKING_PROTECTION = "tracking_protection"
        private const val KEY_JAVASCRIPT = "javascript_enabled"
        private const val KEY_BLOCK_POPUPS = "block_popups"
    }
}
