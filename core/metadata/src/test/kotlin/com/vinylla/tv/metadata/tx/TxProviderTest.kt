package com.vinylla.tv.metadata.tx

import com.vinylla.tv.metadata.model.MusicMetadata
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * TxProvider 解析单测：网络出口注入固定 JSON，不打真网。
 * 样例都按真实接口返回裁剪过（字段名、嵌套层级与线上一致）。
 */
class TxProviderTest {

    private class FakeHttp(
        private val handler: (url: String, body: String?) -> String,
    ) : TxHttp {
        override suspend fun get(url: String, headers: Map<String, String>): String =
            handler(url, null)

        override suspend fun post(url: String, body: String, headers: Map<String, String>): String =
            handler(url, body)
    }

    private fun provider(body: String) = TxProvider(FakeHttp { _, _ -> body })

    private fun provider(handler: (String, String?) -> String) = TxProvider(FakeHttp(handler))

    @Test
    fun `搜索解析出取址必需字段`() = runBlocking {
        val body = """
            {"code":0,"data":{"song":{"totalnum":600,"curpage":1,"list":[
              {"songname":"晴天","songmid":"0039MnYb0qxYhV","media_mid":"003Qui1q2u1Zho",
               "strMediaMid":"003Qui1q2u1Zho","albummid":"000MkMni19ClKG","albumname":"叶惠美",
               "interval":269,"size128":4317292,"size320":10792943,"sizeflac":55397039,
               "singer":[{"mid":"0025NhlN2yWrP4","name":"周杰伦"}]}
            ]}}}
        """.trimIndent()

        val result = provider(body).search("晴天", page = 1)
        val page = result.data
        assertNotNull(page)
        assertEquals(600, page.total)
        assertEquals(20, page.allPage)
        assertEquals(30, page.limit)

        val song = page.list.single()
        assertEquals("0039MnYb0qxYhV", song.songmid)
        assertEquals("晴天", song.name)
        assertEquals("周杰伦", song.singer)
        assertEquals("000MkMni19ClKG", song.albumId)
        assertEquals("叶惠美", song.albumName)
        assertEquals(269L, song.intervalSec)
        assertEquals("003Qui1q2u1Zho", song.strMediaMid)
        assertEquals(listOf("128k", "320k", "flac"), song.types.map { it.type })
        assertTrue(song.img.contains("000MkMni19ClKG"))
        assertEquals("tx", song.source)
    }

    @Test
    fun `搜索优先走 musicu SearchCgiService`() = runBlocking {
        val musicu = """
            {"code":0,"music.search.SearchCgiService":{"code":0,"data":{
              "meta":{"sum":1035},
              "body":{"song":{"list":[{
                "mid":"001ufyHx10iWpg","title":"如愿","interval":265,
                "singer":[{"mid":"000GDDuQ3sGQiT","name":"王菲"}],
                "album":{"mid":"004Kbn3m2HV9Y3","name":"如愿"},
                "file":{"media_mid":"001u49qo3TVkxH","size_128mp3":4247489,
                        "size_320mp3":10618441,"size_flac":50657587,"size_hires":0}
              }]}}}}}
        """.trimIndent()

        var musicuCalled = false
        val result = provider { url, body ->
            when {
                url.contains("musicu.fcg") -> {
                    musicuCalled = true
                    assertTrue(body.orEmpty().contains("DoSearchForQQMusicDesktop"))
                    musicu
                }
                else -> throw IOException("旧搜索不应被调用")
            }
        }.search("王菲", page = 1)

        assertTrue(musicuCalled)
        val page = result.data
        assertNotNull(page)
        assertEquals(1035, page.total)
        val song = page.list.single()
        assertEquals("001ufyHx10iWpg", song.songmid)
        assertEquals("如愿", song.name)
        assertEquals("王菲", song.singer)
        assertEquals("004Kbn3m2HV9Y3", song.albumId)
        assertEquals("001u49qo3TVkxH", song.strMediaMid)
        assertEquals(listOf("128k", "320k", "flac"), song.types.map { it.type })
    }

