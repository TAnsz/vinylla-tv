package com.vinylla.tv.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

/**
 * M3 FilterChip 的 TV 封装：内部用 tv-material3 的 [Surface]（onClick 形参），
 * 焦点缩放与 focusedBorder 全部交给 tv 组件自带能力，不再自绘描边。
 *
 * - [selected]：选中态 primary 实心填充 + 反白文字。
 * - [enabled] = false：置灰、不可聚焦，文字降为 InkMuted。
 * - 同一 pill shape 贯穿 surface（tv 组件内部已做 clip + 边框 + 波纹），无方形底边。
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
    val colors = ClickableSurfaceDefaults.colors(
        containerColor = if (selected && enabled) GlassTokens.PrimaryStart else GlassTokens.SurfaceL2,
        contentColor = if (selected && enabled) GlassTokens.OnPrimary else GlassTokens.Ink,
        focusedContainerColor = GlassTokens.SurfaceL3,
        focusedContentColor = GlassTokens.Ink,
        disabledContainerColor = GlassTokens.SurfaceL1,
        disabledContentColor = GlassTokens.InkMuted,
    )
    // 选中时无边框（视觉纯实心）；未选中细描边；焦点由 tv 组件 focusedBorder 接管。
    val border: androidx.tv.material3.ClickableSurfaceBorder = if (selected && enabled) {
        ClickableSurfaceDefaults.border(
            border = Border(androidx.compose.foundation.BorderStroke(None, GlassTokens.PrimaryStart)),
        )
    } else {
        ClickableSurfaceDefaults.border(
            border = Border(androidx.compose.foundation.BorderStroke(GlassTokens.StrokeWidth, GlassTokens.StrokeColor)),
            focusedBorder = Border(androidx.compose.foundation.BorderStroke(GlassTokens.FocusRingWidth, GlassTokens.PrimaryStart)),
        )
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            // 全站唯一焦点缩放路径（12-16 统一）：不用 tv-material 自带 scale，
            // 与列表行/卡片/按钮同一套 vinyllaFocusScale（1.04 + 弹簧）。
            .vinyllaFocusScale(focused)
            .height(36.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShapeFull),
        colors = colors,
        border = border,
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

/** 圆角 pill：999dp 在 tv-material3 的 surface shape 里等价于全圆角。 */
private val RoundedCornerShapeFull = androidx.compose.foundation.shape.RoundedCornerShape(GlassTokens.RadiusPill)

/** 零宽描边：选中态用，视觉上无边框。 */
private val None = 0.dp
