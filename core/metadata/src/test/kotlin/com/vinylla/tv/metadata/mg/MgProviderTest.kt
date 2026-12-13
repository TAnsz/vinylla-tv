package com.vinylla.tv.metadata.mg

import com.vinylla.tv.metadata.http.FakeProviderHttp
import com.vinylla.tv.metadata.model.MusicMetadata
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MgProviderTest {

    private fun provider(handler: (String, String?) -> String) =
        MgProvider(FakeProviderHttp { url, body, _ -> handler(url, body) })

    @Test
    fun `搜索解析嵌套 resultList 与四档音质`() = runBlocking {
        val body = """
            {"code":"000000","songResultData":{"totalCount":"100","resultList":[[
              {"songId":"3790007","copyrightId":"60054701923","songName":"晴天",
               "singerList":[{"name":"周杰伦"}],"album":"叶惠美","albumId":"8592",
               "duration":"269","img3":"https://p/x.webp",
               "lrcUrl":"https://l/x.lrc",
               "audioFormats":[
                 {"formatType":"PQ","asize":"3357260"},
                 {"formatType":"HQ","asize":"8392832"},
                 {"formatType":"SQ","asize":"20733681"},
                 {"formatType":"ZQ24","asize":"42162029"}
               ]}
            ]]}}
        """.trimIndent()

        val result = provider { _, _ -> body }.search("晴天", page = 1)
        val page = result.data
        assertNotNull(page)
        assertEquals(100, page.total)
        assertEquals(5, page.allPage)

        val song = page.list.single()
        assertEquals("3790007", song.songmid)
        assertEquals("晴天", song.name)
        assertEquals("周杰伦", song.singer)
        assertEquals("叶惠美", song.albumName)
        assertEquals("8592", song.albumId)
        assertEquals(269L, song.intervalSec)
        assertEquals("60054701923", song.copyrightId)
        assertEquals("https://l/x.lrc", song.lrcUrl)
        assertEquals("https://p/x.webp", song.img)
        assertEquals(listOf("128k", "320k", "flac", "flac24bit"), song.types.map { it.type })
        assertEquals("mg", song.source)
    }

    @Test
    fun `歌单详情合并曲目与歌单信息`() = runBlocking {
        val songs = """
            {"code":"000000","data":{"totalCount":1,"songList":[
              {"songId":"1894","copyrightId":"600913000009611664","songName":"遇见",
               "singerList":[{"name":"孙燕姿"}],"album":"孙燕姿","albumId":"3",
               "duration":"209","img3":"https://p/a.webp","lrcUrl":"https://l/a.lrc",
               "audioFormats":[{"formatType":"HQ","asize":"8392832"}]}
            ]}}
        """.trimIndent()
        val info = """
            {"code":"000000","data":{"title":"孙燕姿精选","ownerName":"汤圆",
             "summary":"青春","musicNum":100,"imgItem":{"img":"https://p/i.png"},
             "opNumItem":{"playNum":661902}}}
        """.trimIndent()

        val detail = provider { url, _ ->
            when {
                url.contains("playlist/song/v2.0") -> songs
                url.contains("resource/playlist/v2.0") -> info
                else -> ""
            }
        }.playlistDetail("mg__235312332", page = 1).data

        assertNotNull(detail)
        assertEquals("孙燕姿精选", detail.summary.name)
        assertEquals("汤圆", detail.summary.author)
        assertEquals("https://p/i.png", detail.summary.img)
        assertEquals(100, detail.summary.total)
        assertEquals(661_902L, detail.summary.playCount)

        val song = detail.tracks.single()
        assertEquals("1894", song.songmid)
        assertEquals("孙燕姿", song.singer)
        assertEquals(209L, song.intervalSec) // "03:29"
        assertEquals("600913000009611664", song.copyrightId)
        assertEquals(listOf("320k"), song.types.map { it.type })
    }

    @Test
    fun `歌词优先用列表里的 lrcUrl`() = runBlocking {
        val result = provider { url, _ ->
            if (url == "https://l/a.lrc") "[00:01.00]歌词" else ""
        }.lyric(
            MusicMetadata(source = "mg", songmid = "1894", name = "遇见", singer = "孙燕姿",
                albumName = "孙燕姿", copyrightId = "600913000009611664",
                lrcUrl = "https://l/a.lrc"),
        )
        val lyric = result.data
        assertNotNull(lyric)
        assertEquals("[00:01.00]歌词", lyric.lyric)
    }

    @Test
    fun `没有 lrcUrl 时按 copyrightId 查资源`() = runBlocking {
        val resource = """
            {"code":"000000","data":{"resource":[
              {"lrcUrl":"https://l/b.lrc","mrcUrl":"https://l/b.mrc","copyrightId":"600913000009611664"}
            ]}}
        """.trimIndent()

        val result = provider { url, _ ->
            when {
                url.contains("resourceinfo.do") -> resource
                url == "https://l/b.lrc" -> "[00:02.00]resource"
                else -> ""
            }
        }.lyric(
            MusicMetadata(source = "mg", songmid = "1894", name = "遇见", singer = "孙燕姿",
                albumName = "孙燕姿", copyrightId = "600913000009611664"),
        )
        assertEquals("[00:02.00]resource", result.data?.lyric)
    }

    @Test
    fun `只有 mrcUrl 时用 MRC 解密出歌词`() = runBlocking {
        val resource = """
            {"code":"000000","data":{"resource":[
              {"mrcUrl":"https://l/b.mrc","copyrightId":"600913000009611664"}
            ]}}
        """.trimIndent()
        val hex = javaClass.getResourceAsStream("/mg-mrc-1894.hex")!!
            .bufferedReader()
            .readText()
            .trim()

        val result = provider { url, _ ->
            when {
                url.contains("resourceinfo.do") -> resource
                url == "https://l/b.mrc" -> hex
                else -> ""
            }
        }.lyric(
            MusicMetadata(source = "mg", songmid = "1894", name = "遇见", singer = "孙燕姿",
                albumName = "孙燕姿", copyrightId = "600913000009611664"),
        )

        val lyric = result.data?.lyric
        assertNotNull(lyric)
        assertTrue(lyric.contains("[ti:遇见]"))
        assertTrue(lyric.contains("[00:25.119]听见冬天的离开"))
    }

    @Test
    fun `榜单目录递归取 rankId 与榜单曲目`() = runBlocking {
        val boards = """
            {"code":"000000","data":{"contents":[
              {"view":"ZJ-RANK","contents":[
                {"rankId":"83048887","rankName":"全网热歌榜","imageUrl":"https://p/r.webp"},
                {"rankId":"83049014","rankName":"抖音热歌榜"}
              ]},
              {"view":"BANNER","contents":[{"img":"https://p/banner.webp"}]}
            ]}}
        """.trimIndent()
        val songs = """
            {"code":"000000","columnInfo":{"contents":[
              {"objectInfo":{"songId":"1143381206","copyrightId":"13044801432","songName":"我好想你",
                "singer":"易梦玲","album":"单曲发行","albumId":"2","length":"04:11",
                "newRateFormats":[{"formatType":"HQ","isize":"8392832"}],
                "lrcUrl":"https://l/c.lrc"}}
            ]}}
        """.trimIndent()

        val provider = provider { url, _ ->
            when {
                url.contains("rank-index") -> boards
                url.contains("querycontentbyId") -> songs
                else -> ""
            }
        }
        val list = provider.toplists().data
        assertNotNull(list)
        assertEquals(2, list.size)
        assertEquals("mg__83048887", list[0].id)
        assertEquals("全网热歌榜", list[0].name)
        assertEquals("https://p/r.webp", list[0].cover)

        val track = provider.toplistSongs("mg__83048887", page = 1).data?.single()
        assertNotNull(track)
        assertEquals("1143381206", track.songmid)
        assertEquals("易梦玲", track.singer)
        assertEquals(251L, track.intervalSec)
        assertEquals("13044801432", track.copyrightId)
        assertEquals(listOf("320k"), track.types.map { it.type })
    }

    @Test
    fun `纯数字榜单 id 也能剥前缀`() = runBlocking {
        val songs = """{"code":"000000","columnInfo":{"contents":[]}}"""
        val provider = provider { _, _ -> songs }
        val result = provider.toplistSongs("83048887", page = 1)
        assertTrue(result.data != null)
    }
}
