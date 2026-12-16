@file:OptIn(
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.vinylla.tv.feature.search

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.ErrorCard
import com.vinylla.tv.designsystem.GlassCover
import com.vinylla.tv.designsystem.LoadingHint
import com.vinylla.tv.designsystem.SkeletonListRow
import com.vinylla.tv.designsystem.VinyllaIcons
import com.vinylla.tv.designsystem.GlassOverlay
import com.vinylla.tv.designsystem.VinyllaFilterChip
import com.vinylla.tv.designsystem.vinyllaFocusBorder
import com.vinylla.tv.designsystem.FocusKey
import com.vinylla.tv.designsystem.rememberFocusRegistry
import com.vinylla.tv.designsystem.vinyllaFocusScale
import com.vinylla.tv.player.model.Track
import com.vinylla.tv.source.import.ImportServerInfo
import com.vinylla.tv.source.import.ImportServerState
import com.vinylla.tv.source.import.LocalImportServer

/**
 * 平台选项：平台 id（kw/kg/tx/wy/mg）+ 显示名；[enabled]=false 时置灰不可选，
 * [badge] 为附加说明（如「即将支持」），可空。
 */
data class PlatformOption(
    val id: String,
    val label: String,
    val enabled: Boolean = true,
    val badge: String? = null,
)

/** 默认平台清单：五个平台全部可选（app 未传 platforms 时的向后兼容值）。 */
val DEFAULT_PLATFORMS: List<PlatformOption> = listOf(
    PlatformOption("kw", "酷我"),
    PlatformOption("kg", "酷狗"),
    PlatformOption("tx", "QQ音乐"),
    PlatformOption("wy", "网易云"),
    PlatformOption("mg", "咪咕"),
)

/**
 * 搜索页（按 `design/stitch-m3/search.png` 还原）：
 *
 * ```
 * ┌ 搜索药丸 60%（放大镜 + placeholder）· 手机扫码输入 chip · 平台 chip · 清空（文字）┐
 * ├ 左：电视键盘 55%（QWERTY 三行 + 空格行、键 48dp、间距 4dp，垂直居中）┬ 右：结果面板 45% ┤
 * └ 底部常驻播放条由 app 主容器提供（本页不画第二条，也不留空档）┘
 * ```
 *
 * 平台 chip 是稿外入口（稿里搜索页只有「手机扫码输入」和「清空」）：保留是为了不丢切换平台的能力，
 * 位置仍在搜索栏右侧；若要求严格按稿，删掉这一颗 chip 即可（数据参数 platformId 不受影响）。
 *
 * 纯 UI：搜索状态与点歌编排由调用方（MainActivity）做，本页只回显。
 * 四态：空态（未搜索）/ 加载中 / 无结果 / 失败（errorMessage 原文原样显示）。
 *
 * 焦点链（键盘键位见 [keyboardNavTable]，结果行边界见 [resultRowFocusTarget]）：
 * 播放条 ↕ 搜索药丸 ↕ 键盘（四行，行内左右到头即停，不外逃）↕ 结果列表，结果列表 ← 回搜索框。
 * Back：结果列表 → 搜索框，搜索框 → 页面返回（[onBack]）。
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
    platformId: String = "kw",
    onPlatformChange: (String) -> Unit = {},
    platforms: List<PlatformOption> = DEFAULT_PLATFORMS,
    entryFocus: FocusRequester? = null,
    /** 锚点获得焦点时回调（容器清 pendingEnterContent；本页无 EntryAnchor 时忽略）。 */
    onAnchored: () -> Unit = {},
    /** 转交判据：只有容器显式进入内容（→/确定）时锚点才转交首项（契约第 1 条）。 */
    canEnterContent: () -> Boolean = { true },
    /** Bug1 兜底：锚点不该拿焦点却拿了 → 容器把焦点还回 rail。 */
    onRejectTransfer: () -> Unit = {},
    onFocusPlayerBar: (() -> Unit)? = null,
    /**
     * 二级态 BACK 处理器上送（契约：handler 优先于容器回 rail 兜底）。
     * 焦点在键盘网格或结果列表时上送 `{ 焦点回搜索框; return true }`；
     * 焦点在搜索框/其它处或离开本页时上送 null（容器走既有回 rail 路径）。
     */
    onContentBackHandlerChange: ((() -> Boolean)?) -> Unit = {},
) {
    DeviceScaleBox(
        modifier = modifier
            .fillMaxSize()
            .background(GlassTokens.Canvas),
    ) {
        // 契约 v1 §2：本页唯一一张焦点注册表；页面控件一律经它取 requester，不再各自 remember。
        val focusRegistry = rememberFocusRegistry("search")
        // 搜索框的 requester：外层注入（Tab 行 ↓）就沿用，未注入时从注册表取。
        val fieldFocus = remember(entryFocus) {
            entryFocus ?: focusRegistry.newRequester(FocusKey.of("search", "input", 0))
        }
        // 进内容锚点（trampoline）：常驻 1dp 透明，承接容器 contentFocus 请求；
        // 拿到焦点后转交搜索框并回调 onAnchored 清容器 pendingEnterContent。
        // （与首页/榜单同机制；此前本页无锚点，→ 进内容被 rail 焦点竞争吞掉。）
        val anchorEntry = entryFocus ?: fieldFocus
        com.vinylla.tv.designsystem.EntryAnchor(
            entryFocus = anchorEntry,
            firstItemFocus = fieldFocus,
            readyKey = results.size,
            onAnchored = onAnchored,
            canTransfer = canEnterContent,
            onRejectTransfer = onRejectTransfer,
        )
        // 键盘键位也进本页注册表（`search:key:r*10+c`），键位表的目标解析同一套 key。
        val keyboardFirstFocus = remember { focusRegistry.newRequester(FocusKey.of("search", "key", 0)) }
        val firstResultFocus = remember { focusRegistry.newRequester(FocusKey.of("search", "results", 0)) }
        val platformChipFocus = remember { focusRegistry.newRequester(FocusKey.of("search", "platforms", 0)) }
        val phoneImportFocus = remember { focusRegistry.newRequester(FocusKey.of("search", "tools", 0)) }

        val keyboardState = rememberTvKeyboardState(query, onQueryChange)

        // 手机扫码输入：页面自建导入服务，/input 页面回传搜索词写入搜索框。
        val context = LocalContext.current
        val sourceManager = remember { com.vinylla.tv.source.SourceManager.get(context) }
        val importServer = remember { LocalImportServer(context, sourceManager) }
        val serverState by importServer.state.collectAsState()
        var phoneImportOpen by remember { mutableStateOf(false) }

        LaunchedEffect(importServer) {
            importServer.phoneInput.collect { text -> onQueryChange(text) }
        }
        DisposableEffect(Unit) {
            onDispose { importServer.stop() }
        }

        var platformPickerOpen by remember { mutableStateOf(false) }
        val hasResultList = results.isNotEmpty() && !isLoading && errorMessage == null

        // ---- 契约：真实焦点区判定（不靠静态 zone 猜）→ 二级态时向容器上送 BACK handler ----
        // 键盘子树 / 结果面板子树各用 onFocusChanged 的 hasFocus 跟踪（父容器 hasFocus 含子树），
        // 由 resolveSearchFocusZone 合成当前区，再用纯函数 contentBackHandlerFor 产出 handler。
        var keyboardHasFocus by remember { mutableStateOf(false) }
        var resultsHasFocus by remember { mutableStateOf(false) }
        val focusZone = resolveSearchFocusZone(
            overlayOpen = phoneImportOpen || platformPickerOpen,
            keyboardHasFocus = keyboardHasFocus,
            resultsHasFocus = resultsHasFocus,
        )
        val onContentBackHandlerChangeLatest by rememberUpdatedState(onContentBackHandlerChange)
        // 只在区切换时上送（避免每帧换 lambda 触发容器反复写状态）：二级态送 handler，其余送 null。
        LaunchedEffect(focusZone) {
            onContentBackHandlerChangeLatest(
                contentBackHandlerFor(focusZone) { runCatching { fieldFocus.requestFocus() } },
            )
        }
        // 离开本页必须清 null，防止容器残留指向已销毁页面的 handler。
        DisposableEffect(Unit) {
            onDispose { onContentBackHandlerChangeLatest(null) }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = GlassTokens.SafeMargin)
                .padding(top = GlassTokens.SafeMargin)
                // 四边安全边：左/右/上 24dp；底部给常驻播放条留 16dp（SpaceL），页面不贴底。
                .padding(bottom = GlassTokens.SpaceL),
        ) {
            // ---- 顶部：搜索药丸（约占 60%）+ 扫码 chip + 平台 chip + 清空 ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    TvSearchField(
                        state = keyboardState,
                        focusRequester = fieldFocus,
                        onDown = {
                            runCatching { keyboardFirstFocus.requestFocus() }
                            Unit
                        },
                        onUp = onFocusPlayerBar,
                        // BACK 矩阵：搜索框 → 离开本页回 rail（[searchBackAction] 的 Input 档）。
                        onBack = if (searchBackAction(SearchFocusZone.Input) == SearchBackAction.LeavePage) {
                            onBack
                        } else {
                            null
                        },
                    )
                }
                TonalIconChip(
                    icon = Icons.Rounded.QrCode2,
                    label = "手机扫码输入",
                    onClick = {
                        phoneImportOpen = true
                        importServer.start()
                    },
                    focusRequester = phoneImportFocus,
                )
                VinyllaFilterChip(
                    label = platforms.firstOrNull { it.id == platformId }?.label ?: platformId,
                    selected = false,
                    onClick = { platformPickerOpen = true },
                    focusRequester = platformChipFocus,
                )
                ClearTextButton(
                    onClick = {
                        keyboardState.clear()
                        runCatching { fieldFocus.requestFocus() }
                    },
                )
            }

            Spacer(modifier = Modifier.height(GlassTokens.SpaceL))

            // ---- 中部：左键盘 55% / 右结果面板 45% ----
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                // 键盘在左栏垂直居中（稿里键盘上下都有留白，不贴着搜索栏）。
                Box(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                        // 真实焦点事实：键盘子树有焦点（hasFocus 含子树）→ 二级态「键盘」。
                        .onFocusChanged { keyboardHasFocus = it.hasFocus }
                        // BACK 矩阵：键盘 → 收起键盘、回搜索框（Keyboard → ToInput）。
                        // 只处理这一个键，其余方向键一律放行，不吞事件。
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.Back &&
                                searchBackAction(SearchFocusZone.Keyboard) == SearchBackAction.ToInput
                            ) {
                                runCatching { fieldFocus.requestFocus() }
                                true
                            } else {
                                false
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    TvKeyboardGrid(
                        state = keyboardState,
                        fieldFocus = fieldFocus,
                        resultsFocus = if (hasResultList) firstResultFocus else null,
                        firstKeyFocus = keyboardFirstFocus,
                        onSubmit = onSubmit,
                        registry = focusRegistry,
                        page = "search",
                    )
                }

                ResultsPanel(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxSize()
                        // 真实焦点事实：结果面板子树有焦点 → 二级态「结果列表」。
                        .onFocusChanged { resultsHasFocus = it.hasFocus },
                    query = query,
                    results = results,
                    isLoading = isLoading,
                    errorMessage = errorMessage,
                    firstRowFocus = firstResultFocus,
                    fieldFocus = fieldFocus,
                    hasPlayerBar = onFocusPlayerBar != null,
                    onFocusPlayerBar = onFocusPlayerBar,
                    onSubmit = onSubmit,
                    onPlay = onPlay,
                )
            }
        }

        if (phoneImportOpen) {
            val info = (serverState as? ImportServerState.Running)?.info
            val errorText = (serverState as? ImportServerState.Failed)?.message
            PhoneInputOverlay(
                info = info,
                errorText = errorText,
                onDismiss = { phoneImportOpen = false },
                restoreFocus = phoneImportFocus,
            )
        }

        if (platformPickerOpen) {
            val pickerFocus = remember { FocusRequester() }
            LaunchedEffect(pickerFocus) { runCatching { pickerFocus.requestFocus() } }
            GlassOverlay(
                visible = true,
                onDismiss = { platformPickerOpen = false },
                // 关闭后焦点归还触发 chip（稿口径：弹层关闭必须还原焦点）。
                restoreFocus = platformChipFocus,
            ) {
                PlatformPickerPanel(
                    platformId = platformId,
                    platforms = platforms,
                    firstChipFocus = pickerFocus,
                    onPick = {
                        onPlatformChange(it)
                        platformPickerOpen = false
                    },
                )
            }
        }
    }
}

