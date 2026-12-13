package com.vinylla.tv.metadata.http

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * provider 解析共用的小工具：JSON 取值、HTML 实体解码、体积格式化、MD5、Base64、播放量。
 *
 * 全部是纯 JVM 实现（不碰 android.util.Base64 之类），保证固定 JSON 的单测能直接跑。
 */

internal fun JsonObject.stringOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.intOrNull(key: String): Int? =
    stringOrNull(key)?.trim()?.toIntOrNull()

internal fun JsonObject.longOrNull(key: String): Long? =
    stringOrNull(key)?.trim()?.toLongOrNull()

internal fun JsonObject.objectOrNull(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.arrayOrNull(key: String): JsonArray? = this[key] as? JsonArray

internal fun JsonObject.booleanOrNull(key: String): Boolean? =
    stringOrNull(key)?.trim()?.lowercase()?.let { it == "true" || it == "1" }

object TextKit {

    private val NAMED: Map<String, String> = mapOf(
        "amp" to "&",
        "quot" to "\"",
        "apos" to "'",
        "lt" to "<",
        "gt" to ">",
        "nbsp" to "\u00A0",
    )

    private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]*);")

    /** 与 lx `decodeName`（he.decode）同口径的常用实体解码。 */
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

    /** lx `sizeFormate`：1024 进制、两位小数，如 `3.19 MiB`。 */
    fun sizeText(bytes: Long): String {
        if (bytes <= 0L) return ""
        val units = arrayOf("B", "KiB", "MiB", "GiB", "TiB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024.0 && unit < units.lastIndex) {
            value /= 1024.0
            unit++
        }
        return if (unit == 0) {
            "${bytes} ${units[0]}"
        } else {
            String.format(java.util.Locale.US, "%.2f %s", value, units[unit])
        }
    }

    /** 与 JS `encodeURIComponent` 同口径：空格是 `%20`。 */
    fun encodeQuery(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /** 十六进制小写 MD5（节点签名、MG 搜索 sign 用）。 */
    fun md5Hex(text: String): String {
        val digest = java.security.MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    /** 标准 Base64 解码（忽略空白、`=` 填充；非法字符跳过）。 */
    fun decodeBase64(text: String): ByteArray {
        if (text.isEmpty()) return ByteArray(0)
        val table = BASE64_TABLE
        val out = java.io.ByteArrayOutputStream(text.length * 3 / 4 + 3)
        var buffer = 0
        var bits = 0
        for (ch in text) {
            if (ch == '=' || ch.isWhitespace()) continue
            if (ch.code >= table.size) continue
            val value = table[ch.code] ?: continue
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    /** `1724.1万` / `1.2亿` / 纯数字 → Long；解析失败返回 0。 */
    fun parsePlayCount(raw: String?): Long {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return 0L
        val unit = when {
            text.endsWith("亿") -> 100_000_000.0
            text.endsWith("万") -> 10_000.0
            else -> 1.0
        }
        val number = text.removeSuffix("亿").removeSuffix("万").toDoubleOrNull() ?: return 0L
        return (number * unit).toLong()
    }

    private val BASE64_TABLE: IntArray = IntArray(128) { -1 }.also { table ->
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        alphabet.forEachIndexed { index, ch -> table[ch.code] = index }
        // URL-safe 变体也接受
        table['-'.code] = 62
        table['_'.code] = 63
    }

    private fun codePointToString(code: Int?): String? {
        if (code == null || code <= 0 || code > 0x10FFFF) return null
        return String(Character.toChars(code))
    }
}
