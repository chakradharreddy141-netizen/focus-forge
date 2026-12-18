package com.focusforge.data.detectors

import java.net.IDN

/** A browser address without credentials, query parameters or fragments. */
internal data class SiteAddress(val host: String, val port: Int?, val path: String) {
    val authority: String get() = if (port == null) host else "$host:$port"

    fun matches(rule: SiteAddress): Boolean =
        (host == rule.host || host.endsWith(".${rule.host}")) &&
            (rule.port == null || port == rule.port) &&
            matchesPath(rule.path)

    fun matchesPath(prefix: String): Boolean =
        prefix.isEmpty() || path == prefix || path.startsWith("$prefix/")

    companion object {
        private val scheme = Regex("^https?://", RegexOption.IGNORE_CASE)

        private fun stripScheme(text: String) =
            text.trim().replaceFirst(scheme, "").removePrefix("//")

        // Existing installations can have rules such as /shorts with no hostname.
        fun pathOnlyRule(text: String): String? {
            val value = text.trim()
            if (!value.startsWith('/') || value.startsWith("//") || value.any { it in "?#" }) return null
            return normalizePath(value).takeIf { it.isNotEmpty() }
        }

        fun parseRule(text: String): SiteAddress? {
            if (text.any { it in "?#" } || '@' in stripScheme(text).substringBefore('/')) return null
            return parse(text)
        }

        // Browser address bars can display characters such as spaces and bare % signs.
        // Split only on real slashes, leaving escaped separators inside their segment.
        private fun normalizePath(path: String): String {
            if (path.isEmpty()) return ""
            val segments = mutableListOf<String>()
            for (part in path.split('/')) {
                when (part) {
                    "", "." -> Unit
                    ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                    else -> segments.add(part.lowercase())
                }
            }
            return if (segments.isEmpty()) "" else segments.joinToString("/", prefix = "/")
        }

        fun parse(text: String): SiteAddress? {
            val value = stripScheme(text.substringBefore('?').substringBefore('#'))
            val authority = value.substringBefore('/').substringAfterLast('@')
            val name = authority.substringBefore(':').removeSuffix(".")
            if ('.' !in name || name.endsWith('.')) return null
            val port = if (':' in authority) {
                authority.substringAfter(':').toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            } else null
            val host = try {
                IDN.toASCII(name, IDN.USE_STD3_ASCII_RULES).lowercase()
            } catch (_: IllegalArgumentException) {
                return null
            }
            return SiteAddress(host, port, normalizePath(value.substringAfter('/', "")))
        }
    }
}

/** Single words and phrases remain supported alongside hostname rules. */
internal fun isSiteKeyword(text: String): Boolean =
    text.isNotBlank() && text.none { it in "./:?#@" }
