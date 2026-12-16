package com.vinylla.tv.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text

/**
 * M3 FilterChip 的 TV 封装：非可点 Surface 画底 + foundation clickable +
 * 全站统一焦点视觉 [vinyllaFocusBorder]（按 [LocalFocusRingStyle] 在 OUTER 外环 /
 * INNER 内描边间切换，与其它可聚焦控件一致）+ [vinyllaFocusScale]。
 *
 * - [selected]：选中态 primary 实心填充 + 反白文字，**不加环**。
 * - [enabled] = false：置灰、不可聚焦，文字降为 InkMuted。
 * - 同一 pill shape 贯穿（clip + 背景 + 边框 + 焦点在同一个 shape 上），无方形底边。
 */
@Composable
fun VinyllaFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    badge: String? = null,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val pill = RoundedCornerShape(GlassTokens.RadiusPill)
    val solid = selected && enabled

    Surface(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, onClick = onClick)
            // 全站唯一焦点缩放路径（12-16 统一）：不用 tv-material 自带 scale。
            // 缩放必须在焦点环之前（外环画在缩放层内，不被 1.04 内容盖住）。
            .vinyllaFocusScale(focused)
            .vinyllaFocusBorder(focused = focused, shape = pill)
            .height(36.dp),
        shape = pill,
        colors = SurfaceDefaults.colors(
            containerColor = when {
                solid -> GlassTokens.PrimaryStart
                !enabled -> GlassTokens.SurfaceL1
                else -> GlassTokens.SurfaceL2
            },
            contentColor = when {
                solid -> GlassTokens.OnPrimary
                !enabled -> GlassTokens.InkMuted
                else -> GlassTokens.Ink
            },
        ),
        border = Border(
            BorderStroke(
                width = if (solid) 0.dp else GlassTokens.StrokeWidth,
                color = if (solid) androidx.compose.ui.graphics.Color.Transparent else GlassTokens.StrokeColor,
            ),
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
            modifier = Modifier.padding(horizontal = GlassTokens.SpaceXl, vertical = 6.dp),
        ) {
            Text(
                text = label,
                style = GlassTokens.TypeRow,
                maxLines = 1,
            )
            if (badge != null) {
                Text(
                    text = badge,
                    style = GlassTokens.TypeCaption,
                    maxLines = 1,
                )
            }
        }
    }
}
