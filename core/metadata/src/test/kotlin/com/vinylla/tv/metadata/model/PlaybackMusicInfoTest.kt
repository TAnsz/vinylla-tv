package com.vinylla.tv.metadata.model

import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.MusicType
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackMusicInfoTest {

    private val meta = MusicMetadata(
        source = "kg",
        songmid = "32100650",
        name = "晴天",
        singer = "周杰伦",
        albumName = "叶惠美",
        albumId = "966846",
        intervalSec = 269,
        hash = "HASH128",
        strMediaMid = "MEDIA_MID",
        copyrightId = "COPYRIGHT_ID",
        lrcUrl = "https://lrc.example/x.lrc",
        types = listOf(MusicType("128k", "3.19 MiB")),
    )

    @Test
    fun `legacy 模式只输出旧格式字段`() {
        val json = buildLxMusicInfo(meta, legacy = true)
        assertTrue(json.contains("\"name\":\"晴天\""))
        assertTrue(json.contains("\"singer\":\"周杰伦\""))
        assertTrue(json.contains("\"songmid\":\"32100650\""))
        assertTrue(json.contains("\"albumId\":\"966846\""))
        assertTrue(json.contains("\"types\""))
        assertTrue(json.contains("\"_types\""))
        assertFalse(json.contains("\"hash\""))
        assertFalse(json.contains("\"strMediaMid\""))
        assertFalse(json.contains("\"copyrightId\""))
        assertFalse(json.contains("\"lrcUrl\""))
    }

    @Test
    fun `增强模式补充五平台取址字段`() {
        val json = buildLxMusicInfo(meta, legacy = false)
        assertTrue(json.contains("\"hash\":\"HASH128\""))
        assertTrue(json.contains("\"strMediaMid\":\"MEDIA_MID\""))
        assertTrue(json.contains("\"copyrightId\":\"COPYRIGHT_ID\""))
        assertTrue(json.contains("\"lrcUrl\":\"https://lrc.example/x.lrc\""))
        assertTrue(json.contains("\"interval\":\"04:29\""))
    }

    @Test
    fun `开关默认关闭且 system property 可开启`() {
        System.clearProperty(MUSICINFO_LEGACY_PROPERTY)
        assertFalse(isLegacyMusicInfo(null))

        System.setProperty(MUSICINFO_LEGACY_PROPERTY, "true")
        try {
            assertTrue(isLegacyMusicInfo(null))
        } finally {
            System.clearProperty(MUSICINFO_LEGACY_PROPERTY)
        }

        System.setProperty(MUSICINFO_LEGACY_PROPERTY, "1")
        try {
            assertTrue(isLegacyMusicInfo(null))
        } finally {
            System.clearProperty(MUSICINFO_LEGACY_PROPERTY)
        }
    }
}
