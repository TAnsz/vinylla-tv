package com.vinylla.tv.metadata.tx

import com.vinylla.tv.metadata.LyricText
import com.vinylla.tv.metadata.MusicProvider
import com.vinylla.tv.metadata.SearchPage
import com.vinylla.tv.metadata.ToplistSummary
import com.vinylla.tv.metadata.model.MetadataError
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.MusicType
import com.vinylla.tv.metadata.model.PlaylistDetail
import com.vinylla.tv.metadata.model.PlaylistSummary
import com.vinylla.tv.metadata.model.ProviderResult
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * QQ 音乐 provider。
 *
 * 接口选择（每一条都实测过 200）：
 * - 搜索：`c.y.qq.com/soso/fcgi-bin/client_search_cp`（无签名、无 cookie；`p` 从 1 开始）。
 *   总管契约点名这条，不用 lx 新版 `musics.fcg?sign=zzc...`（那套要 SHA-1 + 混淆签名）。
 * - 歌单：`fcg_ucc_getcdinfo_byids_cp.fcg`，失败回退 `music.srfDissInfo.aiDissInfo`（lx 同款双路）。
 * - 推荐歌单：`music.playlist.PlaylistSquare/GetRecommendWhole`（lx `songList.js` 原样）。
 * - 排行榜目录：`fcg_myqq_toplist.fcg`（一次拿全 25 个榜 + 封面）。
 * - 排行榜曲目：`fcg_v8_toplist_cp.fcg`（返回 `songlist[].data` 完整曲目；
 *   新版 `ToplistInfoServer/GetDetail` 只回 songId/title，缺 songmid 无法取址，故不用）。
 * - 歌词：`fcg_query_lyric_new.fcg?...&nobase64=1` 直接回明文 LRC；lx 的 QRC 路线要 3DES+inflate
 *   只为逐字时间轴，本期歌词只有行级需求，走 lx 源码注释里的这条旧接口。
 * - 封面：`T002R500x500M000<albumMid>.jpg`（lx `tx/index.js getPic`）。
 *
 * 无 cookie：以上接口都不需要登录。播放能不能成功取决于用户导入的音源脚本，元数据侧只保证
 * `songmid` / `strMediaMid` / `types` 三个取址必需字段齐全。
 */
