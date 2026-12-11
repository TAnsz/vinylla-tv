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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.FocusStyle
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassButtonKind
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
import com.vinylla.tv.designsystem.glassAccentOf
import com.vinylla.tv.player.model.Track
import kotlin.math.abs

/**
 * 播放页。
 *
 * 焦点规则（遥控器）：
 * - 进页默认焦点在「播放/暂停」。
 * - 左右：在 上一首 / 播放暂停 / 下一首 / 音质 / 队列 之间切。
 * - 菜单键：打开播放队列抽屉。
 * - 返回键：弹层/抽屉打开时先关弹层，否则回调 [onBack]。
 *
 * 焦点表现统一走 designsystem 的光环 + 1.04 放大，不新造一套。
 *
 * 播放能力本轮仍为页面自持占位；接真实播放器时替换 [PlayerUiState] 的来源即可。
 */
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    state: PlayerUiState = rememberPlayerMockState(),
) {
    val prevFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val qualityFocus = remember { FocusRequester() }
    val queueFocus = remember { FocusRequester() }
    val overlayFocus = remember { FocusRequester() }

    var overlay by remember { mutableStateOf(PlayerOverlay.None) }

    // 关闭弹层并把焦点还给触发按钮（设计稿：弹层关闭后焦点回到触发按钮）。
    val closeOverlay: (FocusRequester) -> Unit = { trigger ->
        overlay = PlayerOverlay.None
        runCatching { trigger.requestFocus() }
    }

    LaunchedEffect(Unit) { runCatching { playPauseFocus.requestFocus() } }

    Box(
        modifier = modifier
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
                modifier = Modifier.width(520.dp),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
            ) {
                GlassCover(
                    url = state.coverUrl,
                    modifier = Modifier.size(360.dp),
                    shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                    accent = glassAccentOf(state.title),
                )
                Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
                    Text(
                        text = state.title,
                        color = GlassTokens.Ink,
                        style = GlassTokens.TypeHeadline,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.artist,
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeBodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
                    state.qualityTags.forEach { tag ->
                        GlassChip(label = tag, tone = GlassTokens.SecondaryStart)
                    }
                }
            }

            // 右：歌词区。
            LyricsPanel(
                lines = state.lyrics,
                activeIndex = state.activeLyricIndex,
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
                        text = state.positionText,
                        color = GlassTokens.Ink,
                        style = GlassTokens.TypeNumeric,
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                            .background(GlassTokens.InkMuted.copy(alpha = 0.16f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(state.progress.coerceIn(0f, 1f))
                                .height(10.dp)
                                .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(GlassTokens.PrimaryStart, GlassTokens.SecondaryStart),
                                    ),
                                ),
                        )
                    }
                    Text(
                        text = state.durationText,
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
                        onClick = { state.onPrevious() },
                    )
                    Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
                    PlayerControl(
                        glyph = if (state.isPlaying) "❚❚" else "▶",
                        primary = true,
                        focusRequester = playPauseFocus,
                        onLeft = { prevFocus.requestFocus() },
                        onRight = { nextFocus.requestFocus() },
                        onClick = { state.onTogglePlay() },
                    )
                    Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
                    PlayerControl(
                        glyph = "⏭",
                        focusRequester = nextFocus,
                        onLeft = { playPauseFocus.requestFocus() },
                        onRight = { qualityFocus.requestFocus() },
                        onClick = { state.onNext() },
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
                    tracks = state.queue,
                    currentIndex = state.queueIndex,
                    onTrackClick = { state.onPlayQueueIndex(it) },
                    onClear = { state.onClearQueue() },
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
                    options = state.qualityOptions,
                    selected = state.quality,
                    focusRequester = overlayFocus,
                    onSelect = {
                        state.onQualityChange(it)
                        closeOverlay(qualityFocus)
                    },
                )
            }
        }
    }
}

/** 播放页 overlay 的三种状态。 */
private enum class PlayerOverlay { None, Queue, Quality }

