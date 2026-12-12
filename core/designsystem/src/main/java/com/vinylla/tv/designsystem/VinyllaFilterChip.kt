package com.vinylla.tv.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.tv.material3.Text

/**
 * M3 FilterChip 的 TV 封装：选中的 chip 用 primary 实心填充 + 反白文字。
 *
 * - [selected]：选中态 primary 填充；未选中用 L2 卡片底 + 细描边。
 * - [enabled] = false：置灰、不可聚焦（「即将支持」平台用），文字降为 InkMuted。
 * - 焦点反馈统一走 [focusIndicator] + [focusScale]，与其他组件一致。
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
    val shape = RoundedCornerShape(GlassTokens.RadiusPill)

    val background: Color = when {
        !enabled -> GlassTokens.SurfaceL1
        selected -> GlassTokens.PrimaryStart
        else -> GlassTokens.SurfaceL2
    }
    val contentColor: Color = when {
        !enabled -> GlassTokens.InkMuted
        selected -> GlassTokens.OnPrimary
        else -> GlassTokens.Ink
    }

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .height(36.dp)
            .focusScale(enabled && focused)
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = if (badge != null) "$label，$badge" else label }
            .focusIndicator(
                focused = focused,
                shape = shape,
                style = FocusStyle.BORDER,
                enabled = enabled,
            )
            .clip(shape)
            .background(background)
            .border(
                border = androidx.compose.foundation.BorderStroke(
                    width = GlassTokens.StrokeWidth,
                    color = GlassTokens.StrokeColor,
                ),
                shape = shape,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = GlassTokens.SpaceXl),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
        ) {
            Text(
                text = label,
                color = contentColor,
                style = GlassTokens.TypeBodyLarge,
                maxLines = 1,
            )
            if (badge != null) {
                Text(
                    text = badge,
                    color = contentColor,
                    style = GlassTokens.TypeCaption,
                    maxLines = 1,
                )
            }
        }
    }
}
