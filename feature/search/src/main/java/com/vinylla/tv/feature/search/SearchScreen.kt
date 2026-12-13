@file:OptIn(
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.vinylla.tv.feature.search

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassOverlay
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.VinyllaFilterChip
import com.vinylla.tv.designsystem.focusScale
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
 * 搜索页：搜索框 + 电视键盘（左）+ 结果列表（右），两栏并排各占一半高度。
 *
 * 纯 UI：搜索状态与点歌编排由调用方（MainActivity）做，本页只回显。
 * Track 直接消费 core/player 模型；interval 已是格式化字符串，直接显示。
 *
 * 四态：空态（未搜索）/ 加载中 / 无结果 / 失败（errorMessage 原文原样显示）。
 *
 * 焦点链（四块互通，边界规则见 [keyboardFocusTarget] / [resultRowFocusTarget]）：
 *   播放条 ↕ 搜索框 ↕ 键盘（10×4 网格，不外逃）↕ 结果列表，结果列表 ← 回键盘。
 *   Back：结果列表 → 键盘，键盘 → 页面返回（[onBack]）。
 *
 * @param errorMessage 失败原文，非空且非加载时原样显示，不改写不截断。
 * @param platformId 当前音乐平台 id，只回显；切换回调外层。
 * @param platforms 平台清单（app 从 MusicProviders.items() 映射进来）；
 *   默认五个平台全部可选、无 badge。本组件不硬编码平台。
 * @param entryFocus 外层（Tab 行按 ↓）注入的入口焦点；不传时落到搜索框。
 * @param onFocusPlayerBar 顶部播放条的焦点落点（app 注入）；不传时该方向键不外逃。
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
    onFocusPlayerBar: (() -> Unit)? = null,
) {
    DeviceScaleBox(modifier = modifier) {
        val firstResultFocus = remember { FocusRequester() }
        // 搜索框的 requesters：外层注入了入口焦点就沿用那个（Tab 行 ↓ 直接落到搜索框），
        // 否则页面自建一个。同一个 requester 只挂在一个节点上，所以这里不另建。
        val inputFocus = remember(entryFocus) { entryFocus ?: FocusRequester() }
        val platformChipFocus = remember { FocusRequester() }

        // 手机扫码输入：页面自建导入服务，/input 页面回传搜索词写入搜索框。
        val context = LocalContext.current
        val sourceManager = remember { com.vinylla.tv.source.SourceManager.get(context) }
        val importServer = remember { LocalImportServer(context, sourceManager) }
        val serverState by importServer.state.collectAsState()
        var phoneImportOpen by remember { mutableStateOf(false) }

        // 手机提交搜索词 → 填入搜索框（不自动触发搜索，用户确认键自己发）。
        LaunchedEffect(importServer) {
            importServer.phoneInput.collect { text -> onQueryChange(text) }
        }

        // 离开搜索页兜底停服务（幂等）。
        DisposableEffect(Unit) {
            onDispose { importServer.stop() }
        }

        val openPhoneImport = {
            phoneImportOpen = true
            importServer.start()
            Unit
        }

        // 平台选择弹层。
        var platformPickerOpen by remember { mutableStateOf(false) }

        // 进入页面时焦点落在搜索框（外层注入了入口焦点就优先用它）。
        LaunchedEffect(inputFocus) {
            runCatching { inputFocus.requestFocus() }
        }

        // 平台弹层关闭后，焦点回到进来时那颗 chip，不留在空处。
        LaunchedEffect(platformPickerOpen) {
            if (!platformPickerOpen) runCatching { platformChipFocus.requestFocus() }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SearchTokens.SafeMargin),
        ) {
            Spacer(modifier = Modifier.height(SearchTokens.SafeMargin))
            SearchHeader(
                platformLabel = platforms.firstOrNull { it.id == platformId }?.label ?: platformId,
                onOpenPlatformPicker = { platformPickerOpen = true },
                onOpenPhoneImport = openPhoneImport,
                onBack = onBack,
                platformChipFocus = platformChipFocus,
            )

            Spacer(modifier = Modifier.height(SearchTokens.BlockGap))

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(SearchTokens.ColumnGap),
            ) {
                // 左栏：电视键盘（含只读搜索框）。
                TvKeyboard(
                    initial = query,
                    onTextChange = onQueryChange,
                    onSubmit = onSubmit,
                    onDismiss = onBack,
                    inputFocus = inputFocus,
                    // 搜索框 ↓ 落到键盘首格（TvKeyboard 内部显式送焦点），
                    // 键盘末行 ↓ 才进结果列表：搜索框 ↔ 键盘 ↔ 结果列表 是连续链路，不跳档。
                    onFieldUp = onFocusPlayerBar,
                    resultsFocus = if (results.isNotEmpty() && !isLoading && errorMessage == null) {
                        firstResultFocus
                    } else {
                        null
                    },
                    modifier = Modifier.weight(0.52f),
                )

                // 右栏：结果区。四态由状态驱动，组件不判断业务。
                Column(modifier = Modifier.weight(0.48f).fillMaxSize()) {
                    Text(
                        text = if (results.isEmpty()) "搜索结果" else "搜索结果 · ${results.size} 条",
                        color = GlassTokens.Ink,
                        style = SearchTokens.TypeSection,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(SearchTokens.ColumnGap))
                    when {
                        isLoading -> GlassListPlaceholder(text = "搜索中…")
                        errorMessage != null -> GlassListPlaceholder(text = errorMessage)
                        results.isEmpty() && query.isNotBlank() -> GlassListPlaceholder(text = "没有找到「$query」相关歌曲")
                        results.isEmpty() -> GlassListPlaceholder(text = "输入歌名或歌手开始搜索，按确认键提交")
                        else -> TrackResultList(
                            results = results,
                            firstRowFocus = firstResultFocus,
                            inputFocus = inputFocus,
                            onFocusPlayerBar = onFocusPlayerBar,
                            onPlay = onPlay,
                        )
                    }
                }
            }
        }

        if (phoneImportOpen) {
            val info = (serverState as? ImportServerState.Running)?.info
            val errorText = (serverState as? ImportServerState.Failed)?.message
            PhoneInputOverlay(
                info = info,
                errorText = errorText,
                onDismiss = { phoneImportOpen = false },
            )
        }

        // 平台选择弹层：tv-material3 面板，平台列表由参数 platforms 驱动。
        if (platformPickerOpen) {
            val pickerFocus = remember { FocusRequester() }
            LaunchedEffect(pickerFocus) { runCatching { pickerFocus.requestFocus() } }
            GlassOverlay(visible = true, onDismiss = { platformPickerOpen = false }) {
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

/** 顶部：页面标题（24sp）+ 平台 chip + 手机输入 / 返回（图标按钮）。 */
@Composable
private fun SearchHeader(
    platformLabel: String,
    onOpenPlatformPicker: () -> Unit,
    onOpenPhoneImport: () -> Unit,
    onBack: () -> Unit,
    platformChipFocus: FocusRequester,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SearchTokens.ColumnGap),
    ) {
        Text(
            text = "搜索",
            color = GlassTokens.Ink,
            style = SearchTokens.TypePageTitle,
            modifier = Modifier.weight(1f),
        )
        VinyllaFilterChip(
            label = "平台：$platformLabel",
            selected = false,
            onClick = onOpenPlatformPicker,
            focusRequester = platformChipFocus,
        )
        PageIconButton(
            icon = Icons.Rounded.QrCode2,
            contentDescription = "手机扫码输入文字",
            onClick = onOpenPhoneImport,
        )
        PageIconButton(
            icon = Icons.Rounded.ArrowBack,
            contentDescription = "返回上一级",
            onClick = onBack,
        )
    }
}

