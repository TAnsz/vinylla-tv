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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import android.util.Log
import com.vinylla.tv.designsystem.GlassButtonKind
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
import com.vinylla.tv.designsystem.vinyllaFocusScale
import com.vinylla.tv.designsystem.formatDuration
import com.vinylla.tv.designsystem.glassAccentOf
import com.vinylla.tv.metadata.lyric.LyricResolver
import com.vinylla.tv.metadata.model.LyricLine
import com.vinylla.tv.player.PlayerController
import kotlin.math.abs

/**
 * 当前歌词行下标（契约 C）：最后一个 timeMs <= pos 的行。
 * pos <= 0 给 0（还没开始播就高亮首行）；空表给 -1；超出末行收敛到末行。
 */
internal fun activeLyricIndex(lines: List<LyricLine>, pos: Long): Int {
    if (lines.isEmpty()) return -1
    if (pos <= 0) return 0
    // 当前行 = 最后一个已到时间戳的行（两行之间显示前一行，不提前切）；
    // pos 早于首行（无已到行）时高亮首行。
    return lines.indexOfLast { it.timeMs <= pos }.takeIf { it >= 0 } ?: 0
}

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
    onAddFavorite: (com.vinylla.tv.player.model.Track) -> Unit = {},
    onAddToPlaylist: (com.vinylla.tv.player.model.Track) -> Unit = {},
    favoriteSongmids: Set<String> = emptySet(),
    /** 当前播放模式（app 从 PlaybackModePrefs 读入）；UI 只显示与回调切换。 */
    playbackMode: com.vinylla.tv.player.PlaybackMode = com.vinylla.tv.player.PlaybackMode.LIST_LOOP,
    /** 切到下一种模式（列表循环→单曲循环→顺序→随机→列表循环）；纯回调不打断播放。 */
    onCycleMode: () -> Unit = {},
    /** 当前曲是否已在收藏（app 从 LibraryStore.isFavorite 读入）。 */
    isFavorite: Boolean = false,
    /** 收藏切换（加入/移出收藏），app 层接线 LibraryStore.toggleFavorite。 */
    onToggleFavorite: () -> Unit = {},
    /** 取址中或缓冲中（app 从 controller state 映射，Loading/Buffering 皆为 true）。 */
    isLoading: Boolean = false,
    /** 播放失败原文（app 从 controller state.error 映射）。 */
    errorText: String? = null,
    /** 错误重试（重新取址当前曲）。 */
    onRetry: () -> Unit = {},
) {
    // perf: debug counter —— 播放页根内容每次重组 +1（release 由 enabled 开关短路）
    androidx.compose.runtime.SideEffect {
        com.vinylla.tv.designsystem.perf.PerfCounters.bump(com.vinylla.tv.designsystem.perf.PerfCounters.Counter.PLAYER)
    }
    val prevFocus = remember { FocusRequester() }
    val playPauseFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val qualityFocus = remember { FocusRequester() }
    val modeFocus = remember { FocusRequester() }
    val queueFocus = remember { FocusRequester() }
    val overlayFocus = remember { FocusRequester() }
    // 顶部入口（设计稿）：「歌词」「队列」chip 的焦点锚点。
    val lyricsChipFocus = remember { FocusRequester() }
    val queueChipFocus = remember { FocusRequester() }
    val context0 = LocalContext.current

    var overlay by remember { mutableStateOf(PlayerOverlay.None) }
    // 歌词面板显隐：顶部「歌词」chip 切换（设计稿可见入口；默认开）。
    var lyricsVisible by remember { mutableStateOf(true) }
    val playerState by controller.state.collectAsState()
    val track = playerState.track

    // 歌词：换曲时按 source/songmid 取一次（LyricResolver 内部有内存缓存，失败回空表）。
    val lyricSongmid = track?.songmid
    val lyricLines = remember(lyricSongmid) { mutableStateOf(emptyList<LyricLine>()) }
    LaunchedEffect(lyricSongmid, track?.source) {
        lyricLines.value = if (lyricSongmid.isNullOrBlank() || track == null) {
            emptyList()
        } else {
            val lines = LyricResolver.get(context0).resolve(
                source = track.source,
                songmid = lyricSongmid,
                name = track.name,
                singer = track.singer,
            )
            if (lines.isNotEmpty()) Log.i("VinyllaLyric", "歌词行数=${lines.size} songmid=$lyricSongmid")
            lines
        }
    }
    val lyricTexts = lyricLines.value.map { it.text }
    val activeIndex = activeLyricIndex(lyricLines.value, playerState.positionMs)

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
            // 顶部入口行（设计稿）：左「← 返回」胶囊，右「歌词/队列」chip。可聚焦、不挡播放键焦点链。
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassButton(
                    label = "返回",
                    kind = GlassButtonKind.Secondary,
                    onClick = onBack,
                )
                Spacer(modifier = Modifier.weight(1f))
                GlassButton(
                    label = "歌词",
                    kind = if (lyricsVisible) GlassButtonKind.Primary else GlassButtonKind.Secondary,
                    focusRequester = lyricsChipFocus,
                    onClick = { lyricsVisible = !lyricsVisible },
                )
                Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                GlassButton(
                    label = "队列",
                    kind = GlassButtonKind.Secondary,
                    focusRequester = queueChipFocus,
                    onClick = { overlay = PlayerOverlay.Queue },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = PLAYER_DOCK_HEIGHT + GlassTokens.SpaceL),
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXl),
            ) {
                // 左：封面 + 歌名 / 歌手 + 音质标签。
                Column(
                    // 设计稿左栏 520px、封面 360px
                    modifier = Modifier.width(260.dp),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                ) {
                    // 封面 + 右侧探出的黑胶唱片（设计稿）：唱片圆心在封面右缘附近，
                    // 左半被封面盖住、右半露出。纯展示不可聚焦。
                    Box(modifier = Modifier.width(236.dp)) {
                        // 黑胶：直径 180dp，圆心比封面右缘靠右 28dp。
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(180.dp)
                                .offset(x = 28.dp)
                                .clip(CircleShape)
                                .background(GlassTokens.Ink),
                            contentAlignment = Alignment.Center,
                        ) {
                            // 唱片中心标签：primary 小圆。
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(GlassTokens.PrimaryStart),
                            )
                        }
                        GlassCover(
                            url = track?.img,
                            modifier = Modifier.size(180.dp),
                            shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                            accent = glassAccentOf(track?.songmid ?: "empty"),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                        ) {
                            Text(
                                text = track?.name?.takeIf { it.isNotBlank() } ?: "未在播放",
                                color = GlassTokens.Ink,
                                style = GlassTokens.TypeSection,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            // 收藏心形图标：实心 primary=已收藏，描边 muted=未收藏；app 接线 LibraryStore。
                            com.vinylla.tv.designsystem.M3IconButton(
                                icon = if (isFavorite) {
                                    com.vinylla.tv.designsystem.VinyllaIcons.FavoriteFilled
                                } else {
                                    com.vinylla.tv.designsystem.VinyllaIcons.FavoriteBorder
                                },
                                contentDescription = if (isFavorite) "取消收藏" else "加入收藏",
                                onClick = onToggleFavorite,
                            )
                        }
                        Text(
                            text = listOfNotNull(
                                track?.singer?.takeIf { it.isNotBlank() },
                                track?.albumName?.takeIf { it.isNotBlank() }?.let { "专辑《$it》" },
                            ).joinToString(" · "),
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeRow,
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

                // 右：歌词区；取址/缓冲与错误提示覆盖其上（状态规范稿）。
                // P0 修正：已经出声/在播（position>0 或 isPlaying）时不再显示加载环——
                // Buffering 态在播放中会持续出现，不能拿它当「转圈」盖住歌词区。
                // 没有歌词时整个面板隐藏（用户要求：没歌词就直接隐藏，不留「暂无歌词」占位）。
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (lyricsVisible && lyricTexts.isNotEmpty()) {
                        LyricsPanel(
                            lines = lyricTexts,
                            activeIndex = activeIndex,
                            modifier = Modifier.fillMaxHeight(),
                        )
                    }
                    val startedPlaying = playerState.isPlaying || playerState.positionMs > 0
                    when {
                        isLoading && !startedPlaying -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            // 尚未开播的取址/缓冲：24dp 主色环 + 12sp 文案。
                            com.vinylla.tv.designsystem.LoadingHint(
                                text = if (playerState.state == com.vinylla.tv.player.model.PlaybackState.Buffering) {
                                    "缓冲中…"
                                } else {
                                    "正在准备播放…"
                                },
                            )
                        }

                        !isLoading && errorText != null -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            // 错误原文 + 重试（状态规范稿错误卡）。
                            com.vinylla.tv.designsystem.ErrorCard(
                                title = "播放失败",
                                message = errorText,
                                onRetry = onRetry,
                            )
                        }
                    }
                }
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
                            icon = com.vinylla.tv.designsystem.VinyllaIcons.SkipPrevious,
                            label = "上一首",
                            focusRequester = prevFocus,
                            left = null,
                            right = playPauseFocus,
                            onClick = { controller.skipPrevious() },
                        )
                        Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
                        PlayerControl(
                            icon = if (isLoading) {
                                // 12-16：加载中不靠褪色表达——图标换成 LoadingRing，
                                // 禁用态本身只负责防连按（SurfaceL3 底 + InkMuted）。
                                com.vinylla.tv.designsystem.VinyllaIcons.Loading
                            } else if (playerState.isPlaying) {
                                com.vinylla.tv.designsystem.VinyllaIcons.Pause
                            } else {
                                com.vinylla.tv.designsystem.VinyllaIcons.Play
                            },
                            label = if (playerState.isPlaying) "暂停" else "播放",
                            primary = true,
                            focusRequester = playPauseFocus,
                            left = prevFocus,
                            right = nextFocus,
                            // 加载中禁用防连按（禁用态 12-16 起：SurfaceL3 底 + InkMuted 图标）。
                            enabled = !isLoading,
                            onClick = {
                                controller.togglePlay()
                            },
                        )
                        Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
                        PlayerControl(
                            icon = com.vinylla.tv.designsystem.VinyllaIcons.SkipNext,
                            label = "下一首",
                            focusRequester = nextFocus,
                            left = playPauseFocus,
                            right = modeFocus,
                            onClick = { controller.skipNext() },
                        )
                        Spacer(modifier = Modifier.width(GlassTokens.SpaceXl))
                        // 播放模式：四态图标（列表循环/单曲循环/顺序/随机），激活态 primary 染色。
                        Box(
                            modifier = Modifier.focusProperties {
                                left = nextFocus
                                right = qualityFocus
                            },
                        ) {
                            com.vinylla.tv.designsystem.M3IconButton(
                                icon = when (playbackMode) {
                                    com.vinylla.tv.player.PlaybackMode.LIST_LOOP -> com.vinylla.tv.designsystem.VinyllaIcons.Repeat
                                    com.vinylla.tv.player.PlaybackMode.SINGLE_LOOP -> com.vinylla.tv.designsystem.VinyllaIcons.RepeatOne
                                    com.vinylla.tv.player.PlaybackMode.SEQUENTIAL -> com.vinylla.tv.designsystem.VinyllaIcons.Sequential
                                    com.vinylla.tv.player.PlaybackMode.SHUFFLE -> com.vinylla.tv.designsystem.VinyllaIcons.Shuffle
                                },
                                contentDescription = "播放模式：" + playbackModeLabel(playbackMode),
                                onClick = onCycleMode,
                                active = playbackMode != com.vinylla.tv.player.PlaybackMode.LIST_LOOP,
                                focusRequester = modeFocus,
                            )
                        }
                        Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                        Box(
                            modifier = Modifier.focusProperties {
                                left = modeFocus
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
                            com.vinylla.tv.designsystem.M3IconButton(
                                icon = com.vinylla.tv.designsystem.VinyllaIcons.QueueMusic,
                                contentDescription = "播放列表",
                                onClick = { overlay = PlayerOverlay.Queue },
                                focusRequester = queueFocus,
                            )
                        }
                    }
                }
            }

            // 队列抽屉：右侧 620dp 全高；Back 关抽屉并还焦点给「播放列表」按钮（GlassOverlay restoreFocus）。
            if (overlay == PlayerOverlay.Queue) {
                GlassOverlay(
                    visible = true,
                    onDismiss = { closeOverlay(queueFocus) },
                    alignEnd = true,
                    restoreFocus = queueFocus,
                ) {
                    QueueDrawer(
                        controller = controller,
                        focusRequester = overlayFocus,
                        onDismiss = { closeOverlay(queueFocus) },
                        modifier = Modifier.fillMaxSize(),
                        onAddFavorite = onAddFavorite,
                        onAddToPlaylist = onAddToPlaylist,
                        favoriteSongmids = favoriteSongmids,
                    )
                }
            }

            // 音质弹层：展示这首曲子真实可用的档位，取址已按可用档位自动挑选。
            if (overlay == PlayerOverlay.Quality) {
                GlassOverlay(
                    visible = true,
                    onDismiss = { closeOverlay(qualityFocus) },
                    restoreFocus = qualityFocus,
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
 * 播放模式：直接用 core:player 的 PlaybackMode（feature:player 本就依赖 core:player，
 * 不再保留 feature 层同构枚举）。
 */

/** 播放模式的按钮标签：当前模式一眼可读（不用 icons-extended，文字即语义）。 */
internal fun playbackModeLabel(mode: com.vinylla.tv.player.PlaybackMode): String = when (mode) {
    com.vinylla.tv.player.PlaybackMode.LIST_LOOP -> "循环"
    com.vinylla.tv.player.PlaybackMode.SINGLE_LOOP -> "单曲"
    com.vinylla.tv.player.PlaybackMode.SEQUENTIAL -> "顺序"
    com.vinylla.tv.player.PlaybackMode.SHUFFLE -> "随机"
}

/**
 * 歌词区：当前行升为主色 + 加粗并垫底色，上下行逐级降透明度。
 * 自动滚动：activeIndex 变化时把当前行滚到视觉中间；首末行靠上下等高
 * contentPadding 也能居中。不可聚焦，纯展示。lines 为空时显示空态。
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
        if (lines.isEmpty()) {
            // 歌词数据未接入（合流后由 LyricResolver 提供），先显示空态。
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "暂无歌词",
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeTitle,
                )
            }
        } else {
            val listState = rememberLazyListState()
        // 高亮行变化（含换曲回到 0）时滚到视觉中间；首末行因上下等高
        // contentPadding 也能居中。
        LaunchedEffect(activeIndex) {
            if (activeIndex >= 0) {
                listState.animateScrollToItem(index = activeIndex)
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
            // 上下留与面板等高的 padding，保证首行/末行也能滚到视觉中间。
            contentPadding = PaddingValues(vertical = 120.dp),
        ) {
            itemsIndexed(lines) { index, line ->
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
                    style = if (active) GlassTokens.TypeSection else GlassTokens.TypeTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .then(
                            if (active) {
                                Modifier
                                    .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                                    .background(GlassTokens.SurfaceL3)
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
}

/** 播放控制键：纯图标（M3IconButton），主键（播放/暂停）primary 实心圆 + 白图标。 */
@Composable
private fun PlayerControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    focusRequester: FocusRequester,
    left: FocusRequester?,
    right: FocusRequester?,
    onClick: () -> Unit,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    Box(
        modifier = Modifier.focusProperties {
            if (left != null) this.left = left
            if (right != null) this.right = right
        },
    ) {
        com.vinylla.tv.designsystem.M3IconButton(
            icon = icon,
            contentDescription = label,
            onClick = onClick,
            primary = primary,
            enabled = enabled,
            focusRequester = focusRequester,
        )
    }
}

/**
 * 播放列表抽屉（原「队列」，文案已统一改名）：当前曲高亮 + 波形；↑↓ 选歌、确定跳播。
 * 数据来自 [PlayerController.queueState]，跳播走 playAt；
 * 删除/排序/插播/清空/停住走 B 段队列 API。
 * 按键：Delete 删选中行；←/→ 移动选中行排序；Menu 把选中行插播到当前曲之后。
 *
 * @param onAddFavorite 把某行加入收藏（数据走 LibraryStore，app 层接线）。
 * @param onAddToPlaylist 打开「加入播放列表」选择（app 层弹层）。
 * @param favoriteSongmids 已收藏的 songmid 集合（实心/描边心形区分），可空。
 */
@Composable
private fun QueueDrawer(
    controller: PlayerController,
    focusRequester: FocusRequester,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onAddFavorite: (com.vinylla.tv.player.model.Track) -> Unit = {},
    onAddToPlaylist: (com.vinylla.tv.player.model.Track) -> Unit = {},
    favoriteSongmids: Set<String> = emptySet(),
) {
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    val snapshot by controller.queueState.collectAsState()
    val tracks = snapshot.items
    val currentIndex = snapshot.currentIndex
    // 抽屉内选中的行（最后一次获得焦点的行）：删除/排序/插播都作用于它。
    var selectedIndex by remember { mutableStateOf(currentIndex.coerceAtLeast(0)) }

    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(GlassTokens.RadiusPanel),
        tier = GlassTier.L3,
        contentPadding = GlassTokens.SpaceL,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || tracks.isEmpty()) return@onPreviewKeyEvent false
                    val target = selectedIndex.coerceIn(0, tracks.size - 1)
                    when (event.key) {
                        Key.Delete -> {
                            controller.removeAt(target)
                            true
                        }
                        Key.DirectionLeft -> {
                            controller.moveItem(target, (target - 1).coerceAtLeast(0))
                            selectedIndex = (target - 1).coerceAtLeast(0)
                            true
                        }
                        Key.DirectionRight -> {
                            controller.moveItem(target, (target + 1).coerceAtMost(tracks.size - 1))
                            selectedIndex = (target + 1).coerceAtMost(tracks.size - 1)
                            true
                        }
                        Key.Menu -> {
                            // 插播：把选中行从原位置取出、插到当前曲之后。
                            val track = tracks.getOrNull(target)
                            if (track != null && target != currentIndex) {
                                controller.removeAt(target)
                                controller.playNext(track)
                            }
                            true
                        }
                        else -> false
                    }
                },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = GlassTokens.SpaceL),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "播放列表",
                    color = GlassTokens.Ink,
                    style = GlassTokens.TypeSection,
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
                        text = "播放列表是空的，从首页或搜索点歌开始播放",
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
                            onFocused = { selectedIndex = index },
                            onClick = { controller.playAt(index) },
                            trailing = {
                                // 收藏心形图标：实心=已在收藏。点击直接 toggle（app 层接线 LibraryStore）。
                                androidx.compose.material3.Icon(
                                    imageVector = if (track.songmid in favoriteSongmids) {
                                        com.vinylla.tv.designsystem.VinyllaIcons.FavoriteFilled
                                    } else {
                                        com.vinylla.tv.designsystem.VinyllaIcons.FavoriteBorder
                                    },
                                    contentDescription = if (track.songmid in favoriteSongmids) "取消收藏" else "加入收藏",
                                    tint = if (track.songmid in favoriteSongmids) {
                                        GlassTokens.PrimaryStart
                                    } else {
                                        GlassTokens.InkMuted
                                    },
                                    modifier = Modifier
                                        .size(20.dp)
                                        .padding(end = GlassTokens.SpaceM),
                                )
                            },
                        )
                    }
                }
                // 底部操作条：清空 / 停住 / 关闭。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = GlassTokens.SpaceM),
                    horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                ) {
                    GlassButton(label = "清空", onClick = { controller.clearQueue() })
                    GlassButton(label = "停住", onClick = { controller.stop() })
                    GlassButton(
                        label = "加入播放列表",
                        onClick = {
                            // 把当前播放的这首再追加一份到播放列表尾部（无其它入口，按契约只在抽屉里做）。
                            controller.currentTrack()?.let { controller.enqueue(listOf(it)) }
                        },
                    )
                    GlassButton(label = "关闭", onClick = onDismiss)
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
            Text(text = "音质", color = GlassTokens.Ink, style = GlassTokens.TypeSection)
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
            .vinyllaFocusScale(focused)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        tier = GlassTier.L2,
        focused = focused,
        contentPadding = GlassTokens.SpaceM,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = if (selected || focused) GlassTokens.PrimaryStart else GlassTokens.Ink,
                style = GlassTokens.TypeRow,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                GlassWaveform(modifier = Modifier.height(10.dp), barCount = 3)
            }
        }
    }
}
