package com.vinylla.tv.library

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * 「我的收藏 + 自建播放列表」存储（core/library，无 UI）。
 *
 * 口径：
 * - 「我的收藏」是一条固定 playlist，[FAVORITES_ID]，永远排在 playlists() 第一位，不可删除。
 * - 曲目去重按 songmid+source；同一 playlist 内不重复。
 * - 落盘 filesDir/library.json，写走「临时文件 + rename」原子写；
 *   读失败（坏文件/半截写）一律降级成空库不崩——坏了也不能让 app 白屏。
 * - 所有方法 synchronized 线程安全。
 */
class LibraryStore private constructor(private val file: File) {

    /** 测试用：注入临时目录下的文件。 */
    internal constructor(dir: File, unused: Boolean) : this(File(dir, "library.json"))

    /**
     * 日志出口：生产走 android.util.Log，JVM 单测注入 no-op，
     * 避免「Method w in android.util.Log not mocked」。
     */
    internal var logSink: (String, String) -> Unit = { tag, msg -> android.util.Log.w(tag, msg) }

    // ---- 数据模型 ----

    @Serializable
    data class LibraryTrack(
        val songmid: String,
        val source: String,
        val name: String,
        val singer: String,
        val albumName: String? = null,
        val img: String? = null,
        val durationSec: Long? = null,
    )

    @Serializable
    data class UserPlaylist(
        val id: String,
        val name: String,
        val createdAt: Long,
        val updatedAt: Long,
        val tracks: List<LibraryTrack>,
    )

    // ---- 内部状态 ----

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    @Volatile
    private var cache: MutableList<UserPlaylist>? = null

    private val lock = Any()

    // ---- 读 ----

    fun playlists(): List<UserPlaylist> = synchronized(lock) {
        load().sortedWith(
            compareByDescending<UserPlaylist> { it.id == FAVORITES_ID }
                .thenByDescending { it.id == TEMP_ID } // 收藏第一、临时列表第二、其余按 updatedAt
                .thenByDescending { it.updatedAt },
        )
    }

    fun playlist(id: String): UserPlaylist? = synchronized(lock) {
        load().firstOrNull { it.id == id }
    }

    // ---- 临时播放列表（常驻，与播放队列同步；照 lx 的「试听列表」语义） ----

    fun temp(): UserPlaylist = synchronized(lock) {
        load().firstOrNull { it.id == TEMP_ID }
            ?: UserPlaylist(TEMP_ID, TEMP_NAME, 0, System.currentTimeMillis(), emptyList()).also {
                val all = load().toMutableList()
                all.add(it)
                save(all)
            }
    }

    fun isTemp(id: String): Boolean = id == TEMP_ID

    /** 用 [tracks] 整体替换临时列表（歌单「播放全部」语义，顺序保持）。 */
    fun replaceTemp(tracks: List<LibraryTrack>) = synchronized(lock) {
        val all = load()
        val existing = all.firstOrNull { it.id == TEMP_ID }
        val replaced = (existing ?: UserPlaylist(TEMP_ID, TEMP_NAME, 0, System.currentTimeMillis(), emptyList()))
            .copy(tracks = tracks, updatedAt = System.currentTimeMillis())
        save(
            if (existing != null) all.map { if (it.id == TEMP_ID) replaced else it }
            else all + replaced,
        )
    }

    /** 单曲加入临时列表尾部；已存在（songmid+source）则复用不重复、不动位置。 */
    fun addToTemp(track: LibraryTrack): Boolean = add(TEMP_ID, track)

    // ---- 写 ----

    fun create(name: String): UserPlaylist = synchronized(lock) {
        val now = System.currentTimeMillis()
        val pl = UserPlaylist(
            id = UUID.randomUUID().toString(),
            name = name,
            createdAt = now,
            updatedAt = now,
            tracks = emptyList(),
        )
        val all = load().toMutableList()
        all.add(pl)
        save(all)
        pl
    }

    fun rename(id: String, name: String): Boolean = synchronized(lock) {
        if (id == FAVORITES_ID || id == TEMP_ID) return false // 固定列表不改名
        mutate(id) { it.copy(name = name, updatedAt = System.currentTimeMillis()) }
    }

    fun delete(id: String): Boolean = synchronized(lock) {
        if (id == FAVORITES_ID || id == TEMP_ID) return false // 固定列表不可删
        val all = load().toMutableList()
        val removed = all.removeAll { it.id == id }
        if (removed) save(all)
        removed
    }

    /** 追加到列表尾；按 songmid+source 去重，重复返回 false、不写盘。 */
    fun add(playlistId: String, track: LibraryTrack): Boolean = synchronized(lock) {
        val all = load()
        val pl = all.firstOrNull { it.id == playlistId } ?: return false
        if (pl.tracks.any { it.songmid == track.songmid && it.source == track.source }) return false
        val updated = pl.copy(
            tracks = pl.tracks + track,
            updatedAt = System.currentTimeMillis(),
        )
        save(all.map { if (it.id == playlistId) updated else it })
        true
    }

    fun remove(playlistId: String, songmid: String, source: String): Boolean = synchronized(lock) {
        val all = load()
        val pl = all.firstOrNull { it.id == playlistId } ?: return false
        val before = pl.tracks.size
        val remaining = pl.tracks.filterNot { it.songmid == songmid && it.source == source }
        if (remaining.size == before) return false
        save(
            all.map {
                if (it.id == playlistId) {
                    it.copy(tracks = remaining, updatedAt = System.currentTimeMillis())
                } else {
                    it
                }
            },
        )
        true
    }

