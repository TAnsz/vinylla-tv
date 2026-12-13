package com.vinylla.tv.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.tv.material3.Text
import androidx.compose.ui.unit.dp

/**
 * M3 推荐做法的卡片组件：封面在上、文字在下（媒体卡），或整幅封面压
 * 标题的 hero 卡。全部纯色 + 细描边，零玻璃。
 */

/** 媒体卡：封面占卡片 75% 高，下方标题 + 副标题，卡片可聚焦。 */
@Composable
fun M3MediaCard(
    title: String,
    coverUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> =
        GlassTokens.PrimaryStart to GlassTokens.PrimaryEnd,
    focusStyle: FocusStyle = FocusStyle.BORDER,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    onFocused: () -> Unit = {},
) {
    GlassMediaCard(
        title = title,
        subtitle = subtitle,
        coverUrl = coverUrl,
        accent = accent,
        focusStyle = focusStyle,
        focusRequester = focusRequester,
        onFocused = onFocused,
        onClick = onClick,
        modifier = modifier,
    )
}

/** 16:9 横图卡片：歌单推荐用，左图右文。 */
@Composable
fun M3WideCard(
    title: String,
    coverUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> =
        GlassTokens.PrimaryStart to GlassTokens.PrimaryEnd,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    onFocused: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)

    GlassSurface(
        modifier = modifier
            .width(200.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .focusScale(focused)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable { onClick() }
            .semantics { contentDescription = subtitle?.let { "$title，$it" } ?: title },
        shape = shape,
        focused = focused,
        focusStyle = FocusStyle.BORDER,
        contentPadding = 0.dp,
    ) {
        Column {
            GlassCover(
                url = coverUrl,
                modifier = Modifier.fillMaxWidth().height(112.dp),
                shape = RoundedCornerShape(topStart = GlassTokens.RadiusCard, topEnd = GlassTokens.RadiusCard),
                accent = accent,
            )
            Column(
                modifier = Modifier.padding(GlassTokens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
            ) {
                Text(
                    text = title,
                    color = if (focused) GlassTokens.PrimaryStart else GlassTokens.Ink,
                    style = GlassTokens.TypeCardTitle,
                    maxLines = 1,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeCaption,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 顶部导航 rail 项：左 icon 位 + 文字，选中 primary 实心、未选中透明底。 */
@Composable
fun M3NavItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassTokens.RadiusPill)

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .fillMaxWidth()
            .height(44.dp)
            .focusScale(focused)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .focusIndicator(focused = focused, shape = shape, style = FocusStyle.BORDER)
            .clip(shape)
            .background(
                when {
                    focused -> GlassTokens.SurfaceL3
                    selected -> GlassTokens.PrimaryStart
                    else -> androidx.compose.ui.graphics.Color.Transparent
                },
            )
            .clickable { onClick() }
            .padding(horizontal = GlassTokens.SpaceL),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            // icon 位：小圆点标识（正式 icon 下轮补 Material Icons 依赖后换）。
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(100)),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            if (selected) GlassTokens.OnPrimary else GlassTokens.PrimaryStart,
                            RoundedCornerShape(100),
                        ),
                )
            }
            Text(
                text = label,
                color = if (selected && !focused) GlassTokens.OnPrimary else GlassTokens.Ink,
                style = GlassTokens.TypeBodyLarge,
                maxLines = 1,
            )
        }
    }
}

/** 页面顶部 wordmark + 状态区：不可聚焦，纯展示。 */
@Composable
fun M3Wordmark(
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = GlassTokens.SafeMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "VINYLLA TV",
            color = GlassTokens.Ink,
            style = GlassTokens.TypeTitle,
        )
        Spacer(modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/**
 * 左侧 M3 Navigation Rail（TV 版）：宽 100dp 整列到底，竖排导航项。
 *
 * - 选中项 primary 实心药丸 + 白字；焦点项 2dp 焦点环 + L3 底。
 * - 图标位沿用占位小圆点（material-icons-extended 未引入）。
 * - D-pad：rail 内 ↑↓ 移动；[onMoveToContent] 在内容区按 ← 时回 rail；
 *   rail 最后一项按 ↓ 吞掉（不出去）。
 * - 顶部 wordmark 槽 [header] 画在 rail 顶端（设计稿：vinyl♬）。
 */
@Composable
fun M3NavigationRail(
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemFocusRequesters: List<FocusRequester>? = null,
    onItemFocused: (Boolean) -> Unit = {},
    onMoveToContent: () -> Unit = {},
    header: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .width(100.dp)
            .fillMaxHeight()
            .background(GlassTokens.SurfaceL1)
            .onFocusChanged { onItemFocused(it.hasFocus) }
            .padding(horizontal = GlassTokens.SpaceM),
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        header?.invoke()
        Spacer(modifier = Modifier.height(GlassTokens.SpaceL))
        items.forEachIndexed { index, label ->
            M3NavItem(
                label = label,
                selected = index == selectedIndex,
                onClick = { onSelected(index) },
                focusRequester = itemFocusRequesters?.getOrNull(index),
                onFocused = { },
                modifier = Modifier
                    .height(44.dp)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            // 内容区在右侧：rail 上按 → 进内容区入口。
                            Key.DirectionRight -> {
                                onMoveToContent()
                                true
                            }

                            else -> false
                        }
                    },
            )
        }
    }
}
