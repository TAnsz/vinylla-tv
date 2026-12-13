@file:OptIn(
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.vinylla.tv.feature.settings

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.QrCode2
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassButtonKind
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassOverlay
import com.vinylla.tv.designsystem.VinyllaFilterChip
import com.vinylla.tv.designsystem.focusIndicatorOuter
import com.vinylla.tv.source.SourceManager
import com.vinylla.tv.source.import.ImportServerInfo
import com.vinylla.tv.source.import.ImportServerState
import com.vinylla.tv.source.import.LocalImportServer
import com.vinylla.tv.source.model.SourceInfo
import kotlinx.coroutines.launch

/**
 * 设置页（lx 结构）：音乐平台 / 音源管理 / 音质与缓存 / 播放列表与收藏 / 关于。
 *
 * 纯 UI：所有值从参数进，写操作只回调，本组件不读存储。
 *
 * 焦点链：分组卡片内**每行都是一个焦点目标**（上下移动即跨分组、跨行），
 * 行内「确定键」执行该行动作；音源管理是独立二级页，返回后焦点回到进来时那一行。
 * 说明文字 14sp 完整换行（不 maxLines 裁字），行间距 12dp。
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

    // 音源管理那一行自己的焦点请求器：外层入口焦点优先，返回二级页时回到它。
    val manageRowFocus = remember { FocusRequester() }
    // 入口焦点：外层（Tab 行 Down）注入的 entryFocus 直接挂到「音源管理」这一行，
    // 这样 Tab ↓ 有落点；没注入时用页内自建的 requester。
    val entry = entryFocus ?: manageRowFocus
    val bannerFocus = remember { FocusRequester() }
    // 二级页开关：true = 显示音源管理整页（返回键回设置主页）。
    var showSourceManager by remember { mutableStateOf(false) }

    DeviceScaleBox(modifier = modifier.fillMaxSize().background(SettingsTokens.Canvas)) {
        if (showSourceManager) {
            SourceManagerPage(
                sources = sources,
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
                manageRowFocus = entry,
                bannerText = bannerText,
                bannerIsError = bannerIsError,
                bannerFocused = bannerFocused,
                bannerFocus = bannerFocus,
                onBannerFocusChange = { bannerFocused = it },
                onDismissBanner = { dismissBanner() },
                onBack = onBack,
            )
        }

        if (phoneImportOpen) {
            val serverInfo = (serverState as? ImportServerState.Running)?.info
            val serverError = (serverState as? ImportServerState.Failed)?.message
            PhoneImportOverlay(info = serverInfo, errorText = serverError, onDismiss = closePhoneImport)
        }
    }

    // 入口焦点始终挂接（音源管理那一行），避免横幅占屏时初始焦点无处可挂；
    // 请求焦点做异常兜底（composable 尚未上屏时 requestFocus 会抛）。
    LaunchedEffect(entry) {
        runCatching { entry.requestFocus() }
    }

    // 二级页返回：焦点回到进来时那一行（音源管理），不留在空处。
    LaunchedEffect(showSourceManager) {
        if (!showSourceManager) runCatching { entry.requestFocus() }
    }
}

/**
 * 设置主页：页面标题 + 分组卡片，整页纵向滚动。
 * 每张卡片是「区块标题 20sp + 若干设置行」，行是独立焦点目标，上下即跨行跨分组。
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
    manageRowFocus: FocusRequester,
    bannerText: String?,
    bannerIsError: Boolean,
    bannerFocused: Boolean,
    bannerFocus: FocusRequester,
    onBannerFocusChange: (Boolean) -> Unit,
    onDismissBanner: () -> Unit,
    onBack: () -> Unit,
) {
    var cacheLimitPickerOpen by remember { mutableStateOf(false) }
    val cacheLimit = cacheLimitOptions.firstOrNull { it.bytes == cacheLimitBytes }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SettingsTokens.SafeMargin)
            .padding(top = SettingsTokens.SafeMargin)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && event.key == Key.Back && !cacheLimitPickerOpen) {
                    onBack()
                    true
                } else {
                    false
                }
            },
    ) {
        Text(text = "设置", color = SettingsTokens.Ink, style = SettingsTokens.TypePageTitle, maxLines = 1)
        Spacer(modifier = Modifier.height(SettingsTokens.RowSpacing))
        Text(
            text = "上下移动焦点，确定键执行操作；说明文字完整显示，不裁行。",
            color = SettingsTokens.InkMuted,
            style = SettingsTokens.TypeMeta,
        )
        Spacer(modifier = Modifier.height(SettingsTokens.BlockGap))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // 上下各留 4dp：首尾行的外偏焦点环不被滚动容器裁切。
                .padding(vertical = SettingsTokens.FocusSlot),
            verticalArrangement = Arrangement.spacedBy(SettingsTokens.BlockGap),
        ) {
            if (bannerText != null) {
                MessageBanner(
                    text = bannerText,
                    isError = bannerIsError,
                    focusRequester = bannerFocus,
                    focused = bannerFocused,
                    onFocusChanged = onBannerFocusChange,
                    onDismiss = onDismissBanner,
                )
            }

            // 音乐平台：五平台 chips 单选（五个都可用）。
            SettingsCard(title = "音乐平台") {
                ChipRow(
                    options = listOf(
                        PlatformChip("kw", "酷我"),
                        PlatformChip("tx", "QQ音乐"),
                        PlatformChip("kg", "酷狗"),
                        PlatformChip("wy", "网易云"),
                        PlatformChip("mg", "咪咕"),
                    ),
                    selectedId = platformId,
                    onSelect = onPlatformChange,
                )
                SettingsHint("切换后首页、歌单、排行榜、搜索都按所选平台取数")
            }

            // 音源管理：总览行（整行可聚焦，确定键进二级页）。
            SettingsCard(title = "音源管理") {
                SettingsRow(
                    title = "已导入 $sourceCount 个音源 · 启用 $enabledSourceCount 个",
                    description = "从本地文件或手机扫码导入音源脚本，进二级页可单个启用 / 删除 / 自检",
                    actionLabel = "管理",
                    focusRequester = manageRowFocus,
                    onClick = onManageSources,
                )
            }

            // 音质与缓存。
            SettingsCard(title = "音质与缓存") {
                ChipRow(
                    options = QUALITY_OPTIONS.map { PlatformChip(it.first, it.second) },
                    selectedId = quality,
                    onSelect = onQualityChange,
                    leading = "音质",
                )
                SettingsRow(
                    title = "音频缓存：已用 $audioCacheSizeText · 上限 ${cacheLimit?.label ?: "1 GB"}",
                    description = "播放过的音频留在本机，再播不走网络；到上限自动清理最旧的文件",
                    actionLabel = "缓存上限",
                    onClick = { cacheLimitPickerOpen = true },
                )
                SettingsRow(
                    title = "清理音频缓存",
                    description = "清掉已缓存的音频文件，下次播放重新联网取流",
                    actionLabel = "清理",
                    onClick = onClearAudioCache,
                )
                SettingsRow(
                    title = "取址缓存：$addressCacheSummary",
                    description = "只缓存成功的取址结果，命中后不再请求音源",
                    actionLabel = "清空",
                    onClick = onClearAddressCache,
                )
            }

            // 播放列表与收藏：入口行。
            SettingsCard(title = "播放列表与收藏") {
                SettingsRow(
                    title = "我的收藏与自建播放列表",
                    description = "收藏固定第一，自建播放列表可改名、删除；进页面管理曲目",
                    actionLabel = "打开",
                    onClick = onOpenLibrary,
                )
            }

            // 关于：版本信息 + 更新入口。
            SettingsCard(title = "关于") {
                SettingsHint(
                    "版本 $appVersionName（$appVersionCode） · 已导入音源 $sourceCount 个 · " +
                        "可用平台 $availablePlatformCount 个"
                )
                SettingsHint("上次检查：" + (lastCheckText ?: "从未检查"))
                SettingsRow(
                    title = if (updateState.checking) "正在检查更新…" else "检查是否有新版本",
                    description = "从 GitHub releases/latest 取最新版本号，下载当前签名的安装包",
                    actionLabel = if (updateState.checking) "检查中…" else "检查更新",
                    enabled = !updateState.checking,
                    onClick = onCheckUpdate,
                )
                if (updateState.availableVersion != null) {
                    SettingsRow(
                        title = "发现新版本 ${updateState.availableVersion}",
                        description = "查看发布说明并下载安装",
                        actionLabel = "查看",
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
            Surface(
                modifier = Modifier.width(360.dp),
                shape = RoundedCornerShape(SettingsTokens.Radius),
                colors = androidx.tv.material3.SurfaceDefaults.colors(
                    containerColor = SettingsTokens.CardSurface,
                    contentColor = SettingsTokens.Ink,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(SettingsTokens.BlockGap),
                    verticalArrangement = Arrangement.spacedBy(SettingsTokens.RowSpacing),
                ) {
                    Text(text = "缓存上限", color = SettingsTokens.Ink, style = SettingsTokens.TypeSection)
                    cacheLimitOptions.forEach { option ->
                        VinyllaFilterChip(
                            label = option.label,
                            selected = option.bytes == cacheLimitBytes,
                            onClick = {
                                onCacheLimitChange(option.bytes)
                                cacheLimitPickerOpen = false
                            },
                            focusRequester = null,
                        )
                    }
                }
            }
        }
    }
}

/** 分组卡片：白底 + 12dp 圆角 + 20sp 区块标题 + 12dp 行间距。 */
@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SettingsTokens.Radius),
        colors = androidx.tv.material3.SurfaceDefaults.colors(
            containerColor = SettingsTokens.CardSurface,
            contentColor = SettingsTokens.Ink,
        ),
    ) {
        Column(
            modifier = Modifier.padding(SettingsTokens.CardPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsTokens.RowSpacing),
        ) {
            Text(text = title, color = SettingsTokens.Ink, style = SettingsTokens.TypeSection, maxLines = 1)
            content()
        }
    }
}

