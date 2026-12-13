package com.vinylla.tv.metadata.kg

import com.vinylla.tv.metadata.http.FakeProviderHttp
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class KgProviderTest {

    private fun provider(handler: (String, String?) -> String) =
        KgProvider(FakeProviderHttp { url, body, _ -> handler(url, body) })

    @Test
    fun `搜索解析出 hash 与四档音质`() = runBlocking {
        val body = """
            {"status":1,"error_code":0,"data":{"total":480,"lists":[
              {"Audioid":"32100650","FileHash":"B3A52A7A958BF0AED0EBFBA2E9A818B7",
               "FileSize":4317292,"HQFileHash":"1B56","HQFileSize":10792943,
               "SQFileHash":"0A69","SQFileSize":31633244,
               "ResFileHash":"D667","ResFileSize":55397039,
               "SongName":"晴天","OriSongName":"晴天","Suffix":"",
               "AlbumID":"966846","AlbumName":"叶惠美","Duration":269,
               "Singers":[{"name":"周杰伦"}]}
            ]}}
        """.trimIndent()

        val result = provider { _, _ -> body }.search("晴天", page = 1)
        val page = result.data
        assertNotNull(page)
        assertEquals(480, page.total)
        assertEquals(16, page.allPage)

        val song = page.list.single()
        assertEquals("32100650", song.songmid)
        assertEquals("晴天", song.name)
        assertEquals("周杰伦", song.singer)
        assertEquals("叶惠美", song.albumName)
        assertEquals("966846", song.albumId)
        assertEquals(269L, song.intervalSec)
        assertEquals("B3A52A7A958BF0AED0EBFBA2E9A818B7", song.hash)
        assertEquals(listOf("128k", "320k", "flac", "flac24bit"), song.types.map { it.type })
        assertEquals("kg", song.source)
    }

    @Test
    fun `歌单曲目走 collection 签名再批量补全`() = runBlocking {
        val collection = """
            {"error_code":0,"data":{"info":[{"hash":"AAA"},{"hash":"BBB"}]}}
        """.trimIndent()
        val gateway = """
            {"error_code":0,"data":[[
              {"author_name":"周杰伦","songname":"晴天",
               "album_info":{"album_id":"966846","album_name":"叶惠美"},
               "audio_info":{"audio_id":"32100650","hash":"AAA","timelength":"269000",
                             "filesize":"4317292","filesize_320":"10792943",
                             "filesize_flac":"0","filesize_high":"0"}}
            ]]}
        """.trimIndent()

        var collectionUrl = ""
        val result = provider { url, _ ->
            when {
                url.contains("get_other_list_file") -> { collectionUrl = url; collection }
                url.contains("gateway.kugou.com") -> gateway
                else -> ""
            }
        }.playlistDetail("kg__collection_3_1049244401_2005_0", page = 1)

        val detail = result.data
        assertNotNull(detail)
        assertTrue(collectionUrl.contains("global_collection_id=collection_3_1049244401_2005_0"))
        assertTrue(collectionUrl.contains("signature="))
        assertEquals(1, detail.summary.total)

        val song = detail.tracks.single()
        assertEquals("32100650", song.songmid)
        assertEquals("晴天", song.name)
        assertEquals("周杰伦", song.singer)
        assertEquals("966846", song.albumId)
        assertEquals(269L, song.intervalSec)
        assertEquals("AAA", song.hash)
        assertEquals(listOf("128k", "320k"), song.types.map { it.type })
    }

    @Test
    fun `歌词先搜候选再下载 LRC`() = runBlocking {
        val search = """
            {"status":200,"candidates":[{"id":"274944371","accesskey":"KEY","krctype":0,"contenttype":0}]}
        """.trimIndent()
        // "WzAwOjAxLjAwXXRlc3Q=" == "[00:01.00]test"
        val download = """
            {"status":1,"fmt":"lrc","content":"WzAwOjAxLjAwXXRlc3Q="}
        """.trimIndent()

        var searchUrl = ""
        val result = provider { url, _ ->
            when {
                url.contains("lyrics.kugou.com/search") -> { searchUrl = url; search }
                url.contains("lyrics.kugou.com/download") -> download
                else -> ""
            }
        }.lyric(
            com.vinylla.tv.metadata.model.MusicMetadata(
                source = "kg", songmid = "32100650", name = "晴天", singer = "周杰伦",
                albumName = "叶惠美", intervalSec = 269, hash = "B3A5",
            ),
        )

        val lyric = result.data
        assertNotNull(lyric)
        assertEquals("[00:01.00]test", lyric.lyric)
        assertTrue(searchUrl.contains("hash=B3A5"))
        assertTrue(searchUrl.contains("timelength=269000"))
    }

    @Test
    fun `榜单目录过滤非歌曲榜并补封面尺寸`() = runBlocking {
        val body = """
            {"errcode":0,"data":{"info":[
              {"rankid":8888,"rankname":"TOP500","isvol":1,"album_img_9":"http://img/{size}/x.png"},
              {"rankid":8889,"rankname":"无 isvol 字段的榜","album_img_9":"http://img/{size}/y.png"},
              {"rankid":1,"rankname":"隐藏榜","isvol":0}
            ]}}
        """.trimIndent()

        val list = provider { _, _ -> body }.toplists().data
        assertNotNull(list)
        // isvol=1 与「字段缺失」都收（真实接口 57 条里 56 条 isvol=1），只有明确 0 的跳过。
        assertEquals(2, list.size)
        assertEquals("kg__8888", list[0].id)
        assertEquals("TOP500", list[0].name)
        assertEquals("http://img/240/x.png", list[0].cover)
        assertEquals("kg__8889", list[1].id)
    }

    @Test
    fun `榜单曲目映射 hash 与音质`() = runBlocking {
        val body = """
            {"errcode":0,"data":{"info":[
              {"audio_id":"123","songname":"歌","authors":[{"author_name":"歌手"}],
               "album_id":"9","remark":"专辑","duration":200,"hash":"H",
               "filesize":100,"320filesize":200,"sqfilesize":300,"filesize_high":0}
            ]}}
        """.trimIndent()

        val songs = provider { _, _ -> body }.toplistSongs("kg__8888", page = 1).data
        assertNotNull(songs)
        val song = songs.single()
        assertEquals("123", song.songmid)
        assertEquals("歌", song.name)
        assertEquals("歌手", song.singer)
        assertEquals("专辑", song.albumName)
        assertEquals("H", song.hash)
        assertEquals(listOf("128k", "320k", "flac"), song.types.map { it.type })
    }

    @Test
    fun `纯数字 specialid 走 special song 再补全`() = runBlocking {
        val specialSongs = """
            {"errcode":0,"data":{"total":30,"info":[{"hash":"AAA"},{"hash":"BBB"}]}}
        """.trimIndent()
        val specialInfo = """
            {"errcode":0,"data":{"specialid":3339907,"specialname":"乡村之旅",
             "nickname":"蔓若","songcount":30,"playcount":17241417}}
        """.trimIndent()
        val gateway = """
            {"error_code":0,"data":[[
              {"author_name":"周杰伦","songname":"晴天",
               "album_info":{"album_id":"966846","album_name":"叶惠美"},
               "audio_info":{"audio_id":"32100650","hash":"AAA","timelength":"269000",
                             "filesize":"4317292","filesize_320":"10792943",
                             "filesize_flac":"0","filesize_high":"0"}}
            ]]}
        """.trimIndent()

        var specialUrl = ""
        val result = provider { url, _ ->
            when {
                url.contains("special/song") -> { specialUrl = url; specialSongs }
                url.contains("special/info") -> specialInfo
                url.contains("gateway.kugou.com") -> gateway
                else -> ""
            }
        }.playlistDetail("3339907", page = 1)

        val detail = result.data
        assertNotNull(detail)
        assertEquals("3339907", detail.summary.id)
        assertEquals("乡村之旅", detail.summary.name)
        assertEquals("蔓若", detail.summary.author)
        assertEquals(30, detail.summary.total)
        assertEquals(17_241_417L, detail.summary.playCount)
        assertTrue(specialUrl.contains("specialid=3339907"))
        assertEquals("32100650", detail.tracks.single().songmid)
    }
}