    /** 纯重排（from/to 都是列表下标，越界返回 false）；按曲目对象重算，不打断任何东西。 */
    fun reorder(playlistId: String, from: Int, to: Int): Boolean = synchronized(lock) {
        val all = load()
        val pl = all.firstOrNull { it.id == playlistId } ?: return false
        if (from !in pl.tracks.indices || to !in pl.tracks.indices || from == to) return false
        val tracks = pl.tracks.toMutableList()
        val moved = tracks.removeAt(from)
        tracks.add(to, moved)
        save(
            all.map {
                if (it.id == playlistId) {
                    it.copy(tracks = tracks, updatedAt = System.currentTimeMillis())
                } else {
                    it
                }
            },
        )
        true
    }

    // ---- 收藏 ----

    fun isFavorite(songmid: String, source: String): Boolean = synchronized(lock) {
        load().firstOrNull { it.id == FAVORITES_ID }
            ?.tracks?.any { it.songmid == songmid && it.source == source } ?: false
    }

    /** toggle；返回操作后是否在收藏中（true = 刚加入，false = 刚移出）。 */
    fun toggleFavorite(track: LibraryTrack): Boolean = synchronized(lock) {
        val all = load()
        val favIdx = all.indexOfFirst { it.id == FAVORITES_ID }
        val favorites = if (favIdx >= 0) all[favIdx] else {
            // 首次收藏时兜底建收藏夹（正常初始化会建好，坏文件降级后可能丢）。
            val now = System.currentTimeMillis()
            UserPlaylist(FAVORITES_ID, FAVORITES_NAME, now, now, emptyList())
        }
        val exists = favorites.tracks.any { it.songmid == track.songmid && it.source == track.source }
        val updated = if (exists) {
            favorites.copy(
                tracks = favorites.tracks.filterNot { it.songmid == track.songmid && it.source == track.source },
                updatedAt = System.currentTimeMillis(),
            )
        } else {
            favorites.copy(
                tracks = favorites.tracks + track,
                updatedAt = System.currentTimeMillis(),
            )
        }
        save(if (favIdx >= 0) all.mapIndexed { i, pl -> if (i == favIdx) updated else pl } else all + updated)
        !exists
    }

    // ---- 内部：读写盘 ----

    private fun load(): List<UserPlaylist> {
        cache?.let { return it }
        val loaded: MutableList<UserPlaylist> = try {
            if (!file.exists()) {
                mutableListOf<UserPlaylist>().also { ensureFavorites(it) }
            } else {
                val parsed = json.decodeFromString<List<UserPlaylist>>(file.readText())
                parsed.toMutableList().also { ensureFavorites(it) }
            }
        } catch (e: Exception) {
            logSink(TAG, "library.json 读取失败，降级空库: ${e.message}")
            mutableListOf<UserPlaylist>().also { ensureFavorites(it) }
        }
        cache = loaded
        return loaded
    }

    private fun save(all: List<UserPlaylist>) {
        try {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(all))
            val target = file
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            cache = all.toMutableList()
        } catch (e: Exception) {
            logSink(TAG, "library.json 写入失败: ${e.message}")
            // 写失败不清缓存：内存态保留本次操作，下次启动若盘上还是旧的会以盘为准——
            // 这是「缓存坏了不能影响功能」的取舍，最多丢一次写。
        }
    }

    private fun ensureFavorites(list: MutableList<UserPlaylist>): UserPlaylist {
        list.firstOrNull { it.id == FAVORITES_ID }?.let { favorites ->
            // 存量用户升级：临时列表不存在就补建（首次初始化/坏文件降级同样生效）。
            if (list.none { it.id == TEMP_ID }) {
                list.add(
                    1.coerceAtMost(list.size),
                    UserPlaylist(TEMP_ID, TEMP_NAME, 0, System.currentTimeMillis(), emptyList()),
                )
            }
            return favorites
        }
        val now = System.currentTimeMillis()
        val fav = UserPlaylist(FAVORITES_ID, FAVORITES_NAME, now, now, emptyList())
        list.add(0, fav)
        list.add(1, UserPlaylist(TEMP_ID, TEMP_NAME, 0, now, emptyList()))
        return fav
    }

    private fun mutate(id: String, transform: (UserPlaylist) -> UserPlaylist): Boolean {
        val all = load()
        val idx = all.indexOfFirst { it.id == id }
        if (idx < 0) return false
        save(
            all.mapIndexed { i: Int, pl: UserPlaylist -> if (i == idx) transform(pl) else pl },
        )
        return true
    }

    companion object {
        private const val TAG = "LibraryStore"

        /** 「我的收藏」固定 id，不可删、不可改名、永远排第一。 */
        const val FAVORITES_ID = "favorites"

        /** 「我的收藏」默认名。 */
        const val FAVORITES_NAME = "我的收藏"

        /** 「临时播放列表」固定 id：不可删、不可改名，固定排在收藏之后、自建列表之前。 */
        const val TEMP_ID = "temp"

        /** 「临时播放列表」默认名。 */
        const val TEMP_NAME = "临时播放列表"

        @Volatile
        private var instance: LibraryStore? = null

        fun get(context: Context): LibraryStore = instance ?: synchronized(this) {
            instance ?: LibraryStore(File(context.applicationContext.filesDir, "library.json"))
                .also { instance = it }
        }
    }
}
