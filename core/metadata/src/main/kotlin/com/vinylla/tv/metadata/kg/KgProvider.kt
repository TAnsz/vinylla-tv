package com.vinylla.tv.metadata.kg

import com.vinylla.tv.metadata.LyricText
import com.vinylla.tv.metadata.MusicProvider
import com.vinylla.tv.metadata.SearchPage
import com.vinylla.tv.metadata.ToplistSummary
import com.vinylla.tv.metadata.http.ProviderHttp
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.zip.Inflater

/**
 * 酷狗 provider。接口全部照 lx `kg` 目录下的实现抄：
 * - 搜索：`songsearch.kugou.com/song_search_v2`（无签名、无 cookie）
 * - 推荐歌单：`www2.kugou.kugou.com/yueku/v9/special/getSpecial`（`special_db`）
 * - 歌单曲目：`pubsongscdn.tx.kugou.com/v2/get_other_list_file`（**MD5 签名**，参数取
 *   `global_collection_id`），再用 `gateway.kugou.com/v3/album_audio/audio` 批量补全曲目信息
 * - 歌词：`lyrics.kugou.com/search` + `/download`；KRC 按 lx `kg/util.js` 解（base64 去前
 *   4 字节 → 16 字节密钥异或 → zlib）；LRC 直接 base64 解
 * - 封面：`media.store.kugou.com/v1/get_res_privilege`
 * - 榜单：`mobilecdnbj.kugou.com/api/v5/rank/list` 与 `/api/v3/rank/song`
 *
 * 已知限制：
 * - 歌单 id 用 lx 的 `global_collection_id`（形如 `collection_3_1049244401_2005_0`），
 *   纯数字 specialid 不保证能解析（老 HTML 里已没有 `global.features`）。
 * - `MusicType` 没有每档 hash 字段，取址只带 128k 的 `hash`；320k/flac 档位能否拿到取决于
 *   音源脚本是否回退到 `hash`（要彻底解决需给 `MusicType` 加 hash，属接口契约变更）。
 */
