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
 * 包一层设备缩放：TV 直接透传 children（零变化）；非 TV 用缩小后的
 * density 覆盖，树内 dp/sp 全部按 [DeviceScaleFactor] 缩放。
 */
@Composable
fun DeviceScaleBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scale = rememberDeviceScale()
    if (scale.needsScale) {
        val base = LocalDensity.current
        val scaled = remember(base) {
            Density(base.density * DeviceScaleFactor, base.fontScale)
        }
        CompositionLocalProvider(LocalDensity provides scaled) {
            androidx.compose.foundation.layout.Box(modifier = modifier) { content() }
        }
    } else {
        androidx.compose.foundation.layout.Box(modifier = modifier) { content() }
    }
}
