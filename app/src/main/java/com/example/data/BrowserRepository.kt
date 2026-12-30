package com.example.data

import kotlinx.coroutines.flow.Flow

class BrowserRepository(private val database: KotenDatabase) {
    private val bookmarkDao = database.bookmarkDao()
    private val historyDao = database.historyDao()
    private val shortcutDao = database.shortcutDao()
    private val downloadDao = database.downloadDao()

    val bookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.getAllBookmarks()
    val recentBookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.getRecentBookmarks()
    val history: Flow<List<HistoryEntity>> = historyDao.getAllHistory()
    val shortcuts: Flow<List<ShortcutEntity>> = shortcutDao.getAllShortcuts()
    val downloads: Flow<List<DownloadEntity>> = downloadDao.getAllDownloads()

    fun searchBookmarks(query: String): Flow<List<BookmarkEntity>> =
        if (query.isBlank()) bookmarkDao.getAllBookmarks() else bookmarkDao.searchBookmarks(query.trim())

    fun searchHistory(query: String): Flow<List<HistoryEntity>> =
        if (query.isBlank()) historyDao.getAllHistory() else historyDao.searchHistory(query.trim())

    suspend fun isBookmarked(url: String): Boolean = bookmarkDao.isBookmarked(url)

    suspend fun toggleBookmark(title: String, url: String): Boolean {
        val existing = bookmarkDao.findByUrl(url)
        return if (existing != null) {
            bookmarkDao.deleteByUrl(url)
            false
        } else {
            bookmarkDao.insert(BookmarkEntity(title = title.ifBlank { url }, url = url))
            true
        }
    }

    suspend fun saveBookmark(title: String, url: String) {
        bookmarkDao.insert(BookmarkEntity(title = title.ifBlank { url }, url = url))
    }

    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteById(id)

    suspend fun recordHistory(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        historyDao.insert(HistoryEntity(title = title.ifBlank { url }, url = url))
    }

    suspend fun deleteHistory(id: Long) = historyDao.deleteById(id)

    suspend fun clearHistory() = historyDao.clearAll()

    suspend fun addShortcut(title: String, url: String, colorHex: String) {
        val currentCount = shortcutDao.count()
        shortcutDao.insert(
            ShortcutEntity(
                title = title.ifBlank { url },
                url = url,
                badgeColorHex = colorHex,
                position = currentCount
            )
        )
    }

    suspend fun deleteShortcut(id: Long) = shortcutDao.deleteById(id)

    suspend fun recordDownload(fileName: String, url: String, mimeType: String) {
        downloadDao.insert(DownloadEntity(fileName = fileName, url = url, mimeType = mimeType))
    }

    suspend fun deleteDownload(id: Long) = downloadDao.deleteById(id)

    suspend fun clearDownloads() = downloadDao.clearAll()

    suspend fun ensureDefaultShortcuts() {
        if (shortcutDao.count() == 0) {
            shortcutDao.insertAll(
                listOf(
                    ShortcutEntity(title = "Wikipedia", url = "https://www.wikipedia.org", badgeColorHex = "#FF4E505B", position = 0),
                    ShortcutEntity(title = "GitHub", url = "https://github.com", badgeColorHex = "#FF24292E", position = 1),
                    ShortcutEntity(title = "DuckDuckGo", url = "https://duckduckgo.com", badgeColorHex = "#FFDE5833", position = 2),
                    ShortcutEntity(title = "MDN Docs", url = "https://developer.mozilla.org", badgeColorHex = "#FF0060DF", position = 3),
                    ShortcutEntity(title = "StackOverflow", url = "https://stackoverflow.com", badgeColorHex = "#FFF48024", position = 4),
                    ShortcutEntity(title = "BBC News", url = "https://www.bbc.com/news", badgeColorHex = "#FFB80000", position = 5),
                    ShortcutEntity(title = "YouTube", url = "https://m.youtube.com", badgeColorHex = "#FFFF0000", position = 6),
                    ShortcutEntity(title = "Reddit", url = "https://www.reddit.com", badgeColorHex = "#FFFF4500", position = 7)
                )
            )
        }
    }
}
