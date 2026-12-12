package com.vinylla.tv.metadata.tx

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URLEncoder

/**
 * TX 侧的小工具：HTML 实体解码、歌手拼接、体积格式化、URL 编码。
 *
 * 刻意不 import `kw.KwUtil`：两个 provider 各自独立，避免 kw 的实现变动牵连 tx。
 */
internal object TxUtil {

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

    /** 把 `[{"name":"周杰伦"},...]` 拼成 `周杰伦、方文山`，照 lx `formatSingerName`。 */
    fun singer(singers: JsonArray?): String {
        if (singers == null) return ""
        val names = singers.mapNotNull { element ->
            (element as? JsonObject)?.stringOrNull("name")?.takeIf { it.isNotBlank() }
        }
        return decodeName(names.joinToString("、"))
    }

    /** 第一个歌手的 mid，专辑缺失时用它拼 T001 头像。 */
    fun firstSingerMid(singers: JsonArray?): String? =
        (singers?.firstOrNull() as? JsonObject)?.stringOrNull("mid")?.takeIf { it.isNotBlank() }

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
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun codePointToString(code: Int?): String? {
        if (code == null || code <= 0 || code > 0x10FFFF) return null
        return String(Character.toChars(code))
    }
}

// ---- JSON 读取小扩展（tx 各解析函数共用）----

internal fun JsonObject.stringOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.intOrNull(key: String): Int? =
    stringOrNull(key)?.trim()?.toIntOrNull()

internal fun JsonObject.longOrNull(key: String): Long? =
    stringOrNull(key)?.trim()?.toLongOrNull()

internal fun JsonObject.objectOrNull(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.arrayOrNull(key: String): JsonArray? = this[key] as? JsonArray
