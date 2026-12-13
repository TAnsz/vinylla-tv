package com.vinylla.tv.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
// 焦点跟随：列表是 Column+verticalScroll，焦点移动不会自动滚，需手动 bringIntoView。
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.tv.material3.Text
import androidx.compose.foundation.Image
import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.vinylla.tv.source.import.ImportServerInfo
import com.vinylla.tv.source.import.ImportServerState
import com.vinylla.tv.source.import.LocalImportServer
import androidx.compose.ui.graphics.asImageBitmap
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.FocusStyle
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassOverlay
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassSectionHeader
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.VinyllaFilterChip
import com.vinylla.tv.source.model.SourceInfo
import com.vinylla.tv.source.SourceManager
import kotlinx.coroutines.launch

/** 设置页玻璃卡片的柔和渐变底，给模糊提供透光层次。 */
private val SettingsPalette = listOf(
    listOf(Color(0xFFB9CBFF), Color(0xFFD3BDFF)),
    listOf(Color(0xFFA8EFE4), Color(0xFFB9CBFF)),
    listOf(Color(0xFFFFD3C4), Color(0xFFFFC9E0)),
    listOf(Color(0xFFD3BDFF), Color(0xFFFFC9E0)),
)

/**
 * 设置 · 音源管理页。
 *
 * 遥控器导航：进入时焦点落在第一行音源（或「从本地导入」按钮）；
 * D-pad 上下在行间移动；焦点行内左右切启用/停用开关；回车点「自检」/「导入」。
 * 焦点表现：描边 + 缩放 + 亮度一起上。
 *
 * 反馈：import 失败原因原文（SourceManager.lastImportError）与导入成功提示
 * 显示在标题下方横幅；横幅可聚焦（确认为「知道了」，或按返回键逐级退出），
 * 长文本限高 + 竖向滚动，焦点可达、不被截断。
 * 自检失败原因原文由行内 checkResult 直接展示。
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    entryFocus: FocusRequester? = null,
    onBack: () -> Unit = {},
    platformId: String = "kw",
    onPlatformChange: (String) -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    quality: String = "auto",
    onQualityChange: (String) -> Unit = {},
    addressCacheSummary: String = "30 分钟 · 只缓存成功",
    onClearAddressCache: () -> Unit = {},
    audioCacheSizeText: String = "0 MB",
    cacheLimitOptions: List<CacheLimitOption> = DEFAULT_CACHE_LIMITS,
    cacheLimitBytes: Long = DEFAULT_CACHE_LIMIT_BYTES,
    onCacheLimitChange: (Long) -> Unit = {},
    onClearAudioCache: () -> Unit = {},
    appVersionName: String = "",
    appVersionCode: Long = 0,
    availablePlatformCount: Int = 5,
    lastCheckText: String? = null,
    updateState: UpdateUiState = UpdateUiState(),
    onCheckUpdate: () -> Unit = {},
    onShowUpdate: () -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    onStartDownload: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sourceManager = remember { SourceManager.get(context) }
    val sources by sourceManager.sources.collectAsState()
    val lastImportError by sourceManager.lastImportError.collectAsState()
    val importServer = remember { LocalImportServer(context, sourceManager) }
    val serverState by importServer.state.collectAsState()
    var phoneImportOpen by remember { mutableStateOf(false) }
    // 打开弹层时的音源数量基准：之后多出一条 = 手机上传导入成功（服务端不直接给成功事件）。
    var importBaselineCount by remember { mutableStateOf<Int?>(null) }

    // 横幅内容：null=不显示；失败原文优先，其次最近一次导入成功提示。
    var importSuccessText by remember { mutableStateOf<String?>(null) }
    var bannerFocused by remember { mutableStateOf(false) }
    // 失败原因没有 clear 接口（契约只有 StateFlow），用界面本地「已确认」标记隐藏：
    // 记下已确认的那条原文，新错误（原文不同）会重新弹出。
    var bannerDismissedError by remember { mutableStateOf<String?>(null) }
    // 导入进行中标记：import() 是挂起函数（含最长 30s 的加载自检），
    // 期间界面必须给出可见反馈，否则用户以为「没反应」。
    var importing by remember { mutableStateOf(false) }
    val bannerText = when {
        lastImportError != null && lastImportError != bannerDismissedError -> lastImportError
        importing -> "正在导入音源脚本，请稍候（加载自检最长约 30 秒）…"
        else -> importSuccessText
    }
    val bannerIsError = bannerText != null && bannerText == lastImportError

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                importing = true
                val result = sourceManager.import(uri)
                importing = false
                result.onSuccess { info ->
                    importSuccessText = "导入成功：${info.name}"
                }
            }
        }
    }

    // 失败原因点「知道了」只在本界面隐藏（记下已确认的原文）；成功提示直接清空。
    val dismissBanner = {
        if (bannerIsError) bannerDismissedError = lastImportError else importSuccessText = null
    }

    val openPhoneImport = {
        importBaselineCount = sources.size
        phoneImportOpen = true
        scope.launch { importServer.start() }
    }
    val closePhoneImport = {
        phoneImportOpen = false
        importBaselineCount = null
        importServer.stop()
    }

    // 手机导入成功判定：弹层打开且音源列表比基准多 → 收起弹层、停服务、报成功。
    LaunchedEffect(sources.size, phoneImportOpen) {
        val base = importBaselineCount
        if (phoneImportOpen && base != null && sources.size > base) {
            closePhoneImport()
            importSuccessText = "导入成功：新音源已加入（手机导入）"
        }
    }

    // 离开设置页时兜底停服务（幂等，可重复调）。
    DisposableEffect(Unit) {
        onDispose { importServer.stop() }
    }

    val firstFocus = remember { FocusRequester() }
    val bannerFocus = remember { FocusRequester() }
    // 二级页开关：true = 显示音源管理整页（返回键回设置主页）。
    var showSourceManager by remember { mutableStateOf(false) }
    // 入口焦点：外层（Tab 行 Down 键）传入的 entryFocus 优先，否则用页内兜底。
    val entry = entryFocus ?: firstFocus

    DeviceScaleBox(modifier = modifier) {
        if (showSourceManager) {
            // 二级页：音源管理，整页滚动铺开，不折叠。
            SourceManagerPage(
                sources = sources,
                entryFocus = entry,
                onToggle = { info, enabled ->
                    scope.launch { sourceManager.setEnabled(info.id, enabled) }
                },
                onRemove = { info ->
                    scope.launch { sourceManager.remove(info.id) }
                },
                onImportClick = {
                    importLauncher.launch(arrayOf("text/*", "application/javascript", "*/*"))
                },
                onPhoneImport = { openPhoneImport() },
                onBack = { showSourceManager = false },
            )
        } else {
            SettingsGroupsPage(
                platformId = platformId,
                onPlatformChange = onPlatformChange,
                sourceCount = sources.size,
                enabledSourceCount = sources.count { it.enabled },
                quality = quality,
                onQualityChange = onQualityChange,
                addressCacheSummary = addressCacheSummary,
                onClearAddressCache = onClearAddressCache,
                audioCacheSizeText = audioCacheSizeText,
                cacheLimitOptions = cacheLimitOptions,
                cacheLimitBytes = cacheLimitBytes,
                onCacheLimitChange = onCacheLimitChange,
                onClearAudioCache = onClearAudioCache,
                onOpenLibrary = onOpenLibrary,
                appVersionName = appVersionName,
                appVersionCode = appVersionCode,
                availablePlatformCount = availablePlatformCount,
                lastCheckText = lastCheckText,
                updateState = updateState,
                onCheckUpdate = onCheckUpdate,
                onShowUpdate = onShowUpdate,
                onDismissUpdate = onDismissUpdate,
                onStartDownload = onStartDownload,
                onCancelDownload = onCancelDownload,
                onInstallUpdate = onInstallUpdate,
                onManageSources = { showSourceManager = true },
                entry = entry,
                onBack = onBack,
            )
        }

    if (phoneImportOpen) {
        val serverInfo = (serverState as? ImportServerState.Running)?.info
        val serverError = (serverState as? ImportServerState.Failed)?.message
        PhoneImportOverlay(info = serverInfo, errorText = serverError, onDismiss = closePhoneImport)
    }
    }

    // entry 焦点始终挂接（列表首行或导入按钮），避免横幅占屏时初始焦点无处可挂；
    // 请求焦点做异常兜底（composable 尚未上屏时 requestFocus 会抛）。
    LaunchedEffect(Unit) {
        runCatching { entry.requestFocus() }
    }
}

