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
 * - TV 判定：Leanback 或 Television 系统特性。真机 MiTV-ASSU0 实测
 *   dumpsys：物理 3840x2160 / override 1920x1080 / **density 320**，即
 *   LocalDensity.density 本来就是 2.0，1dp=2px 已经成立——TV 分支的补偿
 *   在该机上系数为 1（空操作，无任何视觉变化）；该补偿只对非 320dpi 的
 *   机型生效，用于把密度拉回设计基准。adb `input` 的 tap 坐标与
 *   uiautomator dump 报告空间不一致（需 ×0.75）是设备工具侧坐标空间
 *   的坑，与本补偿、与 App 布局无关。
 * - 非 TV（手机等）：整树 density 缩小到 0.65 倍，dp 与 sp 一并缩小，
 *   10-foot 布局按比例整体收窄，内容在手机屏幕上可见。布局逻辑、
 *   焦点顺序、按键处理全部不变——只是度量变小。
 */

/** 手机端缩放倍率：1080p 逻辑布局 × 0.65，内容在常见手机宽度内可见。 */
const val DeviceScaleFactor = 0.65f

/** 设计基准 density：全部布局常量按 1080p/1dp=2px（320dpi → density 2.0）落地。 */
const val DesignDensity = 2.0f

/**
 * TV 密度补偿系数（纯函数，可单测、幂等）：设计按 density 2.0 落地。
 * **真机 override density=320（density 2.0）时系数为 1，无视觉变化**；
 * 该补偿只对非 320dpi 机型生效，用于把密度拉回设计基准。已补偿树
 * （base 已是 2.0）再套一层仍返回 1，嵌套 DeviceScaleBox 不叠加。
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
