package com.vinylla.tv.metadata.model

import com.vinylla.tv.source.model.PlayableMedia

/**
 * 播放地址内存缓存（进程生命周期，不落盘）。
 *
 * 存在的理由：取一次址要跑音源脚本、可能重试多个音质，慢且容易被音源拉黑。
 * 暂停恢复 / 重播同曲 / 返回播放页都会再次调 `resolvePlayback`，命中直接返回同一份
 * [PlayableMedia]，不再打音源。
 *
 * 口径（用户拍板）：
 * - 只做内存，TTL = 30 分钟（[DEFAULT_TTL_MS]）。
 * - key = `source|songmid|quality`；**用户手选音质**与**自动挑音质**必须分开成 key
 *   （自动档记 `auto`），否则「自动挑到 128k」会把用户明确要的 320k 顶掉。
 * - 失败结果不进缓存（由 [PlaybackResolver] 只在成功路径 put）。
 *
 * 并发：LinkedHashMap(accessOrder=true) + synchronized 做 LRU，容量 [maxEntries]。
 * 3GB 内存的电视上 [PlayableMedia] 很小（几个字符串 + 头表），256 条可忽略。
 */
class UrlCache(
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {

    private data class Entry(val media: PlayableMedia, val expiresAt: Long)

    private val entries = object : LinkedHashMap<String, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > maxEntries
    }

    /** 命中返回**同一个** [PlayableMedia] 实例；过期条目顺手清掉。 */
    fun get(source: String, songmid: String, quality: String?): PlayableMedia? = synchronized(entries) {
        val key = key(source, songmid, quality)
        val entry = entries[key] ?: return null
        if (entry.expiresAt <= clock()) {
            entries.remove(key)
            return null
        }
        entry.media
    }

    fun put(source: String, songmid: String, quality: String?, media: PlayableMedia) {
        synchronized(entries) {
            entries[key(source, songmid, quality)] = Entry(media, clock() + ttlMs)
        }
    }

    fun clear() {
        synchronized(entries) { entries.clear() }
    }

    /** 当前条数（含已过期未清理的），测试与日志用。 */
    fun size(): Int = synchronized(entries) { entries.size }

    companion object {
        /** 用户拍板：半小时。 */
        const val DEFAULT_TTL_MS: Long = 30L * 60L * 1000L

        const val DEFAULT_MAX_ENTRIES: Int = 256

        /** 自动挑音质的 key 段，必须与任何真实音质名区分开。 */
        const val AUTO_QUALITY: String = "auto"

        internal fun key(source: String, songmid: String, quality: String?): String =
            "$source|$songmid|${quality ?: AUTO_QUALITY}"

        @Volatile
        private var instance: UrlCache? = null

        fun get(): UrlCache = instance ?: synchronized(this) {
            instance ?: UrlCache().also { instance = it }
        }
    }
}
