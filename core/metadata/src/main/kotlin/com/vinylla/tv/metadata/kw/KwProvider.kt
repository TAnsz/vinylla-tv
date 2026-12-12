package com.vinylla.tv.metadata.kw

import com.vinylla.tv.metadata.LyricText
import com.vinylla.tv.metadata.MusicProvider
import com.vinylla.tv.metadata.SearchPage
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 酷我音乐 provider。照抄 lx-music-mobile `kw/musicSearch.js` 的搜索接口
 * 与 `kw/songList.js` 的 `getListDetail`（歌单内的歌，走 nplserver `getlistinfo`）。
 * 本阶段只实现 [search] 与 [songList]，[lyric]、[pic] 返回 [MetadataError.Unsupported]。
 */
class KwProvider : MusicProvider {

    override val id: String get() = ID
    override val displayName: String get() = "酷我"

    override suspend fun search(keyword: String, page: Int): ProviderResult<SearchPage> =
        withContext(Dispatchers.IO) {
            val url = buildSearchUrl(keyword, page)
            var error: MetadataError = MetadataError.NoResult
            for (attempt in 1..MAX_ATTEMPTS) {
                try {
                    val body = fetch(url)
                    if (body.isBlank()) continue
                    val parsed = parseSearch(body)
                    if (parsed != null) return@withContext ProviderResult(parsed, null)
                } catch (e: SocketTimeoutException) {
                    error = MetadataError.Timeout
                } catch (e: IOException) {
                    error = MetadataError.Network(e.message ?: e.toString())
                } catch (e: Exception) {
                    error = MetadataError.ScriptError(-1, e.message ?: e.toString())
                }
            }
            ProviderResult(null, error)
        }

    override suspend fun songList(id: String, page: Int): ProviderResult<List<MusicMetadata>> =
        withContext(Dispatchers.IO) {
            // lx 的 songList.js:377-396 有 5 条路由分支，本期只做 nplserver 这条：
            // 纯数字 id 与 `digest-8__<id>`（取 `__` 后段）。bodian / digest-5 / digest-13 / 其他一律 Unsupported。
            val pid = normalizeSongListId(id)
                ?: return@withContext ProviderResult(null, MetadataError.Unsupported)
            val url = buildSongListUrl(pid, page)
            var error: MetadataError = MetadataError.NoResult
            for (attempt in 1..MAX_ATTEMPTS) {
                try {
                    val body = fetch(url)
                    if (body.isBlank()) continue
                    val parsed = parseSongList(body)
                    if (parsed != null) return@withContext ProviderResult(parsed, null)
                } catch (e: SocketTimeoutException) {
                    error = MetadataError.Timeout
                } catch (e: IOException) {
                    error = MetadataError.Network(e.message ?: e.toString())
                } catch (e: Exception) {
                    error = MetadataError.ScriptError(-1, e.message ?: e.toString())
                }
            }
            ProviderResult(null, error)
        }

    /**
     * 歌单详情：与 [songList] 同一条接口，但把歌单自身的元信息也解析出来
     * （`title` / `pic` / `info` / `uname` / `playnum`，见 lx `getListDetailDigest8`）。
     */
    override suspend fun playlistDetail(
        id: String,
        page: Int,
    ): ProviderResult<PlaylistDetail> = withContext(Dispatchers.IO) {
        val pid = normalizeSongListId(id)
            ?: return@withContext ProviderResult(null, MetadataError.Unsupported)
        val url = buildSongListUrl(pid, page)
        var error: MetadataError = MetadataError.NoResult
        for (attempt in 1..MAX_ATTEMPTS) {
            try {
                val body = fetch(url)
                if (body.isBlank()) continue
                val parsed = parsePlaylistDetail(body, id)
                if (parsed != null) return@withContext ProviderResult(parsed, null)
            } catch (e: SocketTimeoutException) {
                error = MetadataError.Timeout
            } catch (e: IOException) {
                error = MetadataError.Network(e.message ?: e.toString())
            } catch (e: Exception) {
                error = MetadataError.ScriptError(-1, e.message ?: e.toString())
            }
        }
        ProviderResult(null, error)
    }

    override suspend fun lyric(item: MusicMetadata): ProviderResult<LyricText> =
        ProviderResult(null, MetadataError.Unsupported)

