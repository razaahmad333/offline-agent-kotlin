package com.example.kotlinhello.util

import com.example.kotlinhello.model.PairingInfo
import org.json.JSONObject

object QrPairingParser {
    data class ParseResult(
        val pairingInfo: PairingInfo? = null,
        val error: String? = null
    )

    fun parse(raw: String): ParseResult {
        val input = raw.trim()
        if (input.isBlank()) return ParseResult(error = "QR payload is empty")

        if (input.startsWith("{")) {
            return parseJson(input)
        }

        if (input.startsWith("http://") || input.startsWith("https://")) {
            return parseUrl(input)
        }

        return ParseResult(error = "Unsupported QR payload format")
    }

    private fun parseUrl(input: String): ParseResult {
        val normalized = ServerUrlUtils.normalizeServerUrl(input)
        if (normalized.error != null) return ParseResult(error = normalized.error)
        val token = normalized.tokenFromUrl?.trim().orEmpty()
        if (token.isBlank()) return ParseResult(error = "Pairing token missing in QR URL")
        return ParseResult(
            pairingInfo = PairingInfo(
                serverUrl = normalized.normalizedServerUrl.orEmpty(),
                pairingToken = token
            )
        )
    }

    private fun parseJson(input: String): ParseResult {
        return try {
            val json = JSONObject(input)
            val serverUrlRaw = json.optString("serverUrl", "").trim()
            val token = json.optString("pairingToken", json.optString("token", "")).trim()
            val normalized = ServerUrlUtils.normalizeServerUrl(serverUrlRaw)
            if (normalized.error != null) return ParseResult(error = normalized.error)
            if (token.isBlank()) {
                return ParseResult(error = "pairingToken/token is missing in QR JSON")
            }
            ParseResult(
                pairingInfo = PairingInfo(
                    serverUrl = normalized.normalizedServerUrl.orEmpty(),
                    pairingToken = token
                )
            )
        } catch (_: Exception) {
            ParseResult(error = "Malformed JSON QR payload")
        }
    }
}
