package com.vinylla.tv.metadata.kw

import com.vinylla.tv.metadata.LyricText
import com.vinylla.tv.metadata.MusicProvider
import com.vinylla.tv.metadata.SearchPage
import com.vinylla.tv.metadata.ToplistSummary
import com.vinylla.tv.metadata.model.LrcParser
import com.vinylla.tv.metadata.model.LyricLine
import com.vinylla.tv.metadata.model.MetadataError
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.MusicType
import com.vinylla.tv.metadata.model.PlaylistDetail
import com.vinylla.tv.metadata.model.PlaylistSummary
import com.vinylla.tv.metadata.model.ProviderResult
import android.util.Base64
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
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.zip.Inflater

/**
 * 酷我音乐 provider。照抄 lx-music-mobile `kw/musicSearch.js` 的搜索接口
 * 与 `kw/songList.js` 的 `getListDetail`（歌单内的歌，走 nplserver `getlistinfo`）。
 * [lyric] 照抄 `kw/lyric.js` + `kw/decodeLyric.js`（gzip 后的 base64 + `yeelion` 异或）。
 * [pic] 仍是空壳，返回 [MetadataError.Unsupported]。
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
        withContext(Dispatchers.IO) {
            val songmid = item.songmid.trim()
            if (songmid.isEmpty()) return@withContext ProviderResult(null, MetadataError.NoResult)
            val url = buildLyricUrl(normalizeLyricRid(songmid))
            var error: MetadataError = MetadataError.NoResult
            for (attempt in 1..MAX_ATTEMPTS) {
                try {
                    val raw = fetchLyricBytes(url)
                    val lines = LrcParser.parse(decodeLyric(raw))
                    if (lines.isNotEmpty()) {
                        return@withContext ProviderResult(LyricText(lyric = renderLrc(lines)), null)
                    }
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

    /**
     * 排行榜目录：照 lx `kw/leaderboard.js getBoardsData` 的 `qukudata` 树接口
     * （lx 把这段注释掉了、改用静态表；这里用接口，能拿到每个榜的封面与更新信息）。
     * 网络失败回退静态目录，保证排行榜 tab 不会整页空白。
     */
    override suspend fun toplists(): ProviderResult<List<ToplistSummary>> =
        withContext(Dispatchers.IO) {
            for (attempt in 1..MAX_ATTEMPTS) {
                try {
                    val body = fetch(BOARD_LIST_URL)
                    if (body.isBlank()) continue
                    val parsed = parseToplists(body)
                    if (!parsed.isNullOrEmpty()) return@withContext ProviderResult(parsed, null)
                } catch (e: SocketTimeoutException) {
                    // 静态表兜底，继续下一次
                } catch (e: IOException) {
                    // 静态表兜底，继续下一次
                } catch (e: Exception) {
                    // 解析异常同样兜底
                }
            }
            ProviderResult(STATIC_BOARDS, null)
        }

    /**
     * 单个榜单的曲目：照 lx `kw/leaderboard.js` 注释里的 `kbangserver` 接口
     * （`type=bang&id=<bangid>`，一页 100 条）。字段名与搜索接口不同，
     * 时长用 `song_duration`（`duration` 字段不可信），音质由 `formats` 推断。
     */
    override suspend fun toplistSongs(id: String, page: Int): ProviderResult<List<MusicMetadata>> =
        withContext(Dispatchers.IO) {
            val bangid = normalizeBangId(id)
                ?: return@withContext ProviderResult(null, MetadataError.Unsupported)
            val url = buildBangUrl(bangid, page)
            var error: MetadataError = MetadataError.NoResult
            for (attempt in 1..MAX_ATTEMPTS) {
                try {
                    val body = fetch(url)
                    if (body.isBlank()) continue
                    val parsed = parseBangSongs(body)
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

    /** `kw__93` / `93` 都收；非数字返回 null（→ Unsupported）。 */
    private fun normalizeBangId(raw: String): String? {
        val id = raw.trim().removePrefix(KW_BANG_PREFIX)
        return id.takeWhile { it.isDigit() }.takeIf { it.isNotEmpty() }
    }

    private fun buildBangUrl(bangid: String, page: Int): String {
        val pn = (page - 1).coerceAtLeast(0)
        return BANG_URL +
            "?from=pc&fmt=json&pn=$pn&rn=$BANG_RN&type=bang&data=content&id=$bangid" +
            "&show_copyright_off=0&pcmp4=1&isbang=1"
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

    // ---- 歌词：照抄 kw/lyric.js + kw/decodeLyric.js ----

    /** `lyric.js` 的请求地址：`mlyric.kuwo.cn/mobi.s?f=web&type=lyric&lrcx=1&rid=<songmid>&encode=utf8`。 */
    private fun buildLyricUrl(songmid: String): String =
        LYRIC_URL + "?f=web&type=lyric&lrcx=1&rid=" + encodeURIComponent(songmid) + "&encode=utf8"

    /**
     * `rid` 只认纯数字：带 `MUSIC_` 前缀去请求会被服务端当作无歌词（返回 `TP=none`）。
     * 搜索来源的 `songmid` 已去前缀，歌单来源的仍带（见 `mapSongListItem`），这里统一兜一次。
     */
    private fun normalizeLyricRid(songmid: String): String =
        if (songmid.length > MUSIC_RID_PREFIX.length &&
            songmid.regionMatches(0, MUSIC_RID_PREFIX, 0, MUSIC_RID_PREFIX.length, ignoreCase = true)
        ) {
            songmid.substring(MUSIC_RID_PREFIX.length)
        } else {
            songmid
        }

    /** 歌词是 zlib 二进制，必须取 `bytes()`；`string()` 会按 UTF-8 把字节拆坏。 */
    private fun fetchLyricBytes(url: String): ByteArray {
        val builder = Request.Builder().url(url).get()
        HEADERS.forEach { (name, value) -> builder.header(name, value) }
        httpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP " + response.code)
            return response.body?.bytes() ?: ByteArray(0)
        }
    }

    /**
     * `decodeLyric.js` 的 Kotlin 版：前 10 字节必须是 `tp=content`；跳过 `\r\n\r\n` 的
     * zlib 流解压 → base64 解码 → 按 `yeelion` 逐字节异或 → UTF-8 解码 → 去掉逐字时间标签。
     */
    private fun decodeLyric(raw: ByteArray): String {
        if (raw.size < HEADER_PROBE) return ""
        val probe = String(raw, 0, HEADER_PROBE, Charsets.UTF_8).lowercase()
        if (probe != "tp=content") return ""
        val split = indexOf(raw, CRLF_CRLF)
        if (split < 0) return ""
        val start = split + CRLF_CRLF.size
        val inflated = inflate(raw, start, raw.size - start)
        val unbased = Base64.decode(inflated, Base64.DEFAULT)
        return String(xorKey(unbased), Charsets.UTF_8).replace(WORD_TIME_PATTERN, "")
    }

    /** 朴素逐字节查找，返回首个匹配下标，没有返回 -1。 */
    private fun indexOf(data: ByteArray, pattern: ByteArray): Int {
        if (pattern.isEmpty() || data.size < pattern.size) return -1
        val last = data.size - pattern.size
        for (start in 0..last) {
            var matched = true
            for (offset in pattern.indices) {
                if (data[start + offset] != pattern[offset]) {
                    matched = false
                    break
                }
            }
            if (matched) return start
        }
        return -1
    }

    /** zlib 解压（默认 nowrap=false，与 lx 的 pako inflate 同口径）。 */
    private fun inflate(data: ByteArray, offset: Int, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        val inflater = Inflater()
        try {
            inflater.setInput(data, offset, length)
            val out = ByteArrayOutputStream(length * 2 + 64)
            val buffer = ByteArray(INFLATE_BUFFER_SIZE)
            while (!inflater.finished()) {
                val written = inflater.inflate(buffer)
                if (written > 0) {
                    out.write(buffer, 0, written)
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    break
                }
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    /** 与 lx 的 `buf_key` 同口径：按 `yeelion` 的字节循环异或。 */
    private fun xorKey(data: ByteArray): ByteArray {
        val key = BUF_KEY.toByteArray(Charsets.UTF_8)
        if (key.isEmpty() || data.isEmpty()) return data
        val out = ByteArray(data.size)
        for (index in data.indices) {
            out[index] = (data[index].toInt() xor key[index % key.size].toInt()).toByte()
        }
        return out
    }

    /** 输出 `[mm:ss.xx]文本`，与 lx 的 `transformLrc` 同形态（时间精确到十毫秒）。 */
    private fun renderLrc(lines: List<LyricLine>): String {
        val builder = StringBuilder()
        for (line in lines) {
            val total = line.timeMs.coerceAtLeast(0L)
            val minutes = total / 60000
            val seconds = (total / 1000) % 60
            val centis = (total % 1000) / 10
            builder.append('[')
            if (minutes < 10) builder.append('0')
            builder.append(minutes).append(':')
            if (seconds < 10) builder.append('0')
            builder.append(seconds).append('.')
            if (centis < 10) builder.append('0')
            builder.append(centis).append(']').append(line.text).append('\n')
        }
        return builder.toString()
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

    /**
     * 榜单树：`child[]` 里只有 `source == "1"` 是歌曲榜，`sourceid` 即 `bangid`；
     * `pic` / `info`（如「更新于2024-08-15」）直接给 UI。
     */
    internal fun parseToplists(body: String): List<ToplistSummary>? {
        val root = json.parseToJsonElement(body).jsonObject
        val child = root["child"] as? JsonArray ?: return null
        val items = ArrayList<ToplistSummary>(child.size)
        for (element in child) {
            val obj = element as? JsonObject ?: continue
            if (obj.stringOrNull("source") != "1") continue
            val sourceId = obj.stringOrNull("sourceid")?.takeIf { it.isNotBlank() } ?: continue
            items += ToplistSummary(
                id = "$KW_BANG_PREFIX$sourceId",
                name = KwUtil.decodeName(obj.stringOrNull("name") ?: ""),
                cover = obj.stringOrNull("pic")?.takeIf { it.isNotBlank() },
                updateInfo = obj.stringOrNull("info")?.takeIf { it.isNotBlank() },
            )
        }
        return items
    }

    /**
     * 榜单曲目：`musiclist[]` 是扁平字段，音质只有 `formats`（`MP3128|MP3H|ALFLAC|...`），
     * 没有每档字节数，`MusicType.size` 留空（只用于筛音质档，不用于显示大小）。
     */
    internal fun parseBangSongs(body: String): List<MusicMetadata>? {
        val root = json.parseToJsonElement(body).jsonObject
        val list = root["musiclist"] as? JsonArray ?: return null
        val items = ArrayList<MusicMetadata>(list.size)
        for (element in list) {
            val obj = element as? JsonObject ?: continue
            val songmid = obj.stringOrNull("id")?.takeIf { it.isNotBlank() } ?: continue
            items += MusicMetadata(
                source = ID,
                songmid = songmid,
                name = KwUtil.decodeName(obj.stringOrNull("name") ?: ""),
                singer = KwUtil.formatSinger(KwUtil.decodeName(obj.stringOrNull("artist") ?: "")),
                albumName = KwUtil.decodeName(obj.stringOrNull("album") ?: ""),
                albumId = obj.stringOrNull("albumid")?.takeIf { it.isNotBlank() },
                intervalSec = obj.stringOrNull("song_duration")?.toLongOrNull()?.takeIf { it > 0 },
                img = "",
                types = parseBangTypes(obj.stringOrNull("formats") ?: ""),
                typeUrl = emptyMap(),
                headers = HEADERS,
            )
        }
        return items
    }

    private fun parseBangTypes(formats: String): List<MusicType> {
        if (formats.isBlank()) return emptyList()
        val available = HashSet<String>(4)
        for (token in formats.split("|")) {
            val type = BANG_FORMAT_TO_TYPE[token.trim()] ?: continue
            available += type
        }
        // 固定低→高档顺序，不跟 `formats` 的字段顺序走（接口顺序不稳定）。
        return BANG_TYPE_ORDER.filter { it in available }.map { MusicType(it, "") }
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

        /** 榜单目录前缀：`kw__<bangid>`，与 [normalizeBangId] 对称。 */
        private const val KW_BANG_PREFIX = "kw__"

        /** 榜单目录：lx `kw/leaderboard.js:100` 的树接口（拿封面与更新信息）。 */
        private const val BOARD_LIST_URL =
            "http://qukudata.kuwo.cn/q.k?op=query&cont=tree&node=2&pn=0&rn=1000&fmt=json&level=2"

        /** 榜单曲目：lx `kw/leaderboard.js:91` 注释里的 kbangserver 接口。 */
        private const val BANG_URL = "http://kbangserver.kuwo.cn/ksong.s"

        /** 榜单每页条数，与 lx `leaderboard.js limit: 100` 一致。 */
        private const val BANG_RN = 100

        /** `formats` → lx 音质档；AAC/OGG/WMA 等档 lx 元数据层不用，跳过。 */
        private val BANG_FORMAT_TO_TYPE: Map<String, String> = mapOf(
            "MP3128" to "128k",
            "MP3H" to "320k",
            "ALFLAC" to "flac",
        )

        /** 榜单音质档的输出顺序（低 → 高），与搜索接口的 `parseTypes` 口径一致。 */
        private val BANG_TYPE_ORDER: List<String> = listOf("128k", "320k", "flac", "flac24bit")

        /** 榜单目录兜底（lx `kw/leaderboard.js boardList` 的常用条目），网络挂了也不空页。 */
        private val STATIC_BOARDS: List<ToplistSummary> = listOf(
            board("93", "飙升榜"),
            board("17", "新歌榜"),
            board("16", "热歌榜"),
            board("158", "抖音热歌榜"),
            board("284", "热评榜"),
            board("290", "ACG新歌榜"),
            board("255", "KTV点唱榜"),
            board("242", "电音榜"),
            board("187", "流行趋势榜"),
            board("26", "经典怀旧榜"),
            board("104", "华语榜"),
            board("182", "粤语榜"),
            board("22", "欧美榜"),
            board("184", "韩语榜"),
            board("183", "日语榜"),
            board("64", "影视金曲榜"),
            board("176", "DJ嗨歌榜"),
            board("278", "古风音乐榜"),
            board("279", "冬日暖心榜"),
            board("12", "Billboard榜"),
        )

        private fun board(bangid: String, name: String) =
            ToplistSummary(id = "$KW_BANG_PREFIX$bangid", name = name)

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

        /** `kw/lyric.js` 的歌词接口，`lrcx=1` 才返回逐字时间轴。 */
        private const val LYRIC_URL = "http://mlyric.kuwo.cn/mobi.s"

        /** `decodeLyric.js` 的异或密钥，长度 8。 */
        private const val BUF_KEY = "yeelion"

        /** 歌单来源 `songmid` 的 `MUSIC_` 前缀，取歌词前需去掉。 */
        private const val MUSIC_RID_PREFIX = "MUSIC_"

        /** `kw/util.js` 的 `wordTimeAll`：`<起始,时长,可选偏移>` 逐字时间标签，取歌词前去掉。 */
        private val WORD_TIME_PATTERN = Regex("<(-?\\d+),(-?\\d+)(?:,-?\\d+)?>")

        /** `decodeLyric.js` 用前 10 字节判 `tp=content`。 */
        private const val HEADER_PROBE = 10

        private const val INFLATE_BUFFER_SIZE = 8192

        private val CRLF_CRLF = "\r\n\r\n".toByteArray()
    }
}
