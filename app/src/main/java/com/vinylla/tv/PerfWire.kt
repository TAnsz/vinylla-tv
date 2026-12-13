package com.vinylla.tv

import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * 帧诊断打点：聚合帧耗时并按固定格式输出。
 *
 * 纯 Kotlin、无 Android 依赖，聚合与格式化抽在这里以便 JVM 单测钉住口径。
 * Android 侧（MainActivity debug 构建）用 JankStats 回调喂数据，
 * 每 5 秒由一个 handler 周期性调用 [flushLine] 打到 logcat。
 *
 * TAG 固定 `PerfWire`，行格式：
 * `PerfWire: scene=<场景> frames=<n> janky=<n> p50=<ms> p95=<ms> max=<ms>`
 */
object PerfWire {

    /** jank 判定阈值：帧耗时超过预算（16.67ms）的 2 倍算 janky，与 JankStats 默认一致 */
    const val JANK_THRESHOLD_MS = 33.0

    /** 场景标签，@Volatile 只赋值不分配，scene() 零开销 */
    @Volatile
    var scene: String = "home"
        private set

    private val durations = AtomicReference(mutableListOf<Double>())

    /** 轻量场景切换：只赋一个 volatile 字符串，无 IO 无分配 */
    fun scene(name: String) {
        scene = name
    }

    /** JankStats/FrameMetrics 回调喂数据（毫秒），线程安全 */
    fun recordFrame(durationMs: Double) {
        durations.get().add(durationMs)
    }

    /** 一帧都不管聚合的数据类（单测友好） */
    data class Stats(
        val frames: Int,
        val janky: Int,
        val p50Ms: Double,
        val p95Ms: Double,
        val maxMs: Double,
    )

    /**
     * 聚合纯函数：输入一组帧时长（ms）→ 输出统计。
     * p50/p95 用最近邻秩取法（ceil(rank)-1），与 JankStats 百分位口径一致。
     */
    fun aggregate(sortedMs: List<Double>): Stats {
        if (sortedMs.isEmpty()) return Stats(0, 0, 0.0, 0.0, 0.0)
        val sorted = sortedMs.sorted()
        fun pct(rank: Double): Double {
            val idx = (Math.ceil(rank * sorted.size) - 1).toInt().coerceIn(0, sorted.size - 1)
            return sorted[idx]
        }
        val janky = sorted.count { it > JANK_THRESHOLD_MS }
        return Stats(
            frames = sorted.size,
            janky = janky,
            p50Ms = pct(0.50),
            p95Ms = pct(0.95),
            maxMs = sorted.last(),
        )
    }

    /** 固定格式化（单测钉口径），例：`scene=home frames=300 janky=12 p50=15.2 p95=38.7 max=120.4` */
    fun format(stats: Stats, sceneName: String = scene): String = String.format(
        Locale.US,
        "scene=%s frames=%d janky=%d p50=%.1f p95=%.1f max=%.1f",
        sceneName, stats.frames, stats.janky, stats.p50Ms, stats.p95Ms, stats.maxMs,
    )

    /**
     * 取走当前缓冲并聚合成一行（每 5 秒由 Android 侧调用）。
     * 返回 null 表示这 5 秒没有任何帧（App 在后台），不打行。
     */
    fun flushLine(): String? {
        val buf = durations.getAndSet(mutableListOf())
        if (buf.isEmpty()) return null
        return format(aggregate(buf))
    }

    /** 清空缓冲（测试用） */
    fun reset() {
        durations.getAndSet(mutableListOf())
    }
}
