package com.example

import com.example.browser.TrackerBlocker
import com.example.browser.UrlHelper
import com.example.data.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KotenBrowserUnitTest {

    @Test
    fun resolveInput_preservesFullHttpsUrl() {
        val result = UrlHelper.resolveInput("https://github.com/mozilla-mobile", SearchEngine.GOOGLE)
        assertEquals("https://github.com/mozilla-mobile", result)
    }

    @Test
    fun resolveInput_addsHttpsToBareDomain() {
        val result = UrlHelper.resolveInput("wikipedia.org", SearchEngine.DUCKDUCKGO)
        assertEquals("https://wikipedia.org", result)
    }

    @Test
    fun resolveInput_usesSelectedSearchEngineForQueries() {
        val result = UrlHelper.resolveInput("koten browser kotlin", SearchEngine.DUCKDUCKGO)
        assertEquals("https://duckduckgo.com/?q=koten+browser+kotlin", result)
    }

    @Test
    fun extractDisplayHost_stripsWwwAndMobilePrefixes() {
        assertEquals("wikipedia.org", UrlHelper.extractDisplayHost("https://www.wikipedia.org/wiki/Firefox"))
        assertEquals("youtube.com", UrlHelper.extractDisplayHost("https://m.youtube.com/watch?v=123"))
    }

    @Test
    fun isSecureUrl_detectsHttpsCorrectly() {
        assertTrue(UrlHelper.isSecureUrl("https://example.com"))
        assertFalse(UrlHelper.isSecureUrl("http://example.com"))
    }

    @Test
    fun trackerBlocker_identifiesKnownTrackersAndAllowsNormalSites() {
        assertTrue(TrackerBlocker.isBlockedHost("www.google-analytics.com"))
        assertTrue(TrackerBlocker.isBlockedHost("doubleclick.net"))
        assertFalse(TrackerBlocker.isBlockedHost("wikipedia.org"))
        assertFalse(TrackerBlocker.isBlockedHost("github.com"))
    }

    @Test
    fun extractHttpUrlFromSharedText_findsLinkInsideSentence() {
        val shared = "Check out this browser: https://developer.mozilla.org/en-US/ docs"
        assertEquals("https://developer.mozilla.org/en-US/", UrlHelper.extractHttpUrlFromSharedText(shared))
    }
}