/**
 * 设置行：标题 18sp + 说明 14sp（**完整换行，不裁字**）+ 右侧动作标签。
 * 整行是一个焦点目标：确定键执行，上下键跨行。
 */
@Composable
private fun SettingsRow(
    title: String,
    description: String?,
    actionLabel: String,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SettingsTokens.Radius)
    val bringIntoView = remember { BringIntoViewRequester() }
    val desc = if (description.isNullOrBlank()) null else description

    LaunchedEffect(focused) {
        if (focused) runCatching { bringIntoView.bringIntoView() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SettingsTokens.FocusSlot)
            .focusIndicatorOuter(focused = focused, shape = shape, outerOffset = SettingsTokens.FocusRingOffset),
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = SettingsTokens.RowMinHeight)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .bringIntoViewRequester(bringIntoView)
                .semantics {
                    this.contentDescription = if (desc != null) "$title，$desc，$actionLabel" else "$title，$actionLabel"
                },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = SettingsTokens.RowSurface,
                contentColor = SettingsTokens.Ink,
                focusedContainerColor = SettingsTokens.FocusedSurface,
                focusedContentColor = SettingsTokens.Ink,
                disabledContainerColor = SettingsTokens.RowSurface,
                disabledContentColor = SettingsTokens.InkMuted,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        ) {
            // 标题行（标题 + 右侧控件/箭头与标题基线对齐），说明另起一行铺满整行宽度：
            // 这样长说明能完整换行，右侧控件也不会因为说明变两行而被挤到中间。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = SettingsTokens.RowMinHeight)
                    .padding(
                        horizontal = SettingsTokens.RowSpacing,
                        vertical = SettingsTokens.RowPaddingVertical,
                    ),
                verticalArrangement = Arrangement.spacedBy(SettingsTokens.TitleMetaGap),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SettingsTokens.RowSpacing),
                ) {
                    Text(
                        text = title,
                        color = if (focused) SettingsTokens.Primary else SettingsTokens.Ink,
                        style = SettingsTokens.TypeRowTitle,
                        modifier = Modifier.weight(1f),
                    )
                    ActionLabel(text = actionLabel, focused = focused, enabled = enabled)
                    // 图标本体 24dp，行内垂直居中（图标偏上/偏左的老问题在这里定死）。
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = if (enabled) SettingsTokens.InkMuted else SettingsTokens.InkMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(24.dp),
                    )
                }
                if (desc != null) {
                    Text(
                        text = desc,
                        color = SettingsTokens.InkMuted,
                        style = SettingsTokens.TypeMeta,
                    )
                }
            }
        }
    }
}

