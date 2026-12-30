package com.example.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.BrowserPreferences
import java.io.ByteArrayInputStream

interface TabWebCallbacks {
    fun onPageStarted(tab: BrowserTab, url: String)
    fun onPageFinished(tab: BrowserTab, url: String, title: String)
    fun onProgressChanged(tab: BrowserTab, progress: Int)
    fun onTitleReceived(tab: BrowserTab, title: String)
    fun onFaviconReceived(tab: BrowserTab, favicon: Bitmap?)
    fun onTrackerBlocked(tab: BrowserTab)
    fun onDownloadRequested(url: String, userAgent: String, contentDisposition: String, mimeType: String)
    fun onExternalIntent(intent: Intent)
    fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onHideCustomView()
    fun onFindMatches(activeOrdinal: Int, count: Int)
}

object WebViewFactory {
    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64; rv:128.0) Gecko/20100101 Firefox/128.0"

    @SuppressLint("SetJavaScriptEnabled")
    fun createWebView(
        context: Context,
        tab: BrowserTab,
        preferences: BrowserPreferences,
        callbacks: TabWebCallbacks
    ): WebView {
        return WebView(context).apply {
            settings.apply {
                javaScriptEnabled = preferences.javaScriptEnabled
                domStorageEnabled = !tab.isPrivate
                databaseEnabled = !tab.isPrivate
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = true
                loadWithOverviewMode = true
                javaScriptCanOpenWindowsAutomatically = !preferences.blockPopupsEnabled
                setSupportMultipleWindows(false)
                mediaPlaybackRequiresUserGesture = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                allowFileAccess = false
                allowContentAccess = true
                cacheMode = if (tab.isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                if (tab.isDesktopSite) {
                    userAgentString = DESKTOP_USER_AGENT
                }
            }

            CookieManager.getInstance().setAcceptThirdPartyCookies(this, !tab.isPrivate)

            setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
                if (isDoneCounting) {
                    callbacks.onFindMatches(activeMatchOrdinal, numberOfMatches)
                }
            }

            setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                callbacks.onDownloadRequested(url, userAgent, contentDisposition, mimeType)
            })

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString() ?: return null
                    if (preferences.trackingProtectionEnabled &&
                        request.isForMainFrame.not() &&
                        TrackerBlocker.isTracker(reqUrl)
                    ) {
                        callbacks.onTrackerBlocked(tab)
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase() ?: return false
                    if (scheme == "http" || scheme == "https" || scheme == "about") {
                        return false
                    }
                    return try {
                        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                            addCategory(Intent.CATEGORY_BROWSABLE)
                        }
                        callbacks.onExternalIntent(intent)
                        true
                    } catch (_: Exception) {
                        true
                    }
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    val safeUrl = url.orEmpty()
                    tab.url = safeUrl
                    tab.isLoading = true
                    tab.blockedTrackersCount = 0
                    callbacks.onPageStarted(tab, safeUrl)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val safeUrl = url.orEmpty()
                    val pageTitle = view?.title.orEmpty().ifBlank { UrlHelper.extractDisplayHost(safeUrl) }
                    tab.url = safeUrl
                    tab.title = pageTitle
                    tab.isLoading = false
                    tab.progress = 100
                    callbacks.onPageFinished(tab, safeUrl, pageTitle)
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    tab.progress = newProgress
                    tab.isLoading = newProgress in 1..99
                    callbacks.onProgressChanged(tab, newProgress)
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    super.onReceivedTitle(view, title)
                    if (!title.isNullOrBlank()) {
                        tab.title = title
                        callbacks.onTitleReceived(tab, title)
                    }
                }

                override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                    super.onReceivedIcon(view, icon)
                    if (icon != null) {
                        tab.favicon = icon
                        callbacks.onFaviconReceived(tab, icon)
                    }
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view != null && callback != null) {
                        callbacks.onShowCustomView(view, callback)
                    }
                }

                override fun onHideCustomView() {
                    callbacks.onHideCustomView()
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun applySettings(webView: WebView, tab: BrowserTab, preferences: BrowserPreferences) {
        val defaultUa = WebSettings.getDefaultUserAgent(webView.context)
        webView.settings.apply {
            javaScriptEnabled = preferences.javaScriptEnabled
            javaScriptCanOpenWindowsAutomatically = !preferences.blockPopupsEnabled
            userAgentString = if (tab.isDesktopSite) DESKTOP_USER_AGENT else defaultUa
        }
    }

    fun guessFileName(url: String, contentDisposition: String, mimeType: String): String {
        return URLUtil.guessFileName(url, contentDisposition, mimeType).ifBlank {
            Uri.parse(url).lastPathSegment ?: "download"
        }
    }
}
