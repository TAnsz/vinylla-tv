package com.vinylla.tv.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.FocusStyle
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassChip
import com.vinylla.tv.designsystem.GlassCover
import com.vinylla.tv.designsystem.GlassOverlay
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTier
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassTrackRow
import com.vinylla.tv.designsystem.GlassWaveform
import com.vinylla.tv.designsystem.PrimaryGradient
import com.vinylla.tv.designsystem.focusIndicator
import com.vinylla.tv.designsystem.focusScale
import com.vinylla.tv.designsystem.formatDuration
import com.vinylla.tv.designsystem.glassAccentOf
import com.vinylla.tv.player.PlayerController
import com.vinylla.tv.player.model.Track
import kotlin.math.abs

/**
 * 播放页。
 *
 * 数据来源：core:player 的 [PlayerController] 单例。UI 只读 controller.state 并把播控
 * 回调转发到 controller，不自持播放状态；秒→mm:ss 统一走 formatDuration。
 * 队列抽屉直接读 [PlayerController.queue]，跳播走 [PlayerController.playAt]。
 *
 * 焦点规则（遥控器）：
 * - 进页默认焦点在「播放/暂停」。
 * - 左右：在 上一首 / 播放暂停 / 下一首 / 音质 / 队列 之间切。
 * - 菜单键：打开播放队列抽屉。
 * - 返回键：弹层/抽屉打开时先关弹层（焦点回到触发按钮），否则回调 [onBack]。
 *
 * 焦点表现统一走 designsystem 的光环 + 1.04 放大，不新造一套。
 *
 * 音质选择目前只是界面状态：真实切换要等音源层提供按音质取址的入口。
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
    val qualityFocus = remember { FocusRequester() }
    val queueFocus = remember { FocusRequester() }
    val overlayFocus = remember { FocusRequester() }

    var overlay by remember { mutableStateOf(PlayerOverlay.None) }
    var quality by remember { mutableStateOf(DEFAULT_QUALITY) }

    val playerState by controller.state.collectAsState()
    val track = playerState.track
    val queue = controller.queue
    val currentIndex = queue.indexOfFirst { it.lxId == track?.lxId }.coerceAtLeast(0)

    // 关闭弹层并把焦点还给触发按钮（设计稿：弹层关闭后焦点回到触发按钮）。
    val closeOverlay: (FocusRequester) -> Unit = { trigger ->
        overlay = PlayerOverlay.None
        runCatching { trigger.requestFocus() }
    }

    LaunchedEffect(Unit) { runCatching { playPauseFocus.requestFocus() } }

    DeviceScaleBox(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Back -> {
                            // 弹层/抽屉内先关弹层。
                            when (overlay) {
                                PlayerOverlay.Queue -> closeOverlay(queueFocus)
                                PlayerOverlay.Quality -> closeOverlay(qualityFocus)
                                PlayerOverlay.None -> onBack()
                            }
                            true
                        }

                        // 菜单键：打开播放队列抽屉。
                        Key.Menu -> {
                            overlay = PlayerOverlay.Queue
                            true
                        }

                        else -> false
                    }
                }
                .padding(GlassTokens.SafeMargin),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(bottom = PLAYER_DOCK_HEIGHT + GlassTokens.SpaceL),
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXl),
            ) {
                // 左：封面 + 歌名 / 歌手 + 音质标签。
                Column(
                    // 设计稿左栏 520px、封面 360px
                    modifier = Modifier.width(260.dp),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                ) {
                    GlassCover(
                        url = track?.img,
                        modifier = Modifier.size(180.dp),
                        shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                        accent = glassAccentOf(track?.songmid ?: "empty"),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
                        Text(
                            text = track?.name?.takeIf { it.isNotBlank() } ?: "未在播放",
                            color = GlassTokens.Ink,
                            style = GlassTokens.TypeHeadline,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = listOfNotNull(
                                track?.singer?.takeIf { it.isNotBlank() },
                                track?.albumName?.takeIf { it.isNotBlank() }?.let { "专辑《$it》" },
                            ).joinToString(" · "),
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeBodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        playerState.error?.let { error ->
                            // 失败原文原样显示，不改写、不截断语义。
                            Text(
                                text = error.message,
                                color = GlassTokens.Danger,
                                style = GlassTokens.TypeCaption,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
                        GlassChip(label = quality, tone = GlassTokens.SecondaryStart)
                        track?.types?.firstOrNull()?.type?.let { type ->
                            GlassChip(label = type)
                        }
                    }
                }

                // 右：歌词区。
                LyricsPanel(
                    lines = LYRICS_PLACEHOLDER,
                    activeIndex = LYRICS_PLACEHOLDER.indices.firstOrNull() ?: 0,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }

            // 底部：进度条 + 控制条。
            GlassSurface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(PLAYER_DOCK_HEIGHT),
                shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                tier = GlassTier.L2,
                contentPadding = GlassTokens.SpaceL,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                    ) {
                        Text(
                            text = formatDuration(playerState.positionMs / 1000),
                            color = GlassTokens.Ink,
                            style = GlassTokens.TypeNumeric,
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(5.dp)
                                .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                                .background(GlassTokens.InkMuted.copy(alpha = 0.16f)),
                        ) {
                            val progress = if (playerState.durationMs > 0) {
                                (playerState.positionMs.toFloat() / playerState.durationMs).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(GlassTokens.PrimaryStart, GlassTokens.SecondaryStart),
                                        ),
                                    ),
                            )
                        }
                        Text(
                            text = formatDuration(playerState.durationMs / 1000),
                            color = GlassTokens.Ink,
                            style = GlassTokens.TypeNumeric,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayerControl(
                            glyph = "⏮",
                            focusRequester = prevFocus,
                            onLeft = { },
                            onRight = { playPauseFocus.requestFocus() },
                            onClick = { controller.skipPrevious() },
                        )
                        Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
                        PlayerControl(
                            glyph = if (playerState.isPlaying) "❚❚" else "▶",
                            primary = true,
                            focusRequester = playPauseFocus,
                            onLeft = { prevFocus.requestFocus() },
                            onRight = { nextFocus.requestFocus() },
                            onClick = { controller.togglePlay() },
                        )
                        Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
                        PlayerControl(
                            glyph = "⏭",
                            focusRequester = nextFocus,
                            onLeft = { playPauseFocus.requestFocus() },
                            onRight = { qualityFocus.requestFocus() },
                            onClick = { controller.skipNext() },
                        )
                        Spacer(modifier = Modifier.width(GlassTokens.SpaceXl))
                        Box(
                            modifier = Modifier.onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (event.key) {
                                    Key.DirectionLeft -> { nextFocus.requestFocus(); true }
                                    Key.DirectionRight -> { queueFocus.requestFocus(); true }
                                    else -> false
                                }
                            },
                        ) {
                            GlassButton(
                                label = "音质",
                                focusRequester = qualityFocus,
                                onClick = { overlay = PlayerOverlay.Quality },
                            )
                        }
                        Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                        Box(
                            modifier = Modifier.onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (event.key) {
                                    Key.DirectionLeft -> { qualityFocus.requestFocus(); true }
                                    else -> false
                                }
                            },
                        ) {
                            GlassButton(
                                label = "队列",
                                focusRequester = queueFocus,
                                onClick = { overlay = PlayerOverlay.Queue },
                            )
                        }
                    }
                }
            }

            // 队列抽屉：右侧 620dp 全高。
            if (overlay == PlayerOverlay.Queue) {
                GlassOverlay(
                    visible = true,
                    onDismiss = { closeOverlay(queueFocus) },
                    alignEnd = true,
                ) {
                    QueueDrawer(
                        tracks = queue,
                        currentIndex = currentIndex,
                        onTrackClick = { controller.playAt(it) },
                        focusRequester = overlayFocus,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // 音质切换弹层：居中。
            if (overlay == PlayerOverlay.Quality) {
                GlassOverlay(
                    visible = true,
                    onDismiss = { closeOverlay(qualityFocus) },
                ) {
                    QualityDialog(
                        options = QUALITY_OPTIONS,
                        selected = quality,
                        focusRequester = overlayFocus,
                        onSelect = {
                            quality = it
                            closeOverlay(qualityFocus)
                        },
                    )
                }
            }
        }
    }
}

/** 播放页 overlay 的三种状态。 */
private enum class PlayerOverlay { None, Queue, Quality }

