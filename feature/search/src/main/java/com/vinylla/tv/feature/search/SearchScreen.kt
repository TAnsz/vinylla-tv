@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.vinylla.tv.feature.search

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import androidx.compose.runtime.collectAsState
import com.vinylla.tv.source.import.ImportServerInfo
import com.vinylla.tv.source.import.ImportServerState
import com.vinylla.tv.source.import.LocalImportServer
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassListRow
import com.vinylla.tv.designsystem.GlassOverlay
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.FocusStyle
import com.vinylla.tv.designsystem.VinyllaFilterChip
import com.vinylla.tv.player.model.Track
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import android.graphics.Bitmap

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
 * 搜索页：输入框 + 结果列表。
 *
 * 纯 UI：搜索状态与点歌编排由调用方（MainActivity）做，本页只回显。
 * Track 直接消费 core/player 模型；interval 已是格式化字符串，直接显示。
 *
 * 四态：空态（未搜索）/ 加载中 / 无结果 / 失败（errorMessage 原文原样显示）。
 *
 * 焦点：进入时落在输入框；输入框按确认键提交搜索，方向键下进入结果列表，
 * 结果行内上下移动，返回键由外层导航处理。
 *
 * @param errorMessage 失败原文，非空且非加载时原样显示，不改写不截断。
 * @param platformId 当前音乐平台 id，只回显；切换回调外层。
 * @param platforms 平台清单（app 从 MusicProviders.items() 映射进来）；
 *   默认五个平台全部可选、无 badge。本组件不硬编码平台。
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
) {
    DeviceScaleBox(modifier = modifier) {
        // 结果列表的确定性入口：输入框按下 ↓ 时把焦点交给第一条结果。
        // BasicTextField 获得焦点时会吃掉方向键（移动光标），不拦截的话焦点永远下不去。
        val firstResultFocus = remember { FocusRequester() }
        val inputFocus = remember { FocusRequester() }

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
        val closePhoneImport = {
            phoneImportOpen = false
        }

        // 平台选择弹层：chip 在输入框旁，点开可选平台列表。
        var platformPickerOpen by remember { mutableStateOf(false) }

        // 进入页面时焦点落在搜索输入框，失败不静默吞（落不到就留在首行可聚焦处）。
        LaunchedEffect(inputFocus) {
            runCatching { inputFocus.requestFocus() }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = GlassTokens.SafeMargin),
        ) {
            Spacer(modifier = Modifier.height(GlassTokens.SafeMargin))
            SearchHeader(
                query = query,
                onQueryChange = onQueryChange,
                onSubmit = onSubmit,
                onBack = onBack,
                inputFocus = inputFocus,
                onInputDown = {
                    // 只有结果列表真的在显示时才把焦点交出去，避免空态按 ↓ 焦点凭空消失。
                    if (results.isNotEmpty() && !isLoading && errorMessage == null) {
                        runCatching { firstResultFocus.requestFocus() }
                    }
                },
                onOpenPhoneImport = openPhoneImport,
                platformId = platformId,
                platformLabel = platforms.firstOrNull { it.id == platformId }?.label ?: platformId,
                onOpenPlatformPicker = { platformPickerOpen = true },
            )
            Spacer(modifier = Modifier.height(GlassTokens.SpaceL))
            when {
                isLoading -> GlassListPlaceholder(text = "搜索中…")
                errorMessage != null -> GlassListPlaceholder(text = errorMessage)
                results.isEmpty() && query.isNotBlank() -> GlassListPlaceholder(text = "没有找到「${query}」相关歌曲")
                results.isEmpty() -> GlassListPlaceholder(text = "输入歌名或歌手开始搜索，按确认键提交")
                else -> TrackResultList(
                    results = results,
                    focusRequester = firstResultFocus,
                    inputFocus = inputFocus,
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
                onDismiss = closePhoneImport,
            )
        }

        // 平台选择弹层：M3 风格居中面板。平台列表由参数 platforms 驱动（app 从
        // MusicProviders.items() 映射进来），本组件不硬编码任何平台。
        if (platformPickerOpen) {
            val platformPickerFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { platformPickerFocus.requestFocus() } }
            GlassOverlay(
                visible = true,
                onDismiss = { platformPickerOpen = false },
            ) {
                Column(
                    modifier = Modifier
                        .width(320.dp)
                        .background(
                            color = GlassTokens.SurfaceL2,
                            shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                        )
                        .padding(GlassTokens.SpaceXl),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                ) {
                    Text(
                        text = "选择音乐平台",
                        color = GlassTokens.Ink,
                        style = GlassTokens.TypeTitle,
                    )
                    platforms.forEachIndexed { index, option ->
                        VinyllaFilterChip(
                            label = option.label,
                            selected = option.id == platformId,
                            enabled = option.enabled,
                            badge = option.badge,
                            onClick = {
                                onPlatformChange(option.id)
                                platformPickerOpen = false
                            },
                            focusRequester = if (index == 0) platformPickerFocus else null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    inputFocus: FocusRequester,
    onInputDown: () -> Unit,
    onOpenPhoneImport: () -> Unit,
    platformId: String,
    /** 当前平台显示名（调用方从 platforms 查好传入，本组件不持有平台清单）。 */
    platformLabel: String,
    onOpenPlatformPicker: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "搜索",
                color = GlassTokens.Ink,
                style = GlassTokens.TypeHeadline,
            )
            Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
            TvKeyboard(
                initial = query,
                onTextChange = onQueryChange,
                onSubmit = onSubmit,
                onDismiss = onBack,
                inputFocus = inputFocus,
                onFieldDown = onInputDown,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // 平台 chip：显示当前平台名，点开可选平台弹层。
            VinyllaFilterChip(
                label = platformLabel,
                selected = true,
                onClick = onOpenPlatformPicker,
            )
            Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
            androidx.tv.material3.Surface(
                onClick = onOpenPhoneImport,
                shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(GlassTokens.RadiusPill)),
                colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
                    containerColor = GlassTokens.SurfaceL2,
                    contentColor = GlassTokens.Ink,
                    focusedContainerColor = GlassTokens.SurfaceL3,
                ),
            ) {
                Text(
                    text = "手机输入",
                    style = GlassTokens.TypeBodyLarge,
                    modifier = Modifier.padding(horizontal = GlassTokens.SpaceL, vertical = GlassTokens.SpaceS),
                )
            }
            Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
            androidx.tv.material3.Surface(
                onClick = onBack,
                shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(GlassTokens.RadiusPill)),
                colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
                    containerColor = GlassTokens.SurfaceL2,
                    contentColor = GlassTokens.Ink,
                    focusedContainerColor = GlassTokens.SurfaceL3,
                ),
            ) {
                Text(
                    text = "返回",
                    style = GlassTokens.TypeBodyLarge,
                    modifier = Modifier.padding(horizontal = GlassTokens.SpaceL, vertical = GlassTokens.SpaceS),
                )
            }
            Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
            Text(
                text = "遥控器返回键也可退出",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeCaption,
            )
        }
    }
}