/**
 * 消息横幅：导入失败原文或导入成功提示。
 * 长文本（脚本报错可能几百字）限最大高度、可竖向滚动；可聚焦，
 * 确定键 =「知道了」清除；错误横幅有醒目配色。
 */
@Composable
private fun MessageBanner(
    text: String,
    isError: Boolean,
    focusRequester: FocusRequester?,
    focused: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.02f else 1f,
        animationSpec = tween(GlassTokens.MotionMillis),
        label = "bannerScale",
    )
    val scroll = rememberScrollState()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { onFocusChanged(it.isFocused) }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && event.key == Key.DirectionCenter) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .clickable(onClick = onDismiss),
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            focused = focused,
            focusStyle = FocusStyle.BORDER,
            contentPadding = GlassTokens.SpaceS,
            backdrop = {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(SettingsPalette[0])))
            },
        ) {
            Column {
                Text(
                    text = if (isError) "导入失败" else "提示",
                    style = GlassTokens.TypeBody,
                    color = if (isError) GlassTokens.Ink else GlassTokens.Ink,
                )
                Text(
                    text = text,
                    style = GlassTokens.TypeCaption,
                    color = GlassTokens.InkMuted,
                    modifier = Modifier
                        .heightIn(max = 60.dp)
                        .verticalScroll(scroll)
                        .padding(top = GlassTokens.SpaceXs),
                )
                Text(
                    text = "确定键 · 知道了",
                    style = GlassTokens.TypeCaption,
                    color = GlassTokens.InkMuted,
                    modifier = Modifier.padding(top = GlassTokens.SpaceXs),
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun SourceRow(
    index: Int,
    info: SourceInfo,
    focusRequester: FocusRequester?,
    onToggle: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onRemove: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    // 焦点落到该行时把它滚进可见区，修复「第二条被裁在可见区外」。
    val bringIntoView = remember { BringIntoViewRequester() }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.04f else 1f,
        animationSpec = tween(GlassTokens.MotionMillis),
        label = "sourceRowScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0.92f,
        animationSpec = tween(GlassTokens.MotionMillis),
        label = "sourceRowBrightness",
    )

    LaunchedEffect(focused) {
        if (focused) bringIntoView.bringIntoView()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .onFocusChanged { focused = it.isFocused }
            .bringIntoViewRequester(bringIntoView)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> {
                        if (info.enabled) onToggle(false)
                        true
                    }
                    Key.DirectionRight -> {
                        if (!info.enabled) onToggle(true)
                        true
                    }
                    Key.DirectionDown, Key.DirectionUp -> false
                    else -> false
                }
            },
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            focused = focused,
            focusStyle = FocusStyle.BORDER,
            backdrop = {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(SettingsPalette[index.mod(SettingsPalette.size)])))
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(GlassTokens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = info.name,
                            style = GlassTokens.TypeBodyLarge,
                            color = GlassTokens.Ink,
                        )
                        Text(
                            text = "v${info.version} · ${info.author}",
                            style = GlassTokens.TypeCaption,
                            color = GlassTokens.InkMuted,
                        )
                    }
                    Text(
                        text = if (info.enabled) "已启用" else "已停用",
                        style = GlassTokens.TypeBody,
                        color = if (info.enabled) GlassTokens.Ink else GlassTokens.InkMuted,
                    )
                }

                if (info.registeredSources.isNotEmpty()) {
                    Text(
                        text = "平台：${info.registeredSources.joinToString(" / ")}",
                        style = GlassTokens.TypeCaption,
                        color = GlassTokens.InkMuted,
                    )
                }

                info.checkResult?.let { result ->
                    Text(
                        text = if (result.ok) {
                            "自检：可用"
                        } else {
                            "自检：失败\n${result.errorMessage ?: "未知错误"}"
                        },
                        style = GlassTokens.TypeCaption,
                        color = if (result.ok) GlassTokens.Ink else GlassTokens.InkMuted,
                        modifier = Modifier
                            .heightIn(max = 110.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                    GlassActionButton(text = "自检", onClick = onCheck)
                    GlassActionButton(text = if (info.enabled) "停用" else "启用", onClick = { onToggle(!info.enabled) })
                    GlassActionButton(text = "删除", onClick = onRemove)
                }
            }
        }
    }

}