/** 底部控制坞高度：进度条 + 控制条。 */
private val PLAYER_DOCK_HEIGHT = 84.dp

private const val DEFAULT_QUALITY = "无损 FLAC"

/** 音质档位：真实切换要等音源层提供按音质取址的入口。 */
private val QUALITY_OPTIONS = listOf("标准 128k", "高码率 320k", "无损 FLAC", "Hi-Res 24bit")

/** 歌词占位：歌词解析与逐行滚动在二期接 core:metadata 的 lyric()。 */
private val LYRICS_PLACEHOLDER = listOf(
    "歌词区占位",
    "接 core:metadata 的 lyric() 后逐行高亮",
)

/**
 * 歌词区：当前行升为主色 + 加粗并垫白玻璃底，上下行逐级降透明度。
 * 不可聚焦，纯展示。
 */
@Composable
private fun LyricsPanel(
    lines: List<String>,
    activeIndex: Int,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(GlassTokens.RadiusPanel),
        tier = GlassTier.L2,
        contentPadding = GlassTokens.SpaceL,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            lines.forEachIndexed { index, line ->
                val active = index == activeIndex
                // 透明度逐级下降：相邻 0.55、次相邻 0.4、更远 0.3。
                val alpha = when (abs(index - activeIndex)) {
                    0 -> 1f
                    1 -> 0.55f
                    2 -> 0.4f
                    else -> 0.3f
                }
                Text(
                    text = line,
                    color = if (active) {
                        GlassTokens.PrimaryStart
                    } else {
                        GlassTokens.Ink.copy(alpha = alpha)
                    },
                    style = if (active) GlassTokens.TypeHeadline else GlassTokens.TypeTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(vertical = GlassTokens.SpaceS)
                        .then(
                            if (active) {
                                Modifier
                                    .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                                    .background(GlassTokens.GlassWhite.copy(alpha = GlassTokens.FillL3))
                                    .padding(horizontal = GlassTokens.SpaceXl, vertical = GlassTokens.SpaceM)
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }
    }
}

/** 播放控制键：圆形；主键（播放/暂停）用主色实心。 */
@Composable
private fun PlayerControl(
    glyph: String,
    focusRequester: FocusRequester,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onClick: () -> Unit,
    primary: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            // 设计稿主键 96px、次键 72px
            .size(if (primary) 48.dp else 36.dp)
            .focusRequester(focusRequester)
            .focusScale(focused)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> { onLeft(); true }
                    Key.DirectionRight -> { onRight(); true }
                    else -> false
                }
            }
            .clickable(onClick = onClick)
            .focusIndicator(focused = focused, shape = CircleShape, style = FocusStyle.GLOW)
            .clip(CircleShape)
            .then(
                if (primary) {
                    Modifier.background(PrimaryGradient)
                } else {
                    Modifier.background(
                        GlassTokens.GlassWhite.copy(
                            alpha = if (focused) GlassTokens.FillL3 else GlassTokens.FillL2,
                        ),
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            color = if (primary) GlassTokens.OnPrimary else GlassTokens.Ink,
            style = if (primary) GlassTokens.TypeTitle else GlassTokens.TypeCardTitle,
        )
    }
}

/**
 * 播放队列抽屉：当前曲高亮 + 波形；↑↓ 选歌、确定跳播。
 * 数据来自 [PlayerController.queue]，跳播走 playAt。
 */
@Composable
private fun QueueDrawer(
    tracks: List<Track>,
    currentIndex: Int,
    onTrackClick: (Int) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(GlassTokens.RadiusPanel),
        tier = GlassTier.L3,
        contentPadding = GlassTokens.SpaceL,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = GlassTokens.SpaceL),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "播放队列",
                    color = GlassTokens.Ink,
                    style = GlassTokens.TypeHeadline,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${tracks.size} 首",
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeCaption,
                )
            }
            if (tracks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "队列是空的，从首页或搜索点歌开始播放",
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeBody,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
                ) {
                    itemsIndexed(tracks, key = { _, track -> track.lxId }) { index, track ->
                        GlassTrackRow(
                            title = track.name,
                            subtitle = track.singer,
                            duration = track.interval.orEmpty(),
                            playing = index == currentIndex,
                            focusRequester = if (index == 0) focusRequester else null,
                            onClick = { onTrackClick(index) },
                        )
                    }
                }
            }
        }
    }
}

