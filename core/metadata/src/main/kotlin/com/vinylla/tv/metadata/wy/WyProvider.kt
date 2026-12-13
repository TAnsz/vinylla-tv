package com.vinylla.tv.metadata.wy

import com.vinylla.tv.metadata.LyricText
import com.vinylla.tv.metadata.MusicProvider
import com.vinylla.tv.metadata.SearchPage
import com.vinylla.tv.metadata.ToplistSummary
import com.vinylla.tv.metadata.http.ProviderHttp
import com.vinylla.tv.metadata.http.TextKit
import com.vinylla.tv.metadata.http.ProviderHttp.Companion.FORM
import com.vinylla.tv.metadata.http.arrayOrNull
import com.vinylla.tv.metadata.http.intOrNull
import com.vinylla.tv.metadata.http.loadJson
import com.vinylla.tv.metadata.http.longOrNull
import com.vinylla.tv.metadata.http.objectOrNull
import com.vinylla.tv.metadata.http.stringOrNull
import com.vinylla.tv.metadata.model.MetadataError
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.MusicType
import com.vinylla.tv.metadata.model.PlaylistDetail
import com.vinylla.tv.metadata.model.PlaylistSummary
import com.vinylla.tv.metadata.model.ProviderResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * 网易云 provider。
 *
 * lx 走的是 eapi/weapi（AES+RSA 加密），实测 `interface.music.163.com/eapi/batch` 在无登录
 * cookie 时直接回空；这里改用**同一批接口的非加密 web 端点**（返回值字段一致、同样无需 cookie）：
 * - 搜索：`POST /api/cloudsearch/pc`（返回 `result.songs[]`，含 `al/ar/h/m/l/sq/hr/privilege`）
 * - 推荐歌单：`POST /api/playlist/list`（`order=hot/new`）
 * - 歌单/榜单曲目：`POST /api/v6/playlist/detail`（`playlist.tracks[]` 自带各档 size）
 * - 歌词：`GET /api/song/lyric?id=&lv=-1&tv=-1&rv=-1`
 * - 封面：`GET /api/song/detail?ids=[id]`（搜索/歌单已带 `al.picUrl` 时不打）
 * - 榜单目录：`GET /api/toplist`
 *
 * 已知限制：
 * - 未移植 eapi/weapi 加密，若哪天这些 web 端点被关，需要按 lx `wy/utils/crypto.js` 补；
 * - `songmid` 用网易云的 song id（数字），取址脚本读 `songmid`，不需要额外 trackId；
 * - 搜索结果里的 `privilege.maxbr` 只用于补 types，实际档位以 `l/h/sq/hr` 的 size 为准。
 */