    /**
     * 推荐歌单：照 lx `kw/songList.js` 的 `getListUrl`（无 tagId 分支）。
     *
     * 返回的 `id` 是 `digest-<digest>__<id>`，正好是 [songList] 支持的形态，
     * 所以首页点歌单能直接进详情。
     */
    override suspend fun recommendPlaylists(
        order: String,
        page: Int,
    ): ProviderResult<List<PlaylistSummary>> = withContext(Dispatchers.IO) {
        val sort = if (order == "new") "new" else "hot"
        val url = "$RECOMMEND_URL&pn=${page.coerceAtLeast(1)}&rn=$RECOMMEND_RN&order=$sort"
        var error: MetadataError = MetadataError.NoResult
        for (attempt in 1..MAX_ATTEMPTS) {
            try {
                val body = fetch(url)
                if (body.isBlank()) continue
                val parsed = parseRecommend(body)
                if (parsed != null) return@withContext ProviderResult(parsed, null)
            } catch (e: SocketTimeoutException) {
                error = MetadataError.Timeout
            } catch (e: IOException) {
                error = MetadataError.Network(e.message ?: e.toString())
            } catch (e: Exception) {
                error = MetadataError.ScriptError(-1, e.message ?: e.toString())
            }
        }
        ProviderResult(null, error)
    }

    /**
     * 封面：照 lx `kw/pic.js`，接口直接返回图片 URL 文本（不是 JSON）。
     * 非 http 开头视为没有封面。
     */
    override suspend fun pic(item: MusicMetadata): ProviderResult<String> =
        withContext(Dispatchers.IO) {
            if (item.songmid.isBlank()) return@withContext ProviderResult(null, MetadataError.NoResult)
            val url = "$PIC_URL&rid=${item.songmid}"
            try {
                val body = fetch(url).trim()
                if (body.startsWith("http")) {
                    ProviderResult(body, null)
                } else {
                    ProviderResult(null, MetadataError.NoResult)
                }
            } catch (e: SocketTimeoutException) {
                ProviderResult(null, MetadataError.Timeout)
            } catch (e: IOException) {
                ProviderResult(null, MetadataError.Network(e.message ?: e.toString()))
            } catch (e: Exception) {
                ProviderResult(null, MetadataError.ScriptError(-1, e.message ?: e.toString()))
            }
        }

    private fun buildSearchUrl(keyword: String, page: Int): String {
        val pn = (page - 1).coerceAtLeast(0)
        return SEARCH_URL +
            "?client=kt&all=" + encodeURIComponent(keyword) +
            "&pn=" + pn +
            "&rn=" + PAGE_SIZE +
            "&uid=794762570&ver=kwplayer_ar_9.2.2.1&vipver=1&show_copyright_off=1" +
            "&newver=1&ft=music&cluster=0&strategy=2012&encoding=utf8&rformat=json" +
            "&vermerge=1&mobi=1&issubtitle=1"
    }

    /** 与 JS `encodeURIComponent` 同口径：空格是 `%20`，不是 `+`。 */
    private fun encodeURIComponent(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /** 返回 nplserver 的 `pid`；不走 nplserver 的 id 形态返回 null（→ Unsupported）。 */
    private fun normalizeSongListId(raw: String): String? {
        val id = raw.trim()
        if (id.isEmpty()) return null
        if (id.contains("/bodian/")) return null
        if (id.startsWith("digest-5__") || id.startsWith("digest-13__")) return null
        if (id.startsWith("digest-8__")) {
            return id.substringAfter("__").takeWhile { it.isDigit() }.takeIf { it.isNotEmpty() }
        }
        return id.takeIf { candidate -> candidate.all { it.isDigit() } }
    }

    private fun buildSongListUrl(pid: String, page: Int): String {
        val pn = (page - 1).coerceAtLeast(0)
        return SONGLIST_URL +
            "?op=getlistinfo&pid=" + encodeURIComponent(pid) +
            "&pn=" + pn +
            "&rn=" + SONGLIST_RN +
            "&encode=utf8&keyset=pl2012&identity=kuwo&pcmp4=1" +
            "&vipver=MUSIC_9.0.5.0_W1&newver=1"
    }

    private fun fetch(url: String): String {
        val builder = Request.Builder().url(url).get()
        HEADERS.forEach { (name, value) -> builder.header(name, value) }
        httpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP " + response.code)
            return response.body?.string().orEmpty()
        }
    }

