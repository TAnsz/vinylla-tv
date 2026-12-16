@file:OptIn(
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.vinylla.tv.feature.settings

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.EntryAnchor
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassButtonKind
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassOverlay
import com.vinylla.tv.designsystem.vinyllaFocusBorder
import com.vinylla.tv.designsystem.FocusKey
import com.vinylla.tv.designsystem.FocusRegistry
import com.vinylla.tv.designsystem.FocusRingStyle
import com.vinylla.tv.designsystem.rememberFocusRegistry
import com.vinylla.tv.designsystem.vinyllaFocusScale
import com.vinylla.tv.source.SourceManager
import com.vinylla.tv.source.import.ImportServerInfo
import com.vinylla.tv.source.import.ImportServerState
import com.vinylla.tv.source.import.LocalImportServer
import com.vinylla.tv.source.model.SourceInfo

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
    /** 锚点获得焦点时回调（容器清 pendingEnterContent；本页无 EntryAnchor 时忽略）。 */
    onAnchored: () -> Unit = {},
    /** 转交判据：只有容器显式进入内容（→/确定）时锚点才转交首项（契约第 1 条）。 */
    canEnterContent: () -> Boolean = { true },
    /** Bug1 兜底：锚点不该拿焦点却拿了 → 容器把焦点还回 rail。 */
    onRejectTransfer: () -> Unit = {},
    onBack: () -> Unit = {},
    platformId: String = "kw",
    onPlatformChange: (String) -> Unit = {},
    /** 平台清单（id → 显示名）：由 app 传真实平台表；不传时用内置五平台（向后兼容）。 */
    platformOptions: List<Pair<String, String>> = PLATFORM_CHIPS,
    onOpenLibrary: () -> Unit = {},
    quality: String = "auto",
    onQualityChange: (String) -> Unit = {},
    /** 焦点环样式（两版切换）：默认 OUTER（外环，按新设计稿）。由 app 层持久化并传值进来。 */
    focusRingStyle: FocusRingStyle = FocusRingStyle.OUTER,
    onFocusRingStyleChange: (FocusRingStyle) -> Unit = {},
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

    // 契约 v1 §2：本页唯一一张焦点注册表；页面控件一律经它取 requester，不再各自 remember。
    val focusRegistry = rememberFocusRegistry("settings")
    // 二级页返回时的焦点落点：「音源管理」那一行。
    val manageRowFocus = remember { focusRegistry.newRequester(FocusKey.of("settings", "rows", 0)) }
    // 本页首焦点：「音乐平台」第一颗 chip（rail → 内容区 的落点）。
    // 以前首焦点挂在「音源管理」行上，进场时 bringIntoView 把首屏滚到中间，
    // 真机上第一张卡「音乐平台」被裁掉一半——这就是那处裁切的根因。
    val firstChipFocus = remember { focusRegistry.newRequester(FocusKey.of("settings", "chips", 0)) }
    // 二级页「手机导入」按钮：弹层关闭后焦点回到它。
    val phoneImportButtonFocus = remember { focusRegistry.newRequester(FocusKey.of("settings", "tools", 0)) }
    // 音源页固定锚点（「从本地导入脚本」按钮）：删掉音源后触发按钮随卡片消失，焦点落到这里。
    val sourcePageAnchorFocus = remember { focusRegistry.newRequester(FocusKey.of("settings", "anchor", 0)) }
    val bannerFocus = remember { focusRegistry.newRequester(FocusKey.of("settings", "banner", 0)) }
    // 二级页开关：true = 显示音源管理整页（返回键回设置主页）。
    var showSourceManager by remember { mutableStateOf(false) }
    // 待确认删除的音源：非空 = 危险操作确认弹层打开。触发按钮的 requester 一起存下，取消后归还给它。
    var pendingRemove by remember { mutableStateOf<SourceInfo?>(null) }
    var pendingRemoveFocus by remember { mutableStateOf<FocusRequester?>(null) }

    DeviceScaleBox(modifier = modifier.fillMaxSize().background(GlassTokens.Canvas)) {
        // 进内容锚点（trampoline）：常驻 1dp 透明，承接容器 contentFocus 请求；
        // 拿到焦点后转交首 chip 并回调 onAnchored 清容器 pendingEnterContent。
        // （与首页/榜单同机制；此前本页无锚点，→ 进内容被 rail 焦点竞争吞掉。）
        val anchorEntry = entryFocus ?: firstChipFocus
        EntryAnchor(
            entryFocus = anchorEntry,
            firstItemFocus = firstChipFocus,
            readyKey = showSourceManager,
            onAnchored = onAnchored,
            canTransfer = canEnterContent,
            onRejectTransfer = onRejectTransfer,
        )
        if (showSourceManager) {
            SourceManagerPage(
                sources = sources,
                onToggle = { info, enabled ->
                    scope.launch { sourceManager.setEnabled(info.id, enabled) }
                },
                onRemoveRequest = { info, triggerFocus ->
                    pendingRemove = info
                    pendingRemoveFocus = triggerFocus
                },
                onImportClick = {
                    importLauncher.launch(arrayOf("text/*", "application/javascript", "*/*"))
                },
                onPhoneImport = { openPhoneImport() },
                phoneImportFocus = phoneImportButtonFocus,
                importButtonFocus = sourcePageAnchorFocus,
                onBack = { showSourceManager = false },
            )
        } else {
            SettingsGroupsPage(
                platformId = platformId,
                onPlatformChange = onPlatformChange,
                platformOptions = platformOptions,
                sourceCount = sources.size,
                enabledSourceCount = sources.count { it.enabled },
            quality = quality,
            onQualityChange = onQualityChange,
            focusRingStyle = focusRingStyle,
            onFocusRingStyleChange = onFocusRingStyleChange,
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
                manageRowFocus = manageRowFocus,
                focusRegistry = focusRegistry,
                firstChipFocus = firstChipFocus,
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
            PhoneImportOverlay(
                info = serverInfo,
                errorText = serverError,
                onDismiss = closePhoneImport,
                restoreFocus = phoneImportButtonFocus,
            )
        }

        // 删除音源：不可撤销，二次确认；默认焦点在「取消」。
        pendingRemove?.let { info ->
            ConfirmDialog(
                title = "删除这个音源？",
                body = "删除后该音源的脚本与配置会被移除，需要重新导入才能恢复。此操作不可撤销。",
                confirmLabel = "删除",
                confirmTone = ConfirmButtonTone.Danger,
                onConfirm = {
                    scope.launch { sourceManager.remove(info.id) }
                    pendingRemove = null
                },
                onDismiss = { pendingRemove = null },
                restoreFocus = pendingRemoveFocus,
                // 确认后那一行连同触发按钮一起消失，焦点落音源页固定锚点。
                confirmFocusAfter = sourcePageAnchorFocus,
            )
        }
    }

    // 二级页返回：焦点回到进来时那一行（音源管理），不留在空处。
    // 只在「去过二级页再回来」时归还——首次组合时不要抢本页首焦点。
    var sourceManagerVisited by remember { mutableStateOf(false) }
    LaunchedEffect(showSourceManager) {
        if (showSourceManager) {
            sourceManagerVisited = true
        } else if (sourceManagerVisited) {
            runCatching { manageRowFocus.requestFocus() }
        }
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
    platformOptions: List<Pair<String, String>>,
    sourceCount: Int,
    enabledSourceCount: Int,
    quality: String,
    onQualityChange: (String) -> Unit,
    focusRingStyle: FocusRingStyle,
    onFocusRingStyleChange: (FocusRingStyle) -> Unit,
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
    /** 本页焦点注册表（契约 §2）：组内行 / 横幅的 requester 全部从它派生。 */
    focusRegistry: FocusRegistry,
    /** 本页首焦点：第一颗平台 chip。 */
    firstChipFocus: FocusRequester,
    bannerText: String?,
    bannerIsError: Boolean,
    bannerFocused: Boolean,
    bannerFocus: FocusRequester,
    onBannerFocusChange: (Boolean) -> Unit,
    onDismissBanner: () -> Unit,
    onBack: () -> Unit,
) {
    var cacheLimitPickerOpen by remember { mutableStateOf(false) }
    // 两处清理动作的二次确认（稿：危险操作确认弹层的清淡版，主按钮走主色而非 error 色）。
    var audioCacheConfirmOpen by remember { mutableStateOf(false) }
    var addressCacheConfirmOpen by remember { mutableStateOf(false) }
    // 弹层占用状态（纯逻辑）：任一弹层开着时返回键先关弹层、行点击不接力。
    val overlays = SettingsOverlayState(
        cacheLimitPicker = cacheLimitPickerOpen,
        audioCacheConfirm = audioCacheConfirmOpen,
        addressCacheConfirm = addressCacheConfirmOpen,
        updateDialog = updateState.dialogVisible,
    )
    val cacheLimitLabel = cacheLimitOptions.firstOrNull { it.bytes == cacheLimitBytes }?.label ?: "1 GB"
    // 弹层关闭后焦点归还「缓存上限」行；更新弹层关闭后归还「检查更新」行。
    val cacheLimitRowFocus = remember { focusRegistry.newRequester(FocusKey.of("settings", "rows", 1)) }
    val checkUpdateFocus = remember { focusRegistry.newRequester(FocusKey.of("settings", "rows", 2)) }
    // 清理 / 清空两行：确认弹层的焦点落点（取消与确认都回这一行）。
    val audioCacheRowFocus = remember { focusRegistry.newRequester(FocusKey.of("settings", "rows", 3)) }
    val addressCacheRowFocus = remember { focusRegistry.newRequester(FocusKey.of("settings", "rows", 4)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = GlassTokens.SafeMargin)
            .padding(top = GlassTokens.SafeMargin)
            // 四边安全边：左/右/上/下都是 24dp（稿 px-margin / py-margin = 48px）。
            .padding(bottom = GlassTokens.SafeMargin)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && event.key == Key.Back && !overlays.anyOpen) {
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
            color = GlassTokens.Ink,
            style = GlassTokens.TypeTitle,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(GlassTokens.SpaceM))

        // 契约 §5：滚动目标由行号算（[settingsScrollTarget]），用 LazyColumn + scrollToItem，
        // 不再用 BringIntoViewRequester（Aerial 实测 Android 9 上会抖/无效）。
        val listState = rememberLazyListState()
        val scrollScope = rememberCoroutineScope()
        val onRowFocused: (Int) -> Unit = { row ->
            scrollScope.launch {
                runCatching {
                    listState.animateScrollToItem(
                        settingsScrollTarget(row, bannerVisible = bannerText != null),
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                // 限宽必须写在 fill 之前：`fillMaxSize()` 会先把宽度钉成父约束的上限，
                // 之后内层的 `widthIn(max = …)` 再也缩不回来（真机实测卡片铺到 1550px=775dp，
                // 稿是 max-w 1120px = 560dp）。
                .widthIn(max = SettingsContentMaxWidth)
                .fillMaxHeight(),
            state = listState,
            // 上留焦点环槽位；下留安全边 + 常驻播放条高度，最后一行不被底条压住。
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = GlassTokens.SpaceXs,
                bottom = GlassTokens.SafeMargin + SettingsListBottomInset,
            ),
            // 组间距：稿 gap-space-md 20px ÷ 2 = 10dp（无 10dp 档，取最近的 SpaceM 6dp）。
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            if (bannerText != null) {
                item(key = "banner") {
                    MessageBanner(
                        text = bannerText,
                        isError = bannerIsError,
                        focusRequester = bannerFocus,
                        focused = bannerFocused,
                        onFocusChanged = onBannerFocusChange,
                        onDismiss = onDismissBanner,
                    )
                }
            }

            // ---- 音乐平台：5 颗药丸 chip + 说明 ----
            item(key = "card-music") {
                SettingsCard(title = "音乐平台") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                    ) {
                        platformOptions.forEachIndexed { index, chip ->
                            SettingsChip(
                                label = chip.second,
                                selected = chip.first == platformId,
                                onClick = { onPlatformChange(chip.first) },
                                // 进场焦点落在本页首焦点「音乐平台首行」的第一颗 chip 上
                                // （rail → 内容区 的落点；也避免进场时把首屏滚到中间）。
                                focusRequester = if (index == 0) firstChipFocus else null,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
                    Text(
                        text = "切换后首页、歌单、排行榜按所选平台取数",
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeCaption,
                    )
                }
            }

            // ---- 音源管理：总览行 + 管理 chip（整行可聚焦，确定键进二级页）----
            item(key = "card-sources") {
                SettingsCard(title = "音源管理") {
                    SettingActionRow(
                        title = "已导入 $sourceCount 个音源 · 启用 $enabledSourceCount 个",
                        rowIndex = 0,
                        onRowFocused = onRowFocused,
                        actionLabel = "管理",
                        focusRequester = manageRowFocus,
                        onClick = onManageSources,
                    )
                }
            }

            // ---- 音质与缓存：4 行，行间 1px 分隔线 ----
            item(key = "card-quality") {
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
                        rowIndex = 3,
                        onRowFocused = onRowFocused,
                        meta = "已用 $audioCacheSizeText · 上限 $cacheLimitLabel",
                        actionLabel = "清理",
                        focusRequester = audioCacheRowFocus,
                        onClick = { audioCacheConfirmOpen = true },
                    )
                    SettingDivider()
                    SettingActionRow(
                        title = "缓存上限",
                        rowIndex = 1,
                        onRowFocused = onRowFocused,
                        valueLabel = cacheLimitLabel,
                        focusRequester = cacheLimitRowFocus,
                        onClick = { cacheLimitPickerOpen = true },
                    )
                    SettingDivider()
                    SettingActionRow(
                        title = "取址缓存",
                        rowIndex = 4,
                        onRowFocused = onRowFocused,
                        meta = addressCacheSummary,
                        actionLabel = "清空",
                        focusRequester = addressCacheRowFocus,
                        onClick = { addressCacheConfirmOpen = true },
                    )
                }
            }

            // ---- 播放列表与收藏 ----
            item(key = "card-library") {
                SettingsCard(title = "播放列表与收藏") {
                    SettingActionRow(
                        title = "我的收藏、临时播放列表与自建列表",
                        actionLabel = "打开",
                        onClick = onOpenLibrary,
                    )
                }
            }

            // ---- 外观：焦点环两版切换（外环 / 内描边，所选样式由 LocalFocusRingStyle 全站消费）----
            item(key = "card-appearance") {
                SettingsCard(title = "外观") {
                    SettingChipRow(
                        title = "焦点环",
                        options = FOCUS_RING_OPTIONS.map { it.first.name to it.second },
                        selectedId = focusRingStyle.name,
                        onSelect = { id ->
                            FOCUS_RING_OPTIONS.firstOrNull { it.first.name == id }
                                ?.let { onFocusRingStyleChange(it.first) }
                        },
                    )
                }
            }

            // ---- 关于：4 行（版本 / 音源与平台 / 检查更新 / 上次检查）----
            item(key = "card-about") {
                SettingsCard(title = "关于") {
                    SettingStaticRow(title = "版本 $appVersionName（$appVersionCode）")
                    SettingDivider()
                    SettingStaticRow(title = "已导入音源 $sourceCount 个 · 可用平台 $availablePlatformCount 个")
                    SettingDivider()
                    SettingActionRow(
                        title = "检查更新",
                        rowIndex = 2,
                        onRowFocused = onRowFocused,
                        actionLabel = if (updateState.checking) "检查中…" else "检查",
                        focusRequester = checkUpdateFocus,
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
            restoreFocus = checkUpdateFocus,
        )
    }

    if (cacheLimitPickerOpen) {
        val pickerFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { pickerFocus.requestFocus() } }
        GlassOverlay(
            visible = true,
            onDismiss = { cacheLimitPickerOpen = false },
            restoreFocus = cacheLimitRowFocus,
        ) {
            Surface(
                modifier = Modifier.padding(GlassTokens.SafeMargin).widthIn(max = 360.dp),
                shape = RoundedCornerShape(GlassTokens.RadiusCard),
                colors = androidx.tv.material3.SurfaceDefaults.colors(
                    containerColor = GlassTokens.SurfaceL2,
                    contentColor = GlassTokens.Ink,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(GlassTokens.SpaceL),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                ) {
                    Text(text = "缓存上限", color = GlassTokens.Ink, style = GlassTokens.TypeSection)
                    Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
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

    // 清理动作的二次确认：主按钮走主色（可恢复的操作，不用危险色）。
    if (audioCacheConfirmOpen) {
        ConfirmDialog(
            title = "清理音频缓存？",
            body = "已缓存的音频会被清空，下次播放需要重新下载。",
            confirmLabel = "清理",
            confirmTone = ConfirmButtonTone.Primary,
            onConfirm = {
                onClearAudioCache()
                audioCacheConfirmOpen = false
            },
            onDismiss = { audioCacheConfirmOpen = false },
            restoreFocus = audioCacheRowFocus,
        )
    }

    if (addressCacheConfirmOpen) {
        ConfirmDialog(
            title = "清空取址缓存？",
            body = "清空后下次播放会重新获取播放地址，可能需要几秒。",
            confirmLabel = "清空",
            confirmTone = ConfirmButtonTone.Primary,
            onConfirm = {
                onClearAddressCache()
                addressCacheConfirmOpen = false
            },
            onDismiss = { addressCacheConfirmOpen = false },
            restoreFocus = addressCacheRowFocus,
        )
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
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        colors = androidx.tv.material3.SurfaceDefaults.colors(
            containerColor = GlassTokens.SurfaceL2,
            contentColor = GlassTokens.Ink,
        ),
    ) {
        Column(
            modifier = Modifier.padding(GlassTokens.SpaceL),
        ) {
            Text(text = title, color = GlassTokens.Ink, style = GlassTokens.TypeSection, maxLines = 1)
            Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
            // 组内子项之间**不再**加统一间距：稿是「行 / 1px 分隔线 / 行」紧邻，
            // 之前用 spacedBy(SpaceM) 会在分隔线上下各塞 6dp（真机实测行底 714 → 线 726）。
            Column { content() }
        }
    }
}

/** 组内行间分隔线：1px `#c5c5d8`（density 320 下 1px = 0.5dp）。 */
@Composable
private fun SettingDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SettingsDividerThickness)
            .background(GlassTokens.StrokeColor),
    )
}

/**
 * 焦点缩放已统一到 designsystem 的 [com.vinylla.tv.designsystem.vinyllaFocusScale]
 * （契约 §7 唯一一套：1.04 + spring(1f,520f)），本页不再保留私有 1.01/1.04 分档。
 */

/**
 * 可点控件的统一写法（契约 v1 §3 + 真机缺陷兜底，本页全部遵循）：
 * **非可点 `Surface`（只画底）+ `VinyllaPressable`**（壳：[PressableSurface]），
 * 不要用 `Surface(onClick = …)`，也不再用 `Modifier.clickable`（按下即触发、无按压起点校验）。
 *
 * 原因（库字节码级证据）：tv-material3 1.0.0 的可点 Surface 只实现遥控器路径——
 * `SurfaceKt.tvClickable` = `handleDPadEnter(…).focusable(interactionSource).semantics{…}`，
 * 而 `SurfaceKt` / `SurfaceGlowKt` / `SurfaceBorderKt` 里 `pointerInput`、
 * `ClickableKt.clickable` / `detectTapGestures` 的引用数都是 0，
 * 即真机上 **tap 完全不响应**（uiautomator 里 clickable=true 只是 semantics 合成）。
 * `Modifier.clickable` 是 foundation 那条链，触摸与确定键都通。
 *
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
    /** 本行在设置页的稳定行号（见 [settingsRowCardIndex]）；-1 = 不参与滚动定位。 */
    rowIndex: Int = -1,
    /** 行获得焦点时上报行号：由页面按 [settingsScrollTarget] 滚到对应卡。 */
    onRowFocused: ((Int) -> Unit)? = null,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassTokens.RadiusChip)
    val desc = buildString {
        append(title)
        if (!meta.isNullOrBlank()) append("，$meta")
        if (actionLabel != null) append("，$actionLabel")
        if (valueLabel != null) append("，$valueLabel")
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(GlassTokens.SpaceXs),
    ) {
        // 契约 §3：确定键走 VinyllaPressable（KeyUp + 按压起点），环/缩放由壳统一叠。
        PressableSurface(
            onClick = onClick,
            shape = shape,
            focused = focused,
            onFocusedChange = {
                focused = it
                // 契约 §5：焦点行上报 → 页面按 settingsScrollTarget 滚到对应卡。
                if (it && rowIndex >= 0) onRowFocused?.invoke(rowIndex)
            },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = SettingsRowMinHeight),
            enabled = enabled,
            focusRequester = focusRequester,
            label = desc,
            colors = SurfaceDefaults.colors(
                containerColor = if (enabled && focused) GlassTokens.SurfaceL3 else Color.Transparent,
                contentColor = if (enabled) GlassTokens.Ink else GlassTokens.InkMuted,
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = SettingsRowMinHeight)
                    .padding(
                        horizontal = GlassTokens.SpaceM,
                        vertical = GlassTokens.SpaceXs,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = GlassTokens.Ink,
                        style = GlassTokens.TypeRow,
                    )
                    if (!meta.isNullOrBlank()) {
                        Text(
                            text = meta,
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeCaption,
                        )
                    }
                }
                if (actionLabel != null) {
                    StaticChip(label = actionLabel, enabled = enabled)
                }
                if (valueLabel != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
                    ) {
                        Text(text = valueLabel, color = GlassTokens.InkMuted, style = GlassTokens.TypeBody)
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = GlassTokens.InkMuted,
                            modifier = Modifier.size(GlassTokens.IconSm),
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
            .defaultMinSize(minHeight = SettingsRowMinHeight)
            .padding(horizontal = GlassTokens.SpaceM, vertical = GlassTokens.SpaceXs),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = title,
            color = if (metaStyle) GlassTokens.InkMuted else GlassTokens.Ink,
            style = if (metaStyle) GlassTokens.TypeCaption else GlassTokens.TypeRow,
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
            .defaultMinSize(minHeight = SettingsRowMinHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        Text(
            text = title,
            color = GlassTokens.Ink,
            style = GlassTokens.TypeRow,
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs)) {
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
            .padding(GlassTokens.SpaceXs),
    ) {
        // 契约 §3：确定键走 VinyllaPressable（KeyUp + 按压起点），环/缩放由壳统一叠。
        PressableSurface(
            onClick = onClick,
            shape = shape,
            focused = focused,
            onFocusedChange = { focused = it },
            modifier = Modifier
                .defaultMinSize(minHeight = SettingsChipMinHeight),
            enabled = enabled,
            focusRequester = focusRequester,
            label = desc,
            colors = SurfaceDefaults.colors(
                // 契约 v2：**焦点不改变填充色**（焦点只由外环表达），
                // 主色实心只留给「选中态」——焦点时再升一档 PrimaryEnd 会被误读成另一个选中值。
                containerColor = when {
                    !enabled -> GlassTokens.SurfaceL1
                    selected -> GlassTokens.PrimaryStart
                    else -> GlassTokens.SurfaceL2
                },
                // 反色配对：主色实底（选中）→ on-primary 白字；浅底 → 墨色；禁用 → 次色。
                contentColor = when {
                    !enabled -> GlassTokens.InkMuted
                    selected -> GlassTokens.OnPrimary
                    else -> GlassTokens.Ink
                },
            ),
        ) {
            Box(
                modifier = Modifier.padding(
                    horizontal = GlassTokens.SpaceM,
                    vertical = GlassTokens.SpaceXs,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = label, style = GlassTokens.TypeBody, maxLines = 1)
            }
        }
    }
}

/**
 * 行内「动作」chip 的静态版本（不抢焦点，整行是焦点目标）。
 *
 * 契约 v2：这类动作按钮一律**次级样式**——底 `#dfe8ff`、墨色字、1dp `#c5c5d8` 描边；
 * **焦点不再把它染成主色实心**（旧实现 `focused -> PrimaryEnd` 正是用户说的
 * 「按钮到处都是蓝色，跟选中分不清」）。焦点由整行的外环表达。
 */
@Composable
private fun StaticChip(label: String, enabled: Boolean) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = SettingsChipMinHeight)
            .background(if (enabled) GlassTokens.SurfaceL3 else GlassTokens.SurfaceL1, shape)
            .border(BorderStroke(GlassTokens.StrokeWidth, GlassTokens.StrokeColor), shape)
            .padding(horizontal = GlassTokens.SpaceM, vertical = GlassTokens.SpaceXs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (enabled) GlassTokens.Ink else GlassTokens.InkMuted,
            style = GlassTokens.TypeBody,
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
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)
    val scroll = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(GlassTokens.SpaceXs),
    ) {
        // 契约 §3：确定键走 VinyllaPressable；↑↓ 的「先滚长文本、滚不动再放焦点」原语义
        // 用它的 onKey 前置钩子整体搬过来（返回 true 消费、false 放行，行为与原来一致）。
        PressableSurface(
            onClick = onDismiss,
            shape = shape,
            focused = focused,
            onFocusedChange = onFocusChanged,
            modifier = Modifier
                .fillMaxWidth(),
            focusRequester = focusRequester,
            label = (if (isError) "导入失败，" else "提示，") + text,
            onKey = { event ->
                // ↓/↑ 先把长文本滚到底，滚不动了再让焦点走——否则长报错根本看不到最后一行。
                // 规则走纯函数 [bannerKeyAction]（单测覆盖），语义与原来的 onPreviewKeyEvent 一致。
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (
                        bannerKeyAction(
                            down = event.key == Key.DirectionDown,
                            up = event.key == Key.DirectionUp,
                            atBottom = scroll.value >= scroll.maxValue,
                            atTop = scroll.value <= 0,
                        )
                    ) {
                        BannerKeyAction.ScrollDown -> {
                            scroll.dispatchRawDelta(60f * 3)
                            true
                        }

                        BannerKeyAction.ScrollUp -> {
                            scroll.dispatchRawDelta(-60f * 3)
                            true
                        }

                        BannerKeyAction.Pass -> false
                    }
                }
            },
            colors = SurfaceDefaults.colors(
                containerColor = if (isError || focused) GlassTokens.SurfaceL3 else GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(GlassTokens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
            ) {
                Text(
                    text = if (isError) "导入失败" else "提示",
                    color = if (isError) GlassTokens.Danger else GlassTokens.Ink,
                    style = GlassTokens.TypeSection,
                    maxLines = 1,
                )
                Text(
                    text = text,
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeBody,
                    modifier = Modifier
                        .heightIn(max = 120.dp)
                        .verticalScroll(scroll),
                )
                Text(
                    text = "确定键 · 知道了",
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeCaption,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * 音源管理二级页：整页滚动铺开每张音源卡（稿中无此页，沿用 lx 结构 + 本页 tokens）。
 * 每张卡是一个焦点目标，卡内自检 / 启用 / 删除三颗按钮各自可聚焦；返回键回设置主页。
 * 「删除」不可撤销，经 [ConfirmDialog] 二次确认（默认焦点在取消），确认后才回调上层。
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun SourceManagerPage(
    sources: List<SourceInfo>,
    onToggle: (SourceInfo, Boolean) -> Unit,
    /** 删除请求：带上触发按钮的 requester，确认弹层取消后焦点要回到它。 */
    onRemoveRequest: (SourceInfo, FocusRequester) -> Unit,
    onImportClick: () -> Unit,
    onPhoneImport: () -> Unit,
    phoneImportFocus: FocusRequester,
    /** 页面固定锚点：删掉一张卡后，焦点落这里而不是留在空处。 */
    importButtonFocus: FocusRequester,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = GlassTokens.SafeMargin)
            .padding(top = GlassTokens.SafeMargin)
            .padding(bottom = GlassTokens.SafeMargin)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && event.key == Key.Back) {
                    onBack()
                    true
                } else {
                    false
                }
            },
    ) {
        Text(text = "音源管理", color = GlassTokens.Ink, style = GlassTokens.TypeTitle, maxLines = 1)
        Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
        Text(
            text = "已导入 ${sources.size} 个 · 启用 ${sources.count { it.enabled }} 个；" +
                "每张卡可聚焦，卡内按钮左右移动，返回键回设置。",
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeCaption,
        )
        Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
        Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
            GlassButton(
                label = "从本地导入脚本",
                // 契约 v2：primary 实心只留给「唯一主行动（播放/hero）、选中态、危险操作」；
                // 音源页的导入按钮不在此列，改次级（底 #dfe8ff + 墨色字 + 描边），焦点靠外环。
                onClick = onImportClick,
                focusRequester = importButtonFocus,
            )
            GlassButton(
                label = "手机导入",
                onClick = onPhoneImport,
                focusRequester = phoneImportFocus,
            )
            Spacer(modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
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
                    .padding(vertical = GlassTokens.SpaceXs),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                sources.forEach { info ->
                    SourceRow(
                        info = info,
                        onToggle = { enabled -> onToggle(info, enabled) },
                        onCheck = { },
                        onRemove = { triggerFocus -> onRemoveRequest(info, triggerFocus) },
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
            .height(SettingsDividerThickness)
            .background(GlassTokens.StrokeColor),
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
    /** 删除按钮点击：把自己按钮的 requester 交给上层，供确认弹层取消后归还焦点。 */
    onRemove: (FocusRequester) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val removeButtonFocus = remember { FocusRequester() }
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(GlassTokens.SpaceXs),
    ) {
        // 契约 §3：整卡是焦点目标，确定键走 VinyllaPressable（松键才切启停）。
        PressableSurface(
            onClick = { onToggle(!info.enabled) },
            shape = shape,
            focused = focused,
            onFocusedChange = { focused = it },
            modifier = Modifier
                .fillMaxWidth(),
            label = "${info.name}，v${info.version}，作者 ${info.author}，" +
                (if (info.enabled) "已启用" else "已停用"),
            colors = SurfaceDefaults.colors(
                containerColor = if (focused) GlassTokens.SurfaceL3 else GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(GlassTokens.SpaceL),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = info.name,
                            color = GlassTokens.Ink,
                            style = GlassTokens.TypeRow,
                        )
                        Text(
                            text = "v${info.version} · ${info.author}",
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeCaption,
                        )
                    }
                    Text(
                        text = if (info.enabled) "已启用" else "已停用",
                        color = if (info.enabled) GlassTokens.Success else GlassTokens.InkMuted,
                        style = GlassTokens.TypeCaption,
                        maxLines = 1,
                    )
                }

                if (info.registeredSources.isNotEmpty()) {
                    Text(
                        text = "平台：${info.registeredSources.joinToString(" / ")}",
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeCaption,
                    )
                }

                info.checkResult?.let { result ->
                    Text(
                        text = if (result.ok) {
                            "自检：可用"
                        } else {
                            "自检：失败\n${result.errorMessage ?: "未知错误"}"
                        },
                        color = if (result.ok) GlassTokens.Success else GlassTokens.Danger,
                        style = GlassTokens.TypeCaption,
                        modifier = Modifier
                            .heightIn(max = 120.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                    GlassButton(label = "自检", onClick = onCheck)
                    GlassButton(label = if (info.enabled) "停用" else "启用", onClick = { onToggle(!info.enabled) })
                    GlassButton(
                        label = "删除",
                        onClick = { onRemove(removeButtonFocus) },
                        focusRequester = removeButtonFocus,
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
 * 手机导入弹层：显示二维码（已带 token 的局域网网址）与提示。
 * 手机上传成功由列表数量判定（见上），弹层随即自动收起；返回键 = 关闭并停止服务。
 */
@Composable
private fun PhoneImportOverlay(
    info: ImportServerInfo?,
    errorText: String?,
    onDismiss: () -> Unit,
    restoreFocus: FocusRequester? = null,
) {
    val overlayFocus = remember { FocusRequester() }
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)
    LaunchedEffect(overlayFocus) { runCatching { overlayFocus.requestFocus() } }
    GlassOverlay(visible = true, onDismiss = onDismiss, restoreFocus = restoreFocus) {
        Surface(
            modifier = Modifier
                .padding(GlassTokens.SafeMargin).widthIn(max = 760.dp)
                .focusRequester(overlayFocus)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                        runCatching { restoreFocus?.requestFocus() }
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
                containerColor = GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
            ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(GlassTokens.SpaceL),
                // 只留二维码（居中）；原来的「连同一 Wi-Fi / 网址 / 上传成功说明」整段已删。
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                Text(text = "手机导入音源", style = GlassTokens.TypeSection, color = GlassTokens.Ink)
                if (info != null) {
                    Image(
                        bitmap = remember(info.url) { qrBitmap(info.url) }.asImageBitmap(),
                        contentDescription = "手机扫码打开导入页",
                        modifier = Modifier.size(PhoneImportQrSize),
                    )
                }
                // 动态状态（不是提示语）：启动中 / 启动失败原因，放弹层底部一行。
                val statusText = when {
                    errorText != null -> "启动失败：$errorText"
                    info == null -> "正在启动导入服务…"
                    else -> null
                }
                if (statusText != null) {
                    Text(
                        text = statusText,
                        style = GlassTokens.TypeBody,
                        color = if (errorText != null) GlassTokens.Danger else GlassTokens.InkMuted,
                        modifier = Modifier.fillMaxWidth(),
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
