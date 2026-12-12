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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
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
                onMoveToResults = { runCatching { firstResultFocus.requestFocus() } },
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
    onMoveToResults: () -> Unit,
) {
    val inputFocus = remember { FocusRequester() }
    var inputFocused by remember { mutableStateOf(false) }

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
            SearchInput(
                query = query,
                focused = inputFocused,
                onQueryChange = onQueryChange,
                onSubmit = onSubmit,
                onFocusChange = { inputFocused = it },
                focusRequester = inputFocus,
                onMoveToResults = onMoveToResults,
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

    androidx.compose.runtime.LaunchedEffect(Unit) { inputFocus.requestFocus() }
}

@Composable
private fun SearchInput(
    query: String,
    focused: Boolean,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
    focusRequester: FocusRequester,
    onMoveToResults: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .height(28.dp)
            .focusRequester(focusRequester)
            .onFocusChanged { onFocusChange(it.isFocused) }
            // ↓ 不留给文本框（它会用来移动光标），直接进结果列表。
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                    onMoveToResults()
                    true
                } else {
                    false
                }
            },
        textStyle = GlassTokens.TypeBodyLarge.copy(color = GlassTokens.Ink),
        cursorBrush = SolidColor(GlassTokens.PrimaryStart),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        singleLine = true,
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(
                        color = GlassTokens.GlassWhite.copy(
                            alpha = if (focused) GlassTokens.FillL3 else GlassTokens.FillL2,
                        ),
                        shape = RoundedCornerShape(GlassTokens.RadiusCard),
                    )
                    .then(
                        if (focused) Modifier.background(
                            color = GlassTokens.PrimaryStart.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(GlassTokens.RadiusCard),
                        ) else Modifier,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                Text(
                    text = "🔍",
                    color = GlassTokens.PrimaryStart,
                    style = GlassTokens.TypeBodyLarge,
                )
                Spacer(modifier = Modifier.width(GlassTokens.SpaceS))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "搜索歌曲 / 歌手 / 专辑",
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeBodyLarge,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
                if (query.isNotEmpty()) {
                    androidx.tv.material3.IconButton(onClick = { onQueryChange("") }) {
                        Text(text = "✕", color = GlassTokens.InkMuted, style = GlassTokens.TypeBodyLarge)
                    }
                }
                Spacer(modifier = Modifier.width(GlassTokens.SpaceS))
            }
        },
    )
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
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