@Composable
private fun GlassActionButton(text: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.06f else 1f,
        animationSpec = tween(GlassTokens.MotionMillis),
        label = "actionScale",
    )
    GlassSurface(
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            // 不加 focusable()：clickable 已让节点可聚焦，再加会出现两个 focus target。
            .clickable(onClick = onClick)
            .semantics { contentDescription = text },
        focused = focused,
        focusStyle = FocusStyle.BORDER,
        contentPadding = GlassTokens.SpaceM,
        backdrop = {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(SettingsPalette[0])))
        },
    ) {
        Text(text = text, style = GlassTokens.TypeBody, color = GlassTokens.Ink)
    }
}

@Composable
private fun ImportButton(
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.06f else 1f,
        animationSpec = tween(GlassTokens.MotionMillis),
        label = "importScale",
    )
    GlassSurface(
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = "从本地导入脚本" },
        focused = focused,
        focusStyle = FocusStyle.BORDER,
        contentPadding = GlassTokens.SpaceM,
        backdrop = {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(SettingsPalette[1])))
        },
    ) {
        Text(text = "从本地导入脚本", style = GlassTokens.TypeBodyLarge, color = GlassTokens.Ink)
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
 * 手机导入弹层：显示二维码（已带 token 的局域网网址）、4 位配对码与提示。
 * 手机上传成功由列表数量判定（见上），弹层随即自动收起；返回键 = 关闭并停止服务。
 * 服务启动失败时在弹层内显示原因原文，不白屏。
 */
@Composable
private fun PhoneImportOverlay(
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
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .focusRequester(overlayFocus)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyUp && event.key == Key.Back) {
                        onDismiss()
                        true
                    } else {
                        false
                    }
                }
                // 这里没有 clickable，需要显式 focusable 才能接住返回键。
                .focusable()
                .semantics { contentDescription = "手机导入音源弹层，按返回键关闭" },
            focused = true,
            focusStyle = FocusStyle.BORDER,
            contentPadding = GlassTokens.SpaceL,
            backdrop = {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(SettingsPalette[2])))
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                Text(text = "手机导入音源", style = GlassTokens.TypeBodyLarge, color = GlassTokens.Ink)
                if (info != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL)) {
                        Image(
                            bitmap = remember(info.url) { qrBitmap(info.url) }.asImageBitmap(),
                            contentDescription = "手机扫码打开导入页",
                            modifier = Modifier.heightIn(max = 140.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
                            Text(text = "手机连同一 Wi-Fi，扫码或输入网址：", style = GlassTokens.TypeBody, color = GlassTokens.Ink)
                            Text(text = info.url, style = GlassTokens.TypeCaption, color = GlassTokens.InkMuted)
                            Text(
                                text = "配对码：${info.code}",
                                style = GlassTokens.TypeBodyLarge,
                                color = GlassTokens.Ink,
                            )
                            Text(
                                text = "上传成功后本弹层自动关闭。按返回键关闭并停止服务。",
                                style = GlassTokens.TypeCaption,
                                color = GlassTokens.InkMuted,
                            )
                        }
                    }
                } else {
                    Text(
                        text = "正在启动导入服务…" + (errorText?.let { " 失败：$it" } ?: ""),
                        style = GlassTokens.TypeBody,
                        color = GlassTokens.Ink,
                    )
                }
            }
        }
    }
}

