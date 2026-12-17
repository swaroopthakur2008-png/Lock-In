package com.lockin.blocking

import java.net.IDN

object BlockingRules {
    fun normalizeDomain(value: String): String? {
        val domain = try {
            IDN.toASCII(value.trim().trimEnd('.'), IDN.USE_STD3_ASCII_RULES).lowercase()
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (domain.isEmpty() || domain.length > 253 || domain.any { it.isWhitespace() }) return null
        val labels = domain.split('.')
        if (labels.size < 2 || labels.any { label ->
                label.isEmpty() || label.length > 63 ||
                    !label.first().isLetterOrDigit() || !label.last().isLetterOrDigit() ||
                    label.any { !it.isLetterOrDigit() && it != '-' }
            }) return null
        return domain
    }

    fun domainMatches(query: String, blocked: Set<String>): Boolean {
        val normalized = normalizeDomain(query) ?: return false
        return blocked.any { rule ->
            val safeRule = normalizeDomain(rule) ?: return@any false
            normalized == safeRule || normalized.endsWith(".$safeRule")
        }
    }

    fun isShortFormLabel(label: String, expected: String): Boolean =
        label.trim().equals(expected, ignoreCase = true)

    fun isSelectedShortFormLabel(
        packageName: String,
        label: String,
        selected: Boolean,
        blockShorts: Boolean,
        blockReels: Boolean
    ): Boolean = selected && isShortFormTarget(packageName, label, blockShorts, blockReels)

    fun isShortFormTarget(packageName: String, label: String, blockShorts: Boolean, blockReels: Boolean): Boolean =
        (blockShorts && packageName == YOUTUBE_PACKAGE && isShortFormLabel(label, "Shorts")) ||
            (blockReels && packageName == INSTAGRAM_PACKAGE && isShortFormLabel(label, "Reels"))

    const val YOUTUBE_PACKAGE = "com.google.android.youtube"
    const val INSTAGRAM_PACKAGE = "com.instagram.android"
}
