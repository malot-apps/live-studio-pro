package com.example.util

import android.net.Uri
import com.example.model.FacebookEmbedAnalysis
import com.example.model.FacebookInputType
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

object FacebookEmbedParser {

    private val allowedFacebookHosts = setOf(
        "facebook.com",
        "www.facebook.com",
        "m.facebook.com",
        "web.facebook.com",
        "fb.watch",
        "www.fb.watch",
        "fb.gg",
        "www.fb.gg",
    )

    private val iframeSrcRegex = Regex(
        """<iframe[^>]*\bsrc\s*=\s*["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    fun analyze(rawInput: String): FacebookEmbedAnalysis {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return FacebookEmbedAnalysis(
                rawInput = rawInput,
                inputType = FacebookInputType.EMPTY,
                summary = "Paste a Facebook Live URL or <iframe> embed code to validate compatibility.",
            )
        }

        val isIframe = trimmed.contains("<iframe", ignoreCase = true)
        val candidateUrl = if (isIframe) {
            iframeSrcRegex.find(trimmed)?.groupValues?.getOrNull(1)
                ?.replace("&amp;", "&")
                ?.trim()
        } else {
            trimmed
        }

        if (candidateUrl.isNullOrBlank()) {
            return FacebookEmbedAnalysis(
                rawInput = rawInput,
                inputType = FacebookInputType.INVALID,
                urlCategory = "Invalid",
                summary = if (isIframe) {
                    "No valid src=\"...\" attribute found inside the <iframe> snippet."
                } else {
                    "Input is not a valid HTTPS URL or iframe embed snippet."
                },
                restrictions = listOf(
                    "Only https:// URLs hosted on facebook.com, fb.watch, or fb.gg are accepted for security.",
                ),
            )
        }

        val parsed = runCatching { Uri.parse(candidateUrl) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase(Locale.US)
        val host = parsed?.host?.lowercase(Locale.US)

        if (scheme != "https" || host == null || host !in allowedFacebookHosts) {
            return FacebookEmbedAnalysis(
                rawInput = rawInput,
                inputType = FacebookInputType.INVALID,
                extractedUrl = candidateUrl,
                urlCategory = "Unsupported Host",
                summary = "Unsupported host or insecure scheme. Use an https://facebook.com, https://fb.watch, or https://fb.gg URL.",
                restrictions = listOf(
                    "Unverified hosts and http:// URLs are blocked to prevent unsafe WebView embedding.",
                ),
            )
        }

        val path = parsed.path?.lowercase(Locale.US).orEmpty()
        val isPluginUrl = path.startsWith("/plugins/video.php")
        val isShortLink = host == "fb.watch" || host == "www.fb.watch" || host == "fb.gg" || host == "www.fb.gg"

        val isGroupOrPrivate = path.contains("/groups/") ||
            path.contains("/stories/") ||
            path.contains("/messages/") ||
            path.contains("/friends/") ||
            path.contains("/saved/") ||
            path.startsWith("/login")
        val isShareLink = path.startsWith("/share/")
        val isReel = path.contains("/reel/") || path.contains("/reels/")
        val isWatch = path.startsWith("/watch")
        val isVideoOrLive = path.contains("/videos/") || path.contains("/live")

        val category = when {
            isPluginUrl -> "Video Plugin"
            isShortLink -> "Shortlink (${host.removePrefix("www.")})"
            isGroupOrPrivate -> "Group / Private"
            isShareLink -> "Share Link"
            isReel -> "Reel"
            isWatch -> "Watch"
            isVideoOrLive -> "Public Video / Live"
            else -> "Page / Post"
        }

        val likelyLoginRestricted = isGroupOrPrivate || isShareLink

        // Unwrap plugin href=... so "Open in Facebook / Browser" launches the actual video page
        val unwrappedExternal = if (isPluginUrl) {
            runCatching {
                val rawHref = parsed.getQueryParameter("href")
                val decoded = rawHref?.let { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }
                if (decoded != null && ScreenCaptureAnalyzer.isFacebookUrlOpenableExternally(decoded)) {
                    decoded
                } else {
                    candidateUrl
                }
            }.getOrDefault(candidateUrl)
        } else {
            candidateUrl
        }

        val encodedHref = URLEncoder.encode(candidateUrl, StandardCharsets.UTF_8.name())
        val pluginUrl = when {
            isPluginUrl -> candidateUrl
            isShortLink -> null
            isGroupOrPrivate -> null
            else -> "https://www.facebook.com/plugins/video.php?href=$encodedHref&show_text=false&t=0"
        }

        val restrictions = mutableListOf<String>()
        if (isShortLink) {
            restrictions += "${host.removePrefix("www.")} shortlinks cannot be embedded directly inside Facebook's video plugin. Use Live Input (Open & Screen Capture) or paste the full facebook.com/.../videos/... URL."
        }
        if (isGroupOrPrivate) {
            restrictions += "Private, group, story, login-walled, or friends-only videos cannot load in sandboxed WebView embeds. Open it in your Facebook app/browser and capture via Live Input if permitted."
        }
        if (isShareLink) {
            restrictions += "facebook.com/share/... links may redirect or require login inside WebView. Prefer opening in Facebook app/browser for Live Screen Capture."
        }
        if (isReel) {
            restrictions += "Facebook Reels often show portrait chrome or block autoplay inside embedded iframes."
        }
        restrictions += "Preview mode (WebView) is NOT encoded into RTMP. To broadcast a permitted, unprotected Facebook video, switch to Live Input (Screen Capture)."
        restrictions += "DRM-protected or FLAG_SECURE surfaces render black under Android MediaProjection and will trigger a Protected/Blank diagnostic warning."
        if (isIframe && !isPluginUrl && pluginUrl != null) {
            restrictions += "Iframe snippet points outside /plugins/video.php; wrapped safely using the official plugin endpoint."
        }

        val canAttempt = pluginUrl != null
        val summaryText = when {
            isPluginUrl -> "Valid Facebook Video Plugin embed ready for Preview Mode. Use Live Input (Screen Capture) to broadcast."
            isShortLink -> "Valid shortlink detected ($category). Open externally and use Live Screen Capture to stream."
            isGroupOrPrivate -> "Restricted URL ($category) — blocked from WebView preview. Use Open & Live Screen Capture if permitted."
            canAttempt -> "Valid Facebook URL ($category). Wrapped via official video.php for Preview Mode."
            else -> "URL validated, but direct WebView preview is unavailable."
        }

        return FacebookEmbedAnalysis(
            rawInput = rawInput,
            inputType = if (isIframe) FacebookInputType.IFRAME_EMBED else FacebookInputType.LIVE_URL,
            extractedUrl = candidateUrl,
            pluginEmbedUrl = pluginUrl,
            externalOpenUrl = unwrappedExternal,
            urlCategory = category,
            likelyLoginRestricted = likelyLoginRestricted,
            isValid = true,
            canAttemptWebView = canAttempt,
            summary = summaryText,
            restrictions = restrictions,
        )
    }

    fun buildSafeEmbedHtml(pluginUrl: String): String {
        val escapedUrl = pluginUrl
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
              <style>
                html, body {
                  margin: 0; padding: 0; width: 100%; height: 100%;
                  background: #0A0D12; overflow: hidden;
                  display: flex; align-items: center; justify-content: center;
                }
                iframe {
                  width: 100%; height: 100%; border: 0; background: #0A0D12;
                }
              </style>
            </head>
            <body>
              <iframe
                src="$escapedUrl"
                allow="autoplay; clipboard-write; encrypted-media; picture-in-picture; web-share"
                allowfullscreen="true"
                scrolling="no"
                referrerpolicy="strict-origin-when-cross-origin">
              </iframe>
            </body>
            </html>
        """.trimIndent()
    }
}
