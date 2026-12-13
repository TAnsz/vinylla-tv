@file:OptIn(
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.vinylla.tv.feature.settings

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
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
import com.vinylla.tv.designsystem.focusIndicatorOuter
import com.vinylla.tv.source.SourceManager
import com.vinylla.tv.source.import.ImportServerInfo
import com.vinylla.tv.source.import.ImportServerState
import com.vinylla.tv.source.import.LocalImportServer
import com.vinylla.tv.source.model.SourceInfo
import kotlinx.coroutines.launch

/**
 * 设置页（按 Stitch `VINYLLA TV - 设置` 稿的结构还原，screen `6492f809afba4ba289e5e75f19a866ae`）：
 *
 * ```
 * 设置                                   ← 页面标题 20sp（稿 headline-lg 40px÷2）
 * ┌ 音乐平台        （solid #e8eeff 卡片，圆角 6dp，内边距 16dp）
 * │  [酷我][QQ音乐][酷狗][网易云][咪咕]  ← 药丸 chip 24dp，选中 primary 实心
 * └  说明 11sp
 * ┌ 音源管理
 * │  已导入 2 个音源 · 启用 2 个     [管理]
 * ┌ 音质与缓存
 * │  音质                        [自动][FLAC][320k][128k]
 * │  ─────────── 1px #c5c5d8 分隔线 ───────────
 * │  音频缓存     已用 312 MB · 上限 1 GB  [清理]
 * │  ...
 * ```
 *
 * 组间距 10dp（`gap-space-md`），组内行最小高 36dp（`min-h-[72px]`），行间 1px 分隔线。
 * 纯 UI：所有值从参数进，写操作只回调，本组件不读存储。
 *
 * 焦点：分组内每行（或每颗 chip）是一个焦点目标，↑↓ 跨行跨组；
 * 音源管理是独立二级页，返回后焦点回到进来时那一行。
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

    // 「音源管理」那一行自己的焦点请求器：外层入口焦点优先，返回二级页时回到它。
    val manageRowFocus = remember { FocusRequester() }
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

    // 入口焦点始终挂接（音源管理那一行），避免横幅占屏时初始焦点无处可挂。
    LaunchedEffect(entry) {
        runCatching { entry.requestFocus() }
    }

    // 二级页返回：焦点回到进来时那一行（音源管理），不留在空处。
    LaunchedEffect(showSourceManager) {
        if (!showSourceManager) runCatching { entry.requestFocus() }
    }
}

/**
 * 设置主页：页面标题「设置」20sp + 竖向分组卡片（组间距 10dp）。
 * 每张卡片 solid `#e8eeff`、圆角 6dp、内边距 16dp；组内行最小高 36dp、行间 1px 分隔线。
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
    val cacheLimitLabel = cacheLimitOptions.firstOrNull { it.bytes == cacheLimitBytes }?.label ?: "1 GB"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SettingsTokens.Margin)
            .padding(top = SettingsTokens.Margin)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && event.key == Key.Back &&
                    !cacheLimitPickerOpen && !updateState.dialogVisible
                ) {
                    onBack()
                    true
                } else {
                    false
                }
            },
    ) {
        // 页面标题：稿 headline-lg 40px÷2 = 20sp。
        Text(
            text = "设置",
            color = SettingsTokens.Ink,
            style = SettingsTokens.TypePageTitle,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(SettingsTokens.SpaceMd))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = SettingsTokens.ContentMaxWidth)
                .verticalScroll(rememberScrollState())
                // 上下各留焦点环槽位：首尾行的外偏环不被滚动容器裁切。
                .padding(vertical = SettingsTokens.FocusSlot),
            // 组间距：gap-space-md 20px ÷ 2 = 10dp。
            verticalArrangement = Arrangement.spacedBy(SettingsGroupGap),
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

            // ---- 音乐平台：5 颗药丸 chip + 说明 ----
            SettingsCard(title = "音乐平台") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceSm),
                ) {
                    PLATFORM_CHIPS.forEach { chip ->
                        SettingsChip(
                            label = chip.second,
                            selected = chip.first == platformId,
                            onClick = { onPlatformChange(chip.first) },
                        )
                    }
                }
                Text(
                    text = "切换后首页、歌单、排行榜按所选平台取数",
                    color = SettingsTokens.InkMuted,
                    style = SettingsTokens.TypeMeta,
                )
            }

            // ---- 音源管理：总览行 + 管理 chip（整行可聚焦，确定键进二级页）----
            SettingsCard(title = "音源管理") {
                SettingActionRow(
                    title = "已导入 $sourceCount 个音源 · 启用 $enabledSourceCount 个",
                    actionLabel = "管理",
                    focusRequester = manageRowFocus,
                    onClick = onManageSources,
                )
            }

            // ---- 音质与缓存：4 行，行间 1px 分隔线 ----
            SettingsCard(title = "音质与缓存") {
                SettingChipRow(
                    title = "音质",
                    options = QUALITY_OPTIONS,
                    selectedId = quality,
                    onSelect = onQualityChange,
                )
                SettingDivider()
                SettingActionRow(
                    title = "音频缓存",
                    meta = "已用 $audioCacheSizeText · 上限 $cacheLimitLabel",
                    actionLabel = "清理",
                    onClick = onClearAudioCache,
                )
                SettingDivider()
                SettingActionRow(
                    title = "缓存上限",
                    valueLabel = cacheLimitLabel,
                    onClick = { cacheLimitPickerOpen = true },
                )
                SettingDivider()
                SettingActionRow(
                    title = "取址缓存",
                    meta = addressCacheSummary,
                    actionLabel = "清空",
                    onClick = onClearAddressCache,
                )
            }

            // ---- 播放列表与收藏 ----
            SettingsCard(title = "播放列表与收藏") {
                SettingActionRow(
                    title = "我的收藏、临时播放列表与自建列表",
                    actionLabel = "打开",
                    onClick = onOpenLibrary,
                )
            }

            // ---- 关于：4 行（版本 / 音源与平台 / 检查更新 / 上次检查）----
            SettingsCard(title = "关于") {
                SettingStaticRow(title = "版本 $appVersionName（$appVersionCode）")
                SettingDivider()
                SettingStaticRow(title = "已导入音源 $sourceCount 个 · 可用平台 $availablePlatformCount 个")
                SettingDivider()
                SettingActionRow(
                    title = "检查更新",
                    actionLabel = if (updateState.checking) "检查中…" else "检查",
                    enabled = !updateState.checking,
                    onClick = onCheckUpdate,
                )
                if (updateState.availableVersion != null) {
                    SettingDivider()
                    SettingActionRow(
                        title = "发现新版本 ${updateState.availableVersion}",
                        actionLabel = "查看",
                        onClick = onShowUpdate,
                    )
                }
                SettingDivider()
                SettingStaticRow(
                    title = "上次检查：${lastCheckText ?: "从未检查"}",
                    metaStyle = true,
                )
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
                shape = RoundedCornerShape(SettingsTokens.RadiusCard),
                colors = androidx.tv.material3.SurfaceDefaults.colors(
                    containerColor = SettingsTokens.Container,
                    contentColor = SettingsTokens.Ink,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(SettingsTokens.SpaceLg),
                    verticalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceMd),
                ) {
                    Text(text = "缓存上限", color = SettingsTokens.Ink, style = SettingsTokens.TypeSection)
                    Row(horizontalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceSm)) {
                        cacheLimitOptions.forEach { option ->
                            SettingsChip(
                                label = option.label,
                                selected = option.bytes == cacheLimitBytes,
                                onClick = {
                                    onCacheLimitChange(option.bytes)
                                    cacheLimitPickerOpen = false
                                },
                                focusRequester = if (option == cacheLimitOptions.first()) pickerFocus else null,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 分组卡片：solid `#e8eeff`、圆角 6dp、内边距 16dp；
 * 组标题 16sp（稿 title-md 10sp → 按 TV 下限取 16sp），标题到内容 10dp。
 */
@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SettingsTokens.RadiusCard),
        colors = androidx.tv.material3.SurfaceDefaults.colors(
            containerColor = SettingsTokens.Container,
            contentColor = SettingsTokens.Ink,
        ),
    ) {
        Column(
            modifier = Modifier.padding(SettingsTokens.SpaceLg),
            verticalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceMd),
        ) {
            Text(text = title, color = SettingsTokens.Ink, style = SettingsTokens.TypeSection, maxLines = 1)
            content()
        }
    }
}

