package com.vinylla.tv.source.model

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 播放地址合法性校验：**全链路唯一实现**。
 *
 * 两个调用点：
 * 1. [toPlayableMedia] / [MusicUrlResult.isPlayable]：脚本返回对象里的 `url`；
 * 2. `QuickJSSourceEngine` 的裸串兜底：脚本直接返回 URL 字符串时。
 *
 * 为什么必须挡住：真机出现过脚本返回半截/带引号/带中文的字符串，旧逻辑只看
 * `startsWith("http")` 就当成成功，ExoPlayer 到播放阶段才抛 `Malformed URL`。
 *
 * 规则（宁严勿松，非法就走「本次取址失败」继续换源/换档）：
 * - 非空、首尾无空白、内部无空白/换行/控制字符；
 * - 不含引号（`"` `'` `` ` ``）、反斜杠、花括号、非 ASCII 字符（中文等）；
 * - query 里的 `$` 先按酷我式分隔符归一成 `=`（见 [normalize]），归一后仍残留 `$` 判非法；
 * - 必须是 `http://` / `https://` 绝对地址，且 OkHttp [toHttpUrlOrNull] 能解析；
 * - 必须有主机名和文件路径（只有域名、以 `/` 结尾的半截路径都算非法）。
 */
internal object PlayableUrl {

    /** 日志里展示原文的最大长度。 */
    const val PREVIEW_LIMIT = 80

    /**
     * 诊断日志（取址成功 / reject-url）的上限。
     * 比 [PREVIEW_LIMIT] 大得多：真机曾因 80 字符截断把一条完整地址看成「以 / 结尾的半截地址」，
     * 排查方向被带偏一整天。超长时头尾都留，且显式打总长度，不再静默砍掉尾部。
     */
    const val FULL_LOG_LIMIT = 300

    sealed class Check {
        data class Valid(val url: String) : Check()
        data class Invalid(val reason: String) : Check()
    }

    /**
     * 只归一化 query 部分：把 `$` 换成 `=`（酷我 `convert_url_with_sign` 用 `$` 当分隔符）。
     * 主机/路径/fragment、`+`、`%` 一律不动；不含 `?` 时原样返回（幂等）。
     */
    fun normalize(raw: String): String {
        val question = raw.indexOf('?')
        if (question < 0) return raw
        val hash = raw.indexOf('#', question + 1)
        val queryEnd = if (hash >= 0) hash else raw.length
        val query = raw.substring(question + 1, queryEnd).replace('$', '=')
        val fragment = if (hash >= 0) raw.substring(hash) else ""
        return raw.substring(0, question + 1) + query + fragment
    }

    fun check(raw: String?): Check {
        if (raw == null || raw.isEmpty()) return Check.Invalid("地址为空")
        if (raw != raw.trim()) return Check.Invalid("首尾有空白")
        val normalized = normalize(raw)
        for (ch in normalized) {
            // isWhitespace 不含 \u0000 / \u0001 这类控制字符；它们会让 Uri/OkHttp 行为不可预期。
            if (ch.code < 0x20 || ch.code == 0x7F) return Check.Invalid("含控制字符")
            if (ch.isWhitespace()) return Check.Invalid("含空白或换行")
            if (ch == '"' || ch == '\'' || ch == '`') return Check.Invalid("含引号")
            if (ch == '\\') return Check.Invalid("含反斜杠")
            if (ch == '{' || ch == '}') return Check.Invalid("含花括号")
            if (ch == '$') return Check.Invalid("含未归一化的模板符号")
            if (ch.code > 0x7F) return Check.Invalid("含非 ASCII 字符")
        }
        val lower = normalized.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return Check.Invalid("不是 http(s) 绝对地址")
        }
        val url = normalized.toHttpUrlOrNull() ?: return Check.Invalid("URL 解析失败")
        if (url.host.isBlank()) return Check.Invalid("缺主机名")
        val segments = url.pathSegments
        if (segments.isEmpty() || segments.all { it.isBlank() }) {
            return Check.Invalid("缺文件路径")
        }
        // `pathSegments` 在 OkHttp 4.12 会保留末尾空段，但这里不依赖那个实现细节：
        // 直接看编码后的路径是否以 `/` 结尾（只有目录、没有文件段）。
        if (url.encodedPath.endsWith("/") || segments.lastOrNull().isNullOrBlank()) {
            return Check.Invalid("路径不完整（以 / 结尾）")
        }
        if (isQualityDirTail(segments)) {
            return Check.Invalid("路径止于音质目录，缺文件名")
        }
        return Check.Valid(normalized)
    }

    /**
     * 末尾两段是 `resource/<纯数字>`（酷我 30106/10100 这类音质目录）→ 脚本漏拼了文件名。
     * 正常直链形如 `…/resource/30106/abcdef.mp3`（见单测 validUrl），末段带扩展名或非纯数字。
     */
    private fun isQualityDirTail(segments: List<String>): Boolean {
        if (segments.size < 2) return false
        val last = segments.last()
        return last.isNotEmpty() &&
            last.length <= 8 &&
            last.all { it.isDigit() } &&
            segments[segments.size - 2] == "resource"
    }

    fun isValid(raw: String?): Boolean = check(raw) is Check.Valid

    /** 原文前 80 字符（换行转义），给日志用。 */
    fun preview(raw: String?): String =
        (raw ?: "")
            .take(PREVIEW_LIMIT)
            .replace("\r", "\\r")
            .replace("\n", "\\n")

    /**
     * 取址成功 / 拒绝日志用的完整地址（[FULL_LOG_LIMIT] 以内原样，超长时头尾都留并标长度）。
     * 不要再用 [preview] 打被接受的地址：80 字符会把文件名砍掉，看起来像非法半截地址。
     */
    fun forLog(raw: String?): String {
        val s = (raw ?: "").replace("\r", "\\r").replace("\n", "\\n")
        if (s.length <= FULL_LOG_LIMIT) return s
        return s.take(200) + "…" + s.takeLast(80) + "（len=${s.length}）"
    }
}