class KgProvider(
    private val http: ProviderHttp = com.vinylla.tv.metadata.http.OkHttpProviderHttp(),
) : MusicProvider {

    override val id: String get() = ID

    override val displayName: String get() = "酷狗"

    override suspend fun search(keyword: String, page: Int): ProviderResult<SearchPage> {
        val p = page.coerceAtLeast(1)
        return loadJson(fetch = { http.get(buildSearchUrl(keyword, p), HEADERS) }, parse = ::parseSearch)
    }

    private fun buildSearchUrl(keyword: String, page: Int): String =
        SEARCH_URL +
            "?keyword=${TextKit.encodeQuery(keyword)}&page=$page&pagesize=$PAGE_SIZE" +
            "&userid=0&clientver=&platform=WebFilter&filter=2&iscorrection=1" +
            "&privilege_filter=0&area_code=1"

    private fun parseSearch(body: String): SearchPage? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("error_code") != 0) return null
        val data = root.objectOrNull("data") ?: return null
        val raw = data.arrayOrNull("lists") ?: return null

        val items = ArrayList<MusicMetadata>(raw.size)
        for (element in raw) {
            val obj = element as? JsonObject ?: continue
            mapSearchItem(obj)?.let { items += it }
            // lx 会把同一次搜索里的分组版本（Grp）一起摊平
            obj.arrayOrNull("Grp")?.forEach { child ->
                (child as? JsonObject)?.let { mapSearchItem(it)?.let(items::add) }
            }
        }
        val total = data.intOrNull("total") ?: items.size
        return SearchPage(items, total, pageCount(total), PAGE_SIZE)
    }

    private fun mapSearchItem(obj: JsonObject): MusicMetadata? {
        val songmid = obj.stringOrNull("Audioid")?.takeIf { it.isNotBlank() } ?: return null
        val name = TextKit.decodeName(
            (obj.stringOrNull("OriSongName") ?: obj.stringOrNull("SongName") ?: "") +
                (obj.stringOrNull("Suffix")?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""),
        )
        if (name.isBlank()) return null

        val types = ArrayList<MusicType>(4)
        addType(types, obj.longOrNull("FileSize"), "128k")
        addType(types, obj.longOrNull("HQFileSize"), "320k")
        addType(types, obj.longOrNull("SQFileSize"), "flac")
        addType(types, obj.longOrNull("ResFileSize"), "flac24bit")

        return MusicMetadata(
            source = ID,
            songmid = songmid,
            name = name,
            singer = singerOf(obj),
            albumName = TextKit.decodeName(obj.stringOrNull("AlbumName") ?: ""),
            albumId = obj.stringOrNull("AlbumID")?.takeIf { it.isNotBlank() },
            intervalSec = obj.intOrNull("Duration")?.toLong()?.takeIf { it > 0 },
            img = "",
            types = types,
            hash = obj.stringOrNull("FileHash")?.takeIf { it.isNotBlank() },
            headers = HEADERS,
        )
    }

    private fun singerOf(obj: JsonObject): String {
        val singers = obj.arrayOrNull("Singers")
        if (singers != null) {
            val names = singers.mapNotNull { element ->
                (element as? JsonObject)?.stringOrNull("name")?.takeIf { it.isNotBlank() }
            }
            if (names.isNotEmpty()) return TextKit.decodeName(names.joinToString("、"))
        }
        return TextKit.decodeName(obj.stringOrNull("SingerName") ?: "")
    }

    private fun addType(types: MutableList<MusicType>, bytes: Long?, type: String) {
        if (bytes != null && bytes > 0L) types += MusicType(type, TextKit.sizeText(bytes))
    }

    // ---- 歌单 ----

    override suspend fun recommendPlaylists(
        order: String,
        page: Int,
    ): ProviderResult<List<PlaylistSummary>> {
        val p = page.coerceAtLeast(1)
        return loadJson(fetch = { http.get(buildRecommendUrl(p), HEADERS) }, parse = ::parseRecommend)
    }

    private fun buildRecommendUrl(page: Int): String =
        RECOMMEND_URL + "?is_ajax=1&cdn=cdn&t=5&c=&p=$page"

    private fun parseRecommend(body: String): List<PlaylistSummary>? {
        val root = json.parseToJsonElement(body).jsonObject
        val raw = root.arrayOrNull("special_db") ?: return null
        val items = ArrayList<PlaylistSummary>(raw.size)
        for (element in raw) {
            val obj = element as? JsonObject ?: continue
            val collectionId = obj.stringOrNull("global_collection_id")?.takeIf { it.isNotBlank() }
                ?: continue
            items += PlaylistSummary(
                id = "$ID_PREFIX$collectionId",
                name = TextKit.decodeName(obj.stringOrNull("specialname") ?: ""),
                author = TextKit.decodeName(obj.stringOrNull("nickname") ?: ""),
                img = obj.stringOrNull("img") ?: "",
                total = obj.intOrNull("song_count") ?: 0,
                playCount = TextKit.parsePlayCount(obj.stringOrNull("total_play_count")),
                desc = TextKit.decodeName(obj.stringOrNull("intro") ?: ""),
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
        val rawId = id.trim().removePrefix(ID_PREFIX)
        return when {
            rawId.startsWith("collection_") -> collectionDetail(rawId, id, page)
            rawId.isNotEmpty() && rawId.all { it.isDigit() } -> numericDetail(rawId, id, page)
            else -> ProviderResult(null, MetadataError.Unsupported)
        }
    }

    private suspend fun collectionDetail(
        collectionId: String,
        requestedId: String,
        page: Int,
    ): ProviderResult<PlaylistDetail> {
        val hashesResult = loadJson(
            maxAttempts = MAX_ATTEMPTS,
            fetch = { http.get(buildCollectionUrl(collectionId, page.coerceAtLeast(1)), HEADERS) },
            parse = ::parseCollectionHashes,
        )
        val hashes = hashesResult.data
            ?: return ProviderResult(null, hashesResult.error ?: MetadataError.NoResult)
        val tracks = fetchMusicInfos(hashes)
            ?: return ProviderResult(null, MetadataError.NoResult)
        return ProviderResult(
            PlaylistDetail(
                summary = PlaylistSummary(
                    id = requestedId,
                    name = "",
                    author = "",
                    img = "",
                    total = tracks.size,
                    playCount = 0L,
                    desc = "",
                    source = ID,
                ),
                tracks = tracks,
            ),
            null,
        )
    }

    /**
     * 纯数字 `specialid`：lx `getListDetail` 的数字分支走 `getUserListDetailByCode`，
     * 但 `t.kugou.com/command` 现在要签名（实测 err_code=33010），改用酷狗移动端的
     * `api/v3/special/song` 取 hash 列表，再用同一个 gateway 批量补全曲目信息。
     */
    private suspend fun numericDetail(
        specialId: String,
        requestedId: String,
        page: Int,
    ): ProviderResult<PlaylistDetail> {
        val hashesResult = loadJson(
            maxAttempts = MAX_ATTEMPTS,
            fetch = { http.get(buildSpecialSongsUrl(specialId, page.coerceAtLeast(1)), HEADERS) },
            parse = ::parseSpecialHashes,
        )
        val hashes = hashesResult.data
            ?: return ProviderResult(null, hashesResult.error ?: MetadataError.NoResult)
        val tracks = fetchMusicInfos(hashes)
            ?: return ProviderResult(null, MetadataError.NoResult)
        val info = loadJson(
            fetch = { http.get(buildSpecialInfoUrl(specialId), HEADERS) },
            parse = ::parseSpecialInfo,
        ).data
        return ProviderResult(
            PlaylistDetail(
                summary = PlaylistSummary(
                    id = requestedId,
                    name = TextKit.decodeName(info?.stringOrNull("specialname") ?: ""),
                    author = TextKit.decodeName(info?.stringOrNull("nickname") ?: ""),
                    img = info?.stringOrNull("imgurl")?.takeIf { it.isNotBlank() } ?: "",
                    total = info?.intOrNull("songcount") ?: tracks.size,
                    playCount = info?.longOrNull("playcount") ?: 0L,
                    desc = "",
                    source = ID,
                ),
                tracks = tracks,
            ),
            null,
        )
    }

    private fun buildSpecialSongsUrl(specialId: String, page: Int): String =
        "$SPECIAL_SONG_URL?specialid=$specialId&page=$page&pagesize=$SONG_PAGE_SIZE&area_code=1"

    private fun buildSpecialInfoUrl(specialId: String): String =
        "$SPECIAL_INFO_URL?specialid=$specialId"

    private fun parseSpecialHashes(body: String): List<String>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("errcode") != 0) return null
        val data = root.objectOrNull("data") ?: return null
        val raw = data.arrayOrNull("info") ?: return null
        return raw.mapNotNull { element ->
            (element as? JsonObject)?.stringOrNull("hash")?.takeIf { it.isNotBlank() }
        }
    }

    private fun parseSpecialInfo(body: String): JsonObject? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("errcode") != 0) return null
        return root.objectOrNull("data")
    }

    private fun buildCollectionUrl(collectionId: String, page: Int): String {
        val pairs = listOf(
            "specialid=0",
            "need_sort=1",
            "module=CloudMusic",
            "clientver=11409",
            "pagesize=$SONG_PAGE_SIZE",
            "global_collection_id=$collectionId",
            "userid=0",
            "page=$page",
            "type=1",
            "area_code=1",
            "appid=1005",
        )
        val params = pairs.joinToString("&")
        val signature = TextKit.md5Hex(SIGN_KEY + pairs.sorted().joinToString("") + SIGN_KEY)
        return "$COLLECTION_URL?$params&signature=$signature"
    }

    private fun parseCollectionHashes(body: String): List<String>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("error_code") != 0) return null
        val data = root.objectOrNull("data") ?: return null
        val raw = data.arrayOrNull("info") ?: return null
        return raw.mapNotNull { element ->
            (element as? JsonObject)?.stringOrNull("hash")?.takeIf { it.isNotBlank() }
        }
    }

    /** `gateway.kugou.com` 批量补全：每批 100 个 hash，返回 `data[[item...]]`。 */
    private suspend fun fetchMusicInfos(hashes: List<String>): List<MusicMetadata>? {
        if (hashes.isEmpty()) return emptyList()
        val items = ArrayList<MusicMetadata>(hashes.size)
        for (batch in hashes.chunked(GATEWAY_BATCH)) {
            val body = buildJsonObject {
                put("area_code", "1")
                put("show_privilege", 1)
                put("show_album_info", "1")
                put("is_publish", "")
                put("appid", 1005)
                put("clientver", 11451)
                put("mid", "1")
                put("dfid", "-")
                put("clienttime", System.currentTimeMillis())
                put("key", SIGN_KEY)
                put("fields", "album_info,author_name,audio_info,ori_audio_name,base,songname,classification")
                putJsonArray("data") { batch.forEach { hash -> add(buildJsonObject { put("hash", hash) }) } }
            }.toString()
            val text = http.post(GATEWAY_URL, body, GATEWAY_HEADERS)
            val root = json.parseToJsonElement(text).jsonObject
            if (root.intOrNull("error_code") != 0) return null
            val data = root.arrayOrNull("data") ?: return null
            for (group in data) {
                val list = group as? JsonArray ?: continue
                for (element in list) {
                    (element as? JsonObject)?.let { mapGatewayItem(it)?.let(items::add) }
                }
            }
        }
        return items
    }

    private fun mapGatewayItem(item: JsonObject): MusicMetadata? {
        val audio = item.objectOrNull("audio_info") ?: return null
        val songmid = audio.stringOrNull("audio_id")?.takeIf { it.isNotBlank() } ?: return null
        val name = TextKit.decodeName(item.stringOrNull("songname") ?: "")
        if (name.isBlank()) return null
        val album = item.objectOrNull("album_info")

        val types = ArrayList<MusicType>(4)
        addType(types, audio.longOrNull("filesize")?.takeIf { it > 0 }, "128k")
        addType(types, audio.longOrNull("filesize_320")?.takeIf { it > 0 }, "320k")
        addType(types, audio.longOrNull("filesize_flac")?.takeIf { it > 0 }, "flac")
        addType(types, audio.longOrNull("filesize_high")?.takeIf { it > 0 }, "flac24bit")

        return MusicMetadata(
            source = ID,
            songmid = songmid,
            name = name,
            singer = TextKit.decodeName(item.stringOrNull("author_name") ?: ""),
            albumName = TextKit.decodeName(album?.stringOrNull("album_name") ?: ""),
            albumId = album?.stringOrNull("album_id")?.takeIf { it.isNotBlank() },
            intervalSec = audio.longOrNull("timelength")?.div(1000L)?.takeIf { it > 0 },
            img = "",
            types = types,
            hash = audio.stringOrNull("hash")?.takeIf { it.isNotBlank() },
            headers = HEADERS,
        )
    }

    // ---- 歌词 ----

    override suspend fun lyric(item: MusicMetadata): ProviderResult<LyricText> =
        withContext(Dispatchers.IO) {
        val hash = item.hash?.takeIf { it.isNotBlank() }
            ?: return@withContext ProviderResult(null, MetadataError.NoResult)
        val name = item.name
        val lengthMs = (item.intervalSec ?: 0L) * 1000L
        var error: MetadataError = MetadataError.NoResult
        for (attempt in 1..MAX_ATTEMPTS) {
            try {
                val candidate = searchLyricCandidate(name, hash, lengthMs)
                if (candidate == null) continue
                val fmt = if (candidate.krc) "krc" else "lrc"
                val download = http.get(
                    buildLyricDownloadUrl(candidate.id, candidate.accessKey, fmt),
                    LYRIC_HEADERS,
                )
                val root = json.parseToJsonElement(download).jsonObject
                val content = root.stringOrNull("content") ?: continue
                val actualFmt = root.stringOrNull("fmt") ?: fmt
                val lyric = if (actualFmt.equals("krc", ignoreCase = true)) {
                    krcToLrc(decodeKrc(content))
                } else {
                    String(TextKit.decodeBase64(content), Charsets.UTF_8)
                }
                if (lyric.isNotBlank()) return@withContext ProviderResult(LyricText(lyric), null)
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

    private data class LyricCandidate(val id: String, val accessKey: String, val krc: Boolean)

    private suspend fun searchLyricCandidate(name: String, hash: String, lengthMs: Long): LyricCandidate? {
        val url = LYRIC_SEARCH_URL +
            "?ver=1&man=yes&client=pc&keyword=${TextKit.encodeQuery(name)}" +
            "&hash=$hash&timelength=$lengthMs&lrctxt=1"
        val root = json.parseToJsonElement(http.get(url, LYRIC_HEADERS)).jsonObject
        val candidates = root.arrayOrNull("candidates") ?: return null
        val first = candidates.firstOrNull() as? JsonObject ?: return null
        val id = first.stringOrNull("id") ?: return null
        val accessKey = first.stringOrNull("accesskey") ?: return null
        val isKrc = first.intOrNull("krctype") == 1 && first.intOrNull("contenttype") != 1
        return LyricCandidate(id, accessKey, isKrc)
    }

    private fun buildLyricDownloadUrl(id: String, accessKey: String, fmt: String): String =
        "$LYRIC_DOWNLOAD_URL?ver=1&client=pc&id=$id&accesskey=$accessKey&fmt=$fmt&charset=utf8"

    private fun decodeKrc(base64: String): String {
        val raw = TextKit.decodeBase64(base64)
        if (raw.size <= KRC_HEADER) return ""
        val body = raw.copyOfRange(KRC_HEADER, raw.size)
        for (index in body.indices) {
            body[index] = (body[index].toInt() xor KRC_KEY[index % KRC_KEY.size].toInt()).toByte()
        }
        return inflate(body)
    }

    private fun inflate(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val inflater = Inflater()
        try {
            inflater.setInput(data)
            val out = ByteArrayOutputStream(data.size * 2)
            val buffer = ByteArray(8192)
            while (!inflater.finished()) {
                val written = inflater.inflate(buffer)
                if (written > 0) {
                    out.write(buffer, 0, written)
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    break
                }
            }
            return out.toByteArray().toString(Charsets.UTF_8)
        } finally {
            inflater.end()
        }
    }

    /** KRC → 行级 LRC：`[起始,时长]` 换 `[mm:ss.SSS]`，去掉逐字标签，语言/翻译段跳过。 */
    private fun krcToLrc(text: String): String {
        var body = text.replace("\r", "")
        body = body.replace(Regex("^.*\\[id:\\$\\w+]\\n"), "")
        body = body.replace(Regex("\\[language:[\\w=\\\\/+]+]\\n"), "")
        val out = StringBuilder()
        for (line in body.split("\n")) {
            val match = KRC_LINE_TIME.find(line) ?: continue
            val startMs = match.groupValues[1].toLong()
            val words = line.substring(match.range.last + 1)
                .replace(KRC_WORD_TIME, "")
            out.append(formatLrcTime(startMs)).append(words).append('\n')
        }
        return out.toString().trimEnd('\n')
    }

    private fun formatLrcTime(ms: Long): String {
        val total = ms.coerceAtLeast(0L)
        val minutes = total / 60_000
        val seconds = (total / 1_000) % 60
        val millis = total % 1_000
        return "[%02d:%02d.%03d]".format(minutes, seconds, millis)
    }

    // ---- 封面 ----

    override suspend fun pic(item: MusicMetadata): ProviderResult<String> = loadJson(
        fetch = {
            val body = buildJsonObject {
                put("appid", 1001)
                put("area_code", "1")
                put("behavior", "play")
                put("clientver", "9020")
                put("need_hash_offset", 1)
                put("relate", 1)
                putJsonArray("resource") {
                    add(buildJsonObject {
                        put("album_audio_id", item.songmid)
                        put("album_id", item.albumId ?: "")
                        put("hash", item.hash ?: "")
                        put("id", 0)
                        put("name", "${item.singer} - ${item.name}.mp3")
                        put("type", "audio")
                    })
                }
                put("token", "")
                put("userid", 2626431536L)
                put("vip", 1)
            }.toString()
            http.post(PIC_URL, body, LYRIC_HEADERS)
        },
        parse = { text ->
            val root = json.parseToJsonElement(text).jsonObject
            if (root.intOrNull("error_code") != 0) {
                null
            } else {
                val info = root.arrayOrNull("data")
                    ?.firstOrNull()
                    ?.let { it as? JsonObject }
                    ?.objectOrNull("info")
                val image = info?.stringOrNull("image") ?: ""
                if (image.isBlank()) {
                    null
                } else {
                    val size = info?.arrayOrNull("imgsize")?.firstOrNull()?.let {
                        (it as? kotlinx.serialization.json.JsonPrimitive)?.content
                    }
                    if (size != null) image.replace("{size}", size) else image
                }
            }
        },
    )

    // ---- 排行榜 ----

    override suspend fun toplists(): ProviderResult<List<ToplistSummary>> {
        val result = loadJson(fetch = { http.get(RANK_LIST_URL, HEADERS) }, parse = ::parseBoards)
        val live = result.data
        if (!live.isNullOrEmpty()) return ProviderResult(live, null)
        return ProviderResult(STATIC_BOARDS, null)
    }

    private fun parseBoards(body: String): List<ToplistSummary>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("errcode") != 0) return null
        val data = root.objectOrNull("data") ?: return null
        val raw = data.arrayOrNull("info") ?: return null
        val items = ArrayList<ToplistSummary>(raw.size)
        for (element in raw) {
            val board = element as? JsonObject ?: continue
            val isvol = board.intOrNull("isvol")
            if (isvol != null && isvol != 1) continue
            val rankid = board.intOrNull("rankid") ?: board.stringOrNull("rankid")?.toIntOrNull()
                ?: continue
            val name = TextKit.decodeName(board.stringOrNull("rankname") ?: "")
            if (name.isBlank()) continue
            val cover = (board.stringOrNull("album_img_9") ?: board.stringOrNull("img_9"))
                ?.replace("{size}", "240")
                ?.takeIf { it.isNotBlank() }
            items += ToplistSummary(id = "$ID_PREFIX$rankid", name = name, cover = cover)
        }
        return items
    }

    override suspend fun toplistSongs(id: String, page: Int): ProviderResult<List<MusicMetadata>> {
        val rankid = id.trim().removePrefix(ID_PREFIX).takeWhile { it.isDigit() }
            .takeIf { it.isNotEmpty() }
            ?: return ProviderResult(null, MetadataError.Unsupported)
        val p = page.coerceAtLeast(1)
        return loadJson(
            fetch = { http.get(buildRankSongUrl(rankid, p), HEADERS) },
            parse = ::parseRankSongs,
        )
    }

    private fun buildRankSongUrl(rankid: String, page: Int): String =
        RANK_SONG_URL +
            "?version=9108&ranktype=1&plat=0&pagesize=$RANK_PAGE&area_code=1" +
            "&page=$page&rankid=$rankid&with_res_tag=0&show_portrait_mv=1"

    private fun parseRankSongs(body: String): List<MusicMetadata>? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root.intOrNull("errcode") != 0) return null
        val data = root.objectOrNull("data") ?: return null
        val raw = data.arrayOrNull("info") ?: return null
        val items = ArrayList<MusicMetadata>(raw.size)
        for (element in raw) {
            val obj = element as? JsonObject ?: continue
            val songmid = obj.stringOrNull("audio_id")?.takeIf { it.isNotBlank() } ?: continue
            val name = TextKit.decodeName(obj.stringOrNull("songname") ?: "")
            if (name.isBlank()) continue
            val types = ArrayList<MusicType>(4)
            addType(types, obj.longOrNull("filesize"), "128k")
            addType(types, obj.longOrNull("320filesize"), "320k")
            addType(types, obj.longOrNull("sqfilesize"), "flac")
            addType(types, obj.longOrNull("filesize_high"), "flac24bit")
            items += MusicMetadata(
                source = ID,
                songmid = songmid,
                name = name,
                singer = run {
                    val authors = obj.arrayOrNull("authors")
                    if (authors != null) {
                        TextKit.decodeName(authors.mapNotNull { author ->
                            (author as? JsonObject)?.stringOrNull("author_name")
                        }.joinToString("、"))
                    } else {
                        ""
                    }
                },
                albumName = TextKit.decodeName(obj.stringOrNull("remark") ?: ""),
                albumId = obj.stringOrNull("album_id")?.takeIf { it.isNotBlank() },
                intervalSec = obj.intOrNull("duration")?.toLong()?.takeIf { it > 0 },
                img = "",
                types = types,
                hash = obj.stringOrNull("hash")?.takeIf { it.isNotBlank() },
                headers = HEADERS,
            )
        }
        return items
    }

    private fun pageCount(total: Int): Int =
        if (total <= 0) 0 else (total + PAGE_SIZE - 1) / PAGE_SIZE

    companion object {
        const val ID: String = "kg"

        private const val ID_PREFIX = "kg__"
        private const val PAGE_SIZE = 30
        private const val SONG_PAGE_SIZE = 1000
        private const val RANK_PAGE = 100
        private const val MAX_ATTEMPTS = 3
        private const val GATEWAY_BATCH = 100
        private const val KRC_HEADER = 4

        /*
         * 协议不是随手写的：2026-12-13 本机对每个域名同时试 https/http 后定版。
         * - songsearch / pubsongscdn / gateway / lyrics：https 证书正常，用 https；
         * - www2.kugou.kugou.com / media.store.kugou.com / mobilecdnbj.kugou.com：
         *   https 返回 ERR_TLS_CERT_ALTNAME_INVALID（证书域名不匹配），只有 http 200，
         *   所以这三处必须保留 http；Android 侧靠 manifest 全局 cleartextTrafficPermitted=true。
         * 榜单目录/曲目走 http 实测 200 且带 rankid/audio_id，不再吃静态表。
         */
        private const val SEARCH_URL = "https://songsearch.kugou.com/song_search_v2"
        private const val RECOMMEND_URL = "http://www2.kugou.kugou.com/yueku/v9/special/getSpecial"
        private const val COLLECTION_URL = "https://pubsongscdn.tx.kugou.com/v2/get_other_list_file"
        private const val GATEWAY_URL = "https://gateway.kugou.com/v3/album_audio/audio"
        private const val LYRIC_SEARCH_URL = "https://lyrics.kugou.com/search"
        private const val LYRIC_DOWNLOAD_URL = "https://lyrics.kugou.com/download"
        private const val PIC_URL = "http://media.store.kugou.com/v1/get_res_privilege"
        private const val RANK_LIST_URL =
            "http://mobilecdnbj.kugou.com/api/v5/rank/list" +
                "?version=9108&plat=0&showtype=2&parentid=0&apiver=6&area_code=1&withsong=1"
        private const val RANK_SONG_URL = "http://mobilecdnbj.kugou.com/api/v3/rank/song"

        /** 纯数字 specialid 的曲目 hash 列表（替代已要求签名的 t.kugou.com/command）。 */
        private const val SPECIAL_SONG_URL = "http://mobilecdnbj.kugou.com/api/v3/special/song"
        private const val SPECIAL_INFO_URL = "http://mobilecdnbj.kugou.com/api/v5/special/info"

        /** lx `kg/util.js signatureParams` 的 android key。 */
        private const val SIGN_KEY = "OIlwieks28dk2k092lksi2UIkp"

        /** lx `kg/util.js enc_key`：KRC 异或密钥，16 字节。 */
        private val KRC_KEY = byteArrayOf(
            0x40, 0x47, 0x61, 0x77, 0x5e, 0x32, 0x74, 0x47,
            0x51, 0x36, 0x31, 0x2d, 0xce.toByte(), 0xd2.toByte(), 0x6e, 0x69,
        )

        private val KRC_LINE_TIME = Regex("^\\s*\\[(\\d+),\\d+]")
        private val KRC_WORD_TIME = Regex("<\\d+,\\d+(?:,\\d+)?>")

        private val HEADERS: Map<String, String> = mapOf(
            "User-Agent" to (
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                ),
            "Referer" to "http://www.kugou.com/",
        )

        private val LYRIC_HEADERS: Map<String, String> = mapOf(
            "KG-RC" to "1",
            "KG-THash" to "expand_search_manager.cpp:852736169:451",
            "User-Agent" to "KuGou2012-9020-ExpandSearchManager",
        )

        private val GATEWAY_HEADERS: Map<String, String> = mapOf(
            "KG-THash" to "13a3164",
            "KG-RC" to "1",
            "KG-Fake" to "0",
            "KG-RF" to "00869891",
            "User-Agent" to "Android712-AndroidPhone-11451-376-0-FeeCacheUpdate-wifi",
            "x-router" to "kmr.service.kugou.com",
            "Referer" to "http://www.kugou.com/",
        )

        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** 榜单目录兜底（lx `kg/leaderboard.js boardList` 的常用条目）。 */
        private val STATIC_BOARDS: List<ToplistSummary> = listOf(
            board(8888, "TOP500"),
            board(6666, "飙升榜"),
            board(59703, "蜂鸟流行音乐榜"),
            board(52144, "抖音热歌榜"),
            board(52767, "快手热歌榜"),
            board(24971, "DJ热歌榜"),
            board(23784, "网络红歌榜"),
            board(44412, "说唱先锋榜"),
            board(31308, "内地榜"),
            board(33160, "电音榜"),
            board(31313, "香港地区榜"),
            board(51341, "民谣榜"),
            board(54848, "台湾地区榜"),
            board(31310, "欧美榜"),
            board(33162, "ACG新歌榜"),
            board(31311, "韩国榜"),
            board(31312, "日本榜"),
            board(33165, "粤语金曲榜"),
            board(33163, "影视金曲榜"),
            board(30972, "酷狗音乐人原创榜"),
        )

        private fun board(rankid: Int, name: String) =
            ToplistSummary(id = "$ID_PREFIX$rankid", name = name)
    }
}
