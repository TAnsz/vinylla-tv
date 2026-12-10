package com.vinylla.tv.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text

/**
 * 通用列表组件：所有列表型界面（首页各行、歌单曲目、搜索结果、设置项）共用。
 *
 * 约定：
 * - 组件自己持有焦点状态并把 `focused` 交给 [GlassSurface]，调用方不写焦点分支。
 * - 焦点反馈统一走 [FocusStyle]，默认行用 [FocusStyle.INSET]（不压相邻行），卡片用 [FocusStyle.BORDER]。
 * - 不接受任何业务模型，只吃字符串和插槽，feature 侧自己把 mock 或真实字段映射进来。
 * - 尺寸、间距、圆角、字阶全部取自 [GlassTokens]，调用方只在 [modifier] 里加布局约束。
 */

/** 列表分区标题：不可聚焦，纯文字。 */
@Composable
fun GlassSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable BoxScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = GlassTokens.OnGlass,
                style = GlassTokens.TypeTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
                Text(
                    text = subtitle,
                    color = GlassTokens.OnGlassMuted,
                    style = GlassTokens.TypeCaption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Box(content = trailing)
        }
    }
}

/**
 * 通用列表行：左插槽 + 标题/副标题 + 右插槽。
 * 默认高度 80dp、整行可聚焦、焦点用 Inset 形态。
 */
@Composable
fun GlassListRow(
    title: String,
    modifier: Modifier = Modifier.fillMaxWidth().height(80.dp),
    subtitle: String? = null,
    leading: (@Composable BoxScope.() -> Unit)? = null,
    trailing: (@Composable BoxScope.() -> Unit)? = null,
    focusStyle: FocusStyle = FocusStyle.INSET,
    backdrop: (@Composable () -> Unit)? = null,
    onFocused: () -> Unit = {},
    onClick: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }

    GlassSurface(
        modifier = modifier
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable { onClick() },
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        focused = focused,
        focusStyle = focusStyle,
        contentPadding = GlassTokens.SpaceM,
        backdrop = backdrop ?: {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(GlassTokens.FocusGlow.copy(alpha = 0.18f), GlassTokens.BackgroundElevated)),
                ),
            )
        },
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                Box(content = leading)
                Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = GlassTokens.OnGlass,
                    style = GlassTokens.TypeBodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
                    Text(
                        text = subtitle,
                        color = GlassTokens.OnGlassMuted,
                        style = GlassTokens.TypeBody,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                Box(content = trailing)
            }
        }
    }
}

/**
 * 曲目行：序号 + 标题 + 「歌手 · 专辑」+ 时长。
 * [index] 为 null 时不画序号（搜索结果等无序场景）。
 */
@Composable
fun GlassTrackRow(
    title: String,
    subtitle: String,
    duration: String,
    modifier: Modifier = Modifier.fillMaxWidth().height(80.dp),
    index: Int? = null,
    backdrop: (@Composable () -> Unit)? = null,
    onFocused: () -> Unit = {},
    onClick: () -> Unit = {},
) {
    val indexSlot: (@Composable BoxScope.() -> Unit)? = if (index == null) {
        null
    } else {
        {
            Text(
                text = index.toString().padStart(2, '0'),
                color = GlassTokens.OnGlassMuted,
                style = GlassTokens.TypeBody,
                modifier = Modifier.width(48.dp),
            )
        }
    }

    GlassListRow(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        leading = indexSlot,
        trailing = {
            Text(
                text = duration,
                color = GlassTokens.OnGlassMuted,
                style = GlassTokens.TypeBody,
            )
        },
        onFocused = onFocused,
        backdrop = backdrop,
        onClick = onClick,
    )
}

/**
 * 通用媒体卡：纵向卡片，底部压标题/副标题。
 * 默认 300dp × 220dp；[backdrop] 交给 [GlassSurface] 按当前玻璃档位处理。
 */
@Composable
fun GlassMediaCard(
    title: String,
    modifier: Modifier = Modifier.width(300.dp).height(220.dp),
    subtitle: String? = null,
    backdrop: (@Composable () -> Unit)? = null,
    focusStyle: FocusStyle = FocusStyle.BORDER,
    onFocused: () -> Unit = {},
    onClick: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }

    GlassSurface(
        modifier = modifier
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable { onClick() },
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        focused = focused,
        focusStyle = focusStyle,
        contentPadding = GlassTokens.SpaceL,
        backdrop = backdrop,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Text(
                text = title,
                color = GlassTokens.OnGlass,
                style = GlassTokens.TypeTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
                Text(
                    text = subtitle,
                    color = GlassTokens.OnGlassMuted,
                    style = GlassTokens.TypeBody,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 列表占位：空列表 / 加载中 / 出错时居中显示一行说明文字，不可聚焦。
 * 真实文案由调用方给，组件不判断状态。
 */
@Composable
fun GlassListPlaceholder(
    text: String,
    modifier: Modifier = Modifier.fillMaxSize().padding(GlassTokens.SpaceXl),
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = GlassTokens.OnGlassMuted,
            style = GlassTokens.TypeBodyLarge,
        )
    }
}