/** 结果面板：solid 卡片（#EEF0FF）+ 区块标题「歌曲」20sp + 结果行 + 底部操作提示。 */
@Composable
private fun ResultsPanel(
    modifier: Modifier = Modifier,
    query: String,
    results: List<Track>,
    isLoading: Boolean,
    errorMessage: String?,
    firstRowFocus: FocusRequester,
    fieldFocus: FocusRequester,
    hasPlayerBar: Boolean,
    onFocusPlayerBar: (() -> Unit)?,
    onSubmit: () -> Unit,
    onPlay: (Track) -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        colors = androidx.tv.material3.SurfaceDefaults.colors(
            containerColor = GlassTokens.SurfaceL2,
            contentColor = GlassTokens.Ink,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(GlassTokens.SpaceL),
        ) {
            Text(
                text = "歌曲",
                color = GlassTokens.Ink,
                style = GlassTokens.TypeSection,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
            Box(modifier = Modifier.weight(1f)) {
                // 状态决策是纯函数（[searchPanelState]，单测覆盖）：错误 → 骨架 → 结果 → 空态 → 引导。
                when (searchPanelState(isLoading, errorMessage, results.size, query)) {
                    // 3) 失败：错误卡，重试复用现有 onSubmit。
                    SearchPanelState.Error -> SearchErrorState(errorMessage = errorMessage, onRetry = onSubmit)
                    // 1) 加载且无结果：3 行骨架 + 一行 12sp「搜索中…」（designsystem 组件）。
                    SearchPanelState.Loading -> SearchLoadingSkeleton()
                    // 2) 搜过但没有结果：空态面板（outline 音符 + 16sp 标题 + 12sp 说明）。
                    SearchPanelState.Empty -> SearchEmptyState()
                    // 未开始搜索：引导文案（不属于结果空态）。
                    SearchPanelState.Idle -> PanelPlaceholder("输入歌名或歌手开始搜索，按确认键提交")
                    SearchPanelState.Results -> TrackResultList(
                        results = results,
                        firstRowFocus = firstRowFocus,
                        fieldFocus = fieldFocus,
                        hasPlayerBar = hasPlayerBar,
                        onFocusPlayerBar = onFocusPlayerBar,
                        onPlay = onPlay,
                    )
                }
            }
            Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
            Text(
                text = "按确定播放 · 按返回关闭键盘",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeCaption,
                maxLines = 1,
            )
        }
    }
}