class WyProvider(
    private val http: ProviderHttp = com.vinylla.tv.metadata.http.OkHttpProviderHttp(),
) : MusicProvider {

    override val id: String get() = ID

    override val displayName: String get() = "网易云"

    override suspend fun search(keyword: String, page: Int): ProviderResult<SearchPage> {
        val p = page.coerceAtLeast(1)
        val offset = (p - 1) * PAGE_SIZE
        return loadJson(
            fetch = {
                http.post(
                    CLOUDSEARCH_URL,
                    form(
                        "s" to keyword,
                        "type" to "1",
                        "limit" to PAGE_SIZE.toString(),
                        "offset" to offset.toString(),
                    ),
                    HEADERS,
                    FORM,
                )
            },
            parse = { body -> parseSearch(body, PAGE_SIZE) },
        )
    }

    private fun parseSearch(body: String, limit: Int): SearchPage? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 200) return null
        val result = root.objectOrNull("result") ?: return null
        val raw = result.arrayOrNull("songs") ?: return null
        val items = raw.mapNotNull { element -> (element as? JsonObject)?.let(::mapTrack) }
        val total = result.intOrNull("songCount") ?: items.size
        return SearchPage(items, total, pageCount(total, limit), limit)
    }

    // ---- 歌单 ----

    override suspend fun recommendPlaylists(
        order: String,
        page: Int,
    ): ProviderResult<List<PlaylistSummary>> {
        val p = page.coerceAtLeast(1)
        val sort = if (order == "new") "new" else "hot"
        return loadJson(
            fetch = {
                http.post(
                    PLAYLIST_LIST_URL,
                    form(
                        "cat" to "全部",
                        "order" to sort,
                        "limit" to RECOMMEND_PAGE.toString(),
                        "offset" to ((p - 1) * RECOMMEND_PAGE).toString(),
                        "total" to "true",
                    ),
                    HEADERS,
                    FORM,
                )
            },
            parse = ::parseRecommend,
        )
    }

    private fun parseRecommend(body: String): List<PlaylistSummary>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 0) return null
        val raw = root.arrayOrNull("playlists") ?: return null
        val items = ArrayList<PlaylistSummary>(raw.size)
        for (element in raw) {
            val obj = element as? JsonObject ?: continue
            val id = obj.stringOrNull("id")?.takeIf { it.isNotBlank() } ?: continue
            items += PlaylistSummary(
                id = "$ID_PREFIX$id",
                name = TextKit.decodeName(obj.stringOrNull("name") ?: ""),
                author = TextKit.decodeName(obj.objectOrNull("creator")?.stringOrNull("nickname") ?: ""),
                img = obj.stringOrNull("coverImgUrl") ?: "",
                total = obj.intOrNull("trackCount") ?: 0,
                playCount = obj.longOrNull("playCount") ?: 0L,
                desc = TextKit.decodeName(obj.stringOrNull("description") ?: ""),
                source = ID,
            )
        }
        return items
    }

    override suspend fun songList(id: String, page: Int): ProviderResult<List<MusicMetadata>> {
        val detail = playlistDetail(id, page)
        val data = detail.data
        return if (data != null) {
            ProviderResult(data.tracks, null)
        } else {
            ProviderResult(null, detail.error ?: MetadataError.NoResult)
        }
    }

    override suspend fun playlistDetail(id: String, page: Int): ProviderResult<PlaylistDetail> {
        val playlistId = normalizeId(id)
            ?: return ProviderResult(null, MetadataError.Unsupported)
        return loadJson(
            fetch = {
                http.post(
                    PLAYLIST_DETAIL_URL,
                    form("id" to playlistId, "n" to SONG_LIMIT.toString()),
                    HEADERS,
                    FORM,
                )
            },
            parse = { body -> parsePlaylistDetail(body, id) },
        )
    }

    /** 只认数字 id 或 `wy__<数字>`；网页链接里的 `id=` 也收。 */
    private fun normalizeId(raw: String): String? {
        val id = raw.trim().removePrefix(ID_PREFIX)
        Regex("[?&]id=(\\d+)").find(id)?.let { return it.groupValues[1] }
        return id.takeWhile { it.isDigit() }.takeIf { it.isNotEmpty() }
    }

    private fun parsePlaylistDetail(body: String, requestedId: String): PlaylistDetail? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 200) return null
        val playlist = root.objectOrNull("playlist") ?: return null
        val raw = playlist.arrayOrNull("tracks") ?: return null
        val tracks = raw.mapNotNull { element -> (element as? JsonObject)?.let(::mapTrack) }
        val summary = PlaylistSummary(
            id = requestedId,
            name = TextKit.decodeName(playlist.stringOrNull("name") ?: ""),
            author = TextKit.decodeName(playlist.objectOrNull("creator")?.stringOrNull("nickname") ?: ""),
            img = playlist.stringOrNull("coverImgUrl") ?: "",
            total = playlist.intOrNull("trackCount") ?: tracks.size,
            playCount = playlist.longOrNull("playCount") ?: 0L,
            desc = TextKit.decodeName(playlist.stringOrNull("description") ?: ""),
            source = ID,
        )
        return PlaylistDetail(summary, tracks)
    }

    // ---- 曲目映射 ----

    private fun mapTrack(obj: JsonObject): MusicMetadata? {
        val songmid = obj.stringOrNull("id")?.takeIf { it.isNotBlank() } ?: return null
        val pc = obj.objectOrNull("pc")
        val name = TextKit.decodeName(
            obj.stringOrNull("name")?.takeIf { it.isNotBlank() } ?: pc?.stringOrNull("sn") ?: "",
        )
        if (name.isBlank()) return null

        val album = obj.objectOrNull("al")
        val singers = obj.arrayOrNull("ar")
        val singer = if (singers != null) {
            TextKit.decodeName(
                singers.mapNotNull { element ->
                    (element as? JsonObject)?.stringOrNull("name")?.takeIf { it.isNotBlank() }
                }.joinToString("、"),
            )
        } else {
            TextKit.decodeName(pc?.stringOrNull("ar") ?: "")
        }
        val albumName = TextKit.decodeName(
            album?.stringOrNull("name") ?: pc?.stringOrNull("alb") ?: "",
        )

        val types = ArrayList<MusicType>(4)
        addType(types, obj.objectOrNull("l")?.longOrNull("size"), "128k")
        addType(types, obj.objectOrNull("h")?.longOrNull("size"), "320k")
        addType(types, obj.objectOrNull("sq")?.longOrNull("size"), "flac")
        addType(types, obj.objectOrNull("hr")?.longOrNull("size"), "flac24bit")

        return MusicMetadata(
            source = ID,
            songmid = songmid,
            name = name,
            singer = singer,
            albumName = albumName,
            albumId = album?.stringOrNull("id")?.takeIf { it.isNotBlank() },
            intervalSec = obj.longOrNull("dt")?.div(1000L)?.takeIf { it > 0 },
            img = album?.stringOrNull("picUrl") ?: "",
            types = types,
            headers = HEADERS,
        )
    }

    private fun addType(types: MutableList<MusicType>, bytes: Long?, type: String) {
        if (bytes != null && bytes > 0L) types += MusicType(type, TextKit.sizeText(bytes))
    }

    // ---- 歌词 ----

    override suspend fun lyric(item: MusicMetadata): ProviderResult<LyricText> {
        val songmid = item.songmid.trim()
        if (songmid.isEmpty()) return ProviderResult(null, MetadataError.NoResult)
        return loadJson(
            fetch = {
                http.get(
                    "$LYRIC_URL?id=$songmid&lv=-1&tv=-1&rv=-1",
                    HEADERS,
                )
            },
            parse = ::parseLyric,
        )
    }

    private fun parseLyric(body: String): LyricText? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 200) return null
        val lyric = root.objectOrNull("lrc")?.stringOrNull("lyric")?.takeIf { it.isNotBlank() }
            ?: return null
        val trans = root.objectOrNull("tlyric")?.stringOrNull("lyric")
            ?.takeIf { it.isNotBlank() }
        return LyricText(
            lyric = fixTimeLabel(lyric),
            tlyric = trans?.let(::fixTimeLabel),
        )
    }

    /** lx `wy/lyric.js fixTimeLabel`：`[mm:ss:SS]` → `[mm:ss.SS]`。 */
    private fun fixTimeLabel(lrc: String): String =
        lrc.replace(TIME_LABEL) { match ->
            "[${match.groupValues[1]}.${match.groupValues[2]}]"
        }

    // ---- 封面 ----

    override suspend fun pic(item: MusicMetadata): ProviderResult<String> {
        if (item.img.startsWith("http")) return ProviderResult(item.img, null)
        val songmid = item.songmid.trim()
        if (songmid.isEmpty()) return ProviderResult(null, MetadataError.NoResult)
        return loadJson(
            fetch = { http.get("$SONG_DETAIL_URL?ids=${TextKit.encodeQuery("[$songmid]")}", HEADERS) },
            parse = { body ->
                val root = json.parseToJsonElement(body).jsonObject
                if (root.intOrNull("code") != 200) {
                    null
                } else {
                    root.arrayOrNull("songs")
                        ?.firstOrNull()
                        ?.let { it as? JsonObject }
                        ?.objectOrNull("al")
                        ?.stringOrNull("picUrl")
                        ?.takeIf { it.isNotBlank() }
                }
            },
        )
    }

    // ---- 排行榜 ----

    override suspend fun toplists(): ProviderResult<List<ToplistSummary>> {
        val result = loadJson(fetch = { http.get(TOPLIST_URL, HEADERS) }, parse = ::parseBoards)
        val live = result.data
        if (!live.isNullOrEmpty()) return ProviderResult(live, null)
        return ProviderResult(STATIC_BOARDS, null)
    }

    private fun parseBoards(body: String): List<ToplistSummary>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 200) return null
        val raw = root.arrayOrNull("list") ?: return null
        val items = ArrayList<ToplistSummary>(raw.size)
        for (element in raw) {
            val board = element as? JsonObject ?: continue
            val rankid = board.stringOrNull("id")?.takeIf { it.isNotBlank() } ?: continue
            val name = TextKit.decodeName(board.stringOrNull("name") ?: "")
            if (name.isBlank()) continue
            val cover = (board.stringOrNull("coverImgUrl")
                ?: board.stringOrNull("coverImageUrl")
                ?: board.stringOrNull("iconImageUrl"))
                ?.takeIf { it.isNotBlank() }
            val update = board.stringOrNull("updateFrequency")?.takeIf { it.isNotBlank() }
            items += ToplistSummary(
                id = "$ID_PREFIX$rankid",
                name = name,
                cover = cover,
                updateInfo = update,
            )
        }
        return items
    }

    override suspend fun toplistSongs(id: String, page: Int): ProviderResult<List<MusicMetadata>> =
        songList(id, page)

    private fun form(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (key, value) ->
            "${TextKit.encodeQuery(key)}=${TextKit.encodeQuery(value)}"
        }

    private fun pageCount(total: Int, limit: Int): Int =
        if (total <= 0) 0 else (total + limit - 1) / limit

    companion object {
        const val ID: String = "wy"

        private const val ID_PREFIX = "wy__"
        private const val PAGE_SIZE = 30
        private const val RECOMMEND_PAGE = 30
        private const val SONG_LIMIT = 1000

        private const val CLOUDSEARCH_URL = "https://music.163.com/api/cloudsearch/pc"
        private const val PLAYLIST_LIST_URL = "https://music.163.com/api/playlist/list"
        private const val PLAYLIST_DETAIL_URL = "https://music.163.com/api/v6/playlist/detail"
        private const val LYRIC_URL = "https://music.163.com/api/song/lyric"
        private const val SONG_DETAIL_URL = "https://music.163.com/api/song/detail"
        private const val TOPLIST_URL = "https://music.163.com/api/toplist"

        private val TIME_LABEL = Regex("\\[(\\d{2}:\\d{2}):(\\d{2})]")

        private val HEADERS: Map<String, String> = mapOf(
            "User-Agent" to (
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                ),
            "Referer" to "https://music.163.com/",
            "Origin" to "https://music.163.com",
        )

        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** 榜单目录兜底（lx `wy/leaderboard.js topList` 的常用条目）。 */
        private val STATIC_BOARDS: List<ToplistSummary> = listOf(
            board(19723756, "飙升榜"),
            board(3779629, "新歌榜"),
            board(2884035, "原创榜"),
            board(3778678, "热歌榜"),
            board(991319590, "说唱榜"),
            board(71384707, "古典榜"),
            board(1978921795, "电音榜"),
            board(71385702, "ACG榜"),
            board(745956260, "韩语榜"),
            board(180106, "UK排行榜周榜"),
            board(60198, "美国Billboard榜"),
            board(3812895, "Beatport全球电子舞曲榜"),
            board(60131, "日本Oricon榜"),
            board(5059644681, "日语榜"),
            board(5059633707, "摇滚榜"),
            board(5059642708, "国风榜"),
            board(5059661515, "民谣榜"),
            board(6723173524, "网络热歌榜"),
            board(7785066739, "黑胶VIP热歌榜"),
        )

        private fun board(rankid: Long, name: String) =
            ToplistSummary(id = "$ID_PREFIX$rankid", name = name)
    }
}
