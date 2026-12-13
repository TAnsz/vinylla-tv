package com.vinylla.tv.designsystem.perf

import java.util.concurrent.atomic.AtomicLongArray

/**
 * debug 重组/绘制计数（替代真机上拿不到的主线程栈）。
 *
 * 背景：gfxinfo 显示 slow UI thread 134/141、slow issue draw commands 115、GPU 仅 21–22ms
 * → 瓶颈在 UI 线程每帧录制大量绘制命令。非 root 拿不到 Java 栈，用计数法定位。
 *
 * 由 app 启动时调 [init]（注入 BuildConfig.DEBUG）；未 init 时 [bump] 直接 return，
 * release 与未初始化场景零开销（一次 volatile 读 + 分支）。
 * wire 一行（PerfWireInstaller 每 5 秒取走打 logcat）：
 * `PerfWire: counts window=5s root=n card=n cover=n cover_draw=n bar=n rail=n imgreq=n home=n player=n`
 */
object PerfCounters {

    enum class Counter {
        /** MainActivity 根内容重组 */
        ROOT,
        /** 媒体卡片重组（GlassMediaCard / 榜单卡 / 列表行） */
        CARD,
        /** 封面组合（GlassCover） */
        COVER,
        /** 封面绘制（GlassCover drawWithContent 执行一次 +1，区分重组 vs 绘制） */
        COVER_DRAW,
        /** 播放条重组（M3NowPlayingBar） */
        BAR,
        /** rail 项重组（M3NavItem） */
        RAIL,
        /** Coil 图片请求 onStart */
        IMGREQ,
        /** 首页根内容重组 */
        HOME,
        /** 播放页根内容重组 */
        PLAYER,
    }

    private val COUNT = Counter.entries.size
    private val sums = AtomicLongArray(COUNT)

    /** 开关：app 启动时 init(BuildConfig.DEBUG)；false 时 bump 全部短路 */
    @Volatile
    var enabled: Boolean = false
        private set

    fun init(enabled: Boolean) {
        this.enabled = enabled
    }

    /** 线程安全自增；未启用时一次 volatile 读即返回 */
    fun bump(c: Counter) {
        if (!enabled) return
        sums.incrementAndGet(c.ordinal)
    }

    /** debug 内部计数（统计核对用） */
    fun debugGet(c: Counter): Long = sums.get(c.ordinal)

    /**
     * 取走并清零全部计数，按 wire 格式拼行（每 5 秒调用）。
     * 空窗口（全零）不打行，返回 null。
     */
    fun flushCountsLine(windowSeconds: Int = 5): String? {
        val vals = LongArray(COUNT) { sums.getAndSet(it, 0) }
        if (vals.all { it == 0L }) return null
        return buildString {
            append("counts window=").append(windowSeconds).append("s")
            Counter.entries.forEachIndexed { i, c ->
                append(' ').append(c.name.lowercase()).append('=').append(vals[i])
            }
        }
    }
}