/** 面板内的空态 / 加载 / 失败文案：居中一行，14sp 起。 */
@Composable
private fun PanelPlaceholder(text: String) {
    Box(modifier = Modifier.fillMaxSize().padding(GlassTokens.SpaceL), contentAlignment = Alignment.Center) {
        Text(text = text, color = GlassTokens.InkMuted, style = GlassTokens.TypeCaption)
    }
}

/**
 * 加载态：3 行骨架（[SkeletonListRow]，每行 72dp = 48dp 方形 + 60%/40% 文本条，
 * #DFE8FF 实色、圆角 6dp、无动画）+ 一行 12sp「搜索中…」（[LoadingHint]，唯一允许的环）。
 */
@Composable
private fun SearchLoadingSkeleton() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
    ) {
        repeat(3) {
            SkeletonListRow(modifier = Modifier.fillMaxWidth())
        }
        Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
        LoadingHint(text = "搜索中…")
    }
}

/**
 * 空态：outline 色音符图形（[VinyllaIcons.MusicNote]）+ 16sp「没有找到相关结果」
 * + 12sp「换个关键词试试」。不可聚焦，不影响键盘/搜索框。
 */
@Composable
private fun SearchEmptyState() {
    Box(modifier = Modifier.fillMaxSize().padding(GlassTokens.SpaceL), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            Icon(
                imageVector = VinyllaIcons.MusicNote,
                contentDescription = null,
                tint = GlassTokens.StrokeColor,
                modifier = Modifier.size(GlassTokens.IconLg),
            )
            Text(
                text = "没有找到相关结果",
                color = GlassTokens.Ink,
                style = GlassTokens.TypeSection,
                maxLines = 1,
            )
            Text(
                text = "换个关键词试试",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeBody,
                maxLines = 1,
            )
        }
    }
}