/**
 * 图标按钮：tv-material3 Surface 承载 clip / 背景 / 波纹 / 缩放（同一 shape 贯穿），
 * 外圈再叠一条外偏 2dp 的焦点环；图标一律走 [ImageVector]，不用文字冒充图标。
 */
@Composable
internal fun PageIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SearchTokens.Radius)
    val desc = contentDescription

    Box(
        modifier = modifier
            .size(44.dp + SearchTokens.FocusRingWidth * 2)
            .padding(SearchTokens.FocusRingWidth)
            .pageFocusRing(focused = focused, shape = shape),
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .size(44.dp)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .semantics { this.contentDescription = desc },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
                focusedContainerColor = GlassTokens.SurfaceL3,
                focusedContentColor = GlassTokens.PrimaryStart,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(imageVector = icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/**
 * 搜索结果行：序号 + 标题（18sp 单行省略）+「歌手 · 专辑」（14sp 单行省略）+ 时长。
 *
 * 行高下限 72dp = 上 12 + 标题 24 + 中间 4 + 副标题 19 + 下 12，两行文本都完整可见；
 * 焦点环 2dp 外偏 2dp，行外留 4dp 槽位，环不压邻行、不被列表裁切。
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
    val shape = RoundedCornerShape(SearchTokens.Radius)
    val bringIntoView = remember { BringIntoViewRequester() }
    val subtitle = searchResultSubtitle(track.singer, track.albumName)

    LaunchedEffect(focused) {
        if (focused) runCatching { bringIntoView.bringIntoView() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SearchTokens.FocusRingWidth)
            .pageFocusRing(focused = focused, shape = shape),
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SearchTokens.RowMinHeight)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(
                    if (focusProps != null) {
                        Modifier.focusProperties { focusProps.invoke(this) }
                    } else {
                        Modifier
                    },
                )
                .onFocusChanged { focused = it.isFocused }
                .bringIntoViewRequester(bringIntoView)
                // 末行 ↓：有播放条就把焦点送过去（焦点转移走回调，不靠方向查找猜），
                // 没有播放条就吞掉——「到头不跳键盘」。
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && isLast) {
                        onDownAtEnd()
                        true
                    } else {
                        false
                    }
                }
                .semantics {
                    contentDescription = buildString {
                        append("第 ${index + 1} 首，")
                        append(track.name)
                        if (subtitle.isNotEmpty()) append("，$subtitle")
                        if (!track.interval.isNullOrBlank()) append("，${track.interval}")
                    }
                },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
                focusedContainerColor = GlassTokens.SurfaceL3,
                focusedContentColor = GlassTokens.Ink,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SearchTokens.RowMinHeight)
                    .padding(
                        horizontal = SearchTokens.ColumnGap,
                        vertical = SearchTokens.RowVerticalPadding,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SearchTokens.ColumnGap),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(SearchTokens.Radius))
                        .background(if (focused) GlassTokens.PrimaryStart else GlassTokens.SurfaceL1),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${index + 1}",
                        color = if (focused) GlassTokens.OnPrimary else GlassTokens.InkMuted,
                        style = SearchTokens.TypeMeta,
                        maxLines = 1,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.name,
                        color = if (focused) GlassTokens.PrimaryStart else GlassTokens.Ink,
                        style = SearchTokens.TypeRowTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(SearchTokens.TitleMetaGap))
                    Text(
                        text = subtitle,
                        color = GlassTokens.InkMuted,
                        style = SearchTokens.TypeMeta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = track.interval.orEmpty(),
                    color = GlassTokens.InkMuted,
                    style = SearchTokens.TypeMeta,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 结果列表：↑↓ 在行间走、到头不外逃（首行 ↑ 与末行 ↓ 都吞掉，末行 ↓ 有播放条时去播放条），
 * ← 回键盘，Back 也回键盘（再按一次才退出本页）。
 */
@Composable
private fun TrackResultList(
    results: List<Track>,
    firstRowFocus: FocusRequester,
    inputFocus: FocusRequester,
    onFocusPlayerBar: (() -> Unit)?,
    onPlay: (Track) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            // 结果区按返回键回键盘，不直接退出页面；键盘获得焦点后返回键才往下走。
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                    runCatching { inputFocus.requestFocus() }
                    true
                } else {
                    false
                }
            }
            .focusRestorer(),
        verticalArrangement = Arrangement.spacedBy(SearchTokens.RowGap),
        contentPadding = PaddingValues(
            top = SearchTokens.FocusRingWidth,
            bottom = SearchTokens.BlockGap,
        ),
    ) {
        items(results.size) { index ->
            val track = results[index]
            TrackResultRow(
                index = index,
                track = track,
                isLast = index == results.size - 1,
                focusRequester = if (index == 0) firstRowFocus else null,
                focusProps = {
                    val upTarget = resultRowFocusTarget(
                        index = index,
                        count = results.size,
                        down = false,
                        left = null,
                        hasPlayerBar = onFocusPlayerBar != null,
                    )
                    up = if (upTarget == FocusTarget.Move) FocusRequester.Default else FocusRequester.Cancel
                    val downTarget = resultRowFocusTarget(
                        index = index,
                        count = results.size,
                        down = true,
                        left = null,
                        hasPlayerBar = onFocusPlayerBar != null,
                    )
                    down = when (downTarget) {
                        FocusTarget.Move -> FocusRequester.Default
                        else -> FocusRequester.Cancel
                    }
                    left = if (resultRowFocusTarget(index, results.size, null, true, onFocusPlayerBar != null) == FocusTarget.Input) {
                        inputFocus
                    } else {
                        FocusRequester.Default
                    }
                    right = FocusRequester.Cancel
                },
                onDownAtEnd = { onFocusPlayerBar?.invoke() },
                onClick = { onPlay(track) },
            )
        }
    }
}

