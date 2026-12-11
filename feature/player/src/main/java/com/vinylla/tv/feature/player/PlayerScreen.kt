package com.vinylla.tv.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.FocusStyle
import com.vinylla.tv.designsystem.formatDuration
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.player.PlayerController
import com.vinylla.tv.player.model.PlayerState

/**
 * 播放页（M1 占位版）。
 *
 * 焦点规则（遥控器）：
 * - 进页默认焦点在「播放/暂停」。
 * - 左右：在 上一首 / 播放暂停 / 下一首 之间切。
 * - 上：从控制条到进度条，再上到歌词区；下：原路回到控制条的播放/暂停。
 * - 返回键：根节点拦下后回调 [onBack]，由外层导航回上一页。
 *
 * 焦点表现复用 designsystem 的三态（无焦点 / 有焦点 / 按下），不新造一套，不做缩放、不做位移。
 *
 * 数据来源：core:player 的 [PlayerController] 单例。UI 只读 [PlayerState] 并把播控
 * 回调转发到 controller，不再自持任何播放状态；秒→mm:ss 统一走 formatDuration。
 */
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    controller: PlayerController = PlayerController.get(LocalContext.current),
) {
    val prevFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val progressFocus = remember { FocusRequester() }
    val lyricsFocus = remember { FocusRequester() }

    var lyricsFocused by remember { mutableStateOf(false) }
    var progressFocused by remember { mutableStateOf(false) }

    val playerState by controller.state.collectAsState()
    val state = PlayerUiState(
        title = playerState.track?.name?.takeIf { it.isNotBlank() } ?: "未在播放",
        artist = playerState.track?.singer.orEmpty(),
        isPlaying = playerState.isPlaying,
        progress = if (playerState.durationMs > 0) {
            (playerState.positionMs.toFloat() / playerState.durationMs).coerceIn(0f, 1f)
        } else 0f,
        positionText = formatDuration(playerState.positionMs / 1000),
        durationText = formatDuration(playerState.durationMs / 1000),
        lyricsHint = playerState.error?.message ?: "歌词区占位",
        errorMessage = playerState.error?.message,
        onTogglePlay = controller::togglePlay,
        onPrevious = controller::skipPrevious,
        onNext = controller::skipNext,
    )

    LaunchedEffect(Unit) { playPauseFocus.requestFocus() }

    DeviceScaleBox(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GlassTokens.Background)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                        onBack()
                        true
                    } else {
                        false
                    }
                }
                .padding(GlassTokens.SafeMargin),
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // 左：封面占位 + 歌名 / 歌手
            Column(
                modifier = Modifier.width(520.dp),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
            ) {
                GlassSurface(
                    modifier = Modifier.size(360.dp),
                    shape = RoundedCornerShape(GlassTokens.RadiusCard),
                    focusStyle = FocusStyle.BORDER,
                    backdrop = {
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.linearGradient(
                                    listOf(GlassTokens.FocusGlow.copy(alpha = 0.35f), GlassTokens.BackgroundElevated),
                                ),
                            ),
                        )
                    },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        GlassTokens.FocusGlow.copy(alpha = 0.35f),
                                        GlassTokens.BackgroundElevated,
                                    ),
                                ),
                            ),
                    )
                    Text(
                        text = "封面占位",
                        color = GlassTokens.OnGlassMuted,
                        style = GlassTokens.TypeBody,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
                    Text(
                        text = state.title,
                        color = GlassTokens.OnGlass,
                        style = GlassTokens.TypeHeadline,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.artist,
                        color = GlassTokens.OnGlassMuted,
                        style = GlassTokens.TypeTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (state.errorMessage != null) {
                        // 失败原文原样显示，不改写、不截断语义。
                        Text(
                            text = state.errorMessage,
                            color = GlassTokens.Danger,
                            style = GlassTokens.TypeBody,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(GlassTokens.SpaceXl))

            // 右：歌词区占位
            GlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .focusRequester(lyricsFocus)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionDown -> { progressFocus.requestFocus(); true }
                            else -> false
                        }
                    }
                    .onFocusChanged { lyricsFocused = it.isFocused }
                    .clickable { },
                focused = lyricsFocused,
                focusStyle = FocusStyle.INSET,
                backdrop = {
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.linearGradient(
                                listOf(GlassTokens.FocusGlow.copy(alpha = 0.15f), GlassTokens.BackgroundElevated),
                            ),
                        ),
                    )
                },
            ) {
                Text(
                    text = state.lyricsHint,
                    color = if (lyricsFocused) GlassTokens.OnGlass else GlassTokens.OnGlassMuted,
                    style = GlassTokens.TypeTitle,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }

        // 底部：进度条 + 控制条
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
        ) {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .focusRequester(progressFocus)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionUp -> { lyricsFocus.requestFocus(); true }
                            Key.DirectionDown -> { playPauseFocus.requestFocus(); true }
                            else -> false
                        }
                    }
                    .onFocusChanged { progressFocused = it.isFocused }
                    .clickable { },
                focused = progressFocused,
                focusStyle = FocusStyle.INSET,
                backdrop = {
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.linearGradient(
                                listOf(GlassTokens.FocusGlow.copy(alpha = 0.12f), GlassTokens.BackgroundElevated),
                            ),
                        ),
                    )
                },
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .background(GlassTokens.StrokeDim, RoundedCornerShape(GlassTokens.RadiusPill)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(state.progress.coerceIn(0f, 1f))
                                .height(8.dp)
                                .background(
                                    if (progressFocused) GlassTokens.FocusRing else GlassTokens.OnGlassMuted,
                                    RoundedCornerShape(GlassTokens.RadiusPill),
                                ),
                        )
                    }
                    Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = state.positionText,
                            color = GlassTokens.OnGlassMuted,
                            style = GlassTokens.TypeCaption,
                        )
                        Text(
                            text = state.durationText,
                            color = GlassTokens.OnGlassMuted,
                            style = GlassTokens.TypeCaption,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerControl(
                    label = "上一首",
                    glyph = "⏮",
                    focusRequester = prevFocus,
                    onLeft = { },
                    onRight = { playPauseFocus.requestFocus() },
                    onUp = { progressFocus.requestFocus() },
                    onClick = { state.onPrevious() },
                )
                Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
                PlayerControl(
                    label = if (state.isPlaying) "暂停" else "播放",
                    glyph = if (state.isPlaying) "❚❚" else "▶",
                    focusRequester = playPauseFocus,
                    onLeft = { prevFocus.requestFocus() },
                    onRight = { nextFocus.requestFocus() },
                    onUp = { progressFocus.requestFocus() },
                    onClick = { state.onTogglePlay() },
                )
                Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
                PlayerControl(
                    label = "下一首",
                    glyph = "⏭",
                    focusRequester = nextFocus,
                    onLeft = { playPauseFocus.requestFocus() },
                    onRight = { },
                    onUp = { progressFocus.requestFocus() },
                    onClick = { state.onNext() },
                )
            }
        }
    }
}
}

