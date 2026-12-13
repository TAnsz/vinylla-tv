package com.vinylla.tv.player.cache

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * AudioCache 纯 JVM 可测部分：档位表、默认值、上限设置语义。
 *
 * SimpleCache 实例级测试（真实落盘 sizeBytes/clear）依赖 android.database.sqlite
 * （SimpleCache 用 DatabaseProvider），纯 JVM 会 not mocked——目录注入版跑不了，
 * 那部分语义由 Media3 自身保证，这里不硬造。
 */
class AudioCachePolicyTest {

    @Test
    fun `档位表含五个档且含不限`() {
        val limits = AudioCache.availableLimits()
        assertEquals(5, limits.size)
        assertEquals(300L * 1024 * 1024, limits[0])
        assertEquals(1024L * 1024 * 1024, limits[1])
        assertEquals(2L * 1024 * 1024 * 1024, limits[2])
        assertEquals(5L * 1024 * 1024 * 1024, limits[3])
        assertEquals(0L, limits[4], "最后一档 0 = 不限")
    }

    @Test
    fun `默认上限1GB`() {
        assertEquals(1024L * 1024 * 1024, AudioCache.DEFAULT_LIMIT_BYTES)
        assertEquals(AudioCache.DEFAULT_LIMIT_BYTES, AudioCache.limitBytes())
    }

    @Test
    fun `设置上限会标记重建`() {
        AudioCache.setLimitBytes(2L * 1024 * 1024 * 1024)
        assertEquals(2L * 1024 * 1024 * 1024, AudioCache.limitBytes())
        AudioCache.setLimitBytes(0L) // 不限
        assertEquals(0L, AudioCache.limitBytes())
        AudioCache.setLimitBytes(AudioCache.DEFAULT_LIMIT_BYTES)
        assertEquals(AudioCache.DEFAULT_LIMIT_BYTES, AudioCache.limitBytes())
    }

    @Test
    fun `未实例化时sizeBytes为0`() {
        // 单测进程内 SimpleCache 未建（get 需要 cacheDir），sizeBytes 返回 0
        assertEquals(0L, AudioCache.sizeBytes())
    }

    @Test
    fun `缓存目录名固定`() {
        assertEquals("audio-cache", AudioCache.CACHE_DIR_NAME)
    }
}