    @Test
    fun `musicu 空结果回退旧搜索接口`() = runBlocking {
        val emptyMusicu = """
            {"code":0,"music.search.SearchCgiService":{"code":0,"data":{
              "meta":{"sum":0},"body":{"song":{"list":[]}}
            }}}
        """.trimIndent()
        val old = """
            {"code":0,"data":{"song":{"totalnum":600,"curpage":1,"list":[
              {"songname":"晴天","songmid":"0039MnYb0qxYhV","media_mid":"003Qui1q2u1Zho",
               "albummid":"000MkMni19ClKG","albumname":"叶惠美","interval":269,
               "size128":4317292,"size320":10792943,"sizeflac":55397039,
               "singer":[{"mid":"0025NhlN2yWrP4","name":"周杰伦"}]}
            ]}}}
        """.trimIndent()

        val result = provider { url, _ ->
            if (url.contains("musicu.fcg")) emptyMusicu else old
        }.search("晴天", page = 1)

        assertEquals("0039MnYb0qxYhV", result.data?.list?.single()?.songmid)
    }

    @Test
    fun `排行榜目录剥掉巅峰榜前缀并排除 MV 榜`() = runBlocking {
        val body = """
            {"code":0,"data":{"topList":[
              {"id":26,"topTitle":"巅峰榜·热歌","picUrl":"https://img/26.jpg"},
              {"id":201,"topTitle":"巅峰榜·MV","picUrl":"https://img/mv.jpg"}
            ]}}
        """.trimIndent()

        val result = provider(body).toplists()
        val list = result.data
        assertNotNull(list)
        assertEquals(1, list.size)
        assertEquals("tx__26", list[0].id)
        assertEquals("热歌榜", list[0].name)
        assertEquals("https://img/26.jpg", list[0].cover)
    }

    @Test
    fun `排行榜曲目从 songlist 的 data 里取`() = runBlocking {
        val body = """
            {"code":0,"songlist":[{"data":{
              "songmid":"000yg6pd41Ysc5","strMediaMid":"002Leq512vuozp","songname":"一眼万年",
              "albummid":"000TuW8h0AH2n4","albumname":"她说 概念自选辑","interval":258,
              "size128":4130478,"size320":10325456,"sizeflac":30159889,
              "singer":[{"name":"林俊杰"}]
            }}]}
        """.trimIndent()

        val result = provider(body).toplistSongs("tx__26", page = 1)
        val songs = result.data
        assertNotNull(songs)
        val song = songs.single()
        assertEquals("000yg6pd41Ysc5", song.songmid)
        assertEquals("一眼万年", song.name)
        assertEquals("林俊杰", song.singer)
        assertEquals("002Leq512vuozp", song.strMediaMid)
        assertEquals(258L, song.intervalSec)
        assertEquals(3, song.types.size)
    }

    @Test
    fun `推荐歌单解析`() = runBlocking {
        val body = """
            {"code":0,"playlist":{"code":0,"data":{"FeedRsp":{"List":[
              {"Playlist":{"basic":{
                "tid":9562579769,"title":"越听越上头 FUNK","desc":"越听越上头<br>发烧友",
                "song_cnt":241,"play_cnt":11064291,"creator":{"nick":"MKMS"},
                "cover":{"medium_url":"https://img/m.jpg","default_url":"https://img/d.jpg"}
              }}}
            ]}}}}
        """.trimIndent()

        val result = provider(body).recommendPlaylists(order = "hot", page = 1)
        val list = result.data
        assertNotNull(list)
        val item = list.single()
        assertEquals("9562579769", item.id)
        assertEquals("越听越上头 FUNK", item.name)
        assertEquals("MKMS", item.author)
        assertEquals("https://img/m.jpg", item.img)
        assertEquals(241, item.total)
        assertEquals(11_064_291L, item.playCount)
        assertTrue(item.desc.contains("\n"))
        assertEquals("tx", item.source)
    }