/** 音质切换弹层：标准 / 320k / 无损 / Hi-Res。 */
@Composable
private fun QualityDialog(
    options: List<String>,
    selected: String,
    focusRequester: FocusRequester,
    onSelect: (String) -> Unit,
) {
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    GlassSurface(
        modifier = Modifier.width(320.dp),
        shape = RoundedCornerShape(GlassTokens.RadiusPanel),
        tier = GlassTier.L3,
        contentPadding = GlassTokens.SpaceXl,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
            Text(text = "音质", color = GlassTokens.Ink, style = GlassTokens.TypeHeadline)
            Text(
                text = "优先使用母带或无损音轨输出至电视或功放",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeCaption,
            )
            Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
            options.forEachIndexed { index, option ->
                QualityOption(
                    label = option,
                    selected = option == selected,
                    focusRequester = if (index == 0) focusRequester else null,
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

@Composable
private fun QualityOption(
    label: String,
    selected: Boolean,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }

    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .focusScale(focused)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        tier = GlassTier.L2,
        focused = focused,
        focusStyle = FocusStyle.INSET,
        contentPadding = GlassTokens.SpaceM,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = if (selected || focused) GlassTokens.PrimaryStart else GlassTokens.Ink,
                style = GlassTokens.TypeBodyLarge,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                GlassWaveform(modifier = Modifier.height(10.dp), barCount = 3)
            }
        }
    }
}
