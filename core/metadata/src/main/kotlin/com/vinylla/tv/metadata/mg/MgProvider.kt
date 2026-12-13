package com.vinylla.tv.metadata.mg

import com.vinylla.tv.metadata.LyricText
import com.vinylla.tv.metadata.MusicProvider
import com.vinylla.tv.metadata.SearchPage
import com.vinylla.tv.metadata.ToplistSummary
import com.vinylla.tv.metadata.http.ProviderHttp
import com.vinylla.tv.metadata.http.ProviderHttp.Companion.FORM
import com.vinylla.tv.metadata.http.TextKit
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * 咪咕 provider。照 lx `mg` 目录下的实现抄：
 * - 搜索：`jadeite.migu.cn/music_search/v3/search/searchAll`（**MD5 签名头**，lx `createSignature` 原样）
 * - 推荐歌单：`app.c.nf.migu.cn/pc/bmw/page-data/playlist-square-recommend`
 * - 歌单曲目/信息：`MIGUM3.0/resource/playlist/song/v2.0` + `resource/playlist/v2.0`
 * - 歌词：`MusicMetadata.lrcUrl`（搜索/歌单已带）直接取；没带再查 `resourceinfo.do`。
 *   MRC（加密歌词）本期不解，只有 `mrcUrl` 的曲目返回空歌词。
 * - 封面：`albumImgs[0].img`（列表已带）或 `resourceinfo.do`
 * - 榜单：`pc/bmw/rank/rank-index/v1.0` + `querycontentbyId.do`
 *
 * 已知限制：
 * - 榜单 `needAll=0` 单次最多 50 条（接口固定），不分页；
 * - `copyrightId` 必须带出来，咪咕取址脚本依赖它；
 * - 搜索 `sign` 里的 deviceId/signatureMd5 是 lx 内置常量，不是密钥。
 */