    @Test
    fun `歌单详情解析出封面与曲目`() = runBlocking {
        val body = """
            {"code":0,"subcode":0,"cdlist":[{
              "dissname":"晨跑活力站","logo":"https://img/logo.jpg","desc":"晨跑",
              "nickname":"QQ音乐官方歌单","visitnum":1588466,"total_song_num":35,
              "songlist":[{
                "mid":"003esFsv2t80PA","name":"Clap Clap!!","title":"Clap Clap!! (Live)",
                "interval":210,"singer":[{"mid":"003IyCPY1jTNSS","name":"西野加奈"}],
                "album":{"mid":"0049gd9u47sHnJ","name":"Kanayan"},
                "file":{"media_mid":"000AQ0eB3BaFq9","size_128mp3":3371932,
                        "size_320mp3":8429448,"size_flac":0,"size_hires":0}
              }]
            }]}
        """.trimIndent()

        val result = provider(body).playlistDetail("7217720898", page = 1)
        val detail = result.data
        assertNotNull(detail)
        assertEquals("晨跑活力站", detail.summary.name)
        assertEquals("QQ音乐官方歌单", detail.summary.author)
        assertEquals("https://img/logo.jpg", detail.summary.img)
        assertEquals(35, detail.summary.total)
        assertEquals(1_588_466L, detail.summary.playCount)

        val song = detail.tracks.single()
        assertEquals("003esFsv2t80PA", song.songmid)
        assertEquals("Clap Clap!! (Live)", song.name)
        assertEquals("0049gd9u47sHnJ", song.albumId)
        assertEquals("000AQ0eB3BaFq9", song.strMediaMid)
        assertEquals(listOf("128k", "320k"), song.types.map { it.type })
    }

    @Test
    fun `歌词接口取明文 LRC`() = runBlocking {
        val body = """
            {"retcode":0,"code":0,"lyric":"[ti:晴天]\n[00:01.00]晴天 - 周杰伦","trans":""}
        """.trimIndent()

        val item = MusicMetadata(source = "tx", songmid = "0039MnYb0qxYhV", name = "晴天",
            singer = "周杰伦", albumName = "叶惠美")
        val result = provider(body).lyric(item)
        val lyrics = result.data
        assertNotNull(lyrics)
        assertTrue(lyrics.lyric.startsWith("[ti:晴天]"))
        assertTrue(lyrics.lyric.contains("[00:01.00]"))
        assertNull(lyrics.tlyric)
    }

    @Test
    fun `有 QRC 时优先返回逐字歌词`() = runBlocking {
        val hex = javaClass.getResourceAsStream("/tx-qrc-qingtian.hex")!!
            .bufferedReader()
            .readText()
            .trim()
        val songDetail = """{"code":0,"req":{"code":0,"data":{"track_info":{"id":97773}}}}"""
        val qrc = """{"code":0,"req":{"code":0,"data":{"lyric":"$hex","trans":""}}}"""

        val item = MusicMetadata(source = "tx", songmid = "0039MnYb0qxYhV", name = "晴天",
            singer = "周杰伦", albumName = "叶惠美")
        val result = provider { _, body ->
            when {
                body != null && body.contains("get_song_detail_yqq") -> songDetail
                body != null && body.contains("GetPlayLyricInfo") -> qrc
                else -> ""
            }
        }.lyric(item)

        val lyric = result.data
        assertNotNull(lyric)
        assertTrue(lyric.lyric.contains("[00:00.000]晴天"))
        assertTrue(lyric.lyric.contains("[00:02.250]词：周杰伦"))
        assertNotNull(lyric.lxlyric)
        assertTrue(lyric.lxlyric!!.contains("<0,160>晴"))
    }

    @Test
    fun `歌词为空按无结果处理`() = runBlocking {
        val body = """{"retcode":0,"code":0,"lyric":""}"""
        val item = MusicMetadata(source = "tx", songmid = "x", name = "n", singer = "s", albumName = "a")
        assertEquals(null, provider(body).lyric(item).data)
    }

    @Test
    fun `封面按专辑 mid 拼`() = runBlocking {
        val item = MusicMetadata(source = "tx", songmid = "x", name = "n", singer = "s",
            albumName = "a", albumId = "000MkMni19ClKG")
        val result = TxProvider(FakeHttp { _, _ -> "" }).pic(item)
        assertEquals(
            "https://y.gtimg.cn/music/photo_new/T002R500x500M000000MkMni19ClKG.jpg",
            result.data,
        )
    }

    @Test
    fun `榜单目录网络失败时回退静态表`() = runBlocking {
        val provider = TxProvider(FakeHttp { _, _ -> throw IOException("boom") })

        val result = provider.toplists()
        val list = result.data
        assertNotNull(list)
        assertTrue(list.isNotEmpty())
        assertTrue(list.any { it.id == "tx__26" })
    }
}