// ===== 12-13 设置页重排（lx 结构）：分组卡片 + 音源管理二级页 =====

/** 缓存上限选项：label 用于显示，bytes 为字节数（0 = 不限）。 */
data class CacheLimitOption(val label: String, val bytes: Long)

/** 缓存上限候选：与 AudioCache.availableLimits 对齐（app 层会传真值）。 */
val DEFAULT_CACHE_LIMITS = listOf(
    CacheLimitOption("300 MB", 300L * 1024 * 1024),
    CacheLimitOption("1 GB", 1024L * 1024 * 1024),
    CacheLimitOption("2 GB", 2L * 1024 * 1024 * 1024),
    CacheLimitOption("5 GB", 5L * 1024 * 1024 * 1024),
    CacheLimitOption("不限", 0L),
)

/** 默认缓存上限：1 GB（与 AudioCache.DEFAULT_LIMIT_BYTES 对齐）。 */
const val DEFAULT_CACHE_LIMIT_BYTES: Long = 1024L * 1024 * 1024

/** 音质档位选项。 */
private val QUALITY_OPTIONS = listOf(
    "auto" to "自动",
    "flac" to "FLAC",
    "320k" to "320k",
    "128k" to "128k",
)

/**
 * 设置主页：lx 结构的分组卡片，整页纵向滚动。
 * 所有值从参数进，写操作只回调，本组件不读存储。
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun SettingsGroupsPage(
    platformId: String,
    onPlatformChange: (String) -> Unit,
    sourceCount: Int,
    enabledSourceCount: Int,
    quality: String,
    onQualityChange: (String) -> Unit,
    addressCacheSummary: String,
    onClearAddressCache: () -> Unit,
    audioCacheSizeText: String,
    cacheLimitOptions: List<CacheLimitOption>,
    cacheLimitBytes: Long,
    onCacheLimitChange: (Long) -> Unit,
    onClearAudioCache: () -> Unit,
    onOpenLibrary: () -> Unit,
    appVersionName: String,
    appVersionCode: Long,
    availablePlatformCount: Int,
    lastCheckText: String?,
    updateState: UpdateUiState,
    onCheckUpdate: () -> Unit,
    onShowUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onManageSources: () -> Unit,
    entry: FocusRequester,
    onBack: () -> Unit,
) {
    var cacheLimitPickerOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(GlassTokens.SafeMargin)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && event.key == Key.Back) {
                    onBack()
                    true
                } else {
                    false
                }
            },
    ) {
        GlassSectionHeader(
            title = "设置",
            subtitle = "上下移动焦点，确定键执行操作",
        )
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
        ) {
            // 音乐平台：五平台 chips 单选（kg/wy/mg 已全部可用）。
            SettingsCard(title = "音乐平台") {
                Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                    VinyllaFilterChip("酷我", platformId == "kw", onClick = { onPlatformChange("kw") })
                    VinyllaFilterChip("QQ音乐", platformId == "tx", onClick = { onPlatformChange("tx") })
                    VinyllaFilterChip("酷狗", platformId == "kg", onClick = { onPlatformChange("kg") })
                    VinyllaFilterChip("网易云", platformId == "wy", onClick = { onPlatformChange("wy") })
                    VinyllaFilterChip("咪咕", platformId == "mg", onClick = { onPlatformChange("mg") })
                }
                SettingsHint("切换后首页、歌单、排行榜按所选平台取数")
            }

            // 音源管理：总览行 + 管理按钮（详情在二级页整页铺开）。
            SettingsCard(title = "音源管理") {
                SettingsActionRow(
                    text = "已导入 $sourceCount 个音源 · 启用 $enabledSourceCount 个",
                    actionLabel = "管理",
                    focusRequester = entry,
                    onClick = onManageSources,
                )
            }

            // 音质与缓存：音质单选 + 音频缓存 + 取址缓存。
            SettingsCard(title = "音质与缓存") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "音质", color = GlassTokens.Ink, style = GlassTokens.TypeBodyLarge)
                    QUALITY_OPTIONS.forEach { (value, label) ->
                        VinyllaFilterChip(
                            label = label,
                            selected = quality == value,
                            onClick = { onQualityChange(value) },
                        )
                    }
                }
                SettingsActionRow(
                    text = "音频缓存：已用 $audioCacheSizeText · 上限 ${
                        cacheLimitOptions.firstOrNull { it.bytes == cacheLimitBytes }?.label ?: "1 GB"
                    }",
                    actionLabel = "缓存上限",
                    focusRequester = null,
                    onClick = { cacheLimitPickerOpen = true },
                )
                SettingsActionRow(
                    text = "清理音频缓存（播放过的文件不再重新联网）",
                    actionLabel = "清理音频缓存",
                    focusRequester = null,
                    onClick = onClearAudioCache,
                )
                SettingsActionRow(
                    text = "取址缓存：$addressCacheSummary",
                    actionLabel = "清空取址缓存",
                    focusRequester = null,
                    onClick = onClearAddressCache,
                )
            }

            // 播放列表与收藏：入口行。
            SettingsCard(title = "播放列表与收藏") {
                SettingsActionRow(
                    text = "我的收藏与自建播放列表",
                    actionLabel = "打开",
                    focusRequester = null,
                    onClick = onOpenLibrary,
                )
            }

            // 关于：版本信息 + 更新入口。
            SettingsCard(title = "关于") {
                SettingsHint("版本 $appVersionName（$appVersionCode） · 已导入音源 $sourceCount 个 · 可用平台 $availablePlatformCount 个")
                SettingsHint("上次检查：" + (lastCheckText ?: "从未检查"))
                SettingsActionRow(
                    text = if (updateState.checking) "正在检查更新…" else "检查是否有新版本",
                    actionLabel = if (updateState.checking) "检查中…" else "检查更新",
                    focusRequester = null,
                    enabled = !updateState.checking,
                    onClick = onCheckUpdate,
                )
                // 有新版本时给出入口；弹层由 updateState 驱动。
                if (updateState.availableVersion != null) {
                    SettingsActionRow(
                        text = "发现新版本 ${updateState.availableVersion}",
                        actionLabel = "查看",
                        focusRequester = null,
                        enabled = true,
                        onClick = onShowUpdate,
                    )
                }
            }
        }
    }

    // 更新弹层：状态机随 updateState，关闭/下载/安装回调全部向外抛。
    if (updateState.dialogVisible) {
        UpdateDialog(
            state = updateState,
            onStartDownload = onStartDownload,
            onCancelDownload = onCancelDownload,
            onInstallUpdate = onInstallUpdate,
            onRetry = onCheckUpdate,
            onDismiss = onDismissUpdate,
        )
    }

    if (cacheLimitPickerOpen) {
        val pickerFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { pickerFocus.requestFocus() } }
        GlassOverlay(visible = true, onDismiss = { cacheLimitPickerOpen = false }) {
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
                Text(text = "缓存上限", color = GlassTokens.Ink, style = GlassTokens.TypeTitle)
                cacheLimitOptions.forEach { option ->
                    VinyllaFilterChip(
                        label = option.label,
                        selected = option.bytes == cacheLimitBytes,
                        onClick = {
                            onCacheLimitChange(option.bytes)
                            cacheLimitPickerOpen = false
                        },
                    )
                }
            }
        }
    }
}

/**
 * 音源管理二级页：整页滚动铺开每张音源卡，不折叠、不藏在「展开」后面。
 * 返回键回设置主页（onBack）。
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun SourceManagerPage(
    sources: List<SourceInfo>,
    entryFocus: FocusRequester,
    onToggle: (SourceInfo, Boolean) -> Unit,
    onRemove: (SourceInfo) -> Unit,
    onImportClick: () -> Unit,
    onPhoneImport: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(GlassTokens.SafeMargin)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && event.key == Key.Back) {
                    onBack()
                    true
                } else {
                    false
                }
            },
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
    ) {
        GlassSectionHeader(
            title = "音源管理",
            subtitle = "已导入 ${sources.size} 个 · 启用 ${sources.count { it.enabled }} 个",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
            ImportButton(
                focusRequester = entryFocus,
                onClick = onImportClick,
                enabled = true,
            )
            GlassActionButton(text = "手机导入", onClick = onPhoneImport)
        }
        if (sources.isEmpty()) {
            GlassListPlaceholder(
                text = "还没有已安装的音源，按上方按钮添加",
                modifier = Modifier.fillMaxWidth().height(120.dp),
            )
        } else {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                sources.forEach { info ->
                    SourceRow(
                        index = sources.indexOf(info),
                        info = info,
                        focusRequester = null,
                        onToggle = { enabled -> onToggle(info, enabled) },
                        onCheck = { },
                        onRemove = { onRemove(info) },
                    )
                }
            }
        }
    }
}

/** 分组卡片：白底 + 细描边 + 标题 + 内容槽。 */
@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        tier = com.vinylla.tv.designsystem.GlassTier.L2,
        contentPadding = GlassTokens.SpaceXl,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
            Text(text = title, color = GlassTokens.Ink, style = GlassTokens.TypeTitle)
            content()
        }
    }
}

/** 左说明 + 右按钮的行。[enabled]=false 时按钮置灰不可点。 */
@Composable
private fun SettingsActionRow(
    text: String,
    actionLabel: String,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        Text(
            text = text,
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeBody,
            modifier = Modifier.weight(1f),
        )
        GlassButton(
            label = actionLabel,
            focusRequester = focusRequester,
            enabled = enabled,
            onClick = onClick,
        )
    }
}

/** 说明行小字。 */
@Composable
private fun SettingsHint(text: String) {
    Text(text = text, color = GlassTokens.InkMuted, style = GlassTokens.TypeCaption)
}
