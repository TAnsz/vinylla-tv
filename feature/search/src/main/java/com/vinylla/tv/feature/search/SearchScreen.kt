@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.vinylla.tv.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassListRow
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.FocusStyle
import com.vinylla.tv.player.model.Track

/**
 * 搜索页：输入框 + 结果列表。
 *
 * 纯 UI：搜索状态与点歌编排由调用方（MainActivity）做，本页只回显。
 * Track 直接消费 core/player 模型；interval 已是格式化字符串，直接显示。
 *
 * 四态：空态（未搜索）/ 加载中 / 无结果 / 失败（errorMessage 原文原样显示）。
 *
 * 焦点：进入时落在输入框；输入框按确认键提交搜索，方向键下进入结果列表，
 * 结果行内上下移动，返回键由外层导航处理。
 *
 * @param errorMessage 失败原文，非空且非加载时原样显示，不改写不截断。
 */
@Composable
fun SearchScreen(
    query: String,
    results: List<Track>,
    isLoading: Boolean,
    errorMessage: String?,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onPlay: (Track) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DeviceScaleBox(modifier = modifier) {
        // 结果列表的确定性入口：输入框按下 ↓ 时把焦点交给第一条结果。
        // BasicTextField 获得焦点时会吃掉方向键（移动光标），不拦截的话焦点永远下不去。
        val firstResultFocus = remember { FocusRequester() }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = GlassTokens.SafeMargin),
        ) {
            Spacer(modifier = Modifier.height(GlassTokens.SafeMargin))
            SearchHeader(
                query = query,
                onQueryChange = onQueryChange,
                onSubmit = onSubmit,
                onBack = onBack,
            )
            Spacer(modifier = Modifier.height(GlassTokens.SpaceL))
            when {
                isLoading -> GlassListPlaceholder(text = "搜索中…")
                errorMessage != null -> GlassListPlaceholder(text = errorMessage)
                results.isEmpty() && query.isNotBlank() -> GlassListPlaceholder(text = "没有找到「${query}」相关歌曲")
                results.isEmpty() -> GlassListPlaceholder(text = "输入歌名或歌手开始搜索，按确认键提交")
                else -> TrackResultList(
                    results = results,
                    focusRequester = firstResultFocus,
                    onPlay = onPlay,
                )
            }
        }
    }
}

@Composable
private fun SearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "搜索",
                color = GlassTokens.Ink,
                style = GlassTokens.TypeHeadline,
            )
            Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
            TvKeyboard(
                initial = query,
                onTextChange = onQueryChange,
                onSubmit = onSubmit,
                onDismiss = onBack,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.tv.material3.Surface(
                onClick = onBack,
                shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(GlassTokens.RadiusPill)),
                colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
                    containerColor = GlassTokens.GlassWhite.copy(alpha = GlassTokens.FillL2),
                    contentColor = GlassTokens.Ink,
                    focusedContainerColor = GlassTokens.GlassWhite.copy(alpha = GlassTokens.FillL3),
                ),
            ) {
                Text(
                    text = "返回",
                    style = GlassTokens.TypeBodyLarge,
                    modifier = Modifier.padding(horizontal = GlassTokens.SpaceL, vertical = GlassTokens.SpaceS),
                )
            }
            Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
            Text(
                text = "遥控器返回键也可退出",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeCaption,
            )
        }
    }
}

@Composable
private fun TrackResultList(
    results: List<Track>,
    focusRequester: FocusRequester,
    onPlay: (Track) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "结果 ${results.size} 条",
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeCaption,
        )
        Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier.fillMaxSize().focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
            contentPadding = PaddingValues(bottom = GlassTokens.SpaceXl),
        ) {
            items(results.size) { index ->
                val track = results[index]
                GlassListRow(
                    title = track.name,
                    subtitle = listOf(track.singer, track.albumName).filter { it.isNotBlank() }.joinToString(" · "),
                    focusStyle = FocusStyle.INSET,
                    focusRequester = if (index == 0) focusRequester else null,
                    onClick = { onPlay(track) },
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(
                                    GlassTokens.GlassWhite.copy(alpha = GlassTokens.FillL2),
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = "${index + 1}", color = GlassTokens.InkMuted, style = GlassTokens.TypeCaption)
                        }
                    },
                    trailing = {
                        Text(
                            text = track.interval ?: "",
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeCaption,
                        )
                    },
                )
            }
        }
    }
}
