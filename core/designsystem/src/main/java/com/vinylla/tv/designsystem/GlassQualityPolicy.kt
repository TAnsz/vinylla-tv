package com.vinylla.tv.designsystem

import android.util.Log
import android.view.Choreographer
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 降档原因，供日志与调试面板展示。 */
enum class GlassDowngradeReason(val label: String) {
    UNSUPPORTED_API("系统版本不支持"),
    LOW_MEMORY("低内存设备"),
    FRAME_DROPS("连续丢帧"),
    THERMAL("机身过热"),
    MANUAL("手动指定"),
}

/** 降档事件。 */
data class GlassDowngradeEvent(
    val from: GlassLevel,
    val to: GlassLevel,
    val reason: GlassDowngradeReason,
)

/**
 * 玻璃质量策略：决定当前档位。
 * 铁律：只降不升——[requestLevel] 里任何高于当前档位的请求都会被忽略。
 */
@Stable
interface GlassQualityPolicy {
    val level: GlassLevel

    /** 允许注入的降档观测入口（埋点、日志、调试面板）。 */
    var onDowngrade: ((GlassDowngradeEvent) -> Unit)?

    /** 请求切到某档；只接受比当前便宜的档位，否则忽略并返回 false。 */
    fun requestLevel(target: GlassLevel, reason: GlassDowngradeReason): Boolean

    /** 上报一帧耗时（纳秒），供帧预算保护使用。 */
    fun reportFrameDuration(nanos: Long)

    /** 上报热状态（[android.os.PowerManager.THERMAL_STATUS_*]），严重时降档。 */
    fun reportThermalStatus(status: Int)
}

/** 帧预算保护参数。 */
data class GlassFrameBudget(
    /** 目标帧间隔（纳秒），60Hz 约 16.7ms。 */
    val targetNanos: Long = 16_666_667L,
    /** 单帧超过 target * 该倍数算丢帧。 */
    val dropFactor: Float = 1.6f,
    /** 连续丢帧达到该次数就降一档。 */
    val consecutiveDrops: Int = 12,
    /** 连续丢帧计数在这么多帧正常后清零。 */
    val recoverFrames: Int = 30,
)

/** 默认实现：起始档位按机型能力取，运行时只降不升。 */
class DefaultGlassQualityPolicy(
    initial: GlassLevel,
    private val budget: GlassFrameBudget = GlassFrameBudget(),
    private val logger: (String) -> Unit = { Log.i(TAG, it) },
) : GlassQualityPolicy {

    // 用 Compose 状态承载当前档位：GlassSurface 读 policy.level 时才能随降档重组。
    private var levelState by mutableStateOf(initial)

    override val level: GlassLevel get() = levelState

    private val _events = MutableStateFlow<GlassDowngradeEvent?>(null)

    /** 最近一次降档事件，供演示页显示。 */
    val lastEvent: StateFlow<GlassDowngradeEvent?> = _events.asStateFlow()

    override var onDowngrade: ((GlassDowngradeEvent) -> Unit)? = null

    private var drops = 0
    private var goodFrames = 0

    override fun requestLevel(target: GlassLevel, reason: GlassDowngradeReason): Boolean {
        val current = levelState
        if (!target.isCheaperThan(current)) return false // 只降不升
        levelState = target
        drops = 0
        goodFrames = 0
        val event = GlassDowngradeEvent(current, target, reason)
        _events.value = event
        logger("玻璃降档 ${current.name} -> ${target.name}（${reason.label}）")
        onDowngrade?.invoke(event)
        return true
    }

    override fun reportFrameDuration(nanos: Long) {
        // 已经在最低档，无需再测。
        if (levelState == GlassLevel.GRADIENT) return
        val limit = (budget.targetNanos * budget.dropFactor).toLong()
        if (nanos > limit) {
            drops++
            goodFrames = 0
            if (drops >= budget.consecutiveDrops) {
                val next = if (levelState == GlassLevel.REALTIME_BLUR) {
                    GlassLevel.PRE_BLUR
                } else {
                    GlassLevel.GRADIENT
                }
                requestLevel(next, GlassDowngradeReason.FRAME_DROPS)
            }
        } else {
            goodFrames++
            if (goodFrames >= budget.recoverFrames) drops = 0
        }
    }

    override fun reportThermalStatus(status: Int) {
        // THERMAL_STATUS_SEVERE = 3 及以上视为过热。
        if (status >= 3) requestLevel(GlassLevel.GRADIENT, GlassDowngradeReason.THERMAL)
    }

    @VisibleForTesting
    fun resetForTest(level: GlassLevel) {
        levelState = level
        drops = 0
        goodFrames = 0
    }

    companion object {
        const val TAG = "GlassQuality"
    }
}

/**
 * 帧预算探针：用 [Choreographer] 统计相邻两帧的间隔。
 * 只有开启实时模糊时才 attach；降档后立即 detach，不给低档位添负担。
 */
class FrameBudgetProbe(private val policy: GlassQualityPolicy) {

    private var lastFrameNanos = 0L
    private var attached = false

    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val prev = lastFrameNanos
            lastFrameNanos = frameTimeNanos
            if (prev != 0L) policy.reportFrameDuration(frameTimeNanos - prev)
            if (attached) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun attach() {
        if (attached) return
        attached = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(callback)
    }

    fun detach() {
        if (!attached) return
        attached = false
        Choreographer.getInstance().removeFrameCallback(callback)
    }
}

/** 全局注入点：未提供时用最保守的渐变档，避免意外上实时模糊。 */
val LocalGlassQualityPolicy = staticCompositionLocalOf<GlassQualityPolicy> {
    DefaultGlassQualityPolicy(GlassLevel.GRADIENT)
}
