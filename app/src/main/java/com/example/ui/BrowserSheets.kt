package com.example.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.BuildConfig
import com.example.R
import com.example.browser.BrowserTab
import com.example.browser.UrlHelper
import com.example.data.BrowserPreferences
import com.example.data.BrowserRepository
import com.example.data.SearchEngine
import com.example.data.ThemeMode
import com.example.data.ToolbarPosition
import com.example.databinding.DialogAddEntryBinding
import com.example.databinding.SheetBrowserMenuBinding
import com.example.databinding.SheetSettingsBinding
import com.example.databinding.SheetTabsTrayBinding
import com.example.databinding.SheetUrlListBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class UrlListSheetType {
    BOOKMARKS,
    HISTORY,
    DOWNLOADS
}

data class MenuCallbacks(
    val onBack: () -> Unit,
    val onForward: () -> Unit,
    val onReloadOrStop: () -> Unit,
    val onShare: () -> Unit,
    val onToggleBookmark: () -> Unit,
    val onNewTab: () -> Unit,
    val onNewPrivateTab: () -> Unit,
    val onOpenBookmarks: () -> Unit,
    val onOpenHistory: () -> Unit,
    val onOpenDownloads: () -> Unit,
    val onAddShortcut: () -> Unit,
    val onFindInPage: () -> Unit,
    val onToggleDesktopSite: () -> Unit,
    val onToggleTrackingProtection: (Boolean) -> Unit,
    val onOpenSettings: () -> Unit
)

object BrowserSheets {

    fun showMenuSheet(
        context: Context,
        tab: BrowserTab,
        canGoBack: Boolean,
        canGoForward: Boolean,
        isBookmarked: Boolean,
        trackingEnabled: Boolean,
        callbacks: MenuCallbacks
    ) {
        val dialog = BottomSheetDialog(context)
        val binding = SheetBrowserMenuBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true

        val onPage = !tab.isHome
        binding.menuBtnBack.isEnabled = canGoBack
        binding.menuBtnBack.alpha = if (canGoBack) 1f else 0.35f
        binding.menuBtnForward.isEnabled = canGoForward
        binding.menuBtnForward.alpha = if (canGoForward) 1f else 0.35f
        binding.menuBtnReload.isEnabled = onPage
        binding.menuBtnReload.alpha = if (onPage) 1f else 0.35f
        binding.menuBtnReload.setImageResource(if (tab.isLoading) R.drawable.ic_close else R.drawable.ic_reload)
        binding.menuBtnShare.isEnabled = onPage
        binding.menuBtnShare.alpha = if (onPage) 1f else 0.35f
        binding.menuBtnBookmark.isEnabled = onPage
        binding.menuBtnBookmark.alpha = if (onPage) 1f else 0.35f
        binding.menuBtnBookmark.setImageResource(
            if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline
        )

        binding.menuAddShortcut.isEnabled = onPage
        binding.menuAddShortcut.alpha = if (onPage) 1f else 0.45f
        binding.menuFindInPage.isEnabled = onPage
        binding.menuFindInPage.alpha = if (onPage) 1f else 0.45f
        binding.switchDesktopSite.isChecked = tab.isDesktopSite
        binding.switchMenuTracking.isChecked = trackingEnabled
        binding.tvMenuTrackersBlocked.text = context.getString(R.string.trackers_blocked_format, tab.blockedTrackersCount)

        binding.menuBtnBack.setOnClickListener { dialog.dismiss(); callbacks.onBack() }
        binding.menuBtnForward.setOnClickListener { dialog.dismiss(); callbacks.onForward() }
        binding.menuBtnReload.setOnClickListener { dialog.dismiss(); callbacks.onReloadOrStop() }
        binding.menuBtnShare.setOnClickListener { dialog.dismiss(); callbacks.onShare() }
        binding.menuBtnBookmark.setOnClickListener { dialog.dismiss(); callbacks.onToggleBookmark() }
        binding.menuNewTab.setOnClickListener { dialog.dismiss(); callbacks.onNewTab() }
        binding.menuNewPrivateTab.setOnClickListener { dialog.dismiss(); callbacks.onNewPrivateTab() }
        binding.menuBookmarks.setOnClickListener { dialog.dismiss(); callbacks.onOpenBookmarks() }
        binding.menuHistory.setOnClickListener { dialog.dismiss(); callbacks.onOpenHistory() }
        binding.menuDownloads.setOnClickListener { dialog.dismiss(); callbacks.onOpenDownloads() }
        binding.menuAddShortcut.setOnClickListener { if (onPage) { dialog.dismiss(); callbacks.onAddShortcut() } }
        binding.menuFindInPage.setOnClickListener { if (onPage) { dialog.dismiss(); callbacks.onFindInPage() } }
        binding.menuDesktopSiteRow.setOnClickListener {
            dialog.dismiss()
            callbacks.onToggleDesktopSite()
        }
        binding.menuTrackingRow.setOnClickListener {
            val next = !binding.switchMenuTracking.isChecked
            binding.switchMenuTracking.isChecked = next
            callbacks.onToggleTrackingProtection(next)
        }
        binding.menuSettings.setOnClickListener { dialog.dismiss(); callbacks.onOpenSettings() }

        dialog.show()
    }