/** 失败态：designsystem 的 [ErrorCard]（1px 描边 + 警示图形 + 标题/原文两行 + tonal 重试药丸）。 */
@Composable
private fun SearchErrorState(errorMessage: String?, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        ErrorCard(
            title = "搜索失败",
            message = errorMessage.orEmpty(),
            onRetry = onRetry,
            // ErrorCard 自带 360dp 定宽；这里用 fillMaxWidth 让它贴合 45% 结果面板，不溢出。
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * 结果行：封面 48dp + 标题 18sp（单行省略）+「歌手 · 专辑」14sp（单行省略）+ 时长 + 播放三角。
 *
 * 行高下限 72dp = 上 12 + 标题 24 + 中间 4 + 副标题 19 + 下 12；
 * 首行焦点态 #DFE8FF + 2dp 主色环（外偏 2dp）。
 */
@Composable
private fun TrackResultRow(
    index: Int,
    track: Track,
    isLast: Boolean,
    focusRequester: FocusRequester?,
    focusProps: (androidx.compose.ui.focus.FocusProperties.() -> Unit)?,
    onDownAtEnd: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)
    val subtitle = searchResultSubtitle(track.singer, track.albumName)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(GlassTokens.SpaceXs),
    ) {
        // 契约 §3：确定键走 VinyllaPressable；末行 ↓ 的跨区落点用它的 onKey 前置钩子。
        PressableSurface(
            onClick = onClick,
            shape = shape,
            focused = focused,
            onFocusedChange = { focused = it },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SearchRowMinHeight)
                .then(
                    if (focusProps != null) {
                        Modifier.focusProperties { focusProps.invoke(this) }
                    } else {
                        Modifier
                    },
                ),
            focusRequester = focusRequester,
            label = buildString {
                append("第 ${index + 1} 首，")
                append(track.name)
                if (subtitle.isNotEmpty()) append("，$subtitle")
                if (!track.interval.isNullOrBlank()) append("，${track.interval}")
            },
            // 末行 ↓：有播放条就把焦点送过去，没有就吞掉——「到头不跳键盘」。
            onKey = { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && isLast) {
                    onDownAtEnd()
                    true
                } else {
                    false
                }
            },
            colors = androidx.tv.material3.SurfaceDefaults.colors(
                containerColor = if (focused) GlassTokens.SurfaceL3 else androidx.compose.ui.graphics.Color.Transparent,
                contentColor = GlassTokens.Ink,
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SearchRowMinHeight)
                    .padding(
                        horizontal = GlassTokens.SpaceM,
                        vertical = GlassTokens.SpaceM,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                GlassCover(
                    url = track.img.takeIf { it.isNotBlank() },
                    modifier = Modifier.size(SearchThumbSize),
                    shape = RoundedCornerShape(GlassTokens.RadiusChip),
                    accent = GlassTokens.PrimaryStart to GlassTokens.SecondaryStart,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.name,
                        // 稿：焦点行只加环和底衬，标题保持墨色，不换色。
                        color = GlassTokens.Ink,
                        style = GlassTokens.TypeRow,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
                    Text(
                        text = subtitle,
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = track.interval.orEmpty(),
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeCaption,
                    maxLines = 1,
                )
                Icon(
                    imageVector = VinyllaIcons.Play,
                    contentDescription = null,
                    // 稿：结果行尾的播放三角统一主色。
                    tint = GlassTokens.PrimaryStart,
                    modifier = Modifier.size(GlassTokens.IconMd),
                )
            }
        }
    }
}

