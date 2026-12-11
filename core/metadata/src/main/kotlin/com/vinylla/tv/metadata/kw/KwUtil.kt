package com.vinylla.tv.metadata.kw

object KwUtil {
    private val NAMED: Map<String, String> = mapOf(
        "amp" to "&",
        "quot" to "\"",
        "apos" to "'",
        "lt" to "<",
        "gt" to ">",
        "nbsp" to "\u00A0",
    )

    private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]*);")

    fun decodeName(s: String): String {
        if (s.isEmpty() || s.indexOf('&') < 0) return s
        return ENTITY.replace(s) { match ->
            val body = match.groupValues[1]
            when {
                body.startsWith("#x") || body.startsWith("#X") ->
                    codePointToString(body.substring(2).toIntOrNull(16)) ?: match.value
                body.startsWith("#") ->
                    codePointToString(body.substring(1).toIntOrNull()) ?: match.value
                else -> NAMED[body] ?: match.value
            }
        }
    }

    fun formatSinger(s: String): String = s.replace("&", "、")

    private fun codePointToString(code: Int?): String? {
        if (code == null || code <= 0 || code > 0x10FFFF) return null
        return String(Character.toChars(code))
    }
}
