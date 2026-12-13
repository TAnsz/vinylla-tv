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
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.PlayArrow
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
import com.vinylla.tv.designsystem.GlassCover
import com.vinylla.tv.designsystem.GlassOverlay
import com.vinylla.tv.designsystem.M3IconButton
import com.vinylla.tv.designsystem.VinyllaFilterChip
import com.vinylla.tv.designsystem.focusIndicatorOuter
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
 * ┌ 搜索药丸 60%（放大镜 + placeholder）· 手机扫码输入 chip · 平台 chip · 清空 ┐
 * ├ 左：电视键盘 55%（10×4、键 48dp、间距 8dp）┬ 右：结果面板 45% ┤
 * └ 底部常驻播放条由 app 主容器提供（本页不画第二条，也不留空档）┘
 * ```
 *
 * 纯 UI：搜索状态与点歌编排由调用方（MainActivity）做，本页只回显。
 * 四态：空态（未搜索）/ 加载中 / 无结果 / 失败（errorMessage 原文原样显示）。
 *
 * 焦点链（边界规则见 [keyboardFocusTarget] / [resultRowFocusTarget]）：
 * 播放条 ↕ 搜索药丸 ↕ 键盘（10×4 网格，不外逃）↕ 结果列表，结果列表 ← 回搜索框。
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
    onFocusPlayerBar: (() -> Unit)? = null,
) {
    DeviceScaleBox(
        modifier = modifier
            .fillMaxSize()
            .background(SearchTokens.Canvas),
    ) {
        // 搜索框的 requester：外层注入（Tab 行 ↓）就沿用，未注入时页面自建。
        val fieldFocus = remember(entryFocus) { entryFocus ?: FocusRequester() }
        val keyboardFirstFocus = remember { FocusRequester() }
        val firstResultFocus = remember { FocusRequester() }
        val platformChipFocus = remember { FocusRequester() }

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

        // 进入页面：焦点落在搜索药丸。
        LaunchedEffect(fieldFocus) {
            runCatching { fieldFocus.requestFocus() }
        }
        // 平台弹层关闭后焦点回到平台 chip。
        LaunchedEffect(platformPickerOpen) {
            if (!platformPickerOpen) runCatching { platformChipFocus.requestFocus() }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SearchTokens.SafeMargin)
                .padding(top = SearchTokens.SafeMargin),
        ) {
            // ---- 顶部：搜索药丸（约占 60%）+ 扫码 chip + 平台 chip + 清空 ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SearchTokens.ColumnGap),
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
                    )
                }
                TonalIconChip(
                    icon = Icons.Rounded.QrCode2,
                    label = "手机扫码输入",
                    onClick = {
                        phoneImportOpen = true
                        importServer.start()
                    },
                )
                VinyllaFilterChip(
                    label = platforms.firstOrNull { it.id == platformId }?.label ?: platformId,
                    selected = false,
                    onClick = { platformPickerOpen = true },
                    focusRequester = platformChipFocus,
                )
                M3IconButton(
                    icon = Icons.Rounded.Clear,
                    contentDescription = "清空搜索词",
                    onClick = {
                        keyboardState.clear()
                        runCatching { fieldFocus.requestFocus() }
                    },
                )
            }

            Spacer(modifier = Modifier.height(SearchTokens.BlockGap))

            // ---- 中部：左键盘 55% / 右结果面板 45% ----
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(SearchTokens.ColumnGap),
            ) {
                TvKeyboardGrid(
                    state = keyboardState,
                    fieldFocus = fieldFocus,
                    resultsFocus = if (hasResultList) firstResultFocus else null,
                    firstKeyFocus = keyboardFirstFocus,
                    onSubmit = onSubmit,
                    modifier = Modifier.weight(0.55f),
                )

                ResultsPanel(
                    modifier = Modifier.weight(0.45f).fillMaxSize(),
                    query = query,
                    results = results,
                    isLoading = isLoading,
                    errorMessage = errorMessage,
                    firstRowFocus = firstResultFocus,
                    fieldFocus = fieldFocus,
                    hasPlayerBar = onFocusPlayerBar != null,
                    onFocusPlayerBar = onFocusPlayerBar,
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
            )
        }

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
    onPlay: (Track) -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(SearchTokens.Radius),
        colors = androidx.tv.material3.SurfaceDefaults.colors(
            containerColor = SearchTokens.Surface,
            contentColor = SearchTokens.Ink,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(SearchTokens.PanelPadding),
        ) {
            Text(
                text = "歌曲",
                color = SearchTokens.Ink,
                style = SearchTokens.TypeSection,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(SearchTokens.ColumnGap))
            Box(modifier = Modifier.weight(1f)) {
                when {
                    isLoading -> PanelPlaceholder("搜索中…")
                    errorMessage != null -> PanelPlaceholder(errorMessage)
                    results.isEmpty() && query.isNotBlank() -> PanelPlaceholder("没有找到「$query」相关歌曲")
                    results.isEmpty() -> PanelPlaceholder("输入歌名或歌手开始搜索，按确认键提交")
                    else -> TrackResultList(
                        results = results,
                        firstRowFocus = firstRowFocus,
                        fieldFocus = fieldFocus,
                        hasPlayerBar = hasPlayerBar,
                        onFocusPlayerBar = onFocusPlayerBar,
                        onPlay = onPlay,
                    )
                }
            }
            Spacer(modifier = Modifier.height(SearchTokens.ColumnGap))
            Text(
                text = "按确定播放 · 按返回关闭键盘",
                color = SearchTokens.InkMuted,
                style = SearchTokens.TypeMeta,
                maxLines = 1,
            )
        }
    }
}

/** 面板内的空态 / 加载 / 失败文案：居中一行，14sp 起。 */
@Composable
private fun PanelPlaceholder(text: String) {
    Box(modifier = Modifier.fillMaxSize().padding(SearchTokens.BlockGap), contentAlignment = Alignment.Center) {
        Text(text = text, color = SearchTokens.InkMuted, style = SearchTokens.TypeMeta)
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
    val shape = RoundedCornerShape(SearchTokens.Radius)
    val bringIntoView = remember { BringIntoViewRequester() }
    val subtitle = searchResultSubtitle(track.singer, track.albumName)

    LaunchedEffect(focused) {
        if (focused) runCatching { bringIntoView.bringIntoView() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SearchTokens.FocusSlot)
            .focusIndicatorOuter(focused = focused, shape = shape, outerOffset = SearchTokens.FocusRingOffset),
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
                // 末行 ↓：有播放条就把焦点送过去，没有就吞掉——「到头不跳键盘」。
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
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentColor = SearchTokens.Ink,
                focusedContainerColor = SearchTokens.FocusedSurface,
                focusedContentColor = SearchTokens.Ink,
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
                GlassCover(
                    url = track.img.takeIf { it.isNotBlank() },
                    modifier = Modifier.size(SearchTokens.ThumbSize),
                    shape = RoundedCornerShape(SearchTokens.RadiusSmall),
                    accent = SearchTokens.Primary to SearchTokens.Secondary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.name,
                        color = if (focused) SearchTokens.Primary else SearchTokens.Ink,
                        style = SearchTokens.TypeRowTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(SearchTokens.TitleMetaGap))
                    Text(
                        text = subtitle,
                        color = SearchTokens.InkMuted,
                        style = SearchTokens.TypeMeta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = track.interval.orEmpty(),
                    color = SearchTokens.InkMuted,
                    style = SearchTokens.TypeMeta,
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = if (focused) SearchTokens.Primary else SearchTokens.InkMuted,
                    modifier = Modifier.size(20.dp),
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
        verticalArrangement = Arrangement.spacedBy(SearchTokens.RowGap),
        contentPadding = PaddingValues(vertical = SearchTokens.FocusSlot),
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
 * 带图标的 tonal chip：底 [SearchTokens.Surface]、胶囊形、图标 20dp + 文字 14sp，
 * 高度 40dp；焦点态底转 [SearchTokens.FocusedSurface] + 2dp 主色环。
 */
@Composable
private fun TonalIconChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    // 药丸（rounded-full）：规格里药丸不随 radius tokens 变。
    val shape = RoundedCornerShape(percent = 50)
    val desc = label

    Box(
        modifier = Modifier
            .padding(SearchTokens.FocusSlot)
            .focusIndicatorOuter(focused = focused, shape = shape, outerOffset = SearchTokens.FocusRingOffset),
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .height(44.dp)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = desc },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = SearchTokens.Surface,
                contentColor = SearchTokens.Ink,
                focusedContainerColor = SearchTokens.FocusedSurface,
                focusedContentColor = SearchTokens.Ink,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = SearchTokens.BlockGap),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SearchTokens.RowGap),
            ) {
                Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(text = label, color = SearchTokens.Ink, style = SearchTokens.TypeKey, maxLines = 1)
            }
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
            containerColor = SearchTokens.Surface,
            contentColor = SearchTokens.Ink,
        ),
    ) {
        Column(
            modifier = Modifier.padding(SearchTokens.BlockGap),
            verticalArrangement = Arrangement.spacedBy(SearchTokens.ColumnGap),
        ) {
            Text(text = "选择音乐平台", color = SearchTokens.Ink, style = SearchTokens.TypeSection)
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
                containerColor = SearchTokens.Surface,
                contentColor = SearchTokens.Ink,
            ),
        ) {
            Column(
                modifier = Modifier.padding(SearchTokens.BlockGap),
                verticalArrangement = Arrangement.spacedBy(SearchTokens.ColumnGap),
            ) {
                Text(text = "手机扫码输入", style = SearchTokens.TypeSection, color = SearchTokens.Ink)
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
                                color = SearchTokens.Ink,
                                maxLines = 2,
                            )
                            Text(
                                text = info.url.trimEnd('/') + "/input",
                                style = SearchTokens.TypeMeta,
                                color = SearchTokens.InkMuted,
                                maxLines = 2,
                            )
                            Text(
                                text = "在手机网页里输入搜索词，点「发送到电视」，词会填进电视搜索框；" +
                                    "再按遥控器确认键开始搜索。",
                                style = SearchTokens.TypeMeta,
                                color = SearchTokens.InkMuted,
                            )
                        }
                    }
                } else if (errorText != null) {
                    Text(
                        text = errorText + "（设置页的导入服务可能已占用端口，可先去设置页关闭再试）",
                        style = SearchTokens.TypeMeta,
                        color = SearchTokens.Ink,
                    )
                } else {
                    Text(text = "正在启动服务…", style = SearchTokens.TypeMeta, color = SearchTokens.Ink)
                }
            }
        }
    }
}
