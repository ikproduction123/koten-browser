package com.example.browser

import com.example.data.SearchEngine
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

object UrlHelper {
    fun resolveInput(rawInput: String, searchEngine: SearchEngine): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""

        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }

        // Check if it looks like a domain name (e.g. "wikipedia.org", "github.com/user")
        val hasNoSpaces = !trimmed.contains(' ')
        val hasDot = trimmed.contains('.')
        val looksLikeLocalhost = trimmed.startsWith("localhost", ignoreCase = true)
        if (hasNoSpaces && (hasDot || looksLikeLocalhost)) {
            val candidate = if (looksLikeLocalhost) "http://$trimmed" else "https://$trimmed"
            val parsedHost = try {
                URI(candidate).host
            } catch (_: Exception) {
                null
            }
            if (!parsedHost.isNullOrBlank()) {
                return candidate
            }
        }

        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        return searchEngine.searchUrlPrefix + encoded
    }

    fun extractDisplayHost(url: String): String {
        if (url.isBlank()) return ""
        return try {
            val uri = URI(url)
            val host = uri.host?.lowercase(Locale.ROOT) ?: url
            host.removePrefix("www.").removePrefix("m.")
        } catch (_: Exception) {
            url
        }
    }

    fun isSecureUrl(url: String): Boolean {
        return url.startsWith("https://", ignoreCase = true)
    }

    fun extractHttpUrlFromSharedText(text: String): String? {
        val regex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
        return regex.find(text)?.value
    }

    private val BADGE_COLORS = listOf(
        "#FFFF7139",
        "#FF592ACB",
        "#FF0060DF",
        "#FF2AC3A2",
        "#FFDE5833",
        "#FF9059FF",
        "#FF008373",
        "#FFB80000"
    )

    fun colorHexForHost(host: String): String {
        val index = (host.hashCode().and(Int.MAX_VALUE)) % BADGE_COLORS.size
        return BADGE_COLORS[index]
    }
}