/** 组内行间分隔线：1px `#c5c5d8`（density 320 下 1px = 0.5dp）。 */
@Composable
private fun SettingDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SettingsTokens.DividerThickness)
            .background(SettingsTokens.OutlineVariant),
    )
}

/**
 * 可点的设置行：左「标题 14sp（+ 说明 11sp）」，右「动作 chip 或 值 + 箭头」。
 * 整行是一个焦点目标（确定键执行），行高最小 36dp；右侧 chip 只做视觉，不抢焦点。
 */
@Composable
private fun SettingActionRow(
    title: String,
    meta: String? = null,
    actionLabel: String? = null,
    valueLabel: String? = null,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SettingsTokens.RadiusControl)
    val bringIntoView = remember { BringIntoViewRequester() }
    val desc = buildString {
        append(title)
        if (!meta.isNullOrBlank()) append("，$meta")
        if (actionLabel != null) append("，$actionLabel")
        if (valueLabel != null) append("，$valueLabel")
    }

    LaunchedEffect(focused) {
        if (focused) runCatching { bringIntoView.bringIntoView() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SettingsTokens.FocusSlot)
            .focusIndicatorOuter(
                focused = focused,
                shape = shape,
                outerOffset = SettingsTokens.FocusRingOffset,
            ),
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
                .semantics { contentDescription = desc },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentColor = SettingsTokens.Ink,
                focusedContainerColor = SettingsTokens.ContainerHigh,
                focusedContentColor = SettingsTokens.Ink,
                disabledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                disabledContentColor = SettingsTokens.InkMuted,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = SettingsTokens.RowMinHeight)
                    .padding(
                        horizontal = SettingsTokens.SpaceSm,
                        vertical = SettingsTokens.SpaceXs,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SettingsTokens.Gutter),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = SettingsTokens.Ink,
                        style = SettingsTokens.TypeRowTitle,
                    )
                    if (!meta.isNullOrBlank()) {
                        Text(
                            text = meta,
                            color = SettingsTokens.InkMuted,
                            style = SettingsTokens.TypeMeta,
                        )
                    }
                }
                if (actionLabel != null) {
                    StaticChip(label = actionLabel, focused = focused, enabled = enabled)
                }
                if (valueLabel != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceXs),
                    ) {
                        Text(text = valueLabel, color = SettingsTokens.InkMuted, style = SettingsTokens.TypeBody)
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = SettingsTokens.InkMuted,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 纯展示行（无动作）：版本号、统计、上次检查等。不可聚焦。 */
@Composable
private fun SettingStaticRow(title: String, metaStyle: Boolean = false) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SettingsTokens.RowMinHeight)
            .padding(horizontal = SettingsTokens.SpaceSm, vertical = SettingsTokens.SpaceXs),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = title,
            color = if (metaStyle) SettingsTokens.InkMuted else SettingsTokens.Ink,
            style = if (metaStyle) SettingsTokens.TypeMeta else SettingsTokens.TypeRowTitle,
        )
    }
}

