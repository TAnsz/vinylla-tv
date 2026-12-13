package com.vinylla.tv.source.model

/**
 * 可播放媒体：从 [MusicUrlResult] 里挑出「能真正交给播放器」的部分。
 *
 * 存在的理由：脚本 resolve 的对象里混着 url / headers / lyric / quality 等字段，
 * 但哪些算成功、url 是否可用、headers 该怎么过滤，属于音源侧的知识，不该让界面各写一遍。
 * 这里只放 Kotlin 基本类型，core/player 和 feature 拿去用都不会反向依赖 core/source。
 */
data class PlayableMedia(
    /** 已 trim、已校验的 http(s) 地址 */
    val url: String,
    /** 播放时必须带上的请求头（Referer/Cookie/User-Agent 等），可为空 */
    val headers: Map<String, String> = emptyMap(),
    /** 脚本自报音质（128k/320k/flac...） */
    val quality: String? = null,
    /** 容器/编码类型提示（mp3/flac/m4a...） */
    val type: String? = null,
    val sizeBytes: Long? = null,
    /** local 源随 musicUrl 一起返回的歌词原文；在线源一般为 null */
    val lyric: String? = null,
)

/**
 * 成功判定：脚本按 lx 惯例用 code=200 表示成功（部分脚本用 0），
 * 且 url 必须通过 [PlayableUrl] 的完整校验——脚本常见的 `return 'xxx'`、空串、data:、
 * 带引号/中文/换行的半截地址都不算可播（真机曾因此抛 ExoPlayer `Malformed URL`）。
 */
fun MusicUrlResult.isPlayable(): Boolean {
    if (code != 200 && code != 0) return false
    return PlayableUrl.isValid(url)
}

/**
 * 规范化入口：成功转成 [PlayableMedia]，失败返回 null（原文保留在 code/message，
 * 需要给人看的原因用 [failureReason]，不吞不改写）。
 */
fun MusicUrlResult.toPlayableMedia(): PlayableMedia? {
    if (code != 200 && code != 0) return null
    val checked = PlayableUrl.check(url)
    if (checked !is PlayableUrl.Check.Valid) return null
    return PlayableMedia(
        url = checked.url,
        headers = headers.cleanedHeaders(),
        quality = quality?.takeIf { it.isNotBlank() },
        type = type?.takeIf { it.isNotBlank() },
        sizeBytes = size?.takeIf { it > 0 },
        lyric = lyric?.takeIf { it.isNotBlank() },
    )
}

/**
 * 只回答一个问题：**脚本自称成功（code=200/0）但地址不可用时，为什么不可用**。
 *
 * 给调用方打 `LxSource: reject-url reason=… url=…` 用（对象路径的 reject 日志落在
 * `PlaybackResolver`，裸串路径落在 `QuickJSSourceEngine`）。失败码 / 合法地址一律返回 null，
 * 不改变 [toPlayableMedia] 的成功判定，也不引入第二套规则。
 */
fun MusicUrlResult.rejectReason(): String? {
    if (code != 200 && code != 0) return null
    return (PlayableUrl.check(url) as? PlayableUrl.Check.Invalid)?.reason
}

/**
 * 失败原因的可读文本：code + 脚本原始 message，url 非空但不可用时附上地址片段，
 * 便于真机定位是「脚本拒绝」「地址空」「地址不是 http」中的哪一种。
 */
fun MusicUrlResult.failureReason(): String {
    if (code != 200 && code != 0) {
        val msg = message?.takeIf { it.isNotBlank() } ?: "脚本未给出原因"
        return "音源返回 code=$code：$msg"
    }
    if (url.isBlank()) {
        return "音源返回 code=$code 但播放地址为空" + (message?.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: "")
    }
    return when (val checked = PlayableUrl.check(url)) {
        is PlayableUrl.Check.Valid -> "音源返回的地址不可播：${checked.url.take(60)}"
        is PlayableUrl.Check.Invalid ->
        "音源返回的地址非法（${checked.reason}）：原文=${PlayableUrl.preview(url)} " +
            "→ 归一=${PlayableUrl.preview(PlayableUrl.normalize(url))}"
    }
}

/**
 * 只丢掉「键或值为空」的项，不改写任何值。
 * 原因：Referer/Cookie 的值原样透传给 OkHttp，大小写和空格都由脚本自己负责。
 */
internal fun Map<String, String>.cleanedHeaders(): Map<String, String> =
    if (isEmpty()) {
        emptyMap()
    } else {
        buildMap {
            for ((k, v) in this@cleanedHeaders) {
                if (k.isNotBlank() && v.isNotBlank()) put(k.trim(), v)
            }
        }
    }