    fun showTabsTraySheet(
        context: Context,
        getTabs: () -> List<BrowserTab>,
        getActiveTabId: () -> String,
        initialPrivate: Boolean,
        onSelectTab: (BrowserTab) -> Unit,
        onCloseTab: (BrowserTab) -> Unit,
        onCloseAllInSection: (Boolean) -> Unit,
        onCreateNewTab: (Boolean) -> Unit
    ) {
        val dialog = BottomSheetDialog(context)
        val binding = SheetTabsTrayBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)
        expandSheetToFullHeight(dialog, 0.85f)

        var showingPrivate = initialPrivate

        val normalTab = binding.tabTraySwitcher.newTab().setIcon(R.drawable.ic_tabs_normal)
        val privateTab = binding.tabTraySwitcher.newTab().setIcon(R.drawable.ic_private_mask)
        binding.tabTraySwitcher.addTab(normalTab)
        binding.tabTraySwitcher.addTab(privateTab)

        lateinit var adapter: TabsAdapter

        fun renderSection() {
            val allTabs = getTabs()
            val normalCount = allTabs.count { !it.isPrivate }
            val privateCount = allTabs.count { it.isPrivate }
            normalTab.text = "${context.getString(R.string.tabs_normal)} ($normalCount)"
            privateTab.text = "${context.getString(R.string.tabs_private)} ($privateCount)"

            val filtered = allTabs.filter { it.isPrivate == showingPrivate }
            adapter.submitList(filtered, getActiveTabId(), showingPrivate)

            val bgRes = if (showingPrivate) R.color.koten_private_bg else R.color.koten_bg
            val accentRes = if (showingPrivate) R.color.koten_private_accent else R.color.koten_accent_orange
            binding.tabsTrayRoot.setBackgroundColor(ContextCompat.getColor(context, bgRes))
            binding.tabTraySwitcher.setSelectedTabIndicatorColor(ContextCompat.getColor(context, accentRes))
            binding.tabTraySwitcher.setTabTextColors(
                ContextCompat.getColor(context, if (showingPrivate) R.color.koten_private_text_secondary else R.color.koten_text_secondary),
                ContextCompat.getColor(context, accentRes)
            )
            binding.fabNewTab.backgroundTintList = ContextCompat.getColorStateList(context, accentRes)

            val isEmpty = filtered.isEmpty()
            binding.rvTabsGrid.visibility = if (isEmpty) View.GONE else View.VISIBLE
            binding.tabsEmptyState.visibility = if (isEmpty) View.VISIBLE else View.GONE
            binding.ivTabsEmptyIcon.setImageResource(
                if (showingPrivate) R.drawable.ic_private_mask else R.drawable.ic_tabs_normal
            )
            binding.tvTabsEmptyMessage.setText(
                if (showingPrivate) R.string.tabs_empty_private else R.string.tabs_empty_normal
            )
        }

        adapter = TabsAdapter(
            onTabClick = { tab ->
                dialog.dismiss()
                onSelectTab(tab)
            },
            onTabClose = { tab ->
                onCloseTab(tab)
                renderSection()
            }
        )
        binding.rvTabsGrid.layoutManager = GridLayoutManager(context, 2)
        binding.rvTabsGrid.adapter = adapter

