package com.vinylla.tv.designsystem

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember

/**
 * 按机型能力一次性决定玻璃档位，全程只降不升：
 * - API < 31 或低内存设备直接 PRE_BLUR 以下（recommendedLevel 已处理）；
 * - 档位高于 GRADIENT 时挂 [FrameBudgetProbe]，连续丢帧自动降档。
 *
 * 在根 composable（MainActivity）remember 一次并注入 LocalGlassQualityPolicy。
 */
@Composable
fun rememberGlassQualityPolicy(context: Context): DefaultGlassQualityPolicy {
    val policy = remember {
        DefaultGlassQualityPolicy(GlassCapabilities.recommendedLevel(context))
    }
    // 档位高于渐变档才挂帧预算探针；降档后 DisposableEffect 自动换 key、先 detach。
    if (policy.level > GlassLevel.GRADIENT) {
        DisposableEffect(policy) {
            val probe = FrameBudgetProbe(policy)
            probe.attach()
            onDispose { probe.detach() }
        }
    }
    return policy
}
