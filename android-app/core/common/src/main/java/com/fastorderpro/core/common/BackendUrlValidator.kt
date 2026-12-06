package com.fastorderpro.core.common

import java.net.URI
import java.util.Locale

/**
 * Validates that backend base URLs are real, non-placeholder HTTPS origins.
 */
object BackendUrlValidator {

    const val PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE =
        "Payment service is not configured yet. Please try again later."

    const val PAYMENT_SERVICE_UNAVAILABLE_MESSAGE =
        "Payment service is currently unavailable. Please try again later."

    private val blockedExactHosts = setOf(
        "example.com",
        "example.org",
        "example.net",
        "localhost",
        "127.0.0.1",
        "0.0.0.0"
    )

    private val blockedHostSuffixes = listOf(
        ".example.com",
        ".example.org",
        ".example.net",
        ".invalid",
        ".local"
    )

    fun normalizeAndValidateHttpsUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (!uri.userInfo.isNullOrBlank()) return null
        if (uri.query != null || uri.fragment != null) return null

        val host = uri.host?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: return null
        if (host in blockedExactHosts) return null
        if (blockedHostSuffixes.any { host.endsWith(it) }) return null
        if (!host.contains('.')) return null

        return trimmed
    }

    fun isValidHttpsBackendUrl(rawUrl: String?): Boolean =
        normalizeAndValidateHttpsUrl(rawUrl) != null
}