    /** 返回 null 表示按 lx 的 handleResult 口径要重试。 */
    private fun parseSearch(body: String): SearchPage? {
        val root = json.parseToJsonElement(body).jsonObject
        val total = root.stringOrNull("TOTAL")?.toIntOrNull() ?: 0
        val show = root.stringOrNull("SHOW") ?: ""
        if (total != 0 && show == "0") return null

        val abslist = root["abslist"] as? JsonArray ?: return null
        if (abslist.isEmpty()) return SearchPage(emptyList(), 0, 0, PAGE_SIZE)

        val items = ArrayList<MusicMetadata>(abslist.size)
        for (element in abslist) {
            val obj = element as? JsonObject ?: return null
            val nminfo = obj.stringOrNull("N_MINFO")
            if (nminfo.isNullOrBlank()) return null
            items += mapItem(obj, nminfo)
        }

        val allPage = if (total <= 0) 0 else (total + PAGE_SIZE - 1) / PAGE_SIZE
        return SearchPage(items, total, allPage, PAGE_SIZE)
    }

    /**
     * 歌单内的歌。lx 只在 `body.result !== 'ok'` 时重试（songList.js:175-194），
     * `musiclist` 缺失/非数组 lx 不防御，我们按 ScriptError 透出。
     */
    private fun parseSongList(body: String): List<MusicMetadata>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.stringOrNull("result") != "ok") return null

        val musiclist = root["musiclist"] as? JsonArray
            ?: throw IllegalArgumentException("musiclist missing or not an array")

        val items = ArrayList<MusicMetadata>(musiclist.size)
        for (element in musiclist) {
            val obj = element as? JsonObject
                ?: throw IllegalArgumentException("musiclist item is not an object")
            items += mapSongListItem(obj)
        }
        return items
    }

    /**
     * 歌单详情解析。`result != 'ok'` 返回 null 走重试（与 [parseSongList] 同口径）。
     *
     * 歌单信息字段照 lx `getListDetailDigest8`：`title` / `pic` / `info` /
     * `uname` / `playnum` / `total`。
     */
    private fun parsePlaylistDetail(body: String, id: String): PlaylistDetail? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.stringOrNull("result") != "ok") return null

        val musiclist = root["musiclist"] as? JsonArray
            ?: throw IllegalArgumentException("musiclist missing or not an array")

        val tracks = ArrayList<MusicMetadata>(musiclist.size)
        for (element in musiclist) {
            val obj = element as? JsonObject
                ?: throw IllegalArgumentException("musiclist item is not an object")
            tracks += mapSongListItem(obj)
        }

        val summary = PlaylistSummary(
            id = id,
            name = KwUtil.decodeName(root.stringOrNull("title") ?: ""),
            author = KwUtil.decodeName(root.stringOrNull("uname") ?: ""),
            img = root.stringOrNull("pic") ?: "",
            total = root.stringOrNull("total")?.toIntOrNull() ?: tracks.size,
            playCount = root.stringOrNull("playnum")?.toLongOrNull() ?: 0L,
            desc = root.stringOrNull("info") ?: "",
            source = ID,
        )
        return PlaylistDetail(summary, tracks)
    }

    private fun mapItem(obj: JsonObject, nminfo: String): MusicMetadata {
        val album = obj.stringOrNull("ALBUM") ?: ""
        return MusicMetadata(
            source = ID,
            songmid = (obj.stringOrNull("MUSICRID") ?: "").replace("MUSIC_", ""),
            name = KwUtil.decodeName(obj.stringOrNull("SONGNAME") ?: ""),
            singer = KwUtil.formatSinger(KwUtil.decodeName(obj.stringOrNull("ARTIST") ?: "")),
            albumName = if (album.isNotBlank()) KwUtil.decodeName(album) else "",
            albumId = obj.stringOrNull("ALBUMID")?.takeIf { it.isNotBlank() },
            intervalSec = (obj.stringOrNull("DURATION") ?: "").toLongOrNull() ?: 0L,
            img = "",
            types = parseTypes(nminfo),
            typeUrl = emptyMap(),
            hash = null,
            strMediaMid = null,
            copyrightId = null,
            lrcUrl = null,
            headers = HEADERS,
        )
    }

    /** 歌单接口字段是小写（search 是大写），`songmid` 保留 `MUSIC_` 前缀，`albumid` 不解码。 */
    private fun mapSongListItem(obj: JsonObject): MusicMetadata {
        val album = obj.stringOrNull("album") ?: ""
        return MusicMetadata(
            source = ID,
            songmid = obj.stringOrNull("id") ?: "",
            name = KwUtil.decodeName(obj.stringOrNull("name") ?: ""),
            singer = KwUtil.formatSinger(KwUtil.decodeName(obj.stringOrNull("artist") ?: "")),
            albumName = if (album.isNotBlank()) KwUtil.decodeName(album) else "",
            albumId = obj.stringOrNull("albumid")?.takeIf { it.isNotBlank() },
            intervalSec = (obj.stringOrNull("duration") ?: "").toIntOrNull()?.toLong() ?: 0L,
            img = "",
            types = parseTypes(obj.stringOrNull("N_MINFO") ?: ""),
            typeUrl = emptyMap(),
            hash = null,
            strMediaMid = null,
            copyrightId = null,
            lrcUrl = null,
            headers = HEADERS,
        )
    }

    /** `N_MINFO` 形如 `level:ff,bitrate:320,format:mp3,size:9.5M;...`；按 bitrate 定档，低音质在前。 */
    private fun parseTypes(nminfo: String): List<MusicType> {
        val types = ArrayList<MusicType>()
        for (segment in nminfo.split(";")) {
            val match = TYPE_PATTERN.find(segment) ?: continue
            val type = BITRATE_TO_TYPE[match.groupValues[2]] ?: continue
            types += MusicType(type, match.groupValues[4])
        }
        return types.reversed()
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    /**
     * 解析推荐歌单。`code != 200` 返回 null 走重试。
     *
     * 字段照 lx `filterList`：`digest` + `id` 拼成 `digest-<digest>__<id>`，
     * `img` / `uname` / `listencnt` / `total` 都是真实值。
     */
    private fun parseRecommend(body: String): List<PlaylistSummary>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.stringOrNull("code") != "200") return null
        val data = root["data"] as? JsonObject ?: return null
        val list = data["data"] as? JsonArray ?: return emptyList()

        val items = ArrayList<PlaylistSummary>(list.size)
        for (element in list) {
            val obj = element as? JsonObject ?: continue
            val id = obj.stringOrNull("id")?.takeIf { it.isNotBlank() } ?: continue
            val digest = obj.stringOrNull("digest")?.takeIf { it.isNotBlank() } ?: "8"
            items += PlaylistSummary(
                // ${digest} 明确边界：`$digest__` 会被解析成名为 digest__ 的变量。
                id = "digest-${digest}__$id",
                name = KwUtil.decodeName(obj.stringOrNull("name") ?: ""),
                author = KwUtil.decodeName(obj.stringOrNull("uname") ?: ""),
                img = obj.stringOrNull("img") ?: "",
                total = obj.stringOrNull("total")?.toIntOrNull() ?: 0,
                playCount = obj.stringOrNull("listencnt")?.toLongOrNull() ?: 0L,
                desc = obj.stringOrNull("desc") ?: "",
                source = ID,
            )
        }
        return items
    }

    companion object {
        const val ID: String = "kw"

        private const val SEARCH_URL = "http://search.kuwo.cn/r.s"
        private const val SONGLIST_URL = "http://nplserver.kuwo.cn/pl.svc"
        private const val PAGE_SIZE = 30

    /** `songList.js:11 limit_song: 1000`，歌单基本一页装完。 */
    private const val SONGLIST_RN = 1000

        /** 推荐歌单：lx `songList.js:10 limit_list: 36`。 */
        private const val RECOMMEND_RN = 36

        /** 推荐歌单（无 tagId 分支），照 lx `songList.js:34`。 */
        private const val RECOMMEND_URL =
            "http://wapi.kuwo.cn/api/pc/classify/playlist/getRcmPlayList" +
                "?loginUid=0&loginSid=0&appUid=76039576"

        /** 封面：照 lx `kw/pic.js`（返回 URL 文本，不是 JSON）。 */
        private const val PIC_URL =
            "http://artistpicserver.kuwo.cn/pic.web" +
                "?corp=kuwo&type=rid_pic&pictype=500&size=500"

        private const val MAX_ATTEMPTS = 3

        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/69.0.3497.100 Safari/537.36"

        private val HEADERS: Map<String, String> = mapOf(
            "User-Agent" to USER_AGENT,
            "Accept" to "application/json",
        )

        private val TYPE_PATTERN =
            Regex("level:(\\w+),bitrate:(\\d+),format:(\\w+),size:([\\w.]+)")

        /** bitrate → 音质档名；未知 bitrate 直接跳过（不猜档位）。 */
        private val BITRATE_TO_TYPE: Map<String, String> = mapOf(
            "4000" to "flac24bit",
            "2000" to "flac",
            "320" to "320k",
            "128" to "128k",
        )

        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        private val httpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
        }
    }
}
