package com.example.server

import java.net.URI

class CorsPolicy(
    private val customOriginsProvider: () -> String,
    private val allowGitHubPagesProvider: () -> Boolean,
    private val serverPortProvider: () -> Int
) {
    fun allowedOriginFor(requestOrigin: String?): String? {
        if (requestOrigin.isNullOrBlank()) return null
        val trimmed = requestOrigin.trim().trimEnd('/')
        if (trimmed.equals("null", ignoreCase = true)) return null

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null

        // Localhost dev origins
        if (host == "localhost" || host == "127.0.0.1") {
            return trimmed
        }

        // Exact server port on private LAN IP (same device / embedded UI)
        val effectivePort = if (uri.port == -1) {
            if (scheme == "https") 443 else 80
        } else {
            uri.port
        }
        if (scheme == "http" && effectivePort == serverPortProvider() && isPrivateLanHost(host)) {
            return trimmed
        }

        // GitHub Pages HTTPS origins when enabled
        if (allowGitHubPagesProvider() && scheme == "https" &&
            (host == "github.io" || host.endsWith(".github.io"))
        ) {
            return trimmed
        }

        // Explicitly configured origins from Settings
        val customList = customOriginsProvider()
            .split(',', '\n', ';')
            .map { it.trim().trimEnd('/') }
            .filter { it.isNotEmpty() }

        for (allowed in customList) {
            if (allowed.equals(trimmed, ignoreCase = true)) {
                return trimmed
            }
        }

        return null
    }

    private fun isPrivateLanHost(host: String): Boolean {
        val parts = host.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size != 4) return false
        return when {
            parts[0] == 10 -> true
            parts[0] == 192 && parts[1] == 168 -> true
            parts[0] == 172 && parts[1] in 16..31 -> true
            else -> false
        }
    }
}
