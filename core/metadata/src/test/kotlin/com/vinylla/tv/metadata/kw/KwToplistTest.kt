package com.vinylla.tv.metadata.kw

import com.vinylla.tv.metadata.model.MetadataError
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class KwToplistTest {

    private val provider = KwProvider()

    @Test
    fun `榜单树只收 source=1 的歌曲榜`() {
        val body = """
            {"child":[
              {"source":"1","sourceid":"93","name":"酷我飙升榜","pic":"http://img/93.png","info":"更新于2024-08-15"},
              {"source":"1","sourceid":"16","name":"酷我热歌榜","pic":"http://img/16.png","info":"更新于2024-08-15"},
              {"source":"5","sourceid":"","name":"分组节点","pic":"","info":"0个列表"}
            ]}
        """.trimIndent()

        val list = provider.parseToplists(body)
        assertNotNull(list)
        assertEquals(2, list.size)
        assertEquals("kw__93", list[0].id)
        assertEquals("酷我飙升榜", list[0].name)
        assertEquals("http://img/93.png", list[0].cover)
        assertEquals("更新于2024-08-15", list[0].updateInfo)
    }

    @Test
    fun `榜单曲目映射 songmid 时长与音质`() {
        val body = """
            {"name":"酷我飙升榜","musiclist":[
              {"id":"677880660","name":"我心咋能不慌呢 (青衣戏腔版)","artist":"余音绕梁",
               "album":"我心咋能不慌呢（青衣戏腔版）","albumid":"110100626",
               "duration":"2","song_duration":"218",
               "formats":"AAC48|ALFLAC|MP3128|MP3H|OGG192"}
            ]}
        """.trimIndent()

        val songs = provider.parseBangSongs(body)
        assertNotNull(songs)
        val song = songs.single()
        assertEquals("677880660", song.songmid)
        assertEquals("我心咋能不慌呢 (青衣戏腔版)", song.name)
        assertEquals("余音绕梁", song.singer)
        assertEquals("110100626", song.albumId)
        assertEquals(218L, song.intervalSec)
        assertEquals(listOf("128k", "320k", "flac"), song.types.map { it.type })
        // kbangserver 的 formats 只有档位没有字节数，size 必须留空（界面别渲染空串）。
        assertTrue(song.types.all { it.size.isEmpty() })
        assertEquals("kw", song.source)
    }

    @Test
    fun `非数字榜单 id 直接拒绝不再发请求`(): Unit = runBlocking {
        val result = provider.toplistSongs("bodian/abc", page = 1)
        assertEquals(null, result.data)
        assertIs<MetadataError.Unsupported>(result.error)
    }
}
