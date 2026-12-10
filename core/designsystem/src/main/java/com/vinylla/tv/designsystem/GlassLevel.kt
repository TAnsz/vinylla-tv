package com.vinylla.tv.designsystem

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * 玻璃质量三档。ordinal 越大越贵，策略里只允许往小降。
 *
 * - [GRADIENT]：多层半透明 + 内高光 + 渐变描边，全机型基底，零模糊开销。
 * - [PRE_BLUR]：把背景图（封面等）缩小后模糊一次并缓存，运行时只贴一张静态图。
 * - [REALTIME_BLUR]：用 RenderEffect 对小区域背景做逐帧模糊，API 33+ 另加 AGSL 局部流光。
 */
enum class GlassLevel(val label: String) {
    GRADIENT("渐变基底"),
    PRE_BLUR("预渲染模糊"),
    REALTIME_BLUR("实时模糊"),
    ;

    /** 是否比 [other] 便宜（用于只降不升的判定）。 */
    fun isCheaperThan(other: GlassLevel): Boolean = ordinal < other.ordinal
}

/** 运行时能力探测：决定某台机器最高能到哪一档。 */
object GlassCapabilities {

    /** RenderEffect 实时模糊需要 API 31（S）。 */
    val supportsRenderEffect: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /** AGSL RuntimeShader 需要 API 33（Tiramisu）。 */
    val supportsRuntimeShader: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** PowerManager 热状态回调需要 API 29（Q）。 */
    val supportsThermalApi: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /** 这台设备的天花板：低于 API 31 永远拿不到实时模糊。 */
    fun maxLevel(): GlassLevel =
        if (supportsRenderEffect) GlassLevel.REALTIME_BLUR else GlassLevel.PRE_BLUR

    /**
     * 初始档位：按 API 与内存粗分档，只作为起点，后续只降不升。
     * 低内存设备（isLowRamDevice 或 memoryClass < 192MB）直接不给实时模糊。
     */
    fun recommendedLevel(context: Context): GlassLevel {
        val max = maxLevel()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val lowRam = am?.isLowRamDevice == true ||
            (am != null && am.memoryClass < 192)
        return if (lowRam) GlassLevel.PRE_BLUR else max
    }
}