/** 一行可单选的 chip：「音质」这类——每颗 chip 是一个焦点目标，左右切换。 */
@Composable
private fun SettingChipRow(
    title: String,
    options: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SettingsTokens.RowMinHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SettingsTokens.Gutter),
    ) {
        Text(
            text = title,
            color = SettingsTokens.Ink,
            style = SettingsTokens.TypeRowTitle,
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceXs)) {
            options.forEach { (id, label) ->
                SettingsChip(
                    label = label,
                    selected = id == selectedId,
                    onClick = { onSelect(id) },
                )
            }
        }
    }
}

/**
 * 可聚焦 chip：药丸（rounded-full）、最小高 24dp、左右内边距 10dp、文字 12sp。
 * 选中态 primary 实心 + 反白；未选中 surface-container-high；焦点 ring 1dp + 外偏 1dp + 放大 1.04。
 */
@Composable
private fun SettingsChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(percent = 50)
    val desc = label

    Box(
        modifier = Modifier
            .padding(SettingsTokens.FocusSlot)
            .focusIndicatorOuter(
                focused = focused,
                shape = shape,
                outerOffset = SettingsTokens.FocusRingOffset,
                enabled = enabled,
            ),
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .defaultMinSize(minHeight = SettingsTokens.ChipMinHeight)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = desc },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (selected && enabled) SettingsTokens.Primary else SettingsTokens.ContainerHigh,
                contentColor = if (selected && enabled) SettingsTokens.OnPrimary else SettingsTokens.Ink,
                focusedContainerColor = if (selected && enabled) SettingsTokens.PrimaryContainer else SettingsTokens.ContainerLow,
                focusedContentColor = if (selected && enabled) SettingsTokens.OnPrimary else SettingsTokens.Ink,
                disabledContainerColor = SettingsTokens.ContainerLow,
                disabledContentColor = SettingsTokens.InkMuted,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        ) {
            Box(
                modifier = Modifier.padding(
                    horizontal = SettingsTokens.SpaceMd,
                    vertical = SettingsTokens.SpaceXs,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = label, style = SettingsTokens.TypeBody, maxLines = 1)
            }
        }
    }
}

