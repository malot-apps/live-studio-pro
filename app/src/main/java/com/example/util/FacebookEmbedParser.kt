package com.example.util

import android.net.Uri
import com.example.model.FacebookEmbedAnalysis
import com.example.model.FacebookInputType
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
                summary = if (isIframe) {
                    "No valid src=\"...\" attribute found inside the <iframe> snippet."
                } else {
                    "Input is not a valid HTTPS URL or iframe embed snippet."
                },
                restrictions = listOf(
                    "Only https:// URLs hosted on facebook.com or fb.watch are accepted for security.",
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
                summary = "Unsupported host or insecure scheme. Use an https://facebook.com or https://fb.watch URL.",
                restrictions = listOf(
                    "Unverified hosts and http:// URLs are blocked to prevent unsafe WebView embedding.",
                ),
            )
        }

        val isPluginUrl = parsed.path?.startsWith("/plugins/video.php") == true
        val isShortLink = host == "fb.watch" || host == "www.fb.watch"
        val encodedHref = URLEncoder.encode(candidateUrl, StandardCharsets.UTF_8.name())
        val pluginUrl = when {
            isPluginUrl -> candidateUrl
            isShortLink -> null
            else -> "https://www.facebook.com/plugins/video.php?href=$encodedHref&show_text=false&t=0"
        }

        val restrictions = mutableListOf<String>()
        if (isShortLink) {
            restrictions += "fb.watch shortlinks cannot be passed directly to Facebook's video plugin; open it once and paste the full facebook.com/.../videos/... URL."
        }
        restrictions += "Facebook sets X-Frame-Options/CSP rules: non-public, group, age-gated, or login-walled streams will render blank or ask to sign in."
        restrictions += "WebView-rendered Facebook video cannot be mixed into outgoing RTMP hardware streams if the stream uses DRM/protected surfaces; use Screen Capture for public playback or Camera/Media for native compositing."
        if (isIframe && !isPluginUrl) {
            restrictions += "Iframe snippet points outside /plugins/video.php; it has been wrapped safely using the official plugin endpoint."
        }

        val canAttempt = pluginUrl != null
        return FacebookEmbedAnalysis(
            rawInput = rawInput,
            inputType = if (isIframe) FacebookInputType.IFRAME_EMBED else FacebookInputType.LIVE_URL,
            extractedUrl = candidateUrl,
            pluginEmbedUrl = pluginUrl,
            isValid = true,
            canAttemptWebView = canAttempt,
            summary = if (canAttempt) {
                if (isPluginUrl) {
                    "Valid Facebook Video Plugin embed URL ready for sandboxed WebView preview."
                } else {
                    "Valid Facebook Live URL parsed. Wrapped via official video.php plugin for safe preview."
                }
            } else {
                "Valid fb.watch link detected, but full facebook.com video URL is required for embedding."
            },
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