/**
 * 结果列表：↑↓ 在行间走、到头不外逃（首行 ↑ 与末行 ↓ 都吞掉，末行 ↓ 有播放条时去播放条），
 * ← 回搜索框，Back 也回搜索框（再按一次才退出本页）。
 */
@Composable
private fun TrackResultList(
    results: List<Track>,
    firstRowFocus: FocusRequester,
    fieldFocus: FocusRequester,
    hasPlayerBar: Boolean,
    onFocusPlayerBar: (() -> Unit)?,
    onPlay: (Track) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                    runCatching { fieldFocus.requestFocus() }
                    true
                } else {
                    false
                }
            }
            .focusRestorer(),
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
        contentPadding = PaddingValues(vertical = GlassTokens.SpaceXs),
    ) {
        items(results.size) { index ->
            TrackResultRow(
                index = index,
                track = results[index],
                isLast = index == results.size - 1,
                focusRequester = if (index == 0) firstRowFocus else null,
                focusProps = {
                    up = if (
                        resultRowFocusTarget(index, results.size, down = false, left = null, hasPlayerBar = hasPlayerBar) ==
                        FocusTarget.Move
                    ) {
                        FocusRequester.Default
                    } else {
                        FocusRequester.Cancel
                    }
                    down = when (
                        resultRowFocusTarget(index, results.size, down = true, left = null, hasPlayerBar = hasPlayerBar)
                    ) {
                        FocusTarget.Move -> FocusRequester.Default
                        else -> FocusRequester.Cancel
                    }
                    left = if (
                        resultRowFocusTarget(index, results.size, down = null, left = true, hasPlayerBar = hasPlayerBar) ==
                        FocusTarget.Input
                    ) {
                        fieldFocus
                    } else {
                        FocusRequester.Default
                    }
                    right = FocusRequester.Cancel
                },
                onDownAtEnd = { onFocusPlayerBar?.invoke() },
                onClick = { onPlay(results[index]) },
            )
        }
    }
}