@Composable
private fun TrackResultList(
    results: List<Track>,
    focusRequester: FocusRequester,
    inputFocus: FocusRequester,
    onPlay: (Track) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "结果 ${results.size} 条",
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeCaption,
        )
        Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                // 结果区按返回键回输入框，不直接退出页面；输入框获得焦点后返回键才走外层导航。
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                        runCatching { inputFocus.requestFocus() }
                        true
                    } else {
                        false
                    }
                }
                .focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
            contentPadding = PaddingValues(bottom = GlassTokens.SpaceXl),
        ) {
            items(results.size) { index ->
                val track = results[index]
                // 第一行 ↑ 回输入框；其余行走列表默认的上下移动。
                val rowModifier = if (index == 0) {
                    Modifier.focusProperties { up = inputFocus }
                } else {
                    Modifier
                }
                Box(modifier = rowModifier) {
                    GlassListRow(
                        title = track.name,
                        subtitle = listOf(track.singer, track.albumName).filter { it.isNotBlank() }.joinToString(" · "),
                        focusStyle = FocusStyle.INSET,
                        focusRequester = if (index == 0) focusRequester else null,
                        onClick = { onPlay(track) },
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(
                                        GlassTokens.SurfaceL2,
                                        CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = "${index + 1}", color = GlassTokens.InkMuted, style = GlassTokens.TypeCaption)
                            }
                        },
                        trailing = {
                            Text(
                                text = track.interval ?: "",
                                color = GlassTokens.InkMuted,
                                style = GlassTokens.TypeCaption,
                            )
                        },
                    )
                }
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
    LaunchedEffect(Unit) { runCatching { overlayFocus.requestFocus() } }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC0B1120)),
        contentAlignment = Alignment.Center,
    ) {
        androidx.tv.material3.Surface(
            modifier = Modifier
                .fillMaxWidth(0.72f)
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
            shape = RoundedCornerShape(GlassTokens.RadiusPanel),
            colors = androidx.tv.material3.SurfaceDefaults.colors(
                containerColor = GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
            ),
        ) {
            Column(
                modifier = Modifier.padding(GlassTokens.SpaceL),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                Text(text = "手机扫码输入", style = GlassTokens.TypeBodyLarge, color = GlassTokens.Ink)
                if (info != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL)) {
                        Image(
                            bitmap = remember(info.url) {
                                qrBitmap(info.url.trimEnd('/') + "/input")
                            }.asImageBitmap(),
                            contentDescription = "手机扫码打开输入页",
                            modifier = Modifier.heightIn(max = 240.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
                            Text(text = "手机连同一 Wi-Fi，扫码打开输入页：", style = GlassTokens.TypeBody, color = GlassTokens.Ink)
                            Text(text = info.url.trimEnd('/') + "/input", style = GlassTokens.TypeCaption, color = GlassTokens.InkMuted)
                            Text(
                                text = "在手机网页里输入搜索词，点「发送到电视」，词会填进电视搜索框；再按遥控器确认键开始搜索。",
                                style = GlassTokens.TypeCaption,
                                color = GlassTokens.InkMuted,
                            )
                        }
                    }
                } else if (errorText != null) {
                    Text(
                        text = errorText + "（设置页的导入服务可能已占用端口，可先去设置页关闭再试）",
                        style = GlassTokens.TypeBody,
                        color = GlassTokens.Ink,
                    )
                } else {
                    Text(text = "正在启动服务…", style = GlassTokens.TypeBody, color = GlassTokens.Ink)
                }
            }
        }
    }
}