class MgProvider(
    private val http: ProviderHttp = com.vinylla.tv.metadata.http.OkHttpProviderHttp(),
) : MusicProvider {

    override val id: String get() = ID

    override val displayName: String get() = "咪咕"

    override suspend fun search(keyword: String, page: Int): ProviderResult<SearchPage> {
        val p = page.coerceAtLeast(1)
        val time = System.currentTimeMillis().toString()
        val sign = TextKit.md5Hex("$keyword$SIGN_MD5$APP_KEY$DEVICE_ID$time")
        val headers = SEARCH_HEADERS + mapOf(
            "deviceId" to DEVICE_ID,
            "timestamp" to time,
            "sign" to sign,
        )
        return loadJson(
            fetch = { http.get(buildSearchUrl(keyword, p), headers) },
            parse = { body -> parseSearch(body, PAGE_SIZE) },
        )
    }

    private fun buildSearchUrl(keyword: String, page: Int): String =
        SEARCH_URL +
            "?isCorrect=0&isCopyright=1" +
            "&searchSwitch=%7B%22song%22%3A1%2C%22album%22%3A0%2C%22singer%22%3A0" +
            "%2C%22tagSong%22%3A1%2C%22mvSong%22%3A0%2C%22bestShow%22%3A1" +
            "%2C%22songlist%22%3A0%2C%22lyricSong%22%3A0%7D" +
            "&pageSize=$PAGE_SIZE&text=${TextKit.encodeQuery(keyword)}&pageNo=$page&sort=0&sid=USS"

    private fun parseSearch(body: String, limit: Int): SearchPage? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.stringOrNull("code") != SUCCESS_CODE) return null
        val data = root.objectOrNull("songResultData") ?: return null
        val groups = data.arrayOrNull("resultList") ?: return null

        val items = ArrayList<MusicMetadata>(groups.size)
        for (group in groups) {
            val list = group as? JsonArray ?: continue
            for (element in list) {
                (element as? JsonObject)?.let { mapTrack(it)?.let(items::add) }
            }
        }
        val total = data.stringOrNull("totalCount")?.toIntOrNull() ?: items.size
        return SearchPage(items, total, pageCount(total, limit), limit)
    }

    // ---- 歌单 ----

    override suspend fun recommendPlaylists(
        order: String,
        page: Int,
    ): ProviderResult<List<PlaylistSummary>> {
        val p = page.coerceAtLeast(1)
        return loadJson(
            fetch = {
                http.get(
                    "$RECOMMEND_URL?templateVersion=2&pageNo=$p",
                    PAGE_HEADERS,
                )
            },
            parse = ::parseRecommend,
        )
    }

    private fun parseRecommend(body: String): List<PlaylistSummary>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.stringOrNull("code") != SUCCESS_CODE) return null
        val data = root.objectOrNull("data") ?: return null
        val items = ArrayList<PlaylistSummary>()
        val seen = HashSet<String>()
        collectPlaylists(data, items, seen)
        return items
    }

    /** 推荐页是嵌套栏目，递归找 `mgmusic://song-list-info?id=<数字>` 的卡片。 */
    private fun collectPlaylists(
        element: JsonElement,
        out: MutableList<PlaylistSummary>,
        seen: MutableSet<String>,
    ) {
        when (element) {
            is JsonArray -> element.forEach { collectPlaylists(it, out, seen) }
            is JsonObject -> {
                val action = element.stringOrNull("action").orEmpty()
                val id = PLAYLIST_ACTION.find(action)?.groupValues?.get(1)
                if (id != null) {
                    if (seen.add(id)) {
                        val log = element.objectOrNull("logEvent")
                        out += PlaylistSummary(
                            id = "$ID_PREFIX$id",
                            name = TextKit.decodeName(
                                log?.stringOrNull("contentName")
                                    ?: element.stringOrNull("txt")
                                    ?: "",
                            ),
                            author = "",
                            img = resolveImg(element.stringOrNull("img")) ?: "",
                            total = 0,
                            playCount = 0L,
                            desc = "",
                            source = ID,
                        )
                    }
                } else {
                    element.values.forEach { collectPlaylists(it, out, seen) }
                }
            }
            else -> Unit
        }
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
        val p = page.coerceAtLeast(1)
        val songs = loadJson(
            fetch = {
                http.get(
                    "$PLAYLIST_SONGS_URL?pageNo=$p&pageSize=$SONG_LIMIT&playlistId=$playlistId",
                    PAGE_HEADERS,
                )
            },
            parse = ::parsePlaylistSongs,
        )
        val tracks = songs.data ?: return ProviderResult(null, songs.error)

        val info = loadJson(
            fetch = { http.get("$PLAYLIST_INFO_URL?playlistId=$playlistId", PAGE_HEADERS) },
            parse = ::parsePlaylistInfo,
        ).data

        return ProviderResult(
            PlaylistDetail(
                summary = PlaylistSummary(
                    id = id,
                    name = info?.stringOrNull("title") ?: "",
                    author = info?.stringOrNull("ownerName") ?: "",
                    img = info?.objectOrNull("imgItem")?.stringOrNull("img") ?: "",
                    total = info?.intOrNull("musicNum") ?: tracks.size,
                    playCount = info?.objectOrNull("opNumItem")?.longOrNull("playNum") ?: 0L,
                    desc = info?.stringOrNull("summary") ?: "",
                    source = ID,
                ),
                tracks = tracks,
            ),
            null,
        )
    }

    private fun normalizeId(raw: String): String? {
        val id = raw.trim().removePrefix(ID_PREFIX)
        Regex("[?&](?:playlistId|id)=(\\d+)").find(id)?.let { return it.groupValues[1] }
        return id.takeWhile { it.isDigit() }.takeIf { it.isNotEmpty() }
    }

    private fun parsePlaylistSongs(body: String): List<MusicMetadata>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.stringOrNull("code") != SUCCESS_CODE) return null
        val data = root.objectOrNull("data") ?: return null
        val raw = data.arrayOrNull("songList") ?: return null
        return raw.mapNotNull { element -> (element as? JsonObject)?.let(::mapTrack) }
    }

    private fun parsePlaylistInfo(body: String): JsonObject? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.stringOrNull("code") != SUCCESS_CODE) return null
        return root.objectOrNull("data")
    }

    // ---- 曲目映射 ----

    private fun mapTrack(obj: JsonObject): MusicMetadata? {
        val songmid = obj.stringOrNull("songId")?.takeIf { it.isNotBlank() } ?: return null
        val name = TextKit.decodeName(
            obj.stringOrNull("songName")?.takeIf { it.isNotBlank() }
                ?: obj.stringOrNull("name").orEmpty(),
        )
        if (name.isBlank()) return null

        val types = ArrayList<MusicType>(4)
        val formats = obj.arrayOrNull("audioFormats") ?: obj.arrayOrNull("newRateFormats")
        if (formats != null) {
            for (element in formats) {
                val format = element as? JsonObject ?: continue
                val type = when (format.stringOrNull("formatType")) {
                    "PQ" -> "128k"
                    "HQ" -> "320k"
                    "SQ" -> "flac"
                    "ZQ", "ZQ24" -> "flac24bit"
                    else -> null
                } ?: continue
                val bytes = format.longOrNull("asize") ?: format.longOrNull("isize")
                    ?: format.longOrNull("size") ?: 0L
                if (types.none { it.type == type }) {
                    types += MusicType(type, TextKit.sizeText(bytes))
                }
            }
        }

        return MusicMetadata(
            source = ID,
            songmid = songmid,
            name = name,
            singer = singerOf(obj),
            albumName = TextKit.decodeName(
                obj.stringOrNull("album") ?: obj.stringOrNull("albumName") ?: "",
            ),
            albumId = obj.stringOrNull("albumId")?.takeIf { it.isNotBlank() },
            intervalSec = intervalSecOf(obj),
            img = imageOf(obj),
            types = types,
            copyrightId = obj.stringOrNull("copyrightId")?.takeIf { it.isNotBlank() },
            lrcUrl = obj.stringOrNull("lrcUrl")?.takeIf { it.isNotBlank() },
            headers = PAGE_HEADERS,
        )
    }

    private fun singerOf(obj: JsonObject): String {
        val list = obj.arrayOrNull("singerList") ?: obj.arrayOrNull("artists")
        if (list != null) {
            val names = list.mapNotNull { element ->
                (element as? JsonObject)?.stringOrNull("name")?.takeIf { it.isNotBlank() }
            }
            if (names.isNotEmpty()) return TextKit.decodeName(names.joinToString("、"))
        }
        return TextKit.decodeName(obj.stringOrNull("singer") ?: "")
    }

    /** `length` 是 `mm:ss`（榜单）；搜索用 `duration` 秒。 */
    private fun intervalSecOf(obj: JsonObject): Long? {
        val length = obj.stringOrNull("length")
        if (length != null) {
            val match = LENGTH.find(length)
            if (match != null) {
                return match.groupValues[1].toLong() * 60 + match.groupValues[2].toLong()
            }
        }
        val duration = obj.longOrNull("duration") ?: return null
        return (if (duration >= 10_000L) duration / 1000L else duration).takeIf { it > 0 }
    }

    private fun imageOf(obj: JsonObject): String {
        resolveImg(obj.stringOrNull("img3"))?.let { return it }
        resolveImg(obj.stringOrNull("img2"))?.let { return it }
        resolveImg(obj.stringOrNull("img1"))?.let { return it }
        val albumImgs = obj.arrayOrNull("albumImgs")
        val albumImg = albumImgs?.firstOrNull()?.let { (it as? JsonObject)?.stringOrNull("img") }
        return resolveImg(albumImg) ?: ""
    }

    private fun resolveImg(raw: String?): String? {
        val img = raw?.takeIf { it.isNotBlank() } ?: return null
        return if (img.startsWith("http")) img else "$IMG_BASE$img"
    }

    // ---- 歌词 / 封面 ----

    override suspend fun lyric(item: MusicMetadata): ProviderResult<LyricText> =
        withContext(Dispatchers.IO) {
            val directLrc = item.lrcUrl?.takeIf { it.isNotBlank() }
            val resource = if (directLrc == null) resolveResource(item.copyrightId) else null
            val lrcUrl = directLrc ?: resource?.lrcUrl
            val mrcUrl = resource?.mrcUrl
            try {
                when {
                    lrcUrl != null -> {
                        val text = http.get(lrcUrl, PAGE_HEADERS)
                        if (text.isBlank()) {
                            ProviderResult(null, MetadataError.NoResult)
                        } else {
                            ProviderResult(LyricText(text), null)
                        }
                    }
                    mrcUrl != null -> {
                        val hex = http.get(mrcUrl, PAGE_HEADERS)
                        val lrc = MgMrc.parseToLrc(MgMrc.decrypt(hex))
                        if (lrc.isBlank()) {
                            ProviderResult(null, MetadataError.NoResult)
                        } else {
                            ProviderResult(LyricText(lrc), null)
                        }
                    }
                    else -> ProviderResult(null, MetadataError.NoResult)
                }
            } catch (e: SocketTimeoutException) {
                ProviderResult(null, MetadataError.Timeout)
            } catch (e: IOException) {
                ProviderResult(null, MetadataError.Network(e.message ?: e.toString()))
            } catch (e: Exception) {
                ProviderResult(null, MetadataError.ScriptError(-1, e.message ?: e.toString()))
            }
        }

    /** 咪咕资源详情里的歌词地址（LRC 优先，MRC 次选）。 */
    private data class ResourceLyrics(val lrcUrl: String?, val mrcUrl: String?)

    private suspend fun resolveResource(copyrightId: String?): ResourceLyrics? {
        if (copyrightId.isNullOrBlank()) return null
        return try {
            val body = http.post(
                RESOURCE_INFO_URL,
                "resourceId=${TextKit.encodeQuery(copyrightId)}",
                PAGE_HEADERS,
                FORM,
            )
            val root = json.parseToJsonElement(body).jsonObject
            if (root.stringOrNull("code") != SUCCESS_CODE) {
                null
            } else {
                val resource = root.objectOrNull("data")?.arrayOrNull("resource")?.firstOrNull()
                    as? JsonObject
                if (resource == null) {
                    null
                } else {
                    ResourceLyrics(
                        lrcUrl = resource.stringOrNull("lrcUrl")?.takeIf { it.isNotBlank() },
                        mrcUrl = resource.stringOrNull("mrcUrl")?.takeIf { it.isNotBlank() },
                    )
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun pic(item: MusicMetadata): ProviderResult<String> {
        if (item.img.startsWith("http")) return ProviderResult(item.img, null)
        val copyrightId = item.copyrightId?.takeIf { it.isNotBlank() }
            ?: return ProviderResult(null, MetadataError.NoResult)
        return loadJson(
            fetch = {
                http.post(
                    RESOURCE_INFO_URL,
                    "resourceId=${TextKit.encodeQuery(copyrightId)}",
                    PAGE_HEADERS,
                    FORM,
                )
            },
            parse = { body ->
                val root = json.parseToJsonElement(body).jsonObject
                if (root.stringOrNull("code") != SUCCESS_CODE) {
                    null
                } else {
                    val resource = root.objectOrNull("data")?.arrayOrNull("resource")
                        ?.firstOrNull() as? JsonObject
                    val img = resource?.arrayOrNull("albumImgs")
                        ?.firstOrNull()
                        ?.let { (it as? JsonObject)?.stringOrNull("img") }
                    resolveImg(img)
                }
            },
        )
    }

    // ---- 排行榜 ----

    override suspend fun toplists(): ProviderResult<List<ToplistSummary>> {
        val result = loadJson(
            fetch = { http.get(RANK_INDEX_URL, PAGE_HEADERS) },
            parse = ::parseBoards,
        )
        val live = result.data
        if (!live.isNullOrEmpty()) return ProviderResult(live, null)
        return ProviderResult(STATIC_BOARDS, null)
    }

    private fun parseBoards(body: String): List<ToplistSummary>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.stringOrNull("code") != SUCCESS_CODE) return null
        val data = root.objectOrNull("data") ?: return null
        val items = ArrayList<ToplistSummary>()
        val seen = HashSet<String>()
        collectBoards(data, items, seen)
        return items
    }

    private fun collectBoards(
        element: JsonElement,
        out: MutableList<ToplistSummary>,
        seen: MutableSet<String>,
    ) {
        when (element) {
            is JsonArray -> element.forEach { collectBoards(it, out, seen) }
            is JsonObject -> {
                val rankId = element.stringOrNull("rankId")
                val rankName = element.stringOrNull("rankName")
                if (!rankId.isNullOrBlank() && !rankName.isNullOrBlank()) {
                    if (seen.add(rankId)) {
                        out += ToplistSummary(
                            id = "$ID_PREFIX$rankId",
                            name = TextKit.decodeName(rankName),
                            cover = resolveImg(element.stringOrNull("imageUrl")),
                        )
                    }
                } else {
                    element.values.forEach { collectBoards(it, out, seen) }
                }
            }
            else -> Unit
        }
    }

    override suspend fun toplistSongs(id: String, page: Int): ProviderResult<List<MusicMetadata>> {
        val rankId = normalizeId(id)
            ?: return ProviderResult(null, MetadataError.Unsupported)
        return loadJson(
            fetch = {
                http.get(
                    "$RANK_CONTENT_URL?columnId=$rankId&needAll=0",
                    PAGE_HEADERS,
                )
            },
            parse = ::parseRankSongs,
        )
    }

    private fun parseRankSongs(body: String): List<MusicMetadata>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.stringOrNull("code") != SUCCESS_CODE) return null
        val column = root.objectOrNull("columnInfo") ?: return null
        val contents = column.arrayOrNull("contents") ?: return null
        val items = ArrayList<MusicMetadata>(contents.size)
        for (element in contents) {
            val objectInfo = (element as? JsonObject)?.objectOrNull("objectInfo") ?: continue
            mapTrack(objectInfo)?.let(items::add)
        }
        return items
    }

    private fun pageCount(total: Int, limit: Int): Int =
        if (total <= 0) 0 else (total + limit - 1) / limit

    companion object {
        const val ID: String = "mg"

        private const val ID_PREFIX = "mg__"
        private const val PAGE_SIZE = 20
        private const val SONG_LIMIT = 1000
        private const val SUCCESS_CODE = "000000"

        /** lx `mg/musicSearch.js createSignature` 的常量（不是账号密钥）。 */
        private const val DEVICE_ID = "963B7AA0D21511ED807EE5846EC87D20"
        private const val SIGN_MD5 = "6cdc72a439cef99a3418d2a78aa28c73"
        private const val APP_KEY = "yyapp2d16148780a1dcc7408e06336b98cfd50"

        private const val SEARCH_URL = "https://jadeite.migu.cn/music_search/v3/search/searchAll"
        private const val RECOMMEND_URL =
            "https://app.c.nf.migu.cn/pc/bmw/page-data/playlist-square-recommend/v1.0"
        private const val PLAYLIST_SONGS_URL =
            "https://app.c.nf.migu.cn/MIGUM3.0/resource/playlist/song/v2.0"
        private const val PLAYLIST_INFO_URL =
            "https://c.musicapp.migu.cn/MIGUM3.0/resource/playlist/v2.0"
        private const val RESOURCE_INFO_URL =
            "https://c.musicapp.migu.cn/MIGUM2.0/v1.0/content/resourceinfo.do?resourceType=2"
        private const val RANK_INDEX_URL =
            "https://app.c.nf.migu.cn/pc/bmw/rank/rank-index/v1.0"
        private const val RANK_CONTENT_URL =
            "https://app.c.nf.migu.cn/MIGUM2.0/v1.0/content/querycontentbyId.do"

        private const val IMG_BASE = "http://d.musicapp.migu.cn"

        private val PLAYLIST_ACTION = Regex("song-list-info\\?id=(\\d+)")
        private val LENGTH = Regex("^(\\d{1,2}):(\\d{2})$")

        private val SEARCH_HEADERS: Map<String, String> = mapOf(
            "uiVersion" to "A_music_3.6.1",
            "channel" to "0146921",
            "User-Agent" to (
                "Mozilla/5.0 (Linux; U; Android 11.0.0; zh-cn; MI 11 Build/OPR1.170623.032) " +
                    "AppleWebKit/534.30 (KHTML, like Gecko) Version/4.0 Mobile Safari/534.30"
                ),
            "Referer" to "https://app.c.nf.migu.cn/",
        )

        private val PAGE_HEADERS: Map<String, String> = mapOf(
            "User-Agent" to (
                "Mozilla/5.0 (iPhone; CPU iPhone OS 13_2_3 like Mac OS X) " +
                    "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/13.0.3 " +
                    "Mobile/15E148 Safari/604.1"
                ),
            "Referer" to "https://m.music.migu.cn/",
            "channel" to "0146921",
        )

        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** 榜单目录兜底（lx `mg/leaderboard.js boardList`）。 */
        private val STATIC_BOARDS: List<ToplistSummary> = listOf(
            board("27553319", "新歌榜"),
            board("27186466", "热歌榜"),
            board("27553408", "原创榜"),
            board("75959118", "音乐风向榜"),
            board("76557036", "彩铃分贝榜"),
            board("76557745", "会员臻爱榜"),
            board("23189800", "港台榜"),
            board("23189399", "内地榜"),
            board("19190036", "欧美榜"),
            board("83176390", "国风金曲榜"),
        )

        private fun board(rankid: String, name: String) =
            ToplistSummary(id = "$ID_PREFIX$rankid", name = name)
    }
}