@Composable
private fun PlayerControl(
    label: String,
    glyph: String,
    focusRequester: FocusRequester,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onUp: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    GlassSurface(
        modifier = Modifier
            .size(width = 200.dp, height = 96.dp)
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> { onLeft(); true }
                    Key.DirectionRight -> { onRight(); true }
                    Key.DirectionUp -> { onUp(); true }
                    else -> false
                }
            }
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = interaction, indication = null) { onClick() },
        focused = focused || pressed,
        focusStyle = FocusStyle.BORDER,
        backdrop = {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        listOf(GlassTokens.FocusGlow.copy(alpha = 0.16f), GlassTokens.BackgroundElevated),
                    ),
                ),
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = glyph,
                color = GlassTokens.OnGlass,
                style = GlassTokens.TypeDisplay,
            )
            Text(
                text = label,
                color = if (focused) GlassTokens.OnGlass else GlassTokens.OnGlassMuted,
                style = GlassTokens.TypeBody,
            )
        }
    }
}

/** 播放页只读状态：由 PlayerState 映射而来，播控回调直接指向 controller。 */
data class PlayerUiState(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val progress: Float,
    val positionText: String,
    val durationText: String,
    val lyricsHint: String,
    val errorMessage: String?,
    val onTogglePlay: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
)
