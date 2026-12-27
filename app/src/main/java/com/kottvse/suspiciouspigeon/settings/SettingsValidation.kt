package com.kottvse.suspiciouspigeon.settings

internal object SettingsValidation {
    fun tag(raw: String): String? = raw.trim().removePrefix("@")
        .takeIf { it.isNotEmpty() && it.all { c -> c.isLetterOrDigit() || c == '_' } }

    fun phone(raw: String): Boolean {
        if (raw.isBlank()) return true
        val normalized = raw.trim().removePrefix("+")
        return normalized.count(Char::isDigit) in 5..15 &&
            normalized.all { it.isDigit() || it in " ()-" }
    }

    fun host(raw: String): Boolean {
        val host = raw.trim()
        if (host.length !in 1..253) return false
        val parts = host.split('.')
        if (host.all { it.isDigit() || it == '.' }) {
            return parts.size == 4 && parts.all { it.length in 1..3 && it.toIntOrNull() in 0..255 }
        }
        return parts.all { part ->
            part.length in 1..63 && !part.startsWith('-') && !part.endsWith('-') &&
                part.all { it.isLetterOrDigit() || it == '-' }
        }
    }

    fun port(raw: String): Boolean = raw.isNotEmpty() && raw.all(Char::isDigit) &&
        raw.toIntOrNull() in 1..65535
}