/** 平台选择弹层：标题 20sp + 平台 chips（选中态由参数驱动，不硬编码平台）。 */
@Composable
private fun PlatformPickerPanel(
    platformId: String,
    platforms: List<PlatformOption>,
    firstChipFocus: FocusRequester,
    onPick: (String) -> Unit,
) {
    val shape = RoundedCornerShape(SearchTokens.Radius)
    Surface(
        modifier = Modifier.width(360.dp),
        shape = shape,
        colors = androidx.tv.material3.SurfaceDefaults.colors(
            containerColor = GlassTokens.SurfaceL2,
            contentColor = GlassTokens.Ink,
        ),
    ) {
        Column(
            modifier = Modifier.padding(SearchTokens.BlockGap),
            verticalArrangement = Arrangement.spacedBy(SearchTokens.ColumnGap),
        ) {
            Text(text = "选择音乐平台", color = GlassTokens.Ink, style = SearchTokens.TypeSection)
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
) {
    val overlayFocus = remember { FocusRequester() }
    val shape = RoundedCornerShape(SearchTokens.Radius)
    GlassOverlay(visible = true, onDismiss = onDismiss) {
        Surface(
            modifier = Modifier
                .width(760.dp)
                .focusRequester(overlayFocus)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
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
                modifier = Modifier.padding(SearchTokens.BlockGap),
                verticalArrangement = Arrangement.spacedBy(SearchTokens.ColumnGap),
            ) {
                Text(text = "手机扫码输入", style = SearchTokens.TypeSection, color = GlassTokens.Ink)
                if (info != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SearchTokens.BlockGap)) {
                        Image(
                            bitmap = remember(info.url) {
                                qrBitmap(info.url.trimEnd('/') + "/input")
                            }.asImageBitmap(),
                            contentDescription = "手机扫码打开输入页",
                            modifier = Modifier.heightIn(max = 240.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(SearchTokens.RowGap)) {
                            Text(
                                text = "手机连同一 Wi-Fi，扫码打开输入页：",
                                style = SearchTokens.TypeMeta,
                                color = GlassTokens.Ink,
                                maxLines = 2,
                            )
                            Text(
                                text = info.url.trimEnd('/') + "/input",
                                style = SearchTokens.TypeMeta,
                                color = GlassTokens.InkMuted,
                                maxLines = 2,
                            )
                            Text(
                                text = "在手机网页里输入搜索词，点「发送到电视」，词会填进电视搜索框；" +
                                    "再按遥控器确认键开始搜索。",
                                style = SearchTokens.TypeMeta,
                                color = GlassTokens.InkMuted,
                            )
                        }
                    }
                } else if (errorText != null) {
                    Text(
                        text = errorText + "（设置页的导入服务可能已占用端口，可先去设置页关闭再试）",
                        style = SearchTokens.TypeMeta,
                        color = GlassTokens.Ink,
                    )
                } else {
                    Text(text = "正在启动服务…", style = SearchTokens.TypeMeta, color = GlassTokens.Ink)
                }
            }
        }
    }
}