/** 行内「动作」chip 的静态版本（视觉与可聚焦 chip 一致，但不抢焦点）。 */
@Composable
private fun StaticChip(label: String, focused: Boolean, enabled: Boolean) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = SettingsTokens.ChipMinHeight)
            .background(
                color = when {
                    !enabled -> SettingsTokens.ContainerLow
                    focused -> SettingsTokens.PrimaryContainer
                    else -> SettingsTokens.ContainerHigh
                },
                shape = shape,
            )
            .padding(horizontal = SettingsTokens.SpaceMd, vertical = SettingsTokens.SpaceXs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused && enabled) SettingsTokens.OnPrimary else SettingsTokens.Ink,
            style = SettingsTokens.TypeBody,
            maxLines = 1,
        )
    }
}

/**
 * 消息横幅：导入失败原文或导入成功提示。
 * 长文本限高 + 竖向滚动，12sp 完整换行；可聚焦，确定键 =「知道了」；
 * ↑↓ 在可滚动时先滚内容，滚到底才把焦点交出去。
 */
@Composable
private fun MessageBanner(
    text: String,
    isError: Boolean,
    focusRequester: FocusRequester,
    focused: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val shape = RoundedCornerShape(SettingsTokens.RadiusCard)
    val scroll = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SettingsTokens.FocusSlot)
            .focusIndicatorOuter(
                focused = focused,
                shape = shape,
                outerOffset = SettingsTokens.FocusRingOffset,
            ),
    ) {
        Surface(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { onFocusChanged(it.isFocused) }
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
                containerColor = if (isError) SettingsTokens.ContainerHigh else SettingsTokens.Container,
                contentColor = SettingsTokens.Ink,
                focusedContainerColor = SettingsTokens.ContainerHigh,
                focusedContentColor = SettingsTokens.Ink,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SettingsTokens.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceXs),
            ) {
                Text(
                    text = if (isError) "导入失败" else "提示",
                    color = if (isError) SettingsTokens.Danger else SettingsTokens.Ink,
                    style = SettingsTokens.TypeSection,
                    maxLines = 1,
                )
                Text(
                    text = text,
                    color = SettingsTokens.InkMuted,
                    style = SettingsTokens.TypeBody,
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
 * 音源管理二级页：整页滚动铺开每张音源卡（稿中无此页，沿用 lx 结构 + 本页 tokens）。
 * 每张卡是一个焦点目标，卡内自检 / 启用 / 删除三颗按钮各自可聚焦；返回键回设置主页。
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
            .padding(horizontal = SettingsTokens.Margin)
            .padding(top = SettingsTokens.Margin)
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
        Spacer(modifier = Modifier.height(SettingsTokens.SpaceMd))
        Text(
            text = "已导入 ${sources.size} 个 · 启用 ${sources.count { it.enabled }} 个；" +
                "每张卡可聚焦，卡内按钮左右移动，返回键回设置。",
            color = SettingsTokens.InkMuted,
            style = SettingsTokens.TypeMeta,
        )
        Spacer(modifier = Modifier.height(SettingsTokens.SpaceMd))
        Row(horizontalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceSm)) {
            GlassButton(
                label = "从本地导入脚本",
                kind = GlassButtonKind.Primary,
                onClick = onImportClick,
            )
            GlassButton(label = "手机导入", onClick = onPhoneImport)
            Spacer(modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(SettingsTokens.SpaceMd))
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
                verticalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceMd),
            ) {
                sources.forEach { info ->
                    SourceRow(
                        info = info,
                        onToggle = { enabled -> onToggle(info, enabled) },
                        onCheck = { },
                        onRemove = { onRemove(info) },
                    )
                    SourceDivider()
                }
            }
        }
    }
}

