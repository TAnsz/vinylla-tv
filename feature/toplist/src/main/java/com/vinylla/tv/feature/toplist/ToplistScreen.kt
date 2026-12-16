package com.vinylla.tv.feature.toplist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.DetailReturnState
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassButtonKind
import com.vinylla.tv.designsystem.GlassCover
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassListRow
import com.vinylla.tv.designsystem.GlassMediaCard
import com.vinylla.tv.designsystem.GlassStateCard
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.vinyllaFocusBorder
import com.vinylla.tv.designsystem.glassAccentOf
import com.vinylla.tv.designsystem.vinyllaFocusScale

/**
 * 排行榜：两段式。listId 为空显示榜单列表页；非空显示榜单曲目页。
 * 数据一律从参数进来的 state 取，本组件不取数、不碰 provider。
 *
 * 焦点链（确定性入口）：
 * - 列表页进页落在第一张榜单卡；卡内 →/← 移动；↓ 无下个区域（列表页单区）。
 * - 曲目页进页落在「播放全部」；→ 进曲目列表第一行；列表首行 ← 回「播放全部」。
 * - 返回键逐级退出由外层导航处理（onBack 只在曲目页被调，列表页 Back 走外层）。
 *
 * @param onToplistClick 点击榜单卡（外层加载榜单曲目）。
 * @param onPlayAll 点击播放全部（外层把整榜塞进队列）。
 * @param onTrackClick 点击单曲（外层走 playMetadata 真播）。
 * @param onBack 曲目页按返回时回调（外层回榜单列表页）。
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun ToplistScreen(
    listState: ToplistUiState,
    detailState: ToplistDetailUiState?,
    platformId: String,
    onToplistClick: (String) -> Unit,
    onPlayAll: (listId: String, tracks: List<com.vinylla.tv.metadata.model.MusicMetadata>) -> Unit,
    onTrackClick: (com.vinylla.tv.metadata.model.MusicMetadata) -> Unit,
    onBack: () -> Unit,
    /** 网格首行按 ↑ / 首列按 ← 回 rail（契约：列表必须有显式回 rail 出口）。 */
    onReturnToRail: () -> Unit = {},
    modifier: Modifier = Modifier,
    entryFocus: FocusRequester? = null,
    /** 锚点获得焦点时回调（容器清 pendingEnterContent）。 */
    onAnchored: () -> Unit = {},
    /** 转交判据：只有容器显式进入内容（→/确定）时锚点才转交首项（契约第 1 条）。 */
    canEnterContent: () -> Boolean = { true },
    /** Bug1 兜底：锚点不该拿焦点却拿了 → 容器把焦点还回 rail。 */
    onRejectTransfer: () -> Unit = {},
    /**
     * 三级退注册（总管 12-16）：详情态变化时回调，容器据此注册/注销
     * 「详情→列表」的内容区 BACK 处理器（页面级 onPreviewKeyEvent 在某些
     * 焦点路径不触发，逐级退由容器触达）。参数 = 是否处于详情态。
     */
    onContentBackChange: ((Boolean) -> Unit)? = null,
    /** 要恢复焦点的曲目 key（`source|songmid`）：从播放页返回时落在这行；null/匹配不到走默认。 */
    focusTrackKey: String? = null,
) {
    // 详情态变化时向容器注册/注销 BACK 处理器（SideEffect：组合后同步一次，
    // detailState null↔非 null 各触发一次）。
    androidx.compose.runtime.SideEffect {
        onContentBackChange?.invoke(detailState != null)
    }
    DeviceScaleBox(modifier = modifier) {
        // 进内容锚点（trampoline）：常驻；两个子页共用（readyKey=当前态）。
        // 12-16 回归修正：首卡 requester 上提到这里，由 EntryAnchor 在「显式进内容」
        // （→/确定，canTransfer=true）时转交——此前 ToplistListPage 内有一条无条件的
        // LaunchedEffect(state) 会直接 requestFocus 首卡，rail ↓ 切页/数据到达 Content
        // 时把焦点从 rail 抢进网格。
        val anchorEntry = entryFocus ?: remember { FocusRequester() }
        val firstCardFocus = remember { FocusRequester() }
        // 「是否刚从详情返回列表」：详情→列表 BACK 回来的那一下自动落首卡；
        // rail 切页进入（从未打开详情）不自动聚焦。
        var detailReturn by remember { mutableStateOf(DetailReturnState()) }
        LaunchedEffect(detailState) {
            detailReturn = detailReturn.onDetail(detailState != null)
        }
        com.vinylla.tv.designsystem.EntryAnchor(
            entryFocus = anchorEntry,
            firstItemFocus = if (detailState == null) firstCardFocus else null,
            readyKey = detailState ?: listState,
            onAnchored = onAnchored,
            canTransfer = canEnterContent,
            onRejectTransfer = onRejectTransfer,
        )
        if (detailState != null) {
            ToplistDetailPage(
                state = detailState,
                platformId = platformId,
                onPlayAll = onPlayAll,
                onTrackClick = onTrackClick,
                onBack = onBack,
                entryFocus = anchorEntry,
                focusTrackKey = focusTrackKey,
            )
        } else {
        ToplistListPage(
            state = listState,
            platformId = platformId,
            onToplistClick = onToplistClick,
            entryFocus = anchorEntry,
            firstCardFocus = firstCardFocus,
            autoFocusFirstCard = detailReturn.returningToList(detailState != null),
            onReturnToRail = onReturnToRail,
            // 列表页 BACK：直接回 rail（幂等，容器层 focusOnRail=false 分支同语义）。
            onBackRail = onReturnToRail,
            )
        }
    }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
    private fun ToplistListPage(
        state: ToplistUiState,
        platformId: String,
        onToplistClick: (String) -> Unit,
        entryFocus: FocusRequester?,
        /** 首卡 requester（由 ToplistScreen 上提，EntryAnchor 显式进内容时转交）。 */
        firstCardFocus: FocusRequester,
        /** 是否刚从详情返回（BACK 三级退）：只有这时才自动把焦点落到首卡。 */
        autoFocusFirstCard: Boolean = false,
        /** 网格首行 ↑ / 首列 ← 回 rail（出口契约）。 */
        onReturnToRail: () -> Unit = {},
        /** 列表页 BACK：回 rail（容器层也有兜底，这里显式保证任意位置生效）。 */
        onBackRail: () -> Unit = {},
        ) {
    // 12-16 回归修正：只在「详情→列表 BACK」回来时把焦点落首卡（一次）。
    // rail ↑/↓ 切页进入本页（从未打开详情）绝不抢焦点——此前这里是无条件
    // LaunchedEffect(state) 直接 requestFocus，数据到 Content 时把焦点从 rail 拉进网格。
    var autoFocused by remember { mutableStateOf(false) }
    LaunchedEffect(state, autoFocusFirstCard) {
        if (!autoFocusFirstCard || autoFocused) return@LaunchedEffect
        val content = state as? ToplistUiState.Content ?: return@LaunchedEffect
        if (content.toplists.isEmpty()) return@LaunchedEffect
        if (runCatching { firstCardFocus.requestFocus() }.isSuccess) autoFocused = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = GlassTokens.SafeMargin)
            // 出口契约：列表页任意位置按 BACK 回 rail（不靠几何导航落空）。
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                    onBackRail()
                    true
                } else {
                    false
                }
            },
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
    ) {
        Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
        Column {
            Text(
                text = "排行榜",
                color = GlassTokens.Ink,
                style = GlassTokens.TypeSection,
            )
            Text(
                text = GlassTokens.platformLabel(platformId) + " · 热门榜单",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeCaption,
            )
        }
        when (state) {
            ToplistUiState.Loading -> {
                // 状态规范稿骨架：4 个 96dp 卡片位（无动画）。
                Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL)) {
                    repeat(4) { com.vinylla.tv.designsystem.SkeletonMediaCard() }
                }
            }
            is ToplistUiState.Error -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                GlassStateCard(
                    title = "榜单加载失败",
                    description = state.message,
                    glyphIcon = com.vinylla.tv.designsystem.VinyllaIcons.ErrorOutline,
                )
            }

            is ToplistUiState.Content -> {
                if (state.toplists.isEmpty()) {
                    // 空态写清楚：当前平台还没有接榜单。
                    GlassListPlaceholder(
                        text = "当前平台暂无可用榜单",
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                    )
                } else {
                    // 设计稿：4×2 网格，卡片封面左上角 primary 圆形序号徽章，卡下两行文字。
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                        contentPadding = PaddingValues(bottom = GlassTokens.SpaceXl),
                    ) {
                        itemsIndexed(state.toplists, key = { _, item -> item.id }) { index, toplist ->
                            ToplistGridCard(
                                toplist = toplist,
                                rank = index + 1,
                                focusRequester = if (index == 0) firstCardFocus else null,
                                // 出口契约：首行（index<4）按 ↑ 回 rail；首列（index%4==0）按 ← 回 rail。
                                onReturnToRail = if (index < 4 || index % 4 == 0) onReturnToRail else null,
                                onClick = { onToplistClick(toplist.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 排行榜网格卡：封面 + 左上角圆形序号徽章 + 两行文字（榜单名 + 更新信息）。
 * P4：卡高固定 156dp（封面 105 + 内距/两行文字），文字区靠 maxLines 收口，
 * 不随内容变化引起 measure 抖动。 */
private const val TOPLIST_CARD_HEIGHT_DP = 156

@Composable
private fun ToplistGridCard(
    toplist: ToplistUi,
    rank: Int,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** 非 null 时：本卡按 ↑（首行）或 ←（首列）回 rail。 */
    onReturnToRail: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)
    var focused by remember { mutableStateOf(false) }

    // 可点 tv-material3 Surface 退场（契约 B-2，真机 tap 失效根因）：
    // 非可点 Surface + foundation clickable + 统一 vinyllaFocusBorder。
    androidx.tv.material3.Surface(
        modifier = modifier
            .height(TOPLIST_CARD_HEIGHT_DP.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            // 出口契约：首行 ↑ / 首列 ← 显式回 rail（不靠几何导航落空）。
            .then(
                if (onReturnToRail != null) {
                    Modifier.onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && onReturnToRail != null) {
                            when (event.key) {
                                Key.DirectionUp -> { onReturnToRail.invoke(); true }
                                Key.DirectionLeft -> { onReturnToRail.invoke(); true }
                                else -> false
                            }
                        } else false
                    }
                } else Modifier
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .vinyllaFocusBorder(focused = focused, shape = shape)
            .vinyllaFocusScale(focused),
        shape = shape,
        colors = androidx.tv.material3.SurfaceDefaults.colors(
            containerColor = if (focused) GlassTokens.SurfaceL3 else GlassTokens.SurfaceL2,
            contentColor = GlassTokens.Ink,
        ),
    ) {
        Column {
            Box {
                GlassCover(
                    url = toplist.coverUrl,
                    modifier = Modifier.fillMaxWidth().height(105.dp),
                    shape = RoundedCornerShape(
                        topStart = GlassTokens.RadiusCard,
                        topEnd = GlassTokens.RadiusCard,
                    ),
                    accent = glassAccentOf(toplist.id),
                )
                // 左上角 primary 圆形序号徽章。
                Box(
                    modifier = Modifier
                        .padding(GlassTokens.SpaceM)
                        .size(28.dp)
                        .background(GlassTokens.PrimaryStart, RoundedCornerShape(100)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = rank.toString(),
                        color = GlassTokens.OnPrimary,
                        style = GlassTokens.TypeBody,
                    )
                }
            }
            Column(
                modifier = Modifier.padding(GlassTokens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
            ) {
                Text(
                    text = toplist.name,
                    color = if (focused) GlassTokens.PrimaryStart else GlassTokens.Ink,
                    style = GlassTokens.TypeRow,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!toplist.updateInfo.isNullOrBlank()) {
                    Text(
                        text = toplist.updateInfo,
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun ToplistDetailPage(
    state: ToplistDetailUiState,
    platformId: String,
    onPlayAll: (String, List<com.vinylla.tv.metadata.model.MusicMetadata>) -> Unit,
    onTrackClick: (com.vinylla.tv.metadata.model.MusicMetadata) -> Unit,
    onBack: () -> Unit,
    entryFocus: FocusRequester?,
    focusTrackKey: String? = null,
) {
    val playAllFocus = entryFocus ?: remember { FocusRequester() }
    val firstTrackFocus = remember { FocusRequester() }
    val matchedRowFocus = remember { FocusRequester() }

    // 焦点恢复：focusTrackKey 匹配到的曲目行拿初始焦点（从播放页返回落回刚才那首）。
    val content = (state as? ToplistDetailUiState.Content)?.content
    val focusRowIndex = content?.tracks?.indexOfFirst { "${it.source}|${it.songmid}" == focusTrackKey } ?: -1
    LaunchedEffect(focusTrackKey, content?.listId) {
        if (focusRowIndex >= 0) runCatching { matchedRowFocus.requestFocus() }
    }

    when (state) {
        ToplistDetailUiState.Loading -> {
            // 曲目页骨架：3 行 72dp 占位。
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = GlassTokens.SafeMargin),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                repeat(3) { com.vinylla.tv.designsystem.SkeletonListRow() }
            }
        }

        is ToplistDetailUiState.Error -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            GlassStateCard(
                title = "榜单曲目加载失败",
                description = state.message,
                glyphIcon = com.vinylla.tv.designsystem.VinyllaIcons.ErrorOutline,
            )
        }

        is ToplistDetailUiState.Content -> {
            val content = state.content
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = GlassTokens.SafeMargin)
                    // 曲目页返回键先回榜单列表页，由外层 onBack 决定。
                    .onBackPress(onBack),
            ) {
                Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
                Text(
                    text = content.listName,
                    color = GlassTokens.Ink,
                    style = GlassTokens.TypeSection,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXl),
                ) {
                    Column(
                        modifier = Modifier.width(260.dp),
                        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                    ) {
                        GlassButton(
                            label = "播放全部",
                            kind = GlassButtonKind.Primary,
                            focusRequester = playAllFocus,
                            onClick = { onPlayAll(content.listId, content.tracks) },
                        )
                        Text(
                            text = "共 ${content.tracks.size} 首",
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeBody,
                        )
                    }
                    if (content.tracks.isEmpty()) {
                        GlassListPlaceholder(
                            text = "榜单暂无曲目",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                ,
                            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
                            contentPadding = PaddingValues(bottom = GlassTokens.SpaceXl),
                        ) {
                            itemsIndexed(content.tracks, key = { _, t -> "${t.source}:${t.songmid}" }) { index, meta ->
                                val rowModifier = if (index == 0) {
                                    Modifier.focusProperties { left = playAllFocus }
                                } else {
                                    Modifier
                                }
                                Box(modifier = rowModifier) {
                                    GlassListRow(
                                        title = meta.name,
                                        subtitle = listOf(meta.singer, meta.albumName)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · "),
                                        focusRequester = when (index) {
                                            focusRowIndex -> matchedRowFocus
                                            0 -> firstTrackFocus
                                            else -> null
                                        },
                                        onClick = { onTrackClick(meta) },
                                        // 三级退（总管 12-16）：焦点节点自身接 BACK → 详情回列表。
                                        // 容器/父容器的 onPreviewKeyEvent 在此焦点路径不触发
                                        // （v0129 实证 BACK 落 Activity finish），dispatch 阶段
                                        // 焦点节点的 onKeyEvent 必达。
                                        onBackKey = {
                                            android.util.Log.i(
                                                "KeyWire",
                                                "rank-back detail->list via track row",
                                            )
                                            onBack()
                                            true
                                        },
                                        leading = {
                                            Text(
                                                text = (index + 1).toString().padStart(2, '0'),
                                                color = GlassTokens.InkMuted,
                                                style = GlassTokens.TypeNumeric,
                                            )
                                        },
                                        trailing = {
                                            Text(
                                                text = meta.intervalSec.toString(),
                                                color = GlassTokens.InkMuted,
                                                style = GlassTokens.TypeNumeric,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 返回键逐级退出的辅助修饰符：曲目页按 Back 回榜单列表页。 */
private fun Modifier.onBackPress(onBack: () -> Unit): Modifier = this.then(
    Modifier.onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
            onBack()
            true
        } else {
            false
        }
    },
)
