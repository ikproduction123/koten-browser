package com.example.browser

import java.net.URI
import java.util.Locale

object TrackerBlocker {
    private val blockedHosts = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "facebook.net",
        "connect.facebook.net",
        "scorecardresearch.com",
        "quantserve.com",
        "taboola.com",
        "outbrain.com",
        "criteo.com",
        "criteo.net",
        "adnxs.com",
        "rubiconproject.com",
        "pubmatic.com",
        "openx.net",
        "adsrvr.org",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "amplitude.com",
        "zedo.com",
        "popads.net",
        "advertising.com",
        "moatads.com"
    )

    fun isTracker(url: String): Boolean {
        val host = try {
            URI(url).host?.lowercase(Locale.ROOT) ?: return false
        } catch (_: Exception) {
            return false
        }
        return isBlockedHost(host)
    }

    fun isBlockedHost(host: String): Boolean {
        val normalized = host.lowercase(Locale.ROOT)
        return blockedHosts.any { tracker ->
            normalized == tracker || normalized.endsWith(".$tracker")
        }
    }
}