/** 卡间分隔线（与组内行一致：1px `#c5c5d8`）。 */
@Composable
private fun SourceDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SettingsTokens.DividerThickness)
            .background(SettingsTokens.OutlineVariant),
    )
}

/**
 * 单张音源卡：卡本身可聚焦（确定键 = 启用 / 停用），卡内三颗动作按钮各自可聚焦。
 * 文案 14sp / 11sp，说明完整换行。
 */
@Composable
private fun SourceRow(
    info: SourceInfo,
    onToggle: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onRemove: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SettingsTokens.RadiusCard)
    val bringIntoView = remember { BringIntoViewRequester() }

    LaunchedEffect(focused) {
        if (focused) runCatching { bringIntoView.bringIntoView() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SettingsTokens.FocusSlot)
            .focusIndicatorOuter(
                focused = focused,
                shape = shape,
                outerOffset = SettingsTokens.FocusRingOffset,
            ),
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
                containerColor = SettingsTokens.Container,
                contentColor = SettingsTokens.Ink,
                focusedContainerColor = SettingsTokens.ContainerHigh,
                focusedContentColor = SettingsTokens.Ink,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SettingsTokens.SpaceLg),
                verticalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceSm),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = info.name,
                            color = SettingsTokens.Ink,
                            style = SettingsTokens.TypeRowTitle,
                        )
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

                Row(horizontalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceSm)) {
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
 */
@Composable
private fun PhoneImportOverlay(
    info: ImportServerInfo?,
    errorText: String?,
    onDismiss: () -> Unit,
) {
    val overlayFocus = remember { FocusRequester() }
    val shape = RoundedCornerShape(SettingsTokens.RadiusCard)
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
                containerColor = SettingsTokens.Container,
                contentColor = SettingsTokens.Ink,
            ),
        ) {
            Column(
                modifier = Modifier.padding(SettingsTokens.SpaceLg),
                verticalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceMd),
            ) {
                Text(text = "手机导入音源", style = SettingsTokens.TypeSection, color = SettingsTokens.Ink)
                if (info != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceLg)) {
                        Image(
                            bitmap = remember(info.url) { qrBitmap(info.url) }.asImageBitmap(),
                            contentDescription = "手机扫码打开导入页",
                            modifier = Modifier.heightIn(max = 240.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(SettingsTokens.SpaceXs)) {
                            Text(
                                text = "手机连同一 Wi-Fi，扫码或输入网址：",
                                style = SettingsTokens.TypeBody,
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
                        style = SettingsTokens.TypeBody,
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

/** 音乐平台 chip（id → 显示名），与 designsystem/app 的平台集合一致。 */
private val PLATFORM_CHIPS = listOf(
    "kw" to "酷我",
    "tx" to "QQ音乐",
    "kg" to "酷狗",
    "wy" to "网易云",
    "mg" to "咪咕",
)

/** 音质档位选项。 */
private val QUALITY_OPTIONS = listOf(
    "auto" to "自动",
    "flac" to "FLAC",
    "320k" to "320k",
    "128k" to "128k",
)
