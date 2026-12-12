package com.vinylla.tv.metadata.cache

import android.content.Context
import android.util.Log
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.MusicType
import com.vinylla.tv.metadata.model.PlaylistDetail
import com.vinylla.tv.metadata.model.PlaylistSummary
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 元数据磁盘缓存：首页推荐歌单与歌单详情按 key 落盘，冷启动可秒显。
 *
 * 口径：
 * - 缓存只是「先显示」，[com.vinylla.tv.metadata.kw.KwProvider] 仍然每次可重新拉取，
 *   调用方负责「先读缓存显示、再后台刷新」的编排。
 * - 读写失败一律吞掉并降级为空/不写：缓存坏了不能影响正常取数。
 * - 曲目只保留展示与取址需要的字段，音质档照原样存（取址要用）。
 */
class MetadataCache(context: Context) {

    private val dir = File(context.filesDir, "meta-cache")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // ---- 推荐歌单（首页）----

    fun readRecommend(order: String): List<PlaylistSummary>? =
        read(key("recommend", order), cacheListSerializer)?.map { it.toModel() }

    fun writeRecommend(order: String, list: List<PlaylistSummary>) {
        write(key("recommend", order), cacheListSerializer, list.map { PlaylistSummaryCache.of(it) })
    }

    // ---- 歌单详情（按 id）----

    fun readPlaylist(id: String): PlaylistDetail? =
        read(key("playlist", id), cacheDetailSerializer)?.toModel()

    fun writePlaylist(id: String, detail: PlaylistDetail) {
        write(key("playlist", id), cacheDetailSerializer, PlaylistDetailCache.of(detail))
    }

    fun clear() {
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    // ---- 内部 ----

    private fun key(kind: String, id: String): String =
        "${kind}_${id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80)}"

    private fun <T> read(name: String, serializer: kotlinx.serialization.KSerializer<T>): T? = try {
        val file = File(dir, "$name.json")
        if (!file.exists()) {
            null
        } else {
            json.decodeFromString(serializer, file.readText())
        }
    } catch (e: Exception) {
        Log.w(TAG, "缓存读取失败 $name: ${e.message}")
        null
    }

    private fun <T> write(
        name: String,
        serializer: kotlinx.serialization.KSerializer<T>,
        value: T,
    ) {
        try {
            dir.mkdirs()
            // 先写临时文件再改名，避免读到写了一半的内容。
            val tmp = File(dir, "$name.json.tmp")
            tmp.writeText(json.encodeToString(serializer, value))
            val target = File(dir, "$name.json")
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "缓存写入失败 $name: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "MetadataCache"

        private val cacheListSerializer =
            kotlinx.serialization.builtins.ListSerializer(PlaylistSummaryCache.serializer())

        private val cacheDetailSerializer = PlaylistDetailCache.serializer()

        @Volatile
        private var instance: MetadataCache? = null

        fun get(context: Context): MetadataCache = instance ?: synchronized(this) {
            instance ?: MetadataCache(context.applicationContext).also { instance = it }
        }
    }
}

/** [PlaylistSummary] 的落盘形态。 */
@Serializable
internal data class PlaylistSummaryCache(
    val id: String,
    val name: String,
    val author: String,
    val img: String,
    val total: Int,
    val playCount: Long,
    val desc: String = "",
    val source: String = "kw",
) {
    fun toModel() = PlaylistSummary(id, name, author, img, total, playCount, desc, source)

    companion object {
        fun of(m: PlaylistSummary) = PlaylistSummaryCache(
            m.id, m.name, m.author, m.img, m.total, m.playCount, m.desc, m.source,
        )
    }
}

/** [PlaylistDetail] 的落盘形态。 */
@Serializable
internal data class PlaylistDetailCache(
    val summary: PlaylistSummaryCache,
    val tracks: List<MusicMetadataCache>,
) {
    fun toModel() = PlaylistDetail(summary.toModel(), tracks.map { it.toModel() })

    companion object {
        fun of(m: PlaylistDetail) = PlaylistDetailCache(
            PlaylistSummaryCache.of(m.summary),
            m.tracks.map { MusicMetadataCache.of(it) },
        )
    }
}

/** [MusicMetadata] 的落盘形态。 */
@Serializable
internal data class MusicMetadataCache(
    val source: String,
    val songmid: String,
    val name: String,
    val singer: String,
    val albumName: String,
    val albumId: String? = null,
    val intervalSec: Long? = null,
    val img: String = "",
    val types: List<MusicType> = emptyList(),
    val typeUrl: Map<String, String> = emptyMap(),
    val hash: String? = null,
    val strMediaMid: String? = null,
    val copyrightId: String? = null,
    val lrcUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
) {
    fun toModel() = MusicMetadata(
        source, songmid, name, singer, albumName, albumId, intervalSec, img,
        types, typeUrl, hash, strMediaMid, copyrightId, lrcUrl, headers,
    )

    companion object {
        fun of(m: MusicMetadata) = MusicMetadataCache(
            m.source, m.songmid, m.name, m.singer, m.albumName, m.albumId, m.intervalSec,
            m.img, m.types, m.typeUrl, m.hash, m.strMediaMid, m.copyrightId, m.lrcUrl, m.headers,
        )
    }
}
