package com.vinylla.tv.metadata.wy

import com.vinylla.tv.metadata.http.FakeProviderHttp
import com.vinylla.tv.metadata.model.MusicMetadata
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WyProviderTest {

    private fun provider(handler: (String, String?) -> String) =
        WyProvider(FakeProviderHttp { url, body, _ -> handler(url, body) })

    @Test
    fun `搜索按 l h sq hr 生成四档音质`() = runBlocking {
        val body = """
            {"code":200,"result":{"songCount":337,"songs":[
              {"id":2668397359,"name":"晴天 (原唱 周杰伦)","dt":270738,
               "ar":[{"name":"RyaVocal"}],
               "al":{"id":260499608,"name":"晴天","picUrl":"https://p1/x.jpg"},
               "l":{"size":3357260},"h":{"size":8392832},
               "sq":{"size":20733681},"hr":{"size":42162029},
               "privilege":{"maxbr":999000,"maxBrLevel":"hires"}}
            ]}}
        """.trimIndent()

        val result = provider { _, _ -> body }.search("晴天", page = 1)
        val page = result.data
        assertNotNull(page)
        assertEquals(337, page.total)
        assertEquals(12, page.allPage)

        val song = page.list.single()
        assertEquals("2668397359", song.songmid)
        assertEquals("晴天 (原唱 周杰伦)", song.name)
        assertEquals("RyaVocal", song.singer)
        assertEquals("晴天", song.albumName)
        assertEquals("260499608", song.albumId)
        assertEquals(270L, song.intervalSec)
        assertEquals("https://p1/x.jpg", song.img)
        assertEquals(listOf("128k", "320k", "flac", "flac24bit"), song.types.map { it.type })
        assertEquals("wy", song.source)
    }

    @Test
    fun `歌单详情解析封面作者与曲目`() = runBlocking {
        val body = """
            {"code":200,"playlist":{
              "name":"热歌榜","coverImgUrl":"https://p/c.jpg","description":"desc",
              "trackCount":2,"playCount":19500000,
              "creator":{"nickname":"网易云官方"},
              "tracks":[{"id":186016,"name":"晴天","dt":269000,
                "ar":[{"name":"周杰伦"}],
                "al":{"id":18875,"name":"叶惠美","picUrl":"https://p/a.jpg"},
                "l":{"size":100},"h":{"size":200},"sq":{"size":0},"hr":{"size":0}}]
            }}
        """.trimIndent()

        val detail = provider { _, _ -> body }
            .playlistDetail("wy__3778678", page = 1).data
        assertNotNull(detail)
        assertEquals("热歌榜", detail.summary.name)
        assertEquals("网易云官方", detail.summary.author)
        assertEquals("https://p/c.jpg", detail.summary.img)
        assertEquals(2, detail.summary.total)
        assertEquals(19_500_000L, detail.summary.playCount)
        assertEquals("desc", detail.summary.desc)

        val song = detail.tracks.single()
        assertEquals("186016", song.songmid)
        assertEquals("周杰伦", song.singer)
        assertEquals("18875", song.albumId)
        assertEquals(listOf("128k", "320k"), song.types.map { it.type })
    }

    @Test
    fun `歌词修正冒号毫秒并带翻译`() = runBlocking {
        val body = """
            {"code":200,
             "lrc":{"lyric":"[00:00.000] 作词 : 周杰伦\n[00:01:00]晴天"},
             "tlyric":{"lyric":"[00:01:00]Sunny day"}}
        """.trimIndent()

        val result = provider { _, _ -> body }.lyric(
            MusicMetadata(source = "wy", songmid = "186016", name = "晴天", singer = "周杰伦",
                albumName = "叶惠美"),
        )
        val lyric = result.data
        assertNotNull(lyric)
        assertTrue(lyric.lyric.contains("[00:01.00]晴天"))
        assertEquals("[00:01.00]Sunny day", lyric.tlyric)
    }

    @Test
    fun `榜单目录取封面与更新频率`() = runBlocking {
        val body = """
            {"code":200,"list":[
              {"id":19723756,"name":"飙升榜","coverImgUrl":"https://p/b.jpg","updateFrequency":"每天更新"},
              {"id":3778678,"name":"热歌榜","coverImageUrl":"https://p/r.jpg"}
            ]}
        """.trimIndent()

        val list = provider { _, _ -> body }.toplists().data
        assertNotNull(list)
        assertEquals(2, list.size)
        assertEquals("wy__19723756", list[0].id)
        assertEquals("飙升榜", list[0].name)
        assertEquals("https://p/b.jpg", list[0].cover)
        assertEquals("每天更新", list[0].updateInfo)
        assertEquals("https://p/r.jpg", list[1].cover)
    }

    @Test
    fun `已有封面时不打网络`() = runBlocking {
        val result = provider { _, _ -> error("不该发起请求") }.pic(
            MusicMetadata(source = "wy", songmid = "1", name = "n", singer = "s",
                albumName = "a", img = "https://p/exists.jpg"),
        )
        assertEquals("https://p/exists.jpg", result.data)
    }
}
