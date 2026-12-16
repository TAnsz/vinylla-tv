package com.vinylla.tv.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassButtonKind
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassListRow
import com.vinylla.tv.designsystem.GlassOverlay
import com.vinylla.tv.designsystem.GlassStateCard
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassWaveform
import com.vinylla.tv.feature.search.TvKeyboard
import com.vinylla.tv.designsystem.vinyllaFocusScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 播放列表 / 收藏页：左栏列表（我的收藏固定第一 + 自建列表 + 新建按钮），
 * 右栏选中列表的详情（播放全部 + 曲目行）。
 *
 * 纯 UI：数据全部从 [state] 进，写操作只回调（create/rename/delete/play 等），
 * 本组件不读存储。
 *
 * 焦点链（确定性入口）：
 * - 进页落在左栏第一行（我的收藏）。
 * - 左栏内 ↑↓；左栏按 → 进右栏曲目首行；右栏首行按 ← 回左栏。
 * - 「新建播放列表」点开居中弹层：输入框 + 键盘 + 取消/创建（名称为空创建禁用）。
 * - 重命名/删除 chip 在右栏标题行右侧（收藏列表不显示）；删除需二次确认弹层。
 * - 返回键：弹层开先关弹层，否则回调 [onBack]（外层处理退 Tab）。
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun LibraryScreen(
    state: LibraryUiState,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onPlayAll: (playlistId: String) -> Unit,
    onTrackClick: (LibraryTrackUi) -> Unit,
    onToggleFavorite: (LibraryTrackUi) -> Unit,
    onRemoveTrack: (playlistId: String, LibraryTrackUi) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    entryFocus: FocusRequester? = null,
    /** 锚点获得焦点时回调（容器清 pendingEnterContent）。 */
    onAnchored: () -> Unit = {},
    /** 左栏顶行按 ↑ 回 rail（竖列表出口契约）。 */
    onReturnToRail: () -> Unit = {},
    /** 转交判据：只有容器显式进入内容（→/确定）时锚点才转交首项（契约第 1 条）。 */
    canEnterContent: () -> Boolean = { true },
    /** Bug1 兜底：锚点不该拿焦点却拿了 → 容器把焦点还回 rail。 */
    onRejectTransfer: () -> Unit = {},
    /** 要恢复焦点的曲目 key（`source|songmid`）：从播放页返回时落在这行；null/匹配不到走默认。 */
    focusTrackKey: String? = null,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<UserPlaylistUi?>(null) }
    var deleteTarget by remember { mutableStateOf<UserPlaylistUi?>(null) }
    // 首行 requester 独立（EntryAnchor 持 entryFocus 常驻锚点，首项就绪后转交）。
    val firstRowFocus = remember { FocusRequester() }
    // 弹层关闭焦点归还目标：「＋新建」与右栏「重命名/删除」按钮。
    val createButtonFocus = remember { FocusRequester() }
    val rowActionFocus = remember { FocusRequester() }

    DeviceScaleBox(modifier = modifier) {
        // 进内容锚点（trampoline）：常驻可聚焦，容器 → 进来先落这里；
        // 内容就绪（state 变 Content）后转交左栏首行，只转交一次。
        com.vinylla.tv.designsystem.EntryAnchor(
            entryFocus = entryFocus ?: remember { FocusRequester() },
            firstItemFocus = firstRowFocus,
            readyKey = state,
            onAnchored = onAnchored,
            canTransfer = canEnterContent,
            onRejectTransfer = onRejectTransfer,
        )
        when (state) {
            LibraryUiState.Loading -> {
                // 状态规范稿骨架：左栏 4 行占位。
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = GlassTokens.SafeMargin),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                ) {
                    repeat(4) { com.vinylla.tv.designsystem.SkeletonListRow() }
                }
            }

            is LibraryUiState.Error -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                GlassStateCard(
                    title = "播放列表加载失败",
                    description = state.message,
                    glyphIcon = com.vinylla.tv.designsystem.VinyllaIcons.ErrorOutline,
                )
            }

            is LibraryUiState.Content -> {
                val content = state
                // 显式焦点链的锚点：左栏 → 右栏（播放全部），右栏 → 左栏（记住原行）。
                val leftColumnFocus = remember { FocusRequester() }
                val playAllAnchor = remember { FocusRequester() }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = GlassTokens.SafeMargin)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                                if (showCreateDialog || renameTarget != null || deleteTarget != null) {
                                    showCreateDialog = false
                                    renameTarget = null
                                    deleteTarget = null
                                    true
                                } else {
                                    onBack()
                                    true
                                }
                            } else {
                                false
                            }
                        },
                ) {
                    Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
                    Text(
                        text = "播放列表",
                        color = GlassTokens.Ink,
                        style = GlassTokens.TypeSection,
                    )
                    Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXl),
                    ) {
                        // 左栏：列表 + 新建按钮。每行 → 进右栏「播放全部」；← 回 rail（外层容器）。
                        PlaylistListColumn(
                            playlists = content.playlists,
                            selectedId = content.selectedId,
                            entryFocus = firstRowFocus,
                            onSelect = onSelectPlaylist,
                            onCreateClick = { showCreateDialog = true },
                            onMoveRight = { runCatching { playAllAnchor.requestFocus() } },
                            playAllAnchor = playAllAnchor,
                            createButtonFocus = createButtonFocus,
                            onReturnToRail = onReturnToRail,
                            modifier = Modifier.width(280.dp),
                        )
                        // 右栏：详情。首行 ← 回左栏；播放全部挂锚点。
                        PlaylistDetailColumn(
                            detail = content.detail,
                            onPlayAll = onPlayAll,
                            onTrackClick = onTrackClick,
                            onToggleFavorite = onToggleFavorite,
                            onRemoveTrack = onRemoveTrack,
                            onRename = { renameTarget = it },
                            onDelete = { deleteTarget = it },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            firstTrackFocus = remember { FocusRequester() },
                            playAllAnchor = playAllAnchor,
                            onMoveLeft = { runCatching { leftColumnFocus.requestFocus() } },
                            focusTrackKey = focusTrackKey,
                            rowActionFocus = rowActionFocus,
                        )
                    }
                }

                // 新建播放列表弹层：关闭归还焦点到「＋新建」按钮。
                if (showCreateDialog) {
                    NameEditDialog(
                        title = "新建播放列表",
                        confirmLabel = "创建",
                        initialName = "",
                        restoreFocus = createButtonFocus,
                        onConfirm = { name ->
                            showCreateDialog = false
                            onCreatePlaylist(name)
                        },
                        onDismiss = { showCreateDialog = false },
                    )
                }

                // 重命名弹层：关闭归还焦点到「重命名」按钮。
                renameTarget?.let { target ->
                    NameEditDialog(
                        title = "重命名播放列表",
                        confirmLabel = "保存",
                        initialName = target.name,
                        restoreFocus = rowActionFocus,
                        onConfirm = { name ->
                            renameTarget = null
                            onRenamePlaylist(target.id, name)
                        },
                        onDismiss = { renameTarget = null },
                    )
                }

                // 删除确认弹层：危险操作（危险色确认键 + 默认焦点在取消）。
                deleteTarget?.let { target ->
                    ConfirmDialog(
                        title = "删除播放列表",
                        message = "确定删除「${target.name}」？该列表的 ${target.trackCount} 首曲目记录会一并移除。",
                        confirmLabel = "删除",
                        dangerous = true,
                        restoreFocus = rowActionFocus,
                        onConfirm = {
                            deleteTarget = null
                            onDeletePlaylist(target.id)
                        },
                        onDismiss = { deleteTarget = null },
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun PlaylistListColumn(
    playlists: List<com.vinylla.tv.feature.library.UserPlaylistUi>,
    selectedId: String?,
    entryFocus: FocusRequester,
    onSelect: (String) -> Unit,
    onCreateClick: () -> Unit,
    onMoveRight: () -> Unit,
    modifier: Modifier = Modifier,
    /** 右栏「播放全部」的锚点：左栏行按 → 的落点。 */
    playAllAnchor: FocusRequester,
    /** 「＋新建」按钮：弹层关闭后焦点归还目标。 */
    createButtonFocus: FocusRequester,
    /** 顶行按 ↑ 回 rail（出口契约）。 */
    onReturnToRail: () -> Unit = {},
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
        ) {
            itemsIndexed(playlists, key = { _, p -> p.id }) { index, playlist ->
                val selected = playlist.id == selectedId
                // 左栏行按 → 进右栏「播放全部」（显式焦点链，不靠默认空间导航）。
                // 出口契约：顶行（index==0）按 ↑ 回 rail。
                Box(modifier = Modifier.focusProperties { right = playAllAnchor }
                    .then(
                        if (index == 0) {
                            Modifier.onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                    onReturnToRail()
                                    true
                                } else false
                            }
                        } else Modifier
                    )) {
                GlassListRow(
                    title = playlist.name,
                    subtitle = "${playlist.trackCount} 首 · ${formatUpdatedAt(playlist.updatedAt)}",
                    focusRequester = if (index == 0) entryFocus else null,
                    onClick = { onSelect(playlist.id) },
                    leading = {
                        // 图标：收藏=实心心形、临时=播放、自建=播放列表（规格：不用文字凑图标）。
                        androidx.compose.material3.Icon(
                            imageVector = when {
                                playlist.isFavorites -> com.vinylla.tv.designsystem.VinyllaIcons.FavoriteFilled
                                playlist.isTemp -> com.vinylla.tv.designsystem.VinyllaIcons.Play
                                else -> com.vinylla.tv.designsystem.VinyllaIcons.QueueMusic
                            },
                            contentDescription = null,
                            tint = if (playlist.isFavorites) GlassTokens.PrimaryStart else GlassTokens.InkMuted,
                        )
                    },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
                        ) {
                            if (playlist.isTemp) {
                                // 临时播放列表的「播放中」位标记。
                                Text(
                                    text = "播放中",
                                    color = GlassTokens.PrimaryStart,
                                    style = GlassTokens.TypeCaption,
                                )
                            }
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(GlassTokens.PrimaryStart),
                                )
                            }
                        }
                    },
                )
                }
            }
        }
        GlassButton(
            label = "＋ 新建播放列表",
            kind = GlassButtonKind.Secondary,
            focusRequester = createButtonFocus,
            onClick = onCreateClick,
        )
    }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun PlaylistDetailColumn(
    detail: PlaylistDetailUi?,
    onPlayAll: (String) -> Unit,
    onTrackClick: (LibraryTrackUi) -> Unit,
    onToggleFavorite: (LibraryTrackUi) -> Unit,
    onRemoveTrack: (String, LibraryTrackUi) -> Unit,
    onRename: (UserPlaylistUi) -> Unit,
    onDelete: (UserPlaylistUi) -> Unit,
    modifier: Modifier = Modifier,
    firstTrackFocus: FocusRequester,
    /** 「播放全部」的外部锚点：左栏按 → 时焦点落到这里。 */
    playAllAnchor: FocusRequester,
    /** 右栏按 ← 回左栏的回调。 */
    onMoveLeft: () -> Unit,
    /** 要恢复焦点的曲目 key（`source|songmid`），null 走默认首行。 */
    focusTrackKey: String? = null,
    /** 「重命名/删除」按钮：弹层关闭后焦点归还目标。 */
    rowActionFocus: FocusRequester,
) {
    val playAllFocus = remember { FocusRequester() }

    if (detail == null) {
        GlassListPlaceholder(text = "左侧选择一个播放列表查看曲目")
        return
    }

    Column(
        modifier = modifier
            // 右栏按 ← 回左栏（显式焦点链）。
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    onMoveLeft()
                    true
                } else {
                    false
                }
            },
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            // 按钮中心线与「标题首行」对齐（标题两行高，CenterVertically 会让按钮下沉）：
            // 用 Top 对齐 + 给按钮留一行高度的内边距，基线更稳。
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail.playlist.name,
                    color = GlassTokens.Ink,
                    style = GlassTokens.TypeTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${detail.playlist.trackCount} 首",
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeCaption,
                )
            }
            // 重命名 / 删除 chip：收藏与临时播放列表不显示。
            if (!detail.playlist.isFavorites && !detail.playlist.isTemp) {
                Row(
                    modifier = Modifier.padding(top = GlassTokens.SpaceS),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                ) {
                    GlassButton(label = "重命名", focusRequester = rowActionFocus, onClick = { onRename(detail.playlist) })
                    GlassButton(label = "删除", onClick = { onDelete(detail.playlist) })
                }
            }
        }
        // 播放全部：直接挂外部锚点（左栏按 → 的落点就是这个按钮）。
        GlassButton(
            label = "播放全部",
            kind = GlassButtonKind.Primary,
            focusRequester = playAllAnchor,
            onClick = { onPlayAll(detail.playlist.id) },
        )
        // 焦点恢复：focusTrackKey 匹配到的曲目行拿初始焦点（从播放页返回落回刚才那首）。
        val focusRowIndex = detail.tracks.indexOfFirst { "${it.source}|${it.songmid}" == focusTrackKey }
        val matchedRowFocus = remember { FocusRequester() }
        LaunchedEffect(focusTrackKey, detail.playlist.id) {
            if (focusRowIndex >= 0) {
                runCatching { matchedRowFocus.requestFocus() }
            }
        }
        if (detail.tracks.isEmpty()) {
            GlassListPlaceholder(
                text = "这个列表还没有曲目",
                modifier = Modifier.fillMaxWidth().height(160.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    ,
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
                contentPadding = PaddingValues(bottom = GlassTokens.SpaceXl),
            ) {
                itemsIndexed(detail.tracks, key = { _, t -> "${t.source}:${t.songmid}" }) { index, track ->
                    val rowModifier = if (index == 0) {
                        Modifier.focusProperties { left = playAllAnchor }
                    } else {
                        Modifier
                    }
                    Box(modifier = rowModifier) {
                        GlassListRow(
                            title = track.name,
                            subtitle = listOfNotNull(track.singer, track.albumName)
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            focusRequester = when (index) {
                                focusRowIndex -> matchedRowFocus
                                0 -> firstTrackFocus
                                else -> null
                            },
                            onClick = { onTrackClick(track) },
                            leading = {
                                Text(
                                    text = (index + 1).toString().padStart(2, '0'),
                                    color = GlassTokens.InkMuted,
                                    style = GlassTokens.TypeNumeric,
                                    modifier = Modifier.width(24.dp),
                                )
                            },
                            trailing = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                                ) {
                                    Text(
                                        text = track.durationText,
                                        color = GlassTokens.InkMuted,
                                        style = GlassTokens.TypeNumeric,
                                    )
                                    // 收藏心形图标：实心/描边（规格：不用文字凑图标）。
                                    androidx.compose.material3.Icon(
                                        imageVector = if (track.isFavorite) {
                                            com.vinylla.tv.designsystem.VinyllaIcons.FavoriteFilled
                                        } else {
                                            com.vinylla.tv.designsystem.VinyllaIcons.FavoriteBorder
                                        },
                                        contentDescription = if (track.isFavorite) "取消收藏" else "加入收藏",
                                        tint = if (track.isFavorite) GlassTokens.PrimaryStart else GlassTokens.InkMuted,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clickableNoFocus { onToggleFavorite(track) },
                                    )
                                    // 移除：从当前列表移除该曲目（Clear 图标，icons-extended 提供）。
                                    androidx.compose.material3.Icon(
                                        imageVector = com.vinylla.tv.designsystem.VinyllaIcons.Remove,
                                        contentDescription = "从列表移除",
                                        tint = GlassTokens.InkMuted,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clickableNoFocus { onRemoveTrack(detail.playlist.id, track) },
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 名称输入弹层：输入框（只读回显，键来自电视键盘）+ 键盘 + 取消/确认。
 * 名称空白时确认禁用。
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun NameEditDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    /** 弹层关闭后焦点归还目标（触发按钮），透传 GlassOverlay.restoreFocus。 */
    restoreFocus: FocusRequester? = null,
) {
    var name by remember { mutableStateOf(initialName) }
    val inputFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { inputFocus.requestFocus() } }

    GlassOverlay(visible = true, onDismiss = onDismiss, restoreFocus = restoreFocus) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .background(
                    color = GlassTokens.SurfaceL2,
                    shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                )
                .padding(GlassTokens.SpaceXl),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            Text(text = title, color = GlassTokens.Ink, style = GlassTokens.TypeTitle)
            // 名称回显行。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(GlassTokens.RadiusChip))
                    .background(GlassTokens.SurfaceL1)
                    .focusRequester(inputFocus)
                    .focusable()
                    .padding(horizontal = GlassTokens.SpaceM),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = name.ifBlank { "输入名称…" },
                    color = if (name.isBlank()) GlassTokens.InkMuted else GlassTokens.Ink,
                    style = GlassTokens.TypeRow,
                    maxLines = 1,
                )
            }
            TvKeyboard(
                initial = name,
                onTextChange = { name = it },
                onSubmit = { if (name.isNotBlank()) onConfirm(name) },
                onDismiss = onDismiss,
                inputFocus = inputFocus,
                onFieldDown = { runCatching { confirmFocus.requestFocus() } },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassButton(label = "取消", onClick = onDismiss)
                Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                Box(
                    modifier = Modifier.focusProperties { up = inputFocus },
                ) {
                    GlassButton(
                        label = confirmLabel,
                        kind = GlassButtonKind.Primary,
                        enabled = name.isNotBlank(),
                        focusRequester = confirmFocus,
                        onClick = { onConfirm(name) },
                    )
                }
            }
        }
    }
}

/**
 * 通用确认弹层：标题 + 说明 + 取消/确认。
 *
 * 12-13 危险操作规范：[dangerous]=true 时确认键用 Danger #BA1A1A 实底白字、
 * 且**默认焦点落「取消」**（安全默认，不许默认落删除）；Back=取消并还焦点。
 */
@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    /** 危险操作（删除类）：确认键危险色 + 默认焦点在取消。 */
    dangerous: Boolean = false,
    /** 弹层关闭后焦点归还目标（触发按钮），透传 GlassOverlay.restoreFocus。 */
    restoreFocus: FocusRequester? = null,
) {
    val cancelFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    // 安全默认：危险操作焦点落取消；普通确认仍落确认键。
    LaunchedEffect(Unit) {
        runCatching { (if (dangerous) cancelFocus else confirmFocus).requestFocus() }
    }

    GlassOverlay(visible = true, onDismiss = onDismiss, restoreFocus = restoreFocus) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .background(
                    color = GlassTokens.SurfaceL2,
                    shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                )
                .padding(GlassTokens.SpaceXl),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            Text(text = title, color = GlassTokens.Ink, style = GlassTokens.TypeTitle)
            Text(text = message, color = GlassTokens.InkMuted, style = GlassTokens.TypeBody)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Box(modifier = Modifier.focusRequester(cancelFocus)) {
                    GlassButton(label = "取消", onClick = onDismiss)
                }
                Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                if (dangerous) {
                    // 危险键：Danger 实底 + 白字（GlassButton 无 danger kind，最小实现在本页）。
                    var dangerFocused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .then(if (restoreFocus != null) Modifier else Modifier)
                            .vinyllaFocusScale(dangerFocused)
                            .onFocusChanged { dangerFocused = it.isFocused }
                            .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                            .background(GlassTokens.Danger)
                            .clickable(onClick = onConfirm)
                            .padding(horizontal = GlassTokens.SpaceXl, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = confirmLabel,
                            color = GlassTokens.OnPrimary,
                            style = GlassTokens.TypeRow,
                        )
                    }
                } else {
                    GlassButton(
                        label = confirmLabel,
                        kind = GlassButtonKind.Primary,
                        focusRequester = confirmFocus,
                        onClick = onConfirm,
                    )
                }
            }
        }
    }
}

/** 更新时间显示：今年内显示「M月d日」，更早显示「yyyy/M/d」。 */
internal fun formatUpdatedAt(epochMs: Long): String {
    if (epochMs <= 0) return "—"
    val date = Date(epochMs)
    val sameYear = SimpleDateFormat("yyyy", Locale.getDefault()).format(date) ==
        SimpleDateFormat("yyyy", Locale.getDefault()).format(Date())
    val pattern = if (sameYear) "M月d日" else "yyyy/M/d"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(date)
}

/** 行内小按钮的点击（♥/✕）。注意：clickable 节点本身仍是可聚焦目标，这里靠
 *  行内图标尺寸小 + 外层行整行可点，方向键语义仍以整行为准；此写法不改变焦点能力。 */
private fun Modifier.clickableNoFocus(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)
