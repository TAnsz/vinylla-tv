package com.vinylla.tv.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 版本信息与 GitHub release 解析（纯 JVM 可单测）。
 *
 * 更新源：GitHub API `https://api.github.com/repos/TAnsz/vinylla-tv/releases/latest`，
 * 带 UA、connect 8s / read 10s 超时，失败重试一次。
 * 绝不用 raw.githubusercontent.com；备用下载通道走 jsdelivr fastly 线路。
 */
object UpdateParser {

    /** 远端版本：tag 优先，name 兜底。 */
    data class UpdateInfo(
        val tagName: String,
        val versionName: String,
        val releaseNotes: String?,
        val apkName: String?,
        val apkUrl: String?,
        val apkSize: Long?,
        /** sha256 摘要（GitHub digest 形如 "sha256:..."，这里只存 hex 部分），缺失为 null。 */
        val apkDigest: String?,
    )

    /**
     * 解析 GitHub releases/latest 的 JSON。字段对不上 / 无 apk asset 时返回 null（视为无更新可用）。
     */
    fun parse(json: String): UpdateInfo? = runCatching {
        val root = Json.parseToJsonElement(json).jsonObject
        val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
        if (tag.isBlank()) return null
        val name = root["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: tag
        val body = root["body"]?.jsonPrimitive?.contentOrNull
        val assets = root["assets"]?.jsonArray ?: return null
        val apk = assets.firstOrNull { a ->
            val n = (a as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
            n?.endsWith(".apk") == true
        } as? JsonObject ?: return null
        val apkUrl = apk["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return null
        UpdateInfo(
            tagName = tag,
            versionName = name,
            releaseNotes = body,
            apkName = apk["name"]?.jsonPrimitive?.contentOrNull,
            apkUrl = apkUrl,
            apkSize = apk["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull(),
            apkDigest = apk["digest"]?.jsonPrimitive?.contentOrNull?.substringAfter("sha256:")?.takeIf { it != apk["digest"]?.jsonPrimitive?.contentOrNull },
        )
    }.getOrNull()

    /**
     * 版本号比较：tag 形如 `v1.2.3`（去 v）、数字段逐段比较（"1.10" > "1.9"）。
     * 非数字段按 0；段数不同短段补 0；预发布后缀（如 1.2.3-beta）取数字段忽略后缀。
     * 返回 true 表示 [remote] 比 [local] 新。
     */
    fun isNewer(remote: String, local: String): Boolean {
        fun segments(v: String): List<Int> = v.removePrefix("v").removePrefix("V")
            .substringBefore('-').substringBefore('+')
            .split('.').map { it.toIntOrNull() ?: 0 }
        val x = segments(remote)
        val y = segments(local)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }
}
