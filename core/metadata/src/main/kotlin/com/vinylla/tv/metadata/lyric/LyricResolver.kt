package com.vinylla.tv.metadata.lyric

import android.content.Context
import com.vinylla.tv.metadata.kw.KwProvider
import com.vinylla.tv.metadata.model.LrcParser
import com.vinylla.tv.metadata.model.LyricLine
import com.vinylla.tv.metadata.model.MusicMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.LinkedHashMap
import kotlin.coroutines.cancellation.CancellationException

/**
 * 歌词解析入口：按 source + songmid 取原始 LRC，解析成 [LyricLine] 列表。
 *
 * - 只有酷我（"kw"）有歌词，其他平台返回空列表（二期再补）。
 * - 任何失败（网络、超时、脚本异常、解析失败）一律返回 emptyList，不抛异常，调用方无需 try/catch。
 * - 结果放内存 LRU（上限 [CACHE_LIMIT] 条），不落盘。
 */
class LyricResolver private constructor(@Suppress("UNUSED_PARAMETER") context: Context) {

    /** 内存 LRU：accessOrder=true，超过上限淘汰最久未用的一条。 */
    private val cache: MutableMap<String, List<LyricLine>> = Collections.synchronizedMap(
        object : LinkedHashMap<String, List<LyricLine>>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<LyricLine>>): Boolean {
                return size > CACHE_LIMIT
            }
        }
    )

    /**
     * 取一首歌的歌词。
     *
     * @param source 平台标识，目前只有 [KwProvider.ID]（"kw"）可用
     * @param songmid 平台侧歌曲 ID
     * @param name 歌名（部分平台取歌词需要，酷我暂不用）
     * @param singer 歌手（同上）
     * @return 按时间升序的歌词行；取不到或失败返回 emptyList
     */
    suspend fun resolve(
        source: String,
        songmid: String,
        name: String,
        singer: String
    ): List<LyricLine> {
        if (songmid.isBlank()) return emptyList()

        val key = "$source:$songmid"
        cache[key]?.let { return it }

        return try {
            // 5 秒超时：超时按「无歌词」处理（emptyList），不让播放页歌词区一直转圈。
            val lines = kotlinx.coroutines.withTimeoutOrNull(LYRIC_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    fetchAndParse(source, songmid, name, singer)
                }
            } ?: emptyList()
            if (lines.isNotEmpty()) cache[key] = lines
            lines
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    private suspend fun fetchAndParse(
        source: String,
        songmid: String,
        name: String,
        singer: String
    ): List<LyricLine> {
        if (source != KwProvider.ID) return emptyList()

        val item = MusicMetadata(
            source = source,
            songmid = songmid,
            name = name,
            singer = singer,
            albumName = ""
        )
        val lrc = KwProvider().lyric(item).data?.lyric
        if (lrc.isNullOrBlank()) return emptyList()

        return LrcParser.parse(lrc)
    }

    companion object {
        private const val CACHE_LIMIT = 64

        /** 歌词取数超时：超时按「无歌词」（emptyList）返回，播放页歌词区不留转圈。 */
        const val LYRIC_TIMEOUT_MS = 5_000L

        @Volatile
        private var instance: LyricResolver? = null

        fun get(context: Context): LyricResolver {
            return instance ?: synchronized(this) {
                instance ?: LyricResolver(context.applicationContext).also { instance = it }
            }
        }
    }
}
