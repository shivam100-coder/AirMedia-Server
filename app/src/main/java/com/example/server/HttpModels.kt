package com.example.server

import java.net.URLDecoder

data class HttpRequest(
    val method: String,
    val rawTarget: String,
    val path: String,
    val queryParams: Map<String, String>,
    val headers: Map<String, String>,
    val body: String,
    val remoteAddress: String
) {
    fun header(name: String): String? = headers[name.lowercase()]

    fun bearerToken(): String? {
        val auth = header("authorization") ?: return null
        return if (auth.startsWith("Bearer ", ignoreCase = true)) {
            auth.substring(7).trim().takeIf { it.isNotEmpty() }
        } else {
            null
        }
    }

    fun mediaTicket(): String? = queryParams["mt"]?.trim()?.takeIf { it.isNotEmpty() }

    companion object {
        fun parseQueryString(query: String?): Map<String, String> {
            if (query.isNullOrBlank()) return emptyMap()
            val result = linkedMapOf<String, String>()
            for (pair in query.split("&")) {
                if (pair.isBlank()) continue
                val eqIndex = pair.indexOf('=')
                val rawKey = if (eqIndex >= 0) pair.substring(0, eqIndex) else pair
                val rawVal = if (eqIndex >= 0) pair.substring(eqIndex + 1) else ""
                val key = safeUrlDecode(rawKey)
                val value = safeUrlDecode(rawVal)
                if (key.isNotEmpty()) {
                    result[key] = value
                }
            }
            return result
        }

        private fun safeUrlDecode(input: String): String = try {
            URLDecoder.decode(input, "UTF-8")
        } catch (_: Exception) {
            input
        }
    }
}

sealed class RangeParseResult {
    data object None : RangeParseResult()
    data class Single(val start: Long, val end: Long) : RangeParseResult() {
        val length: Long get() = end - start + 1L
    }
    data object Unsatisfiable : RangeParseResult()
}

object RangeParser {
    fun parse(rangeHeader: String?, totalLength: Long): RangeParseResult {
        if (rangeHeader.isNullOrBlank()) return RangeParseResult.None
        if (totalLength <= 0L) return RangeParseResult.Unsatisfiable

        val trimmed = rangeHeader.trim()
        if (!trimmed.startsWith("bytes=", ignoreCase = true)) {
            return RangeParseResult.Unsatisfiable
        }

        val spec = trimmed.substring(6).trim()
        // Reject multi-range requests for simplicity & safety, or serve first? Reject cleanly with 416.
        if (spec.isEmpty() || spec.contains(",")) {
            return RangeParseResult.Unsatisfiable
        }

        val dashIndex = spec.indexOf('-')
        if (dashIndex < 0) return RangeParseResult.Unsatisfiable

        val startStr = spec.substring(0, dashIndex).trim()
        val endStr = spec.substring(dashIndex + 1).trim()

        return when {
            startStr.isEmpty() && endStr.isNotEmpty() -> {
                // Suffix range: bytes=-500
                val suffixLength = endStr.toLongOrNull() ?: return RangeParseResult.Unsatisfiable
                if (suffixLength <= 0L) return RangeParseResult.Unsatisfiable
                val start = (totalLength - suffixLength).coerceAtLeast(0L)
                RangeParseResult.Single(start, totalLength - 1L)
            }
            startStr.isNotEmpty() && endStr.isEmpty() -> {
                // Open-ended range: bytes=500-
                val start = startStr.toLongOrNull() ?: return RangeParseResult.Unsatisfiable
                if (start < 0L || start >= totalLength) return RangeParseResult.Unsatisfiable
                RangeParseResult.Single(start, totalLength - 1L)
            }
            startStr.isNotEmpty() && endStr.isNotEmpty() -> {
                // Explicit range: bytes=0-1023
                val start = startStr.toLongOrNull() ?: return RangeParseResult.Unsatisfiable
                val requestedEnd = endStr.toLongOrNull() ?: return RangeParseResult.Unsatisfiable
                if (start < 0L || requestedEnd < start || start >= totalLength) {
                    return RangeParseResult.Unsatisfiable
                }
                val end = requestedEnd.coerceAtMost(totalLength - 1L)
                RangeParseResult.Single(start, end)
            }
            else -> RangeParseResult.Unsatisfiable
        }
    }
}

object MediaIdValidator {
    private val DIGITS_ONLY = Regex("^[0-9]{1,19}$")

    fun parsePositiveId(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (!DIGITS_ONLY.matches(trimmed)) return null
        return trimmed.toLongOrNull()?.takeIf { it > 0L }
    }

    fun sanitizeAssetPath(rawPath: String): String? {
        val withoutQuery = rawPath.substringBefore('?').substringBefore('#')
        if (withoutQuery.contains('\u0000') || withoutQuery.contains('\\')) return null
        val cleaned = withoutQuery.trimStart('/')
        val target = if (cleaned.isEmpty()) "index.html" else cleaned
        val segments = target.split('/')
        for (seg in segments) {
            if (seg.isEmpty() || seg == "." || seg == "..") return null
        }
        return segments.joinToString("/")
    }
}