/** 底部控制坞高度：进度条 + 控制条。 */
private val PLAYER_DOCK_HEIGHT = 168.dp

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
                val alpha = when (val distance = abs(index - activeIndex)) {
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
            .size(if (primary) 96.dp else 72.dp)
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
 * 播放队列抽屉：当前曲高亮 + 波形；↑↓ 选歌、确定跳播；
 * 底部「保存为歌单」「模式」两颗次按钮。
 */
@Composable
private fun QueueDrawer(
    tracks: List<Track>,
    currentIndex: Int,
    onTrackClick: (Int) -> Unit,
    onClear: () -> Unit,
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
                Spacer(modifier = Modifier.width(GlassTokens.SpaceS))
                GlassButton(label = "清空", kind = GlassButtonKind.Text, onClick = onClear)
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
            ) {
                itemsIndexed(tracks, key = { _, track -> track.songmid }) { index, track ->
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
            Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
            Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                GlassButton(label = "保存为歌单", onClick = onClear, modifier = Modifier.weight(1f))
                GlassButton(label = "模式 · 顺序", onClick = onClear, modifier = Modifier.weight(1f))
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
        modifier = Modifier.width(640.dp),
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
            .height(80.dp)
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
                GlassWaveform(modifier = Modifier.height(20.dp), barCount = 3)
            }
        }
    }
}

/** 播放页占位状态；接 core:player 时整体替换来源。 */
data class PlayerUiState(
    val title: String,
    val artist: String,
    val coverUrl: String? = null,
    val isPlaying: Boolean,
    val progress: Float,
    val positionText: String,
    val durationText: String,
    val lyrics: List<String> = emptyList(),
    val activeLyricIndex: Int = 0,
    val qualityTags: List<String> = emptyList(),
    val quality: String = "",
    val qualityOptions: List<String> = emptyList(),
    val queue: List<Track> = emptyList(),
    val queueIndex: Int = 0,
    val onTogglePlay: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onPlayQueueIndex: (Int) -> Unit = {},
    val onClearQueue: () -> Unit = {},
    val onQualityChange: (String) -> Unit = {},
)

@Composable
private fun rememberPlayerMockState(): PlayerUiState {
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0.32f) }
    var quality by remember { mutableStateOf("无损 FLAC") }
    var queueIndex by remember { mutableIntStateOf(2) }
    var queue by remember {
        mutableStateOf(
            listOf(
                Track(songmid = "q1", name = "不为谁而作的歌", singer = "林俊杰", interval = "04:25"),
                Track(songmid = "q2", name = "十年", singer = "陈奕迅", interval = "03:25"),
                Track(songmid = "q3", name = "晴天", singer = "周杰伦", albumName = "叶惠美", interval = "03:45"),
                Track(songmid = "q4", name = "天黑黑", singer = "孙燕姿", interval = "03:58"),
                Track(songmid = "q5", name = "披星戴月的想你", singer = "告五人", interval = "05:50"),
                Track(songmid = "q6", name = "小幸运", singer = "田馥甄", interval = "04:25"),
                Track(songmid = "q7", name = "模特", singer = "李荣浩", interval = "05:06"),
                Track(songmid = "q8", name = "倔强", singer = "五月天", interval = "04:21"),
                Track(songmid = "q9", name = "普通朋友", singer = "陶喆", interval = "04:15"),
            ),
        )
    }

    return PlayerUiState(
        title = "晴天",
        artist = "周杰伦 · 专辑《叶惠美》",
        isPlaying = playing,
        progress = progress,
        positionText = "01:12",
        durationText = "03:45",
        lyrics = listOf(
            "窗外的麻雀 在电线杆上多嘴",
            "你说这一句 很有夏天的感觉",
            "手中的铅笔 在纸上来来回回",
            "我用几行字形容你...",
            "秋刀鱼的滋味 猫跟你都想了解",
            "初恋的香味 就这样被我们寻回",
            "那温暖的阳光 像刚摘的鲜艳草莓",
        ),
        activeLyricIndex = 3,
        qualityTags = listOf("无损", "44.1kHz", "FLAC"),
        quality = quality,
        qualityOptions = listOf("标准 128k", "高码率 320k", "无损 FLAC", "Hi-Res 24bit"),
        queue = queue,
        queueIndex = queueIndex,
        onTogglePlay = { playing = !playing },
        onPrevious = { progress = (progress - 0.1f).coerceAtLeast(0f) },
        onNext = { progress = (progress + 0.1f).coerceAtMost(1f) },
        onPlayQueueIndex = { queueIndex = it },
        onClearQueue = { queue = emptyList(); queueIndex = 0 },
        onQualityChange = { quality = it },
    )
}