/**
 * 带图标的 tonal chip：底 [GlassTokens.SurfaceL2]、胶囊形、图标 20dp + 文字 14sp，
 * 高度 44dp；焦点态底转 [GlassTokens.SurfaceL3] + 2dp 主色环（外偏 1dp）。
 */
@Composable
private fun TonalIconChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    // 药丸（rounded-full）：规格里药丸不随 radius tokens 变。
    val shape = RoundedCornerShape(percent = 50)
    val desc = label

    Box(
        modifier = Modifier
            .padding(GlassTokens.SpaceXs),
    ) {
        // 契约 §3：确定键走 VinyllaPressable（KeyUp + 按压起点），环/缩放由壳统一叠。
        PressableSurface(
            onClick = onClick,
            shape = shape,
            focused = focused,
            onFocusedChange = { focused = it },
            modifier = Modifier.height(44.dp),
            focusRequester = focusRequester,
            label = desc,
            colors = androidx.tv.material3.SurfaceDefaults.colors(
                containerColor = if (focused) GlassTokens.SurfaceL3 else GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = GlassTokens.SpaceL),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
            ) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(GlassTokens.IconMd))
                Text(text = label, color = GlassTokens.Ink, style = GlassTokens.TypeRow, maxLines = 1)
            }
        }
    }
}

/**
 * 页顶纯文字按钮「清空」（稿：搜索栏最右侧只有一个文字，不是图标按钮）。
 * 可聚焦区高 44dp、左右 12dp；焦点态底 [GlassTokens.SurfaceL3] + 2dp 主色环。
 */
@Composable
private fun ClearTextButton(
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(percent = 50)

    Box(
        modifier = Modifier
            .padding(GlassTokens.SpaceXs),
    ) {
        PressableSurface(
            onClick = onClick,
            shape = shape,
            focused = focused,
            onFocusedChange = { focused = it },
            modifier = Modifier.height(44.dp),
            label = "清空搜索词",
            colors = androidx.tv.material3.SurfaceDefaults.colors(
                containerColor = if (focused) GlassTokens.SurfaceL3 else androidx.compose.ui.graphics.Color.Transparent,
                contentColor = GlassTokens.Ink,
            ),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = GlassTokens.SpaceM),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "清空", color = GlassTokens.Ink, style = GlassTokens.TypeRow, maxLines = 1)
            }
        }
    }
}

