package com.vinylla.tv.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text

/** 顶栏的一个 Tab：文案 + 是否选中。 */
data class GlassTabItem(val label: String)

/**
 * 顶部导航条：高 104dp；左品牌「vinylla」+ 渐变圆点；中 Tab 胶囊；右迷你播放器。
 *
 * 遥控器约定：
 * - 焦点在 Tab 行时 ←/→ 切 Tab（焦点不离开 Tab 行）；→ 到最后一格再按进入迷你播放器。
 * - ↓ 把焦点送进内容区（[onEnterContent]，由调用方把焦点交给内容区入口）。
 *
 * @param tabFocusRequesters 与 [tabs] 一一对应的焦点请求器，切 Tab 后用来把焦点要回来。
 * @param onFocusOnTabsChange Tab 行是否有焦点（返回键逐级退出要靠它判断）。
 */
@Composable
fun VinyllaTopBar(
    tabs: List<GlassTabItem>,
    selectedIndex: Int,
    tabFocusRequesters: List<FocusRequester>,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onFocusOnTabsChange: (Boolean) -> Unit = {},
    onEnterContent: () -> Unit = {},
    onMoveToMiniPlayer: () -> Unit = {},
    miniPlayer: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(GlassTokens.TopBarHeight)
            .padding(horizontal = GlassTokens.SafeMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandMark()
        Spacer(modifier = Modifier.weight(1f))
        Row(
            modifier = Modifier
                .onFocusChanged { onFocusOnTabsChange(it.hasFocus) }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> {
                            onTabSelected((selectedIndex - 1).coerceAtLeast(0))
                            true
                        }

                        Key.DirectionRight -> {
                            if (selectedIndex == tabs.lastIndex) {
                                // 最后一格再向右：进入迷你播放器。
                                onMoveToMiniPlayer()
                            } else {
                                onTabSelected(selectedIndex + 1)
                            }
                            true
                        }

                        Key.DirectionDown -> {
                            onEnterContent()
                            true
                        }

                        else -> false
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, tab ->
                GlassTabPill(
                    label = tab.label,
                    selected = index == selectedIndex,
                    focusRequester = tabFocusRequesters.getOrNull(index),
                    onClick = { onTabSelected(index) },
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Box(modifier = Modifier.width(520.dp), contentAlignment = Alignment.CenterEnd) {
            miniPlayer?.invoke()
        }
    }
}

/** 品牌：字标 + 渐变圆点。 */
@Composable
private fun BrandMark() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "vinylla",
            color = GlassTokens.Ink,
            style = GlassTokens.TypeTitle.copy(fontWeight = FontWeight.Bold),
        )
        Spacer(modifier = Modifier.width(GlassTokens.SpaceS))
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(GlassTokens.PrimaryStart, GlassTokens.SecondaryStart),
                    ),
                ),
        )
    }
}