        binding.tabTraySwitcher.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                showingPrivate = tab?.position == 1
                renderSection()
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) = Unit
            override fun onTabReselected(tab: TabLayout.Tab?) = Unit
        })

        if (initialPrivate) {
            privateTab.select()
        } else {
            normalTab.select()
        }
        renderSection()

        binding.fabNewTab.setOnClickListener {
            dialog.dismiss()
            onCreateNewTab(showingPrivate)
        }
        binding.btnCloseAllTabs.setOnClickListener {
            onCloseAllInSection(showingPrivate)
            renderSection()
        }
        binding.btnCloseTray.setOnClickListener { dialog.dismiss() }

        dialog.show()
    }

    fun showUrlListSheet(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        repository: BrowserRepository,
        type: UrlListSheetType,
        onOpenUrl: (String) -> Unit,
        onMessage: (String) -> Unit
    ) {
        val dialog = BottomSheetDialog(context)
        val binding = SheetUrlListBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)
        expandSheetToFullHeight(dialog, 0.85f)

        val scope = lifecycleOwner.lifecycleScope
        var loadJob: Job? = null

        when (type) {
            UrlListSheetType.BOOKMARKS -> {
                binding.tvSheetListTitle.setText(R.string.bookmarks_title)
                binding.etSheetSearch.setHint(R.string.bookmarks_search_hint)
                binding.ivSheetEmptyIcon.setImageResource(R.drawable.ic_bookmark_outline)
                binding.tvSheetEmptyText.setText(R.string.bookmarks_empty)
                binding.btnSheetListAction.visibility = View.GONE
            }
            UrlListSheetType.HISTORY -> {
                binding.tvSheetListTitle.setText(R.string.history_title)
                binding.etSheetSearch.setHint(R.string.history_search_hint)
                binding.ivSheetEmptyIcon.setImageResource(R.drawable.ic_history)
                binding.tvSheetEmptyText.setText(R.string.history_empty)
                binding.btnSheetListAction.visibility = View.VISIBLE
            }
            UrlListSheetType.DOWNLOADS -> {
                binding.tvSheetListTitle.setText(R.string.downloads_title)
                binding.sheetSearchContainer.visibility = View.GONE
                binding.ivSheetEmptyIcon.setImageResource(R.drawable.ic_download)
                binding.tvSheetEmptyText.setText(R.string.downloads_empty)
                binding.btnSheetListAction.visibility = View.VISIBLE
            }
        }

        val adapter = UrlRowAdapter(
            onItemClick = { item ->
                dialog.dismiss()
                onOpenUrl(item.url)
            },
            onDeleteClick = { item ->
                scope.launch {
                    when (type) {
                        UrlListSheetType.BOOKMARKS -> {
                            repository.deleteBookmark(item.id)
                            onMessage(context.getString(R.string.bookmark_removed))
                        }
                        UrlListSheetType.HISTORY -> repository.deleteHistory(item.id)
                        UrlListSheetType.DOWNLOADS -> repository.deleteDownload(item.id)
                    }
                }
            }
        )
        binding.rvSheetList.layoutManager = LinearLayoutManager(context)
        binding.rvSheetList.adapter = adapter

        fun renderItems(rows: List<UrlRowItem>) {
            adapter.submitList(rows)
            binding.rvSheetList.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
            binding.sheetListEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        }

        fun subscribe(query: String) {
            loadJob?.cancel()
            loadJob = scope.launch {
                when (type) {
                    UrlListSheetType.BOOKMARKS -> {
                        repository.searchBookmarks(query).collectLatest { list ->
                            renderItems(
                                list.map {
                                    UrlRowItem(
                                        id = it.id,
                                        title = it.title,
                                        subtitle = it.url,
                                        url = it.url,
                                        iconRes = R.drawable.ic_bookmark_filled,
                                        showDelete = true
                                    )
                                }
                            )
                        }
                    }
                    UrlListSheetType.HISTORY -> {
                        repository.searchHistory(query).collectLatest { list ->
                            renderItems(
                                list.map {
                                    UrlRowItem(
                                        id = it.id,
                                        title = it.title,
                                        subtitle = UrlHelper.extractDisplayHost(it.url),
                                        url = it.url,
                                        showDelete = true
                                    )
                                }
                            )
                        }
                    }
                    UrlListSheetType.DOWNLOADS -> {
                        repository.downloads.collectLatest { list ->
                            renderItems(
                                list.map {
                                    UrlRowItem(
                                        id = it.id,
                                        title = it.fileName,
                                        subtitle = it.url,
                                        url = it.url,
                                        iconRes = R.drawable.ic_download,
                                        showDelete = true
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        subscribe("")
        binding.etSheetSearch.doAfterTextChanged { text ->
            subscribe(text?.toString().orEmpty())
        }

        binding.btnSheetListAction.setOnClickListener {
            scope.launch {
                when (type) {
                    UrlListSheetType.HISTORY -> {
                        repository.clearHistory()
                        onMessage(context.getString(R.string.history_cleared))
                    }
                    UrlListSheetType.DOWNLOADS -> repository.clearDownloads()
                    UrlListSheetType.BOOKMARKS -> Unit
                }
            }
        }
        binding.btnSheetListClose.setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener { loadJob?.cancel() }
        dialog.show()
    }

    fun showSettingsSheet(
        context: Context,
        preferences: BrowserPreferences,
        onPreferencesChanged: () -> Unit,
        onThemeChanged: (ThemeMode) -> Unit,
        onClearAllData: () -> Unit
    ) {
        val dialog = BottomSheetDialog(context)
        val binding = SheetSettingsBinding.inflate(LayoutInflater.from(context))
        dialog.setContentView(binding.root)
        expandSheetToFullHeight(dialog, 0.85f)

        fun refreshLabels() {
            binding.tvSettingSearchEngineValue.text = preferences.searchEngine.displayName
            binding.tvSettingToolbarValue.setText(
                if (preferences.toolbarPosition == ToolbarPosition.BOTTOM) R.string.toolbar_bottom else R.string.toolbar_top
            )
            binding.tvSettingThemeValue.setText(
                when (preferences.themeMode) {
                    ThemeMode.SYSTEM -> R.string.theme_system
                    ThemeMode.LIGHT -> R.string.theme_light
                    ThemeMode.DARK -> R.string.theme_dark
                }
            )
            binding.switchSettingTracking.isChecked = preferences.trackingProtectionEnabled
            binding.switchSettingJs.isChecked = preferences.javaScriptEnabled
            binding.switchSettingPopups.isChecked = preferences.blockPopupsEnabled
            binding.tvAboutDescription.text = context.getString(R.string.settings_about_desc, BuildConfig.VERSION_NAME)
        }
        refreshLabels()

        binding.settingSearchEngine.setOnClickListener {
            val engines = SearchEngine.entries
            val names = engines.map { it.displayName }.toTypedArray()
            val selected = engines.indexOf(preferences.searchEngine).coerceAtLeast(0)
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.settings_search_engine)
                .setSingleChoiceItems(names, selected) { picker, which ->
                    preferences.searchEngine = engines[which]
                    refreshLabels()
                    onPreferencesChanged()
                    picker.dismiss()
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
        }

        binding.settingToolbarPosition.setOnClickListener {
            val options = arrayOf(
                context.getString(R.string.toolbar_bottom),
                context.getString(R.string.toolbar_top)
            )
            val selected = if (preferences.toolbarPosition == ToolbarPosition.BOTTOM) 0 else 1
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.settings_toolbar_position)
                .setSingleChoiceItems(options, selected) { picker, which ->
                    preferences.toolbarPosition = if (which == 0) ToolbarPosition.BOTTOM else ToolbarPosition.TOP
                    refreshLabels()
                    onPreferencesChanged()
                    picker.dismiss()
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
        }

        binding.settingTheme.setOnClickListener {
            val modes = ThemeMode.entries
            val names = arrayOf(
                context.getString(R.string.theme_system),
                context.getString(R.string.theme_light),
                context.getString(R.string.theme_dark)
            )
            val selected = modes.indexOf(preferences.themeMode).coerceAtLeast(0)
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.settings_theme)
                .setSingleChoiceItems(names, selected) { picker, which ->
                    val newMode = modes[which]
                    preferences.themeMode = newMode
                    refreshLabels()
                    onThemeChanged(newMode)
                    picker.dismiss()
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
        }

        binding.settingTrackingRow.setOnClickListener {
            preferences.trackingProtectionEnabled = !preferences.trackingProtectionEnabled
            refreshLabels()
            onPreferencesChanged()
        }

        binding.settingJsRow.setOnClickListener {
            preferences.javaScriptEnabled = !preferences.javaScriptEnabled
            refreshLabels()
            onPreferencesChanged()
        }

        binding.settingPopupsRow.setOnClickListener {
            preferences.blockPopupsEnabled = !preferences.blockPopupsEnabled
            refreshLabels()
            onPreferencesChanged()
        }

        binding.settingClearData.setOnClickListener {
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.settings_clear_data_confirm)
                .setMessage(R.string.settings_clear_data_message)
                .setPositiveButton(R.string.action_delete) { _, _ ->
                    onClearAllData()
                    dialog.dismiss()
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
        }

        binding.btnSettingsClose.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    fun showAddShortcutDialog(
        context: Context,
        defaultTitle: String = "",
        defaultUrl: String = "",
        onSave: (title: String, url: String) -> Unit
    ) {
        val binding = DialogAddEntryBinding.inflate(LayoutInflater.from(context))
        binding.etEntryTitle.setText(defaultTitle)
        binding.etEntryUrl.setText(defaultUrl)

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.shortcut_dialog_title)
            .setView(binding.root)
            .setPositiveButton(R.string.action_save) { _, _ ->
                val title = binding.etEntryTitle.text?.toString()?.trim().orEmpty()
                val url = binding.etEntryUrl.text?.toString()?.trim().orEmpty()
                if (title.isNotEmpty() && url.isNotEmpty()) {
                    val normalizedUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                    onSave(title, normalizedUrl)
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun expandSheetToFullHeight(dialog: BottomSheetDialog, heightFraction: Float) {
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.let {
                val targetHeight = (dialog.context.resources.displayMetrics.heightPixels * heightFraction).toInt()
                it.layoutParams = it.layoutParams.apply {
                    height = targetHeight
                }
                BottomSheetBehavior.from(it).apply {
                    state = BottomSheetBehavior.STATE_EXPANDED
                    skipCollapsed = true
                }
            }
        }
    }
}