/** 行右侧动作标签：主色文字 + 胶囊底，告诉用户「确定键做什么」。 */
@Composable
private fun ActionLabel(text: String, focused: Boolean, enabled: Boolean) {
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 24.dp)
            .clip(RoundedCornerShape(SettingsTokens.Radius))
            .background(if (focused && enabled) SettingsTokens.Primary else SettingsTokens.FocusedSurface)
            .padding(horizontal = SettingsTokens.RowSpacing, vertical = SettingsTokens.TitleMetaGap),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = when {
                !enabled -> SettingsTokens.InkMuted
                focused -> SettingsTokens.OnPrimary
                else -> SettingsTokens.Primary
            },
            style = SettingsTokens.TypeMeta,
            maxLines = 1,
        )
    }
}

/** 一行可单选 chips（音乐平台 / 音质）：chip 各是一个焦点目标，左右切换。 */
@Composable
private fun ChipRow(
    options: List<PlatformChip>,
    selectedId: String,
    onSelect: (String) -> Unit,
    leading: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SettingsTokens.RowSpacing),
    ) {
        if (leading != null) {
            Text(text = leading, color = SettingsTokens.Ink, style = SettingsTokens.TypeRowTitle, maxLines = 1)
        }
        options.forEach { option ->
            VinyllaFilterChip(
                label = option.label,
                selected = option.id == selectedId,
                onClick = { onSelect(option.id) },
            )
        }
    }
}

