package com.example.kotlinhello.util

import android.net.Uri

object ServerUrlUtils {
    data class NormalizedResult(
        val normalizedServerUrl: String? = null,
        val tokenFromUrl: String? = null,
        val error: String? = null
    )

    fun normalizeServerUrl(input: String, allowLocalhost: Boolean = false): NormalizedResult {
        val raw = input.trim()
        if (raw.isBlank()) return NormalizedResult(error = "Server URL is empty")

        val uri = try {
            Uri.parse(raw)
        } catch (_: Exception) {
            return NormalizedResult(error = "Malformed server URL")
        }

        val scheme = uri.scheme?.lowercase() ?: return NormalizedResult(error = "URL missing scheme")
        if (scheme != "http" && scheme != "https") {
            return NormalizedResult(error = "Server URL must start with http:// or https://")
        }

        val host = uri.host?.trim().orEmpty()
        if (host.isBlank()) return NormalizedResult(error = "URL host is missing")
        if (!allowLocalhost && (host == "localhost" || host == "127.0.0.1")) {
            return NormalizedResult(error = "localhost/127.0.0.1 is not valid from Android device")
        }

        val normalized = buildString {
            append(scheme)
            append("://")
            append(host)
            if (uri.port != -1) {
                append(":")
                append(uri.port)
            }
        }

        val token = uri.getQueryParameter("token")?.trim()
        return NormalizedResult(normalizedServerUrl = normalized, tokenFromUrl = token)
    }
}
