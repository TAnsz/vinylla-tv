package com.vinylla.tv.designsystem

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
/**
 * 手机自适应缩放（任务：手机能看到内容，电视端行为零变化）。
 *
 * - TV 判定：Leanback 或 Television 系统特性。TV 设备不包任何缩放，界面与
 *   既有行为完全一致（DP 值原样，焦点、滚动、按键链路不受影响）。
 * - 非 TV（手机等）：整树 density 缩小到 0.65 倍，dp 与 sp 一并缩小，
 *   10-foot 布局按比例整体收窄，内容在手机屏幕上可见。布局逻辑、
 *   焦点顺序、按键处理全部不变——只是度量变小。
 */

/** 手机端缩放倍率：1080p 逻辑布局 × 0.65，内容在常见手机宽度内可见。 */
const val DeviceScaleFactor = 0.65f

/** 设计基准 density：全部布局常量按 1080p/1dp=2px（320dpi → density 2.0）落地。 */
const val DesignDensity = 2.0f

/**
 * TV 密度补偿系数（纯函数，可单测、幂等）：设计按 density 2.0 落地，
 * 真机 density 不同时把 density 覆盖到 [DesignDensity]，让布局与命中测试
 * 回到同一坐标系（此前真机 240dpi 视觉比稿小约 25%，tap 要 ×0.75 才点中）。
 * 2.0（320dpi 真机/已补偿树）返回 1，嵌套不叠加；1.5（240dpi）返回 4/3。
 */
fun tvDensityFactor(baseDensity: Float): Float = DesignDensity / baseDensity

/** 当前设备是否 TV（缩放策略依据）。 */
class DeviceScale(val isTv: Boolean) {
    /** 非 TV 设备才需要缩。 */
    val needsScale: Boolean get() = !isTv
}

val LocalDeviceScale = staticCompositionLocalOf { DeviceScale(isTv = true) }

fun detectIsTv(context: Context): Boolean {
    val pm = context.packageManager
    return pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
}

@Composable
fun rememberDeviceScale(): DeviceScale {
    val context = LocalContext.current
    return remember { DeviceScale(isTv = detectIsTv(context)) }
}

/**
 * 包一层设备缩放：TV 把 density 补到设计基准 2.0（幂等）；非 TV 用缩小后的
 * density 覆盖，树内 dp/sp 全部按 [DeviceScaleFactor] 缩放。
 */
@Composable
fun DeviceScaleBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scale = rememberDeviceScale()
    val base = LocalDensity.current
    val factor = if (scale.needsScale) DeviceScaleFactor else tvDensityFactor(base.density)
    val scaled = remember(base, factor) {
        Density(base.density * factor, base.fontScale)
    }
    CompositionLocalProvider(LocalDensity provides scaled) {
        androidx.compose.foundation.layout.Box(modifier = modifier) { content() }
    }
}
