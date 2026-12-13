package com.vinylla.tv.player.cache

import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * 音频文件磁盘缓存（Media3 SimpleCache，边播边存的流式缓存）。
 *
 * 分工：[com.vinylla.tv.metadata.model.UrlCache] 是「取址结果」缓存（URL 30 分钟），
 * 本类是「音频内容」缓存——播过的片段重播直接命中本地，不再打网络。
 * 缓存 key 用完整 URL（Media3 默认），不做二次加工。
 *
 * 上限：LRU 淘汰；limit == 0 表示不限（NoOp evictor）。
 * 改上限 / 清空需要 release SimpleCache 后重建——release 前必须先停用引用它的数据源，
 * 所以重建走 [PlayerController] 的「下一曲生效」路径：重建后下一次 loadCurrent 自动接上，
 * 播放中调用不会崩（数据源在上游 release 前持有旧实例，播完释放）。
 */
object AudioCache {

    /** 上限档位：300MB / 1GB / 2GB / 5GB / 0(不限)。 */
    val AVAILABLE_LIMITS: List<Long> = listOf(
        300L * 1024 * 1024,
        1024L * 1024 * 1024,
        2L * 1024 * 1024 * 1024,
        5L * 1024 * 1024 * 1024,
        0L,
    )

    const val DEFAULT_LIMIT_BYTES: Long = 1024L * 1024 * 1024 // 1GB

    const val CACHE_DIR_NAME = "audio-cache"

    @Volatile
    private var cache: SimpleCache? = null

    @Volatile
    private var limit: Long = DEFAULT_LIMIT_BYTES

    private val lock = Any()

    private class NoOpCacheEvictor : androidx.media3.datasource.cache.CacheEvictor {
        override fun requiresCacheSpanTouches(): Boolean = false
        override fun onCacheInitialized() = Unit
        override fun onStartFile(
            cache: androidx.media3.datasource.cache.Cache,
            key: String,
            position: Long,
            length: Long,
        ) = Unit
        override fun onSpanAdded(cache: androidx.media3.datasource.cache.Cache, span: androidx.media3.datasource.cache.CacheSpan) = Unit
        override fun onSpanRemoved(cache: androidx.media3.datasource.cache.Cache, span: androidx.media3.datasource.cache.CacheSpan) = Unit
        override fun onSpanTouched(cache: androidx.media3.datasource.cache.Cache, oldSpan: androidx.media3.datasource.cache.CacheSpan, newSpan: androidx.media3.datasource.cache.CacheSpan) = Unit
    }

    /**
     * 取（或惰性建）SimpleCache 实例。
     * @param cacheDir 缓存目录（filesDir/audio-cache）。参数仅为测试注入，生产不传。
     */
    fun get(cacheDir: File? = null): SimpleCache = synchronized(lock) {
        cache ?: SimpleCache(
            cacheDir ?: throw IllegalArgumentException("cacheDir 必须提供（首次调用时注入 filesDir/audio-cache）"),
            if (limit == 0L) NoOpCacheEvictor() else LeastRecentlyUsedCacheEvictor(limit),
        ).also { cache = it }
    }

    /**
     * 包一层缓存数据源。只对 http(s) 上游生效；调用方负责只在 http(s) 媒体上传入。
     */
    fun dataSourceFactory(
        upstream: DataSource.Factory,
        cacheDir: File,
    ): CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(get(cacheDir))
        .setUpstreamDataSourceFactory(upstream)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    fun sizeBytes(): Long = synchronized(lock) {
        cache?.cacheSpace ?: 0L
    }

    fun limitBytes(): Long = synchronized(lock) { limit }

    fun availableLimits(): List<Long> = AVAILABLE_LIMITS

    /**
     * 变更上限：需 release 旧 SimpleCache 再惰性重建。
     * 结论（报给设置页）：改上限**下一次播放生效**——旧实例在播放中仍被数据源引用，
     * 立即 release 会崩；这里标记重建，PlayerController 下一次 loadCurrent 走新实例。
     */
    fun setLimitBytes(newLimit: Long) = synchronized(lock) {
        if (newLimit == limit) return
        limit = newLimit
        // release 旧的：正在播的实例不立即替换（数据源还引用它），
        // 置空后下一次 get() 重建，重建后新数据源接新缓存。
        cache = null
    }

    /**
     * 清空：与 setLimit 同理，release + 删目录 + 惰性重建。
     * 播放中调用：当前曲目继续播（旧实例），下一次播放接新目录。
     */
    fun clear() = synchronized(lock) {
        cache = null
    }

    /** 目录级清理（配合 clear，在下一次重建前删除旧目录内容）。 */
    fun purgeDirectory(cacheDir: File) = synchronized(lock) {
        cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }
}