/** chip 选项（id + 显示名）。 */
private data class PlatformChip(val id: String, val label: String)

/** 说明行小字：14sp，完整换行。 */
@Composable
private fun SettingsHint(text: String) {
    Text(text = text, color = SettingsTokens.InkMuted, style = SettingsTokens.TypeMeta)
}

/**
 * 消息横幅：导入失败原文或导入成功提示。
 * 长文本（脚本报错可能几百字）限高 + 竖向滚动，14sp 完整换行；可聚焦，
 * 确定键 =「知道了」清除；↑↓ 在可滚动时先滚内容，滚到底才把焦点交出去。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
private fun MessageBanner(
    text: String,
    isError: Boolean,
    focusRequester: FocusRequester,
    focused: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val shape = RoundedCornerShape(SettingsTokens.Radius)
    val scroll = rememberScrollState()
    val bringIntoView = remember { BringIntoViewRequester() }

    LaunchedEffect(focused) {
        if (focused) runCatching { bringIntoView.bringIntoView() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SettingsTokens.FocusSlot)
            .focusIndicatorOuter(focused = focused, shape = shape, outerOffset = SettingsTokens.FocusRingOffset),
    ) {
        Surface(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged {
                    onFocusChanged(it.isFocused)
                }
                .bringIntoViewRequester(bringIntoView)
                .onPreviewKeyEvent { event ->
                    // ↓/↑ 先把长文本滚到底，滚不动了再让焦点走——否则长报错根本看不到最后一行。
                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                        if (scroll.value < scroll.maxValue) {
                            scroll.dispatchRawDelta(60f * 3)
                            true
                        } else {
                            false
                        }
                    } else if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                        if (scroll.value > 0) {
                            scroll.dispatchRawDelta(-60f * 3)
                            true
                        } else {
                            false
                        }
                    } else {
                        false
                    }
                }
                .semantics { contentDescription = (if (isError) "导入失败，" else "提示，") + text },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (isError) SettingsTokens.FocusedSurface else SettingsTokens.RowSurface,
                contentColor = SettingsTokens.Ink,
                focusedContainerColor = SettingsTokens.FocusedSurface,
                focusedContentColor = SettingsTokens.Ink,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SettingsTokens.RowSpacing),
                verticalArrangement = Arrangement.spacedBy(SettingsTokens.TitleMetaGap),
            ) {
                Text(
                    text = if (isError) "导入失败" else "提示",
                    color = SettingsTokens.Ink,
                    style = SettingsTokens.TypeRowTitle,
                    maxLines = 1,
                )
                Text(
                    text = text,
                    color = SettingsTokens.InkMuted,
                    style = SettingsTokens.TypeMeta,
                    modifier = Modifier
                        .heightIn(max = 120.dp)
                        .verticalScroll(scroll),
                )
                Text(
                    text = "确定键 · 知道了",
                    color = SettingsTokens.InkMuted,
                    style = SettingsTokens.TypeMeta,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 音源管理二级页：整页滚动铺开每张音源卡，不折叠、不藏在「展开」后面。
 * 每张卡是一个焦点目标，卡内自检 / 启用 / 删除三颗按钮各自可聚焦；
 * 返回键回设置主页（焦点由上层恢复到「音源管理」那一行）。
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun SourceManagerPage(
    sources: List<SourceInfo>,
    onToggle: (SourceInfo, Boolean) -> Unit,
    onRemove: (SourceInfo) -> Unit,
    onImportClick: () -> Unit,
    onPhoneImport: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SettingsTokens.SafeMargin)
            .padding(top = SettingsTokens.SafeMargin)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && event.key == Key.Back) {
                    onBack()
                    true
                } else {
                    false
                }
            },
    ) {
        Text(text = "音源管理", color = SettingsTokens.Ink, style = SettingsTokens.TypePageTitle, maxLines = 1)
        Spacer(modifier = Modifier.height(SettingsTokens.RowSpacing))
        Text(
            text = "已导入 ${sources.size} 个 · 启用 ${sources.count { it.enabled }} 个；" +
                "每张卡可聚焦，卡内按钮左右移动，返回键回设置。",
            color = SettingsTokens.InkMuted,
            style = SettingsTokens.TypeMeta,
        )
        Spacer(modifier = Modifier.height(SettingsTokens.BlockGap))
        Row(horizontalArrangement = Arrangement.spacedBy(SettingsTokens.RowSpacing)) {
            GlassButton(
                label = "从本地导入脚本",
                kind = GlassButtonKind.Primary,
                onClick = onImportClick,
            )
            GlassButton(label = "手机导入", onClick = onPhoneImport)
            Spacer(modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(SettingsTokens.BlockGap))
        if (sources.isEmpty()) {
            GlassListPlaceholder(
                text = "还没有已安装的音源，按上方按钮添加",
                modifier = Modifier.fillMaxWidth().height(120.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = SettingsTokens.FocusSlot),
                verticalArrangement = Arrangement.spacedBy(SettingsTokens.RowSpacing),
            ) {
                sources.forEach { info ->
                    SourceRow(
                        info = info,
                        onToggle = { enabled -> onToggle(info, enabled) },
                        onCheck = { },
                        onRemove = { onRemove(info) },
                    )
                }
            }
        }
    }
}

/**
 * 单张音源卡：卡本身可聚焦（确定键 = 启用 / 停用），卡内三颗动作按钮各自可聚焦。
 * 文案 18sp / 14sp，说明完整换行。
 */
