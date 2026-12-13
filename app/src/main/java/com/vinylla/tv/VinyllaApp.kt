package com.vinylla.tv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * 全局 Coil ImageLoader（卡顿优化 P1，对照 Aerial 拆解报告）：
 *
 * - 内存缓存 = 可用内存 25% 上限（Aerial 同口径，TV 大图多、防 OOM 与重复解码）。
 * - 磁盘缓存 200MB：冷启动直出上次封面，不用重新拉网络。
 * - allowHardware(true)：封面都是 IMMUABLE 位图，走硬件位图省一份内存拷贝。
 * - crossfade 关闭：TV 上淡入看起来像卡顿（Aerial 结论）。
 * - 请求 key 带目标尺寸：同一 URL 不同显示尺寸各自缓存，避免拿原图缩放。
 *
 * manifest 已注册 android:name=".VinyllaApp"。
 */
class VinyllaApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        // 计数器开关：debug 构建才启用（PerfCounters 下沉 designsystem 后统一由 enabled 挡）
        com.vinylla.tv.designsystem.perf.PerfCounters.init(BuildConfig.DEBUG)
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(200L * 1024 * 1024)
                    .build()
            }
            .allowHardware(true)
            .crossfade(false)
            .eventListener(object : coil.EventListener {
                // 图片请求计数（PerfCounters.IMGREQ）：由 enabled 统一挡（debug 才 init true）
                override fun onStart(request: coil.request.ImageRequest) {
                    com.vinylla.tv.designsystem.perf.PerfCounters.bump(
                        com.vinylla.tv.designsystem.perf.PerfCounters.Counter.IMGREQ,
                    )
                }
            })
            .build()
}
