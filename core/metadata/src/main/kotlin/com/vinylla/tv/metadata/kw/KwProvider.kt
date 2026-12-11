package com.vinylla.tv.metadata.kw

import com.vinylla.tv.metadata.LyricText
import com.vinylla.tv.metadata.MusicProvider
import com.vinylla.tv.metadata.SearchPage
import com.vinylla.tv.metadata.model.MetadataError
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.MusicType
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
 * 酷我音乐 provider。照抄 lx-music-mobile `kw/musicSearch.js` 的搜索接口。
 * 本阶段只实现 [search]，其余三个方法返回 [MetadataError.Unsupported]。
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
        ProviderResult(null, MetadataError.Unsupported)

    override suspend fun lyric(item: MusicMetadata): ProviderResult<LyricText> =
        ProviderResult(null, MetadataError.Unsupported)

    override suspend fun pic(item: MusicMetadata): ProviderResult<String> =
        ProviderResult(null, MetadataError.Unsupported)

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

    private fun mapItem(obj: JsonObject, nminfo: String): MusicMetadata {
        val album = obj.stringOrNull("ALBUM") ?: ""
        return MusicMetadata(
            source = ID,
            songmid = (obj.stringOrNull("MUSICRID") ?: "").replace("MUSIC_", ""),
            name = KwUtil.decodeName(obj.stringOrNull("SONGNAME") ?: ""),
            singer = KwUtil.formatSinger(KwUtil.decodeName(obj.stringOrNull("ARTIST") ?: "")),
            albumName = if (album.isNotBlank()) KwUtil.decodeName(album) else "",
            albumId = KwUtil.decodeName(obj.stringOrNull("ALBUMID") ?: ""),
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

    companion object {
        const val ID: String = "kw"

        private const val SEARCH_URL = "http://search.kuwo.cn/r.s"
        private const val PAGE_SIZE = 30
        private const val MAX_ATTEMPTS = 3

        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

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
