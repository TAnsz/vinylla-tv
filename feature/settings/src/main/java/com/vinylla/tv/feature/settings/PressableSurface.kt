package com.vinylla.tv.feature.settings

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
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
 * `VinyllaPressable` = 确定键只在 KeyUp 且按压始于本控件时触发；触摸 tap = 聚焦 + 抬起触发；
 * 它不画任何视觉，所以焦点环走 `vinyllaFocusBorder`（内描边）、缩放走
 * `vinyllaFocusScale`（全站唯一 1.04 弹簧）。替代 `Modifier.clickable`（按下即触发、无按压起点校验）。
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
            modifier = Modifier.fillMaxSize(),
            shape = shape,
            colors = colors,
            content = content,
        )
    }
}