/**
 * 焦点缩放已统一到 designsystem 的 [com.vinylla.tv.designsystem.vinyllaFocusScale]
 * （契约 §7 唯一一套：1.04 + spring(1f,520f)），本页不再保留私有 1.01/1.02 分档。
 */

/** 平台选择弹层：标题 20sp + 平台 chips（选中态由参数驱动，不硬编码平台）。 */
@Composable
private fun PlatformPickerPanel(
    platformId: String,
    platforms: List<PlatformOption>,
    firstChipFocus: FocusRequester,
    onPick: (String) -> Unit,
) {
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)
    Surface(
        modifier = Modifier.padding(GlassTokens.SafeMargin).widthIn(max = 360.dp),
        shape = shape,
        colors = androidx.tv.material3.SurfaceDefaults.colors(
            containerColor = GlassTokens.SurfaceL2,
            contentColor = GlassTokens.Ink,
        ),
    ) {
        Column(
            modifier = Modifier.padding(GlassTokens.SpaceL),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            Text(text = "选择音乐平台", color = GlassTokens.Ink, style = GlassTokens.TypeSection)
            platforms.forEachIndexed { index, option ->
                VinyllaFilterChip(
                    label = option.label,
                    selected = option.id == platformId,
                    enabled = option.enabled,
                    badge = option.badge,
                    onClick = { onPick(option.id) },
                    focusRequester = if (index == 0) firstChipFocus else null,
                )
            }
        }
    }
}

/** 把链接编码成黑白二维码（ZXing core，仅编码）。 */
private fun qrBitmap(content: String, size: Int = 480): Bitmap {
    val hints = mapOf(EncodeHintType.MARGIN to 1)
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        for (x in 0 until size) {
            pixels[y * size + x] = if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

/**
 * 手机扫码输入弹层：显示 /input 网页地址的二维码与提示。
 * 启动失败时显示原因原文；返回键 = 关闭弹层（服务由页面 DisposableEffect 兜底停）。
 */
@Composable
private fun PhoneInputOverlay(
    info: ImportServerInfo?,
    errorText: String?,
    onDismiss: () -> Unit,
    restoreFocus: FocusRequester? = null,
) {
    val overlayFocus = remember { FocusRequester() }
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)
    GlassOverlay(visible = true, onDismiss = onDismiss, restoreFocus = restoreFocus) {
        Surface(
            modifier = Modifier
                .padding(GlassTokens.SafeMargin).widthIn(max = 760.dp)
                .focusRequester(overlayFocus)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                        // 与 GlassOverlay 一致：关闭前把焦点还给触发按钮。
                        runCatching { restoreFocus?.requestFocus() }
                        onDismiss()
                        true
                    } else {
                        false
                    }
                }
                // 这里没有 onClick，需要显式 focusable 才能接住返回键。
                .focusable()
                .semantics { contentDescription = "手机输入弹层，按返回键关闭" },
            shape = shape,
            colors = androidx.tv.material3.SurfaceDefaults.colors(
                containerColor = GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
            ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(GlassTokens.SpaceL),
                // 只留二维码（居中）；「连同一 Wi-Fi / 网址 / 发送到电视」整段静态说明已删。
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                Text(text = "手机扫码输入", style = GlassTokens.TypeSection, color = GlassTokens.Ink)
                if (info != null) {
                    Image(
                        bitmap = remember(info.url) {
                            qrBitmap(info.url.trimEnd('/') + "/input")
                        }.asImageBitmap(),
                        contentDescription = "手机扫码打开输入页",
                        modifier = Modifier.size(PhoneQrSize),
                    )
                } else if (errorText != null) {
                    Text(
                        text = errorText + "（设置页的导入服务可能已占用端口，可先去设置页关闭再试）",
                        style = GlassTokens.TypeCaption,
                        color = GlassTokens.Danger,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(text = "正在启动服务…", style = GlassTokens.TypeCaption, color = GlassTokens.Ink)
                }
            }
        }
    }
}
