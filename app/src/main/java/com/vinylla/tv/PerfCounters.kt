package com.vinylla.tv

import java.util.concurrent.atomic.AtomicLongArray

/**
 * debug 重组/绘制计数（替代真机上拿不到的主线程栈）。
 *
 * 背景：gfxinfo 显示 slow UI thread 134/141、slow issue draw commands 115、GPU 仅 21–22ms
 * → 瓶颈在 UI 线程每帧录制大量绘制命令。非 root 拿不到 Java 栈，用计数法定位：
 * 各热点（重组、卡片、封面、播放条、rail、图片请求）自增计数，5 秒定时器打一行。
 *
 * release 构建零开销：release 版 [PerfCountersExt.bump] 是空函数（见 PerfCountersExt.kt
 * 的 source set 说明），计数点调用编译后为 no-op，不分配对象。
 */
object PerfCounters {

    enum class Counter {
        /** MainActivity 根内容重组（RootComposition） */
        ROOT,
        /** 媒体卡片重组（GlassMediaCard / 榜单卡 / 列表行） */
        CARD,
        /** 封面组合（GlassCover） */
        COVER,
        /** 播放条重组（NowPlayingBar） */
        BAR,
        /** rail 项重组（M3NavItem） */
        RAIL,
        /** Coil 图片请求 onStart */
        IMGREQ,
        /** 首页容器重组 */
        HOME,
        /** 播放页重组 */
        PLAYER,
    }

    private val COUNT = Counter.entries.size
    private val sums = AtomicLongArray(COUNT)

    /** 线程安全自增；仅 debug 构建被调用 */
    fun bump(c: Counter) {
        sums.incrementAndGet(c.ordinal)
    }

    /** debug 内部计数（单测与统计用） */
    fun debugGet(c: Counter): Long = sums.get(c.ordinal)

    /**
     * 取走并清零全部计数，按 wire 格式拼行（每 5 秒调用）：
     * `PerfWire: counts window=5s root=<n> card=<n> cover=<n> bar=<n> rail=<n> imgreq=<n> home=<n> player=<n>`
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

/**
 * 计数点调用入口。release 的零开销由调用侧的 `if (BuildConfig.DEBUG)` 分支保证——
 * 调用点统一写 `if (BuildConfig.DEBUG) PerfCounters.bump(...)`，R8 在 release
 * 里把死分支整个删掉，不分配对象。不引入 source set 复杂度。
 */

