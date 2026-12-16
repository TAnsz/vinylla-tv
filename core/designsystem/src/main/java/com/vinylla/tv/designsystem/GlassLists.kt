package com.vinylla.tv.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.vinylla.tv.designsystem.perf.PerfCounters
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text

/**
 * 通用列表组件：所有列表型界面（首页各行、歌单曲目、搜索结果、设置项）共用。
 *
 * 约定：
 * - 组件自己持有焦点状态并把 `focused` 交给 [GlassSurface]，调用方不写焦点分支。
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
                color = GlassTokens.Ink,
                style = GlassTokens.TypeTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
                Text(
                    text = subtitle,
                    color = GlassTokens.InkMuted,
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
 * 默认最小高度 72dp（标题 18sp 单行 + 副标题 14sp + 4dp 间距 + 上下 12dp 内边距，
 * 两行文本完整可见不被裁），整行可聚焦、焦点用 Inset 形态。
 */
@Composable
fun GlassListRow(
    title: String,
    modifier: Modifier = Modifier.defaultMinSize(minHeight = 72.dp),
    subtitle: String? = null,
    leading: (@Composable BoxScope.() -> Unit)? = null,
    trailing: (@Composable BoxScope.() -> Unit)? = null,
    tier: GlassTier = GlassTier.L2,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
    onClick: () -> Unit = {},
    /**
     * 焦点节点级 BACK 钩子（总管 12-16 三级退）：返回 true 表示消费。
     * 挂在**焦点节点自己**的 onKeyEvent 上——容器/父容器的 onPreviewKeyEvent
     * 在某些焦点路径不触发（v0129 实证：榜单详情 BACK 落 Activity finish），
     * 焦点节点自身的 onKeyEvent 是 dispatch 阶段必达的路。
     */
    onBackKey: (() -> Boolean)? = null,
) {
    var focused by remember { mutableStateOf(false) }

    GlassSurface(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .vinyllaFocusScale(focused)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .then(
                if (onBackKey != null) {
                    Modifier.onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                            onBackKey()
                        } else {
                            false
                        }
                    }
                } else {
                    Modifier
                },
            )
            .clickable { onClick() }
            .semantics { contentDescription = subtitle?.let { "$title，$it" } ?: title },
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        tier = tier,
        focused = focused,
        contentPadding = GlassTokens.SpaceM,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                Box(content = leading)
                Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
            }
            Column(modifier = Modifier.weight(1f).padding(vertical = GlassTokens.SpaceL)) {
                Text(
                    text = title,
                    color = if (focused) GlassTokens.PrimaryStart else GlassTokens.Ink,
                    style = GlassTokens.TypeRow,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
                    Text(
                        text = subtitle,
                        color = GlassTokens.InkMuted,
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
 * [index] 为 null 时不画序号（搜索结果等无序场景）；[playing] 时把序号换成播放标记并高亮。
 */
@Composable
fun GlassTrackRow(
    title: String,
    subtitle: String,
    duration: String,
    modifier: Modifier = Modifier.defaultMinSize(minHeight = 72.dp),
    index: Int? = null,
    playing: Boolean = false,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
    onClick: () -> Unit = {},
    /** 追加到时长右侧的槽位（如收藏心形），不参与焦点链。 */
    trailing: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
) {
    val leadingSlot: (@Composable BoxScope.() -> Unit)? = when {
        playing -> {
            {
                Box(
                    modifier = Modifier.width(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassWaveform(modifier = Modifier.height(10.dp), barCount = 3)
                }
            }
        }

        index != null -> {
            {
                Text(
                    text = index.toString().padStart(2, '0'),
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeNumeric,
                    modifier = Modifier.width(24.dp),
                )
            }
        }

        else -> null
    }

    GlassListRow(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        leading = leadingSlot,
        trailing = {
            Text(
                text = duration,
                color = if (playing) GlassTokens.PrimaryStart else GlassTokens.InkMuted,
                style = GlassTokens.TypeNumeric,
            )
            if (trailing != null) {
                Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                Box(content = trailing)
            }
        },
        focusRequester = focusRequester,
        onFocused = onFocused,
        onClick = onClick,
    )
}

/**
 * 通用媒体卡（按 design-spec-from-html）：96dp 宽、圆角 6dp、内边距 6dp、
 * 封面正方形圆角 4dp、标题 10sp 两行、副标题 9sp 一行。
 */
@Composable
fun GlassMediaCard(
    title: String,
    modifier: Modifier = Modifier.width(96.dp),
    subtitle: String? = null,
    coverUrl: String? = null,
    accent: Pair<Color, Color> = GlassTokens.PrimaryStart to GlassTokens.PrimaryEnd,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
    onClick: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    // perf: debug counter —— 卡片每次重组 +1（卡顿定位用，release 由 enabled 开关短路）
    SideEffect { PerfCounters.bump(PerfCounters.Counter.CARD) }

    GlassSurface(
        modifier = modifier
            // 按稿预留：封面 84dp + 两行标题(19sp×2) + 一行副标题(16sp) + 间距/内边距，最小高 176dp。
            .defaultMinSize(minHeight = 176.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .vinyllaFocusScale(focused)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable { onClick() }
            .semantics { contentDescription = subtitle?.let { "$title，$it" } ?: title },
        shape = RoundedCornerShape(6.dp),
        focused = focused,
        contentPadding = 6.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // 封面正方形、圆角 4dp（规格 aspect-square rounded-lg）。
            GlassCover(
                url = coverUrl,
                modifier = Modifier.fillMaxWidth().height(84.dp),
                shape = RoundedCornerShape(4.dp),
                accent = accent,
            )
            Column {
                Text(
                    text = title,
                    color = if (focused) GlassTokens.PrimaryStart else GlassTokens.Ink,
                    // 规格 title-md 10sp → 卡片标题下限 14sp，两行省略。
                    style = GlassTokens.TypeRow.copy(fontSize = 14.sp, lineHeight = 19.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        color = GlassTokens.InkMuted,
                        // 规格 body-md 9sp → 正文下限 12sp 单行。
                        style = GlassTokens.TypeCaption.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 横条列表卡：左 64×64 封面 + 标题/副标题 + 时长。
 * 首页热门单曲与最近播放、搜索结果共用。
 */
@Composable
fun GlassTrackBar(
    title: String,
    subtitle: String,
    duration: String,
    modifier: Modifier = Modifier.width(180.dp).height(48.dp),
    coverUrl: String? = null,
    accent: Pair<Color, Color> = GlassTokens.PrimaryStart to GlassTokens.PrimaryEnd,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit = {},
) {
    GlassListRow(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        leading = {
            GlassCover(
                url = coverUrl,
                modifier = Modifier.size(GlassTokens.IconLg),
                shape = RoundedCornerShape(GlassTokens.RadiusChip),
                accent = accent,
            )
        },
        trailing = {
            Text(text = duration, color = GlassTokens.InkMuted, style = GlassTokens.TypeNumeric)
        },
        focusRequester = focusRequester,
        onClick = onClick,
    )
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
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(text = text, color = GlassTokens.InkMuted, style = GlassTokens.TypeRow)
    }
}

/** 分页点：当前项拉长为主色，其余为灰点。不可聚焦。 */
@Composable
fun GlassPagerDots(
    count: Int,
    activeIndex: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val active = index == activeIndex
            Box(
                modifier = Modifier
                    .height(4.dp)
                    .width(if (active) 12.dp else 4.dp)
                    .background(
                        color = if (active) GlassTokens.PrimaryStart else GlassTokens.InkMuted.copy(alpha = 0.3f),
                        shape = CircleShape,
                    ),
            )
        }
    }
}

/** 渐变色板：封面占位用，按 id 取色，保证同一张卡每次进入颜色一致。（P1：色值对齐设计系统） */
val GlassPalette: List<Pair<Color, Color>> = listOf(
    Color(0xFF3848DE) to Color(0xFF5363F7), // primary / primary-container
    Color(0xFF006A63) to Color(0xFF63F9EB), // secondary / secondary-container
    Color(0xFF5363F7) to Color(0xFFDFE8FF), // primary-container / container-high
    Color(0xFF63F9EB) to Color(0xFFB9CBFF), // secondary-container / 旧蓝尾保留
    Color(0xFF3848DE) to Color(0xFFC9D4FF), // primary / 浅尾
    Color(0xFFD9E3FA) to Color(0xFF5363F7), // container-highest / primary-container
)

/** 按任意 id 稳定取一组渐变色。 */
fun glassAccentOf(id: String): Pair<Color, Color> =
    GlassPalette[(id.hashCode().mod(GlassPalette.size))]

/** 渐变画刷的便捷构造：给卡片占位底用。 */
fun accentBrush(accent: Pair<Color, Color>): Brush =
    Brush.linearGradient(listOf(accent.first, accent.second))
