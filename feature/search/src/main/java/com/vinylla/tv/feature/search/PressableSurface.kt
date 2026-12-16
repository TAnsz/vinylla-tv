package com.vinylla.tv.feature.search

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.KeyEvent
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceColors
import androidx.tv.material3.SurfaceDefaults
import com.vinylla.tv.designsystem.VinyllaPressable
import com.vinylla.tv.designsystem.vinyllaFocusBorder
import com.vinylla.tv.designsystem.vinyllaFocusScale

/**
 * 契约 v1 §3 的落地壳：**Surface 只画底，交互全部走 [VinyllaPressable]**。
 *
 * `VinyllaPressable` = 确定键只在 KeyUp 且按压始于本控件时触发（Aerial byKey 口径），
 * 触摸 tap = 聚焦 + 抬起触发；它不画任何视觉，所以：
 * - 焦点环：`vinyllaFocusBorder`（内描边：失焦 1dp 18%、聚焦 2dp 实色、180ms）；
 * - 缩放：`vinyllaFocusScale`（全站唯一 1.04 弹簧，契约 §7）。
 *
 * 替代 `Modifier.clickable`：clickable 是「按下即触发」且没有按压起点校验，
 * 方向键长按会连发、长按开弹层后松键还会误触。
 */
@Composable
internal fun PressableSurface(
    onClick: () -> Unit,
    shape: Shape,
    focused: Boolean,
    onFocusedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    label: String? = null,
    onKey: ((KeyEvent) -> Boolean)? = null,
    colors: SurfaceColors = SurfaceDefaults.colors(),
    content: @Composable BoxScope.() -> Unit,
) {
    VinyllaPressable(
        onClick = onClick,
        enabled = enabled,
        focusRequester = focusRequester,
        label = label,
        onKey = onKey,
        modifier = modifier
            .vinyllaFocusBorder(focused = focused, shape = shape)
            .onFocusChanged { onFocusedChange(it.isFocused) }
            .vinyllaFocusScale(focused),
    ) {
        Surface(
            // 贴内容自适应（总管 12-16，与 settings 同款修法）：原 fillMaxSize 在
            // Row 无 weight 场景会让第一个控件吃掉全部宽度。需要满宽的调用方
            // （结果行 fillMaxWidth / 键盘键 fillMaxWidth+height）已显式传入。
            modifier = Modifier,
            shape = shape,
            colors = colors,
            content = content,
        )
    }
}