@Composable
private fun SourceRow(
    info: SourceInfo,
    onToggle: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onRemove: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SettingsTokens.Radius)
    val bringIntoView = remember { BringIntoViewRequester() }

    LaunchedEffect(focused) {
        if (focused) runCatching { bringIntoView.bringIntoView() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SettingsTokens.FocusSlot)
            .focusIndicatorOuter(focused = focused, shape = shape, outerOffset = SettingsTokens.FocusRingOffset),
    ) {
        Surface(
            onClick = { onToggle(!info.enabled) },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .bringIntoViewRequester(bringIntoView)
                .semantics {
                    contentDescription = "${info.name}，v${info.version}，作者 ${info.author}，" +
                        (if (info.enabled) "已启用" else "已停用")
                },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = SettingsTokens.CardSurface,
                contentColor = SettingsTokens.Ink,
                focusedContainerColor = SettingsTokens.FocusedSurface,
                focusedContentColor = SettingsTokens.Ink,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SettingsTokens.CardPadding),
                verticalArrangement = Arrangement.spacedBy(SettingsTokens.RowSpacing),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = info.name,
                            color = SettingsTokens.Ink,
                            style = SettingsTokens.TypeRowTitle,
                        )
                        Spacer(modifier = Modifier.height(SettingsTokens.TitleMetaGap))
                        Text(
                            text = "v${info.version} · ${info.author}",
                            color = SettingsTokens.InkMuted,
                            style = SettingsTokens.TypeMeta,
                        )
                    }
                    Text(
                        text = if (info.enabled) "已启用" else "已停用",
                        color = if (info.enabled) SettingsTokens.Success else SettingsTokens.InkMuted,
                        style = SettingsTokens.TypeMeta,
                        maxLines = 1,
                    )
                }

                if (info.registeredSources.isNotEmpty()) {
                    Text(
                        text = "平台：${info.registeredSources.joinToString(" / ")}",
                        color = SettingsTokens.InkMuted,
                        style = SettingsTokens.TypeMeta,
                    )
                }

                info.checkResult?.let { result ->
                    Text(
                        text = if (result.ok) {
                            "自检：可用"
                        } else {
                            "自检：失败\n${result.errorMessage ?: "未知错误"}"
                        },
                        color = if (result.ok) SettingsTokens.Success else SettingsTokens.Danger,
                        style = SettingsTokens.TypeMeta,
                        modifier = Modifier
                            .heightIn(max = 120.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(SettingsTokens.RowSpacing)) {
                    GlassButton(label = "自检", onClick = onCheck)
                    GlassButton(label = if (info.enabled) "停用" else "启用", onClick = { onToggle(!info.enabled) })
                    GlassButton(label = "删除", onClick = onRemove)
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
 * 手机导入弹层：显示二维码（已带 token 的局域网网址）与提示。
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
    val shape = RoundedCornerShape(SettingsTokens.Radius)
    LaunchedEffect(overlayFocus) { runCatching { overlayFocus.requestFocus() } }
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
                .semantics { contentDescription = "手机导入音源弹层，按返回键关闭" },
            shape = shape,
            colors = androidx.tv.material3.SurfaceDefaults.colors(
                containerColor = SettingsTokens.CardSurface,
                contentColor = SettingsTokens.Ink,
            ),
        ) {
            Column(
                modifier = Modifier.padding(SettingsTokens.BlockGap),
                verticalArrangement = Arrangement.spacedBy(SettingsTokens.RowSpacing),
            ) {
                Text(text = "手机导入音源", style = SettingsTokens.TypeSection, color = SettingsTokens.Ink)
                if (info != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SettingsTokens.BlockGap)) {
                        Image(
                            bitmap = remember(info.url) { qrBitmap(info.url) }.asImageBitmap(),
                            contentDescription = "手机扫码打开导入页",
                            modifier = Modifier.heightIn(max = 240.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(SettingsTokens.TitleMetaGap)) {
                            Text(
                                text = "手机连同一 Wi-Fi，扫码或输入网址：",
                                style = SettingsTokens.TypeMeta,
                                color = SettingsTokens.Ink,
                            )
                            Text(text = info.url, style = SettingsTokens.TypeMeta, color = SettingsTokens.InkMuted)
                            Text(
                                text = "上传成功后本弹层自动关闭。按返回键关闭并停止服务。",
                                style = SettingsTokens.TypeMeta,
                                color = SettingsTokens.InkMuted,
                            )
                        }
                    }
                } else {
                    Text(
                        text = "正在启动导入服务…" + (errorText?.let { " 失败：$it" } ?: ""),
                        style = SettingsTokens.TypeMeta,
                        color = SettingsTokens.Ink,
                    )
                }
            }
        }
    }
}

// ===== 设置页数据项（纯 UI 参数类型，app 只说值） =====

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