class TxProvider(
    private val http: TxHttp = OkHttpTxHttp(),
) : MusicProvider {

    /** songmid → 数字 songID，QRC 歌词接口只认数字 id；进程内缓存避免每首重复查。 */
    private val songIdCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    override val id: String get() = ID

    override val displayName: String get() = "QQ音乐"

    // ---- 搜索 ----

    override suspend fun search(keyword: String, page: Int): ProviderResult<SearchPage> {
        val p = page.coerceAtLeast(1)
        // 主通道：lx `tx/musicSearch.js` 同款 `music.search.SearchCgiService`（musicu.fcg POST，
        // 实测无需 sign/cookie）；旧的 client_search_cp 2026-12-13 起从本机稳定 500，只作备选。
        val primary = load(
            fetch = { http.post(MUSICU_URL, buildMusicuSearchBody(keyword, p)) },
            parse = { body -> parseMusicuSearch(body, PAGE_SIZE) },
        )
        if (!primary.data?.list.isNullOrEmpty()) return primary

        val fallback = load({ http.get(buildSearchUrl(keyword, p)) }, ::parseSearch)
        if (!fallback.data?.list.isNullOrEmpty()) return fallback
        return primary.data?.let { primary } ?: fallback
    }

    private fun buildMusicuSearchBody(keyword: String, page: Int): String = buildJsonObject {
        putJsonObject("comm") {
            put("_channelid", "0")
            put("_os_version", "6.2.9200-2")
            put("ct", "19")
            put("cv", "2151")
            put("guid", "1F70E520B2EAA7D25E11760783C53CA9")
            put("patch", "118")
            put("psrf_access_token_expiresAt", 0)
            put("psrf_qqaccess_token", "")
            put("psrf_qqopenid", "")
            put("psrf_qqunionid", "")
            put("tmeAppID", "qqmusic")
            put("tmeLoginType", 0)
            put("uin", "0")
            put("wid", "7223299733393904640")
        }
        putJsonObject("music.search.SearchCgiService") {
            put("module", "music.search.SearchCgiService")
            put("method", "DoSearchForQQMusicDesktop")
            putJsonObject("param") {
                put("grp", 1)
                put("num_per_page", PAGE_SIZE)
                put("page_num", page)
                put("query", keyword)
                put("remoteplace", "txt.newclient.top")
                put("search_type", 0)
                put("searchid", newSearchId())
            }
        }
    }.toString()

    /** PC 端形状的 searchid：32 位大写 hex + 5 位补零随机数（服务端只要求形状一致）。 */
    private fun newSearchId(): String {
        val random = java.util.Random()
        val alphabet = "0123456789ABCDEF"
        val guid = buildString(32) {
            repeat(32) { append(alphabet[random.nextInt(alphabet.length)]) }
        }
        return guid + String.format(java.util.Locale.US, "%05d", random.nextInt(100_000))
    }

    /**
     * `musicu` 搜索结果：`music.search.SearchCgiService.data.body.song.list[]`；
     * 也兼容 `req_1` 包装（lx 某些版本用它）。字段是嵌套结构，交给 [mapTrack] 统一映射。
     */
    private fun parseMusicuSearch(body: String, limit: Int): SearchPage? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 0) return null
        val service = root.objectOrNull("music.search.SearchCgiService")
            ?: root.objectOrNull("req_1")
            ?: return null
        if (service.intOrNull("code") != 0) return null
        val data = service.objectOrNull("data") ?: return null
        val song = data.objectOrNull("body")?.objectOrNull("song") ?: return null
        val raw = song.arrayOrNull("list") ?: return null
        val items = raw.mapNotNull { element -> (element as? JsonObject)?.let(::mapTrack) }
        val total = data.objectOrNull("meta")?.intOrNull("sum") ?: items.size
        return SearchPage(items, total, pageCount(total), limit)
    }

    private fun buildSearchUrl(keyword: String, page: Int): String =
        SEARCH_URL +
            "?p=$page&n=$PAGE_SIZE&w=${TxUtil.encodeQuery(keyword)}&format=json&platform=yqq" +
            "&inCharset=utf8&outCharset=utf-8&notice=0"

    /** `data.song.list[]`，字段是扁平结构（`songmid` / `media_mid` / `size128`...）。 */
    private fun parseSearch(body: String): SearchPage? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 0) return null
        val song = root.objectOrNull("data")?.objectOrNull("song") ?: return null
        val raw = song.arrayOrNull("list") ?: return null
        val items = raw.mapNotNull { element -> (element as? JsonObject)?.let(::mapTrack) }
        val total = song.intOrNull("totalnum") ?: items.size
        return SearchPage(items, total, pageCount(total), PAGE_SIZE)
    }

    // ---- 歌单 ----

    override suspend fun songList(id: String, page: Int): ProviderResult<List<MusicMetadata>> {
        val detail = playlistDetail(id, page)
        val data = detail.data
        return if (data != null) {
            ProviderResult(data.tracks, null)
        } else {
            ProviderResult(null, detail.error ?: MetadataError.NoResult)
        }
    }

    override suspend fun recommendPlaylists(
        order: String,
        page: Int,
    ): ProviderResult<List<PlaylistSummary>> {
        val p = page.coerceAtLeast(1)
        return load({ http.post(MUSICU_URL, buildRecommendBody(p)) }, ::parseRecommend)
    }

    private fun buildRecommendBody(page: Int): String {
        val from = (page - 1) * RECOMMEND_PAGE
        return buildJsonObject {
            putJsonObject("comm") {
                put("cv", 1602)
                put("ct", 20)
            }
            putJsonObject("playlist") {
                put("module", "music.playlist.PlaylistSquare")
                put("method", "GetRecommendWhole")
                putJsonObject("param") {
                    put("IsReqFeed", true)
                    putJsonObject("FeedReq") {
                        put("From", from)
                        put("Size", RECOMMEND_PAGE)
                    }
                }
            }
        }.toString()
    }

    private fun parseRecommend(body: String): List<PlaylistSummary>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 0) return null
        val playlist = root.objectOrNull("playlist") ?: return null
        if (playlist.intOrNull("code") != 0) return null
        val feed = playlist.objectOrNull("data")?.objectOrNull("FeedRsp") ?: return null
        val raw = feed.arrayOrNull("List") ?: return emptyList()

        val items = ArrayList<PlaylistSummary>(raw.size)
        for (element in raw) {
            val basic = (element as? JsonObject)
                ?.objectOrNull("Playlist")
                ?.objectOrNull("basic") ?: continue
            val tid = basic.stringOrNull("tid")?.takeIf { it.isNotBlank() } ?: continue
            val cover = basic.objectOrNull("cover")
            items += PlaylistSummary(
                id = tid,
                name = TxUtil.decodeName(basic.stringOrNull("title") ?: ""),
                author = TxUtil.decodeName(basic.objectOrNull("creator")?.stringOrNull("nick") ?: ""),
                img = cover?.stringOrNull("medium_url")
                    ?: cover?.stringOrNull("default_url")
                    ?: "",
                total = basic.intOrNull("song_cnt") ?: 0,
                playCount = basic.longOrNull("play_cnt") ?: 0L,
                desc = TxUtil.decodeName(basic.stringOrNull("desc") ?: "").replace("<br>", "\n"),
                source = ID,
            )
        }
        return items
    }

    override suspend fun playlistDetail(id: String, page: Int): ProviderResult<PlaylistDetail> {
        val disstid = normalizePlaylistId(id)
            ?: return ProviderResult(null, MetadataError.Unsupported)

        // 主路：老接口，字段全、不需要登录；部分歌单 subcode!=0 时按 lx 回退到新版接口。
        val primary = load({ http.get(buildCdInfoUrl(disstid)) }, { body -> parseCdInfo(body, disstid) })
        primary.data?.let { return primary }

        val fallback = load({ http.post(MUSICU_URL, buildDissInfoBody(disstid)) }, { body ->
            parseDissInfo(body, disstid)
        })
        fallback.data?.let { return fallback }
        return primary
    }

    /** 歌单 id 归一：支持数字、`.../playlist/7217720898.html`、`...?id=7217720898`。 */
    private fun normalizePlaylistId(raw: String): String? {
        val id = raw.trim()
        if (id.isEmpty()) return null
        PLAYLIST_LINK.find(id)?.let { return it.groupValues[1] }
        PLAYLIST_ID_PARAM.find(id)?.let { return it.groupValues[1] }
        return id.takeWhile { it.isDigit() }.takeIf { it.isNotEmpty() }
    }

    private fun buildCdInfoUrl(disstid: String): String =
        CD_INFO_URL +
            "?type=1&json=1&utf8=1&onlysong=0&new_format=1&disstid=$disstid" +
            "&loginUin=0&hostUin=0&format=json&inCharset=utf8&outCharset=utf-8" +
            "&notice=0&platform=yqq.json&needNewCode=0"

    private fun parseCdInfo(body: String, disstid: String): PlaylistDetail? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 0) return null
        if (root.intOrNull("subcode") != 0) return null
        val cdlist = root.arrayOrNull("cdlist") ?: return null
        val cd = cdlist.firstOrNull() as? JsonObject ?: return null
        val rawSongs = cd.arrayOrNull("songlist") ?: return null
        val tracks = rawSongs.mapNotNull { element -> (element as? JsonObject)?.let(::mapTrack) }
        val summary = PlaylistSummary(
            id = disstid,
            name = TxUtil.decodeName(cd.stringOrNull("dissname") ?: ""),
            author = TxUtil.decodeName(cd.stringOrNull("nickname") ?: ""),
            img = cd.stringOrNull("logo") ?: "",
            total = cd.intOrNull("total_song_num") ?: tracks.size,
            playCount = cd.longOrNull("visitnum") ?: 0L,
            desc = TxUtil.decodeName(cd.stringOrNull("desc") ?: "").replace("<br>", "\n"),
            source = ID,
        )
        return PlaylistDetail(summary, tracks)
    }

    private fun buildDissInfoBody(disstid: String): String = buildJsonObject {
        putJsonObject("comm") {
            put("cv", 4747474)
            put("ct", 24)
            put("format", "json")
            put("inCharset", "utf-8")
            put("outCharset", "utf-8")
            put("platform", "yqq.json")
            put("needNewCode", 1)
            put("uin", 0)
        }
        putJsonObject("req_1") {
            put("module", "music.srfDissInfo.aiDissInfo")
            put("method", "uniform_get_Dissinfo")
            putJsonObject("param") {
                put("disstid", disstid.toLongOrNull() ?: 0L)
                put("userinfo", 1)
                put("tag", 1)
                put("orderlist", 1)
                put("song_begin", 0)
                put("song_num", SONG_LIST_LIMIT)
                put("onlysonglist", 0)
                put("enc_host_uin", "")
            }
        }
    }.toString()

    private fun parseDissInfo(body: String, disstid: String): PlaylistDetail? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 0) return null
        val req = root.objectOrNull("req_1") ?: return null
        if (req.intOrNull("code") != 0) return null
        val data = req.objectOrNull("data") ?: return null
        val dirinfo = data.objectOrNull("dirinfo")
        val rawSongs = data.arrayOrNull("songlist") ?: return null
        val tracks = rawSongs.mapNotNull { element -> (element as? JsonObject)?.let(::mapTrack) }
        val summary = PlaylistSummary(
            id = disstid,
            name = TxUtil.decodeName(dirinfo?.stringOrNull("title") ?: ""),
            author = TxUtil.decodeName(dirinfo?.stringOrNull("host_nick") ?: ""),
            img = dirinfo?.stringOrNull("picurl") ?: "",
            total = data.intOrNull("total_song_num") ?: tracks.size,
            playCount = dirinfo?.longOrNull("listennum") ?: 0L,
            desc = TxUtil.decodeName(dirinfo?.stringOrNull("desc") ?: "").replace("<br>", "\n"),
            source = ID,
        )
        return PlaylistDetail(summary, tracks)
    }

    // ---- 排行榜 ----

    override suspend fun toplists(): ProviderResult<List<ToplistSummary>> {
        val result = load({ http.get(BOARDS_URL) }, ::parseBoards)
        val live = result.data
        // 网络挂掉时用 lx 的静态目录兜底：排行榜 tab 至少能进，点进去再报错。
        if (!live.isNullOrEmpty()) return ProviderResult(live, null)
        return ProviderResult(STATIC_BOARDS, null)
    }

    private fun parseBoards(body: String): List<ToplistSummary>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 0) return null
        val data = root.objectOrNull("data") ?: return null
        val raw = data.arrayOrNull("topList") ?: return null

        val items = ArrayList<ToplistSummary>(raw.size)
        for (element in raw) {
            val board = element as? JsonObject ?: continue
            val topid = board.intOrNull("id") ?: continue
            // 201 是 MV 榜，不是歌曲榜（lx filterBoardsData 同口径排除）。
            if (topid == MV_BOARD_ID) continue
            val title = board.stringOrNull("topTitle") ?: continue
            items += ToplistSummary(
                id = "$ID_PREFIX$topid",
                name = normalizeBoardName(title),
                cover = board.stringOrNull("picUrl")?.takeIf { it.isNotBlank() },
                updateInfo = null,
            )
        }
        return items
    }

    private fun normalizeBoardName(title: String): String {
        val stripped = title.removePrefix("巅峰榜·").trim()
        return if (stripped.endsWith("榜")) stripped else "${stripped}榜"
    }

    override suspend fun toplistSongs(id: String, page: Int): ProviderResult<List<MusicMetadata>> {
        val topid = normalizeToplistId(id)
            ?: return ProviderResult(null, MetadataError.Unsupported)
        val begin = (page.coerceAtLeast(1) - 1) * TOP_SONG_PAGE
        return load({ http.get(buildToplistSongsUrl(topid, begin)) }, ::parseToplistSongs)
    }

    private fun normalizeToplistId(raw: String): String? {
        val id = raw.trim().removePrefix(ID_PREFIX)
        return id.takeWhile { it.isDigit() }.takeIf { it.isNotEmpty() }
    }

    private fun buildToplistSongsUrl(topid: String, songBegin: Int): String =
        TOPLIST_URL +
            "?g_tk=5381&uin=0&format=json&inCharset=utf-8&outCharset=utf-8&notice=0" +
            "&platform=h5&needNewCode=1&tpl=3&page=detail&type=top&topid=$topid" +
            "&song_begin=$songBegin&song_num=$TOP_SONG_PAGE"

    private fun parseToplistSongs(body: String): List<MusicMetadata>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("code") != 0) return null
        val raw = root.arrayOrNull("songlist") ?: return null
        return raw.mapNotNull { element ->
            val wrapper = element as? JsonObject ?: return@mapNotNull null
            val data = wrapper.objectOrNull("data") ?: wrapper
            mapTrack(data)
        }
    }

    // ---- 歌词 / 封面 ----

    override suspend fun lyric(item: MusicMetadata): ProviderResult<LyricText> {
        val songmid = item.songmid.trim()
        if (songmid.isEmpty()) return ProviderResult(null, MetadataError.NoResult)
        // 优先 QRC（有逐字 + 更准的行时间轴），拿不到再回退旧的明文 LRC 接口。
        fetchQrcLyric(songmid)?.let { return ProviderResult(it, null) }
        return fetchPlainLrc(songmid)
    }

    /**
     * QRC 路线：songmid → 数字 songID（`get_song_detail_yqq`）→ `GetPlayLyricInfo(qrc=1)`
     * → 自研 3DES 变体解密 → inflate → QRC 解析。
     * 任一步失败返回 null，由调用方回退明文 LRC；不让 QRC 失败影响歌词可用性。
     */
    private suspend fun fetchQrcLyric(songmid: String): LyricText? {
        return try {
            val songId = resolveSongId(songmid) ?: return null
            val body = http.post(MUSICU_URL, buildQrcBody(songId))
            val root = json.parseToJsonElement(body).jsonObject
            if (root.intOrNull("code") != 0) return null
            val req = root.objectOrNull("req") ?: return null
            if (req.intOrNull("code") != 0) return null
            val data = req.objectOrNull("data") ?: return null
            val hex = data.stringOrNull("lyric")?.takeIf { it.isNotBlank() } ?: return null
            val plain = QrcDecoder.decode(hex)
            if (plain.isBlank()) return null
            val parsed = QrcLyrics.parse(plain)
            if (parsed.lyric.isBlank()) return null
            val trans = data.stringOrNull("trans")
                ?.takeIf { it.isNotBlank() }
                ?.let { QrcDecoder.decode(it) }
                ?.let { QrcLyrics.parse(it).lyric }
                ?.takeIf { it.isNotBlank() }
            LyricText(
                lyric = parsed.lyric,
                tlyric = trans,
                lxlyric = parsed.lxlyric.takeIf { it.isNotBlank() },
            )
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun resolveSongId(songmid: String): String? {
        songIdCache[songmid]?.let { return it }
        return try {
            val body = http.post(MUSICU_URL, buildSongDetailBody(songmid))
            val root = json.parseToJsonElement(body).jsonObject
            if (root.intOrNull("code") != 0) return null
            val req = root.objectOrNull("req") ?: return null
            if (req.intOrNull("code") != 0) return null
            val id = req.objectOrNull("data")
                ?.objectOrNull("track_info")
                ?.stringOrNull("id")
                ?.takeIf { it.isNotBlank() }
                ?: return null
            songIdCache[songmid] = id
            id
        } catch (e: Exception) {
            null
        }
    }

    private fun buildSongDetailBody(songmid: String): String = buildJsonObject {
        putJsonObject("comm") {
            put("ct", "19")
            put("cv", "1859")
            put("uin", "0")
        }
        putJsonObject("req") {
            put("module", "music.pf_song_detail_svr")
            put("method", "get_song_detail_yqq")
            putJsonObject("param") {
                put("song_type", 0)
                put("song_mid", songmid)
            }
        }
    }.toString()

    private fun buildQrcBody(songId: String): String = buildJsonObject {
        putJsonObject("comm") {
            put("ct", "19")
            put("cv", "1859")
            put("uin", "0")
        }
        putJsonObject("req") {
            put("method", "GetPlayLyricInfo")
            put("module", "music.musichallSong.PlayLyricInfo")
            putJsonObject("param") {
                put("format", "json")
                put("crypt", 1)
                put("ct", 19)
                put("cv", 1873)
                put("interval", 0)
                put("lrc_t", 0)
                put("qrc", 1)
                put("qrc_t", 0)
                put("roma", 1)
                put("roma_t", 0)
                put("songID", songId.toLongOrNull() ?: 0L)
                put("trans", 1)
                put("trans_t", 0)
                put("type", -1)
            }
        }
    }.toString()

    private suspend fun fetchPlainLrc(songmid: String): ProviderResult<LyricText> =
        load({ http.get(buildLyricUrl(songmid), LYRIC_HEADERS) }, ::parseLyric)

    private fun buildLyricUrl(songmid: String): String =
        LYRIC_URL +
            "?songmid=${TxUtil.encodeQuery(songmid)}&g_tk=5381&loginUin=0&hostUin=0" +
            "&format=json&inCharset=utf8&outCharset=utf-8&platform=yqq&nobase64=1"

    private fun parseLyric(body: String): LyricText? {
        val root = json.parseToJsonElement(body).jsonObject
        val code = root.intOrNull("code") ?: root.intOrNull("retcode") ?: return null
        if (code != 0) return null
        val lyrics = root.stringOrNull("lyric")?.takeIf { it.isNotBlank() } ?: return null
        val trans = root.stringOrNull("trans")
            ?.takeIf { it.isNotBlank() && it.trimStart().startsWith("[") }
        return LyricText(lyric = lyrics, tlyric = trans)
    }

    override suspend fun pic(item: MusicMetadata): ProviderResult<String> {
        val albumId = item.albumId?.trim().orEmpty()
        if (albumId.isNotEmpty() && albumId != EMPTY_ALBUM) {
            return ProviderResult("$PIC_BASE$albumId.jpg", null)
        }
        if (item.img.startsWith("http")) return ProviderResult(item.img, null)
        return ProviderResult(null, MetadataError.NoResult)
    }

    // ---- 公共映射 ----

    /**
     * 三种接口形态统一映射（搜索/榜单是扁平字段，歌单歌曲是 `file`/`album` 嵌套）。
     * 缺 `songmid` 的条目直接丢弃——没有它取不了址，留着只会点出错误。
     */
    private fun mapTrack(obj: JsonObject): MusicMetadata? {
        val songmid = obj.stringOrNull("songmid") ?: obj.stringOrNull("mid")
            ?: return null
        if (songmid.isBlank()) return null

        val file = obj.objectOrNull("file")
        val album = obj.objectOrNull("album")
        val albumId = obj.stringOrNull("albummid") ?: album?.stringOrNull("mid") ?: ""
        val albumName = obj.stringOrNull("albumname") ?: album?.stringOrNull("name") ?: ""
        val name = obj.stringOrNull("songname")
            ?: obj.stringOrNull("title")
            ?: obj.stringOrNull("name")
            ?: ""
        if (name.isBlank()) return null

        val singers = obj.arrayOrNull("singer")
        val singer = TxUtil.singer(singers)
        val singerMid = TxUtil.firstSingerMid(singers)
        val albumMid = albumId.takeIf { it.isNotBlank() && it != EMPTY_ALBUM }
        val img = when {
            albumMid != null -> "$COVER_ALBUM_BASE$albumMid.jpg"
            singerMid != null -> "$COVER_SINGER_BASE$singerMid.jpg"
            else -> ""
        }

        val types = ArrayList<MusicType>(4)
        addType(types, flat = obj.longOrNull("size128"), nested = file?.longOrNull("size_128mp3"), type = "128k")
        addType(types, flat = obj.longOrNull("size320"), nested = file?.longOrNull("size_320mp3"), type = "320k")
        addType(types, flat = obj.longOrNull("sizeflac"), nested = file?.longOrNull("size_flac"), type = "flac")
        addType(types, flat = null, nested = file?.longOrNull("size_hires"), type = "flac24bit")

        return MusicMetadata(
            source = ID,
            songmid = songmid,
            name = TxUtil.decodeName(name),
            singer = singer,
            albumName = TxUtil.decodeName(albumName),
            albumId = albumMid,
            intervalSec = (obj.intOrNull("interval")?.toLong() ?: 0L).takeIf { it > 0 },
            img = img,
            types = types,
            typeUrl = emptyMap(),
            strMediaMid = obj.stringOrNull("strMediaMid")
                ?: obj.stringOrNull("media_mid")
                ?: file?.stringOrNull("media_mid"),
            headers = HEADERS,
        )
    }

    private fun addType(types: MutableList<MusicType>, flat: Long?, nested: Long?, type: String) {
        val bytes = flat ?: nested ?: 0L
        if (bytes > 0L) types += MusicType(type, TxUtil.sizeText(bytes))
    }

    private fun pageCount(total: Int): Int =
        if (total <= 0) 0 else (total + PAGE_SIZE - 1) / PAGE_SIZE

    /**
     * 取 JSON 的统一入口：最多试 [MAX_ATTEMPTS] 次；`parse` 返回 null 视为「这轮不算数，重试」。
     * 协程取消原样向上抛，不吞成一次普通失败。
     */
    private suspend fun <T> load(
        fetch: suspend () -> String,
        parse: (String) -> T?,
    ): ProviderResult<T> = withContext(Dispatchers.IO) {
        var error: MetadataError = MetadataError.NoResult
        for (attempt in 1..MAX_ATTEMPTS) {
            try {
                val body = fetch()
                if (body.isBlank()) continue
                parse(body)?.let { return@withContext ProviderResult(it, null) }
            } catch (cancel: CancellationException) {
                throw cancel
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

    companion object {
        const val ID: String = "tx"

        private const val ID_PREFIX = "tx__"
        private const val PAGE_SIZE = 30
        private const val RECOMMEND_PAGE = 36
        private const val SONG_LIST_LIMIT = 1000
        private const val TOP_SONG_PAGE = 100
        private const val MAX_ATTEMPTS = 2
        private const val MV_BOARD_ID = 201
        private const val EMPTY_ALBUM = "空"

        private const val SEARCH_URL = "https://c.y.qq.com/soso/fcgi-bin/client_search_cp"
        private const val CD_INFO_URL = "https://c.y.qq.com/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg"
        private const val BOARDS_URL =
            "https://c.y.qq.com/v8/fcg-bin/fcg_myqq_toplist.fcg" +
                "?g_tk=1928093487&inCharset=utf-8&outCharset=utf-8&notice=0" +
                "&format=json&uin=0&needNewCode=1&platform=h5"
        private const val TOPLIST_URL = "https://c.y.qq.com/v8/fcg-bin/fcg_v8_toplist_cp.fcg"
        private const val MUSICU_URL = "https://u.y.qq.com/cgi-bin/musicu.fcg"
        private const val LYRIC_URL = "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg"

        private const val PIC_BASE = "https://y.gtimg.cn/music/photo_new/T002R500x500M000"
        private const val COVER_ALBUM_BASE = "https://y.gtimg.cn/music/photo_new/T002R500x500M000"
        private const val COVER_SINGER_BASE = "https://y.gtimg.cn/music/photo_new/T001R500x500M000"

        private val PLAYLIST_LINK = Regex("/playlist/(\\d+)")
        private val PLAYLIST_ID_PARAM = Regex("[?&]id=(\\d+)")

        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        private val HEADERS: Map<String, String> = mapOf(
            "User-Agent" to (
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                ),
            "Referer" to "https://y.qq.com/",
            "Accept" to "application/json",
        )

        private val LYRIC_HEADERS: Map<String, String> =
            HEADERS + ("Referer" to "https://y.qq.com/portal/player.html")

        /** 排行榜目录兜底（lx `tx/leaderboard.js boardList` 原表，去掉 MV 榜）。 */
        private val STATIC_BOARDS: List<ToplistSummary> = listOf(
            board(4, "流行指数榜"),
            board(26, "热歌榜"),
            board(27, "新歌榜"),
            board(62, "飙升榜"),
            board(58, "说唱榜"),
            board(57, "喜力电音榜"),
            board(28, "网络歌曲榜"),
            board(5, "内地榜"),
            board(3, "欧美榜"),
            board(59, "香港地区榜"),
            board(16, "韩国榜"),
            board(60, "抖快榜"),
            board(29, "影视金曲榜"),
            board(17, "日本榜"),
            board(52, "腾讯音乐人原创榜"),
            board(36, "K歌金曲榜"),
            board(61, "台湾地区榜"),
            board(63, "DJ舞曲榜"),
            board(64, "综艺新歌榜"),
            board(65, "国风热歌榜"),
            board(67, "听歌识曲榜"),
            board(72, "动漫音乐榜"),
            board(73, "游戏音乐榜"),
            board(75, "有声榜"),
            board(131, "校园音乐人排行榜"),
        )

        private fun board(bangid: Int, name: String) =
            ToplistSummary(id = "$ID_PREFIX$bangid", name = name)
    }
}
