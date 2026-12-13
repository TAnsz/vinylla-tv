package com.vinylla.tv.metadata.cache

import android.content.Context
import android.util.Log
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.MusicType
import com.vinylla.tv.metadata.model.PlaylistDetail
import com.vinylla.tv.metadata.model.PlaylistSummary
import com.vinylla.tv.metadata.platform.Platform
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
 * - **key 带平台维度**：切到 QQ 音乐后不能读到酷我的推荐/歌单，否则首页会串数据。
 */
class MetadataCache(context: Context) {

    private val dir = File(context.filesDir, "meta-cache")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // ---- 推荐歌单（首页）----

    fun readRecommend(platform: Platform, order: String): List<PlaylistSummary>? =
        read(key("recommend", platform, order), cacheListSerializer)?.map { it.toModel() }

    fun writeRecommend(platform: Platform, order: String, list: List<PlaylistSummary>) {
        write(
            key("recommend", platform, order),
            cacheListSerializer,
            list.map { PlaylistSummaryCache.of(it) },
        )
    }

    // ---- 歌单详情（按 id）----

    fun readPlaylist(platform: Platform, id: String): PlaylistDetail? =
        read(key("playlist", platform, id), cacheDetailSerializer)?.toModel()

    fun writePlaylist(platform: Platform, id: String, detail: PlaylistDetail) {
        write(key("playlist", platform, id), cacheDetailSerializer, PlaylistDetailCache.of(detail))
    }

    // ---- 首页轻量快照（冷启动首屏专用）----
    //
    // 首屏只需要「歌单摘要列表 + featured 的前 N 条曲目摘要」，整份 PlaylistDetail 反序列化
    // 是冷启动缓存读取 1–2 秒的主要来源。这里另存一份瘦身快照 home_<platform>.json，
    // 启动只读它：字段少、体积小、解析快。写入口在 writeRecommend / writePlaylist 成功后调用
    // （调用方 app 层负责编排），读到旧快照也没关系——首屏先显示，后台刷新会覆盖。

    /** 首页快照：摘要歌单 + featured 曲目摘要（落盘用 Cache 形态，解析最小字段）。 */
    @kotlinx.serialization.Serializable
    data class HomeSnapshot(
        val platformId: String,
        val playlists: List<PlaylistSummaryCache>,
        /** featured 歌单的前 [FEATURED_TRACK_LIMIT] 条摘要。 */
        val featuredTracks: List<MusicMetadataCache>,
        val savedAt: Long,
    ) {
        fun toPlaylists(): List<PlaylistSummary> = playlists.map { it.toModel() }
        fun toFeaturedTracks(): List<com.vinylla.tv.metadata.model.MusicMetadata> = featuredTracks.map { it.toModel() }

        companion object {
            const val FEATURED_TRACK_LIMIT = 12
        }
    }

    fun readHomeSnapshot(platform: Platform): HomeSnapshot? = try {
        val file = File(dir, "home_${platform.id}.json")
        if (!file.exists()) {
            null
        } else {
            json.decodeFromString(HomeSnapshot.serializer(), file.readText())
        }
    } catch (e: Exception) {
        Log.w(TAG, "首页快照读取失败: ${e.message}")
        null
    }

    /** 组装并落盘首页快照（app 层在 recommend+detail 都就绪后调）。 */
    fun writeHomeSnapshot(platform: Platform, playlists: List<PlaylistSummary>, featuredDetail: PlaylistDetail?) {
        try {
            val snap = HomeSnapshot(
                platformId = platform.id,
                playlists = playlists.map { PlaylistSummaryCache.of(it) },
                featuredTracks = featuredDetail?.tracks.orEmpty()
                    .take(HomeSnapshot.FEATURED_TRACK_LIMIT)
                    .map { MusicMetadataCache.of(it) },
                savedAt = System.currentTimeMillis(),
            )
            val tmp = File(dir, "home_${platform.id}.json.tmp")
            tmp.writeText(json.encodeToString(HomeSnapshot.serializer(), snap))
            val target = File(dir, "home_${platform.id}.json")
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "首页快照写入失败: ${e.message}")
        }
    }

    fun clear() {
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    // ---- 内部 ----

    /**
     * 文件名 = `<kind>_<platform.id>_<id>`，id 里非安全字符替换成 `_`、截断 80。
     * 平台只可能是枚举里的短 id（kw/tx/kg/wy/mg），不需要再做安全过滤。
     */
    private fun key(kind: String, platform: Platform, id: String): String =
        "${kind}_${platform.id}_${id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80)}"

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
data class PlaylistSummaryCache(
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
data class MusicMetadataCache(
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
