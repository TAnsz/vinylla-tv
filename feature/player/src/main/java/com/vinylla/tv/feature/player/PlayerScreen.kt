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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
                        // 显示音源实际给的档位，而不是界面上的偏好值——
                        // 取址已按曲目可用档位挑过，这里如实回显。
                        val actual = playerState.track?.typeUrl?.keys?.firstOrNull()
                            ?: track?.types?.firstOrNull()?.type
                        GlassChip(
                            label = actual?.let { qualityLabel(it) } ?: "标准",
                            tone = GlassTokens.SecondaryStart,
                        )
                    }
                }

                // 右：歌词区。
                // 歌词数据合流后接线（音源分支 feat/core-metadata-kw-search）：
                // TODO(合流后接线)：LyricResolver.get(context).resolve(source, songmid, name, singer)
                //   参数均取 controller.currentTrack()（即 playerState.track，类型 Track）：
                //   source = track.source（平台标识，如 kw / tx）；songmid = track.songmid；
                //   name = track.name；singer = track.singer。
                // 返回 List<LyricLine>（每行 timeMs + text），逐行传入下方 lines；
                // activeIndex 按播放进度算：pos = state.positionMs（playerState.positionMs），
                // indexOfLast { it.timeMs <= pos }.takeIf { pos > 0 } ?: 0，空表传 -1。
                LyricsPanel(
                    lines = emptyList(),
                    activeIndex = -1,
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
                            label = "上一首",
                            focusRequester = prevFocus,
                            left = null,
                            right = playPauseFocus,
                            onClick = { controller.skipPrevious() },
                        )
                        Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
                        PlayerControl(
                            glyph = if (playerState.isPlaying) "❚❚" else "▶",
                            label = if (playerState.isPlaying) "暂停" else "播放",
                            primary = true,
                            focusRequester = playPauseFocus,
                            left = prevFocus,
                            right = nextFocus,
                            onClick = { controller.togglePlay() },
                        )
                        Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
                        PlayerControl(
                            glyph = "⏭",
                            label = "下一首",
                            focusRequester = nextFocus,
                            left = playPauseFocus,
                            right = qualityFocus,
                            onClick = { controller.skipNext() },
                        )
                        Spacer(modifier = Modifier.width(GlassTokens.SpaceXl))
                        Box(
                            modifier = Modifier.focusProperties {
                                left = nextFocus
                                right = queueFocus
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
                            modifier = Modifier.focusProperties {
                                left = qualityFocus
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

            // 音质弹层：展示这首曲子真实可用的档位，取址已按可用档位自动挑选。
            if (overlay == PlayerOverlay.Quality) {
                GlassOverlay(
                    visible = true,
                    onDismiss = { closeOverlay(qualityFocus) },
                ) {
                    QualityDialog(
                        options = track?.types?.map { qualityLabel(it.type) }.orEmpty(),
                        selected = playerState.track?.typeUrl?.keys?.firstOrNull()
                            ?.let { qualityLabel(it) },
                        focusRequester = overlayFocus,
                        onSelect = { closeOverlay(qualityFocus) },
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

/** 音质档位的中文标签。 */
private fun qualityLabel(type: String): String = when (type) {
    "flac24bit" -> "Hi-Res"
    "flac" -> "无损"
    "320k" -> "320k"
    "128k" -> "标准"
    else -> type
}

/**
 * 歌词区：当前行升为主色 + 加粗并垫白玻璃底，上下行逐级降透明度。
 * 不可聚焦，纯展示。lines 为空时显示空态。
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
            if (lines.isEmpty()) {
                // 歌词数据未接入（合流后由 LyricResolver 提供），先显示空态。
                Text(
                    text = "暂无歌词",
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeTitle,
                )
                return@Column
            }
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
    label: String,
    focusRequester: FocusRequester,
    left: FocusRequester?,
    right: FocusRequester?,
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
            // 用 focusProperties 声明左右邻居，让 Compose 焦点系统自己算导航，
            // 不再用 onPreviewKeyEvent 吞方向键（后者绕过框架）。
            .focusProperties {
                if (left != null) this.left = left
                if (right != null) this.right = right
            }
            .clickable(onClick = onClick)
            // 图标是纯字符（⏮ / ▶ / ⏭），读屏需要可读描述。
            .semantics { contentDescription = label }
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
                        if (index == currentIndex) {
                            // 正在播放的这一首：行前缀标出状态。
                            Text(
                                text = "正在播放",
                                color = GlassTokens.PrimaryStart,
                                style = GlassTokens.TypeCaption,
                                modifier = Modifier.padding(start = GlassTokens.SpaceS),
                            )
                        } else if (index == currentIndex + 1) {
                            // 紧跟当前曲的下一首：同样用行前缀标出。
                            Text(
                                text = "下一首",
                                color = GlassTokens.InkMuted,
                                style = GlassTokens.TypeCaption,
                                modifier = Modifier.padding(start = GlassTokens.SpaceS),
                            )
                        }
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

/** 音质弹层：列出这首曲子真实可用的档位，高亮当前生效的一档。 */
@Composable
private fun QualityDialog(
    options: List<String>,
    selected: String?,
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
                text = if (options.isEmpty()) {
                    "音源未提供可选音质，按标准音质播放"
                } else {
                    "按曲目可用档位自动选择，已优先取最高音质"
                },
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
