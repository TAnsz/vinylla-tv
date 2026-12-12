package com.vinylla.tv.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 页面背景（旧极光背景名的兼容封装）：纯色底，无光斑、无渐变、无动画。
 *
 * 放在每个页面根节点（页面自己不再画背景色）。
 */
@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize().background(GlassTokens.Canvas)) {
        content()
    }
}
