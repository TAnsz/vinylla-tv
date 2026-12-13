package com.vinylla.tv

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.metrics.performance.JankStats
import java.util.concurrent.atomic.AtomicReference

/**
 * Android 侧 PerfWire 装配：debug 构建挂 JankStats，每 5 秒打一行。
 *
 * 场景标注用 [PerfWire.scene]（@Volatile 赋值，零开销）；
 * release 构建不挂（无依赖、无日志），整个类只被 MainActivity 的 debug 分支引用。
 */
object PerfWireInstaller {

    private const val TAG = "PerfWire"
    private const val FLUSH_INTERVAL_MS = 5000L

    @Volatile
    private var jankStats: JankStats? = null

    private val handlerRef = AtomicReference<Handler?>()

    fun install(activity: Activity) {
        // 硬要求：诊断代码绝不能影响主流程。任何异常只打一行日志后放弃。
        runCatching {
            if (jankStats != null) return // 幂等：singleTask 只装一次
            // JankStats 要求 DecorView 已建立，必须在 setContentView 之后调用
            // （调用方用 decorView.post 保证时机）。
            val window = activity.window
            val stats = JankStats.createAndTrack(window) { frameInfo ->
                val durNs = frameInfo.frameDurationUiNanos
                PerfWire.recordFrame(durNs / 1_000_000.0)
            }
            // 统计侧用 PerfWire.JANK_THRESHOLD_MS（33ms）自行判定 janky，无需改启发式
            jankStats = stats

            val handler = Handler(Looper.getMainLooper())
            handlerRef.set(handler)
            handler.postDelayed(object : Runnable {
                override fun run() {
                    PerfWire.flushLine()?.let { Log.i(TAG, it) }
                    com.vinylla.tv.designsystem.perf.PerfCounters.flushCountsLine()?.let { Log.i(TAG, it) }
                    handler.postDelayed(this, FLUSH_INTERVAL_MS)
                }
            }, FLUSH_INTERVAL_MS)
            Log.i(TAG, "installed")
        }.onFailure {
            Log.w(TAG, "install failed: ${it.message}")
            jankStats = null
        }
    }

    fun teardown() {
        jankStats?.isTrackingEnabled = false
        jankStats = null
        handlerRef.getAndSet(null)?.removeCallbacksAndMessages(null)
    }
}
