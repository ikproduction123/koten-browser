package com.example

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.browser.BrowserTab
import com.example.browser.TabWebCallbacks
import com.example.browser.UrlHelper
import com.example.browser.WebViewFactory
import com.example.data.BookmarkEntity
import com.example.data.BrowserPreferences
import com.example.data.BrowserRepository
import com.example.data.HistoryEntity
import com.example.data.ShortcutEntity
import com.example.data.ToolbarPosition
import com.example.databinding.ActivityMainBinding
import com.example.ui.BrowserSheets
import com.example.ui.JumpBackInAdapter
import com.example.ui.MenuCallbacks
import com.example.ui.ShortcutAdapter
import com.example.ui.UrlListSheetType
import com.example.ui.UrlRowAdapter
import com.example.ui.UrlRowItem
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: BrowserRepository
    private lateinit var preferences: BrowserPreferences

    private val tabs = mutableListOf<BrowserTab>()
    private val webViews = mutableMapOf<String, WebView>()
    private var activeTabId: String = ""

    private var cachedShortcuts: List<ShortcutEntity> = emptyList()
    private var cachedBookmarks: List<BookmarkEntity> = emptyList()
    private var cachedHistory: List<HistoryEntity> = emptyList()

    private lateinit var shortcutAdapter: ShortcutAdapter
    private lateinit var jumpBackInAdapter: JumpBackInAdapter
    private lateinit var homeBookmarksAdapter: UrlRowAdapter
    private lateinit var suggestionsAdapter: UrlRowAdapter

    private var customFullscreenView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private val currentTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first().also { activeTabId = it.id }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val app = application as KotenApplication
        repository = app.repository
        preferences = app.preferences

        setupWindowInsets()
        setupAdapters()
        setupControls()
        setupBackNavigation()
        observeDatabase()

        // Create initial Home tab
        createTab(isPrivate = false, initialUrl = handleIncomingIntent(intent))
        applyToolbarPosition()
        renderActiveTab()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val incomingUrl = handleIncomingIntent(intent)
        if (!incomingUrl.isNullOrBlank()) {
            createTab(isPrivate = false, initialUrl = incomingUrl)
        }
    }

    private fun handleIncomingIntent(intent: Intent?): String? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                UrlHelper.extractHttpUrlFromSharedText(it)
            }
            else -> null
        }
    }

    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLayout) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(bars.bottom, ime.bottom)
            v.setPadding(bars.left, bars.top, bars.right, bottomInset)
            insets
        }
    }

    private fun setupAdapters() {
        shortcutAdapter = ShortcutAdapter(
            onShortcutClick = { shortcut -> loadInCurrentTab(shortcut.url) },
            onShortcutLongClick = { shortcut -> confirmDeleteShortcut(shortcut) },
            onAddClick = {
                BrowserSheets.showAddShortcutDialog(this) { title, url ->
                    lifecycleScope.launch {
                        val color = UrlHelper.colorHexForHost(UrlHelper.extractDisplayHost(url))
                        repository.addShortcut(title, url, color)
                        showToast(getString(R.string.shortcut_added))
                    }
                }
            }
        )
        binding.rvShortcuts.layoutManager = GridLayoutManager(this, 4)
        binding.rvShortcuts.adapter = shortcutAdapter

        jumpBackInAdapter = JumpBackInAdapter { tab -> switchToTab(tab.id) }
        binding.rvJumpBackIn.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.rvJumpBackIn.adapter = jumpBackInAdapter

        homeBookmarksAdapter = UrlRowAdapter(
            onItemClick = { item -> loadInCurrentTab(item.url) }
        )
        binding.rvHomeBookmarks.layoutManager = LinearLayoutManager(this)
        binding.rvHomeBookmarks.adapter = homeBookmarksAdapter

        suggestionsAdapter = UrlRowAdapter(
            onItemClick = { item ->
                closeUrlOverlay()
                loadInCurrentTab(item.url)
            }
        )
        binding.rvSuggestions.layoutManager = LinearLayoutManager(this)
        binding.rvSuggestions.adapter = suggestionsAdapter
    }

    private fun setupControls() {
        // Pull to refresh
        binding.swipeRefresh.setColorSchemeColors(
            ContextCompat.getColor(this, R.color.koten_accent_orange),
            ContextCompat.getColor(this, R.color.koten_accent_purple)
        )
        binding.swipeRefresh.setOnRefreshListener {
            val wv = webViews[currentTab.id]
            if (wv != null && !currentTab.isHome) {
                wv.reload()
            } else {
                binding.swipeRefresh.isRefreshing = false
            }
        }

        // Toolbar buttons
        binding.btnHome.setOnClickListener { showHomeForCurrentTab() }
        binding.addressBarPill.setOnClickListener { openUrlOverlay() }
        binding.homeSearchCard.setOnClickListener { openUrlOverlay() }
        binding.btnReloadStop.setOnClickListener { reloadOrStopCurrentTab() }
        binding.btnTabsCounter.setOnClickListener { openTabsTray() }
        binding.btnMenu.setOnClickListener { openBrowserMenu() }

        // Home controls
        binding.btnHomePrivateToggle.setOnClickListener { togglePrivateModeFromHome() }
        binding.btnJumpShowAllTabs.setOnClickListener { openTabsTray() }
        binding.btnHomeShowAllBookmarks.setOnClickListener {
            openUrlListSheet(UrlListSheetType.BOOKMARKS)
        }

        // URL Edit Overlay
        binding.btnUrlOverlayBack.setOnClickListener { closeUrlOverlay() }
        binding.btnClearAddress.setOnClickListener { binding.etAddressInput.text?.clear() }
        binding.etAddressInput.doAfterTextChanged { editable ->
            val query = editable?.toString().orEmpty()
            binding.btnClearAddress.visibility = if (query.isNotEmpty()) View.VISIBLE else View.GONE
            updateSuggestions(query)
        }
        binding.etAddressInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH) {
                submitAddressInput()
                true
            } else {
                false
            }
        }

        // Find in Page
        binding.etFindInPage.doAfterTextChanged { editable ->
            val wv = webViews[currentTab.id]
            val query = editable?.toString().orEmpty()
            if (query.isEmpty()) {
                wv?.clearMatches()
                binding.tvFindCount.text = "0/0"
            } else {
                wv?.findAllAsync(query)
            }
        }
        binding.btnFindNext.setOnClickListener { webViews[currentTab.id]?.findNext(true) }
        binding.btnFindPrev.setOnClickListener { webViews[currentTab.id]?.findNext(false) }
        binding.btnFindClose.setOnClickListener { closeFindInPage() }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    customFullscreenView != null -> {
                        customViewCallback?.onCustomViewHidden()
                        hideFullscreenView()
                    }
                    binding.urlEditOverlay.visibility == View.VISIBLE -> closeUrlOverlay()
                    binding.findInPageBar.visibility == View.VISIBLE -> closeFindInPage()
                    !currentTab.isHome && webViews[currentTab.id]?.canGoBack() == true -> {
                        webViews[currentTab.id]?.goBack()
                    }
                    !currentTab.isHome -> showHomeForCurrentTab()
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    private fun observeDatabase() {
        lifecycleScope.launch {
            repository.ensureDefaultShortcuts()
        }
        lifecycleScope.launch {
            repository.shortcuts.collectLatest { list ->
                cachedShortcuts = list
                shortcutAdapter.submitList(list, currentTab.isPrivate)
            }
        }
        lifecycleScope.launch {
            repository.bookmarks.collectLatest { list ->
                cachedBookmarks = list
                renderHomeSections()
            }
        }
        lifecycleScope.launch {
            repository.history.collectLatest { list ->
                cachedHistory = list
            }
        }
    }

    private fun createTab(isPrivate: Boolean, initialUrl: String? = null): BrowserTab {
        val tab = BrowserTab(isPrivate = isPrivate)
        tabs.add(tab)
        activeTabId = tab.id
        if (!initialUrl.isNullOrBlank()) {
            loadInTab(tab, initialUrl)
        } else {
            renderActiveTab()
        }
        return tab
    }

    private fun switchToTab(tabId: String) {
        if (tabs.none { it.id == tabId }) return
        captureCurrentTabPreview()
        activeTabId = tabId
        currentTab.lastActiveAt = System.currentTimeMillis()
        renderActiveTab()
    }

    private fun closeTab(tab: BrowserTab) {
        val index = tabs.indexOfFirst { it.id == tab.id }
        if (index == -1) return

        val closedTab = tabs.removeAt(index)
        webViews.remove(closedTab.id)?.let { destroyWebViewSafely(it, closedTab.isPrivate) }

        if (tabs.none { it.isPrivate == closedTab.isPrivate }) {
            // Ensure at least one tab exists if we closed the very last tab
            if (tabs.isEmpty()) {
                createTab(isPrivate = false)
            } else if (activeTabId == closedTab.id) {
                activeTabId = tabs.last().id
            }
        } else if (activeTabId == closedTab.id) {
            val sameSection = tabs.filter { it.isPrivate == closedTab.isPrivate }
            activeTabId = sameSection.lastOrNull()?.id ?: tabs.last().id
        }

        renderActiveTab()
        Snackbar.make(binding.rootLayout, R.string.tab_closed_undo, Snackbar.LENGTH_SHORT)
            .setAction(R.string.action_undo) {
                tabs.add(index.coerceAtMost(tabs.size), closedTab)
                activeTabId = closedTab.id
                if (closedTab.url.isNotBlank()) {
                    loadInTab(closedTab, closedTab.url)
                } else {
                    renderActiveTab()
                }
            }
            .show()
    }

    private fun closeAllTabsInSection(isPrivate: Boolean) {
        val toRemove = tabs.filter { it.isPrivate == isPrivate }
        toRemove.forEach { tab ->
            webViews.remove(tab.id)?.let { destroyWebViewSafely(it, tab.isPrivate) }
        }
        tabs.removeAll { it.isPrivate == isPrivate }
        if (isPrivate) {
            CookieManager.getInstance().flush()
        }
        if (tabs.isEmpty()) {
            createTab(isPrivate = false)
        } else if (tabs.none { it.id == activeTabId }) {
            activeTabId = tabs.last().id
        }
        renderActiveTab()
    }

    private fun togglePrivateModeFromHome() {
        val targetPrivate = !currentTab.isPrivate
        val existing = tabs.lastOrNull { it.isPrivate == targetPrivate }
        if (existing != null) {
            switchToTab(existing.id)
        } else {
            createTab(isPrivate = targetPrivate)
        }
    }

    private fun showHomeForCurrentTab() {
        captureCurrentTabPreview()
        currentTab.url = ""
        currentTab.title = getString(R.string.new_tab_title)
        currentTab.isLoading = false
        currentTab.progress = 0
        currentTab.blockedTrackersCount = 0
        webViews[currentTab.id]?.stopLoading()
        closeFindInPage()
        renderActiveTab()
    }

    private fun loadInCurrentTab(input: String) {
        val resolved = UrlHelper.resolveInput(input, preferences.searchEngine)
        if (resolved.isBlank()) return
        loadInTab(currentTab, resolved)
    }

    private fun loadInTab(tab: BrowserTab, url: String) {
        tab.url = url
        tab.lastActiveAt = System.currentTimeMillis()
        val wv = webViews.getOrPut(tab.id) {
            WebViewFactory.createWebView(this, tab, preferences, webCallbacks)
        }
        WebViewFactory.applySettings(wv, tab, preferences)
        wv.loadUrl(url)
        if (tab.id == activeTabId) {
            renderActiveTab()
        }
    }

    private fun reloadOrStopCurrentTab() {
        val wv = webViews[currentTab.id] ?: return
        if (currentTab.isLoading) {
            wv.stopLoading()
            currentTab.isLoading = false
        } else {
            wv.reload()
        }
        renderToolbarState()
    }

    private fun renderActiveTab() {
        val tab = currentTab
        val isPrivate = tab.isPrivate

        // Apply Firefox Normal vs Private purple theme dynamically
        applyPrivateThemeColors(isPrivate)

        // Toggle Home vs WebView
        if (tab.isHome) {
            binding.homeScrollView.visibility = View.VISIBLE
            binding.swipeRefresh.visibility = View.GONE
            binding.webViewContainer.removeAllViews()
            renderHomeSections()
        } else {
            binding.homeScrollView.visibility = View.GONE
            binding.swipeRefresh.visibility = View.VISIBLE
            val wv = webViews.getOrPut(tab.id) {
                WebViewFactory.createWebView(this, tab, preferences, webCallbacks).also {
                    it.loadUrl(tab.url)
                }
            }
            if (binding.webViewContainer.childCount != 1 || binding.webViewContainer.getChildAt(0) !== wv) {
                (wv.parent as? ViewGroup)?.removeView(wv)
                binding.webViewContainer.removeAllViews()
                binding.webViewContainer.addView(
                    wv,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
        }

        renderToolbarState()
    }

    private fun renderToolbarState() {
        val tab = currentTab
        val isPrivate = tab.isPrivate

        // Tab counter badge shows count of tabs in current section (normal or private)
        val count = tabs.count { it.isPrivate == isPrivate }
        binding.tvTabCount.text = if (count > 99) "∞" else count.toString()

        if (tab.isHome) {
            binding.tvAddressDisplay.text = getString(
                if (isPrivate) R.string.private_search_hint else R.string.search_or_enter_address
            )
            binding.tvAddressDisplay.setTextColor(
                ContextCompat.getColor(this, if (isPrivate) R.color.koten_private_text_secondary else R.color.koten_text_hint)
            )
            binding.ivSecurityIcon.setImageResource(
                if (isPrivate) R.drawable.ic_private_mask else R.drawable.ic_shield_lock
            )
            binding.ivSecurityIcon.setColorFilter(
                ContextCompat.getColor(this, if (isPrivate) R.color.koten_private_accent else R.color.koten_shield_active)
            )
            binding.btnReloadStop.visibility = View.GONE
            binding.pageProgressBar.visibility = View.GONE
        } else {
            val host = UrlHelper.extractDisplayHost(tab.url)
            binding.tvAddressDisplay.text = host.ifBlank { tab.url }
            binding.tvAddressDisplay.setTextColor(
                ContextCompat.getColor(this, if (isPrivate) R.color.koten_private_text_primary else R.color.koten_text_primary)
            )
            val secure = UrlHelper.isSecureUrl(tab.url)
            binding.ivSecurityIcon.setImageResource(
                when {
                    !secure -> R.drawable.ic_warning
                    preferences.trackingProtectionEnabled -> R.drawable.ic_shield_lock
                    else -> R.drawable.ic_lock
                }
            )
            binding.ivSecurityIcon.setColorFilter(
                ContextCompat.getColor(
                    this,
                    when {
                        !secure -> R.color.koten_insecure_red
                        isPrivate -> R.color.koten_private_accent
                        preferences.trackingProtectionEnabled -> R.color.koten_shield_active
                        else -> R.color.koten_secure_green
                    }
                )
            )
            binding.btnReloadStop.visibility = View.VISIBLE
            binding.btnReloadStop.setImageResource(if (tab.isLoading) R.drawable.ic_close else R.drawable.ic_reload)
            binding.btnReloadStop.contentDescription = getString(if (tab.isLoading) R.string.cd_stop else R.string.cd_reload)
            binding.pageProgressBar.progress = tab.progress
            binding.pageProgressBar.visibility = if (tab.isLoading && tab.progress < 100) View.VISIBLE else View.GONE
        }
    }

    private fun renderHomeSections() {
        val isPrivate = currentTab.isPrivate
        val engine = preferences.searchEngine
        binding.tvHomeEngineBadge.text = engine.badgeLetter
        (binding.tvHomeEngineBadge.background.mutate() as? GradientDrawable)?.setColor(
            Color.parseColor(engine.colorHex)
        )
        binding.tvOverlayEngineBadge.text = engine.badgeLetter
        (binding.tvOverlayEngineBadge.background.mutate() as? GradientDrawable)?.setColor(
            Color.parseColor(engine.colorHex)
        )

        shortcutAdapter.submitList(cachedShortcuts, isPrivate)

        val recentOpenTabs = tabs
            .filter { !it.isHome && it.isPrivate == isPrivate }
            .sortedByDescending { it.lastActiveAt }
            .take(5)
        binding.sectionJumpBackIn.visibility = if (recentOpenTabs.isEmpty()) View.GONE else View.VISIBLE
        jumpBackInAdapter.submitList(recentOpenTabs, isPrivate)

        val recentBookmarks = cachedBookmarks.take(4).map {
            UrlRowItem(
                id = it.id,
                title = it.title,
                subtitle = UrlHelper.extractDisplayHost(it.url),
                url = it.url,
                iconRes = R.drawable.ic_bookmark_filled
            )
        }
        binding.sectionHomeBookmarks.visibility = if (isPrivate || recentBookmarks.isEmpty()) View.GONE else View.VISIBLE
        homeBookmarksAdapter.submitList(recentBookmarks, isPrivate)
    }

    private fun applyPrivateThemeColors(isPrivate: Boolean) {
        val bgColor = ContextCompat.getColor(this, if (isPrivate) R.color.koten_private_bg else R.color.koten_bg)
        val toolbarBg = ContextCompat.getColor(this, if (isPrivate) R.color.koten_private_toolbar else R.color.koten_toolbar_bg)
        val dividerColor = ContextCompat.getColor(this, if (isPrivate) R.color.koten_private_divider else R.color.koten_divider)
        val textPrimary = ContextCompat.getColor(this, if (isPrivate) R.color.koten_private_text_primary else R.color.koten_text_primary)
        val textSecondary = ContextCompat.getColor(this, if (isPrivate) R.color.koten_private_text_secondary else R.color.koten_text_secondary)
        val accentColor = ContextCompat.getColor(this, if (isPrivate) R.color.koten_private_accent else R.color.koten_accent_orange)

        binding.rootLayout.setBackgroundColor(bgColor)
        binding.browserToolbar.setBackgroundColor(toolbarBg)
        binding.toolbarDivider.setBackgroundColor(dividerColor)
        binding.urlEditOverlay.setBackgroundColor(bgColor)
        binding.urlEditBar.setBackgroundColor(toolbarBg)
        binding.privateInfoCard.visibility = if (isPrivate) View.VISIBLE else View.GONE

        binding.tvBrandWordmark.setTextColor(textPrimary)
        binding.tvBrandSubtitle.text = if (isPrivate) getString(R.string.private_mode_badge) else getString(R.string.brand_subtitle)
        binding.tvBrandSubtitle.setTextColor(if (isPrivate) accentColor else textSecondary)
        binding.tvShortcutsTitle.setTextColor(textPrimary)
        binding.tvJumpBackInTitle.setTextColor(textPrimary)
        binding.tvBookmarksTitle.setTextColor(textPrimary)
        binding.tvHomeSearchHint.setText(if (isPrivate) R.string.private_search_hint else R.string.search_or_enter_address)
        binding.tvHomeSearchHint.setTextColor(textSecondary)
        binding.homeSearchCard.setBackgroundResource(if (isPrivate) R.drawable.bg_address_bar_private else R.drawable.bg_address_bar)
        binding.addressBarPill.setBackgroundResource(if (isPrivate) R.drawable.bg_address_bar_private else R.drawable.bg_address_bar)
        binding.urlInputPill.setBackgroundResource(if (isPrivate) R.drawable.bg_address_bar_private else R.drawable.bg_address_bar)
        binding.tvTabCount.setBackgroundResource(if (isPrivate) R.drawable.bg_tab_counter_private else R.drawable.bg_tab_counter)
        binding.tvTabCount.setTextColor(textPrimary)

        binding.btnHome.setColorFilter(textPrimary)
        binding.btnMenu.setColorFilter(textPrimary)
        binding.btnReloadStop.setColorFilter(textPrimary)
        binding.btnUrlOverlayBack.setColorFilter(textPrimary)
        binding.ivHomeSearchIcon.setColorFilter(textSecondary)
        binding.ivPrivateToggleIcon.setColorFilter(if (isPrivate) accentColor else textSecondary)
        binding.etAddressInput.setTextColor(textPrimary)
        binding.etAddressInput.setHintTextColor(textSecondary)

        val isDarkUi = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val useLightBars = !isPrivate && !isDarkUi
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = useLightBars
            isAppearanceLightNavigationBars = useLightBars
        }
    }

    private fun applyToolbarPosition() {
        val wrapper = binding.toolbarWrapper
        (wrapper.parent as? ViewGroup)?.removeView(wrapper)

        if (preferences.toolbarPosition == ToolbarPosition.TOP) {
            binding.topToolbarSlot.visibility = View.VISIBLE
            binding.bottomToolbarSlot.visibility = View.GONE
            binding.topToolbarSlot.addView(wrapper)
        } else {
            binding.topToolbarSlot.visibility = View.GONE
            binding.bottomToolbarSlot.visibility = View.VISIBLE
            binding.bottomToolbarSlot.addView(wrapper)
        }
    }

    private fun openUrlOverlay() {
        binding.urlEditOverlay.visibility = View.VISIBLE
        binding.etAddressInput.setText(currentTab.url)
        binding.etAddressInput.setSelection(binding.etAddressInput.text?.length ?: 0)
        binding.etAddressInput.requestFocus()
        updateSuggestions(currentTab.url)
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(binding.etAddressInput, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun closeUrlOverlay() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(binding.etAddressInput.windowToken, 0)
        binding.urlEditOverlay.visibility = View.GONE
    }

    private fun submitAddressInput() {
        val query = binding.etAddressInput.text?.toString().orEmpty().trim()
        closeUrlOverlay()
        if (query.isNotEmpty()) {
            loadInCurrentTab(query)
        }
    }

    private fun updateSuggestions(query: String) {
        val q = query.trim().lowercase()
        val rows = mutableListOf<UrlRowItem>()

        if (q.isNotEmpty()) {
            rows.add(
                UrlRowItem(
                    title = "Search \"${query.trim()}\" with ${preferences.searchEngine.displayName}",
                    subtitle = preferences.searchEngine.displayName,
                    url = UrlHelper.resolveInput(query, preferences.searchEngine),
                    iconRes = R.drawable.ic_search
                )
            )
        }

        val matchingBookmarks = cachedBookmarks
            .filter { q.isEmpty() || it.title.lowercase().contains(q) || it.url.lowercase().contains(q) }
            .take(4)
            .map {
                UrlRowItem(
                    id = it.id,
                    title = it.title,
                    subtitle = it.url,
                    url = it.url,
                    iconRes = R.drawable.ic_bookmark_filled
                )
            }
        rows.addAll(matchingBookmarks)

        if (!currentTab.isPrivate) {
            val matchingHistory = cachedHistory
                .filter { q.isEmpty() || it.title.lowercase().contains(q) || it.url.lowercase().contains(q) }
                .distinctBy { it.url }
                .take(6)
                .map {
                    UrlRowItem(
                        id = it.id,
                        title = it.title,
                        subtitle = UrlHelper.extractDisplayHost(it.url),
                        url = it.url,
                        iconRes = R.drawable.ic_history
                    )
                }
            rows.addAll(matchingHistory)
        }

        binding.tvSuggestionHeader.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
        binding.tvSuggestionHeader.text = if (q.isEmpty()) getString(R.string.section_recent_bookmarks) else "Suggestions"
        suggestionsAdapter.submitList(rows, currentTab.isPrivate)
    }

    private fun openBrowserMenu() {
        val tab = currentTab
        val wv = webViews[tab.id]
        lifecycleScope.launch {
            val bookmarked = !tab.isHome && repository.isBookmarked(tab.url)
            BrowserSheets.showMenuSheet(
                context = this@MainActivity,
                tab = tab,
                canGoBack = !tab.isHome && (wv?.canGoBack() == true),
                canGoForward = !tab.isHome && (wv?.canGoForward() == true),
                isBookmarked = bookmarked,
                trackingEnabled = preferences.trackingProtectionEnabled,
                callbacks = MenuCallbacks(
                    onBack = { wv?.goBack() },
                    onForward = { wv?.goForward() },
                    onReloadOrStop = { reloadOrStopCurrentTab() },
                    onShare = { shareCurrentPage() },
                    onToggleBookmark = { toggleBookmarkCurrentPage() },
                    onNewTab = { createTab(isPrivate = false) },
                    onNewPrivateTab = { createTab(isPrivate = true) },
                    onOpenBookmarks = { openUrlListSheet(UrlListSheetType.BOOKMARKS) },
                    onOpenHistory = { openUrlListSheet(UrlListSheetType.HISTORY) },
                    onOpenDownloads = { openUrlListSheet(UrlListSheetType.DOWNLOADS) },
                    onAddShortcut = { addCurrentPageToShortcuts() },
                    onFindInPage = { openFindInPage() },
                    onToggleDesktopSite = { toggleDesktopSite() },
                    onToggleTrackingProtection = { enabled ->
                        preferences.trackingProtectionEnabled = enabled
                        renderToolbarState()
                    },
                    onOpenSettings = { openSettingsSheet() }
                )
            )
        }
    }

    private fun openTabsTray() {
        captureCurrentTabPreview()
        BrowserSheets.showTabsTraySheet(
            context = this,
            getTabs = { tabs.toList() },
            getActiveTabId = { activeTabId },
            initialPrivate = currentTab.isPrivate,
            onSelectTab = { tab -> switchToTab(tab.id) },
            onCloseTab = { tab -> closeTab(tab) },
            onCloseAllInSection = { isPrivate -> closeAllTabsInSection(isPrivate) },
            onCreateNewTab = { isPrivate -> createTab(isPrivate = isPrivate) }
        )
    }

    private fun openUrlListSheet(type: UrlListSheetType) {
        BrowserSheets.showUrlListSheet(
            context = this,
            lifecycleOwner = this,
            repository = repository,
            type = type,
            onOpenUrl = { url -> loadInCurrentTab(url) },
            onMessage = { msg -> showToast(msg) }
        )
    }

    private fun openSettingsSheet() {
        BrowserSheets.showSettingsSheet(
            context = this,
            preferences = preferences,
            onPreferencesChanged = {
                applyToolbarPosition()
                renderHomeSections()
                renderToolbarState()
                webViews.forEach { (id, wv) ->
                    tabs.firstOrNull { it.id == id }?.let { tab ->
                        WebViewFactory.applySettings(wv, tab, preferences)
                    }
                }
            },
            onThemeChanged = { mode ->
                (application as KotenApplication).applyTheme(mode)
            },
            onClearAllData = { clearAllBrowsingData() }
        )
    }

    private fun toggleBookmarkCurrentPage() {
        val tab = currentTab
        if (tab.isHome) return
        lifecycleScope.launch {
            val saved = repository.toggleBookmark(tab.title, tab.url)
            showToast(getString(if (saved) R.string.bookmark_saved else R.string.bookmark_removed))
        }
    }

    private fun addCurrentPageToShortcuts() {
        val tab = currentTab
        if (tab.isHome) return
        BrowserSheets.showAddShortcutDialog(
            context = this,
            defaultTitle = tab.title.ifBlank { UrlHelper.extractDisplayHost(tab.url) },
            defaultUrl = tab.url
        ) { title, url ->
            lifecycleScope.launch {
                val color = UrlHelper.colorHexForHost(UrlHelper.extractDisplayHost(url))
                repository.addShortcut(title, url, color)
                showToast(getString(R.string.shortcut_added))
            }
        }
    }

    private fun confirmDeleteShortcut(shortcut: ShortcutEntity) {
        MaterialAlertDialogBuilder(this)
            .setTitle(shortcut.title)
            .setMessage(R.string.action_delete)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                lifecycleScope.launch {
                    repository.deleteShortcut(shortcut.id)
                    showToast(getString(R.string.shortcut_removed))
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun toggleDesktopSite() {
        val tab = currentTab
        tab.isDesktopSite = !tab.isDesktopSite
        webViews[tab.id]?.let { wv ->
            WebViewFactory.applySettings(wv, tab, preferences)
            if (!tab.isHome) wv.reload()
        }
    }

    private fun shareCurrentPage() {
        val tab = currentTab
        if (tab.isHome) return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, tab.title)
            putExtra(Intent.EXTRA_TEXT, tab.url)
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_chooser_title)))
    }

    private fun openFindInPage() {
        if (currentTab.isHome) return
        binding.findInPageBar.visibility = View.VISIBLE
        binding.etFindInPage.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(binding.etFindInPage, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun closeFindInPage() {
        if (binding.findInPageBar.visibility == View.VISIBLE) {
            webViews[currentTab.id]?.clearMatches()
            binding.etFindInPage.text?.clear()
            binding.tvFindCount.text = "0/0"
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(binding.etFindInPage.windowToken, 0)
            binding.findInPageBar.visibility = View.GONE
        }
    }

    private fun clearAllBrowsingData() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        webViews.values.forEach { it.clearCache(true); it.clearHistory() }
        lifecycleScope.launch {
            repository.clearHistory()
            showToast(getString(R.string.settings_data_cleared))
        }
    }

    private fun captureCurrentTabPreview() {
        val tab = currentTab
        if (tab.isHome) return
        val wv = webViews[tab.id] ?: return
        if (wv.width <= 0 || wv.height <= 0) return
        try {
            val scale = 0.25f
            val bmp = Bitmap.createBitmap(
                (wv.width * scale).toInt().coerceAtLeast(1),
                (wv.height * scale).toInt().coerceAtLeast(1),
                Bitmap.Config.RGB_565
            )
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            wv.draw(canvas)
            tab.preview = bmp
        } catch (_: Exception) {
            // Skip preview capture if hardware layer is unavailable
        }
    }

    private fun hideFullscreenView() {
        customFullscreenView?.let { binding.fullscreenContainer.removeView(it) }
        customFullscreenView = null
        customViewCallback = null
        binding.fullscreenContainer.visibility = View.GONE
    }

    private fun destroyWebViewSafely(webView: WebView, wasPrivate: Boolean) {
        (webView.parent as? ViewGroup)?.removeView(webView)
        if (wasPrivate) {
            webView.clearCache(true)
            webView.clearHistory()
        }
        webView.stopLoading()
        webView.destroy()
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private val webCallbacks = object : TabWebCallbacks {
        override fun onPageStarted(tab: BrowserTab, url: String) {
            if (tab.id == activeTabId) {
                renderToolbarState()
            }
        }

        override fun onPageFinished(tab: BrowserTab, url: String, title: String) {
            if (!tab.isPrivate) {
                lifecycleScope.launch { repository.recordHistory(title, url) }
            }
            if (tab.id == activeTabId) {
                binding.swipeRefresh.isRefreshing = false
                renderToolbarState()
                captureCurrentTabPreview()
            }
        }

        override fun onProgressChanged(tab: BrowserTab, progress: Int) {
            if (tab.id == activeTabId) {
                renderToolbarState()
            }
        }

        override fun onTitleReceived(tab: BrowserTab, title: String) {
            if (tab.id == activeTabId) {
                renderToolbarState()
            }
        }

        override fun onFaviconReceived(tab: BrowserTab, favicon: Bitmap?) {
            // Cached on BrowserTab for Jump Back In and Tab Tray cards
        }

        override fun onTrackerBlocked(tab: BrowserTab) {
            tab.blockedTrackersCount++
        }

        override fun onDownloadRequested(
            url: String,
            userAgent: String,
            contentDisposition: String,
            mimeType: String
        ) {
            val fileName = WebViewFactory.guessFileName(url, contentDisposition, mimeType)
            try {
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mimeType)
                    addRequestHeader("User-Agent", userAgent)
                    setDescription("Koten Browser download")
                    setTitle(fileName)
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                }
                val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
                lifecycleScope.launch { repository.recordDownload(fileName, url, mimeType) }
                showToast(getString(R.string.download_started, fileName))
            } catch (_: Exception) {
                showToast(getString(R.string.error_no_app_for_link))
            }
        }

        override fun onExternalIntent(intent: Intent) {
            try {
                startActivity(intent)
            } catch (_: Exception) {
                showToast(getString(R.string.error_no_app_for_link))
            }
        }

        override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
            customFullscreenView = view
            customViewCallback = callback
            binding.fullscreenContainer.removeAllViews()
            binding.fullscreenContainer.addView(view)
            binding.fullscreenContainer.visibility = View.VISIBLE
        }

        override fun onHideCustomView() {
            hideFullscreenView()
        }

        override fun onFindMatches(activeOrdinal: Int, count: Int) {
            val displayIndex = if (count == 0) 0 else activeOrdinal + 1
            binding.tvFindCount.text = getString(R.string.find_match_format, displayIndex, count)
        }
    }

    override fun onDestroy() {
        webViews.forEach { (id, wv) ->
            val wasPrivate = tabs.firstOrNull { it.id == id }?.isPrivate == true
            destroyWebViewSafely(wv, wasPrivate)
        }
        webViews.clear()
        super.onDestroy()
    }
}
