package com.vinylla.tv.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassButtonKind
import com.vinylla.tv.designsystem.GlassChip
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassStateCard
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassSwitch
import com.vinylla.tv.designsystem.GlassTier
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.focusScale
import com.vinylla.tv.source.SourceManager
import com.vinylla.tv.source.model.SourceInfo
import kotlinx.coroutines.launch

/**
 * 设置 Tab：左侧分组导航（播放 / 音质 / 外观 / 音源管理 / 诊断与关于），右侧分组内容。
 *
 * 一期范围：左侧五组都能进；「音源管理」接真实的 [SourceManager]，
 * 其余三组是本地可切换的偏好开关（接 DataStore 时替换 [rememberSettingsState] 的来源）。
 * 「诊断与关于」二期补完。
 *
 * 遥控器导航：进入时焦点落在左侧第一组；上下切组（焦点经过即切换右侧内容），
 * 确定键进入右侧内容区第一行；内容区上下移动、确定键切开关或执行操作。
 * 返回键由外层统一处理（内容区 → Tab 行 → 退出应用）。
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    entryFocus: FocusRequester? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sourceManager = remember { SourceManager.get(context) }
    val sources by sourceManager.sources.collectAsState()
    val lastImportError by sourceManager.lastImportError.collectAsState()

    var importSuccessText by remember { mutableStateOf<String?>(null) }
    var bannerDismissedError by remember { mutableStateOf<String?>(null) }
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
                result.onSuccess { info -> importSuccessText = "导入成功：${info.name}" }
            }
        }
    }

    val dismissBanner = {
        if (bannerIsError) bannerDismissedError = lastImportError else importSuccessText = null
    }

    val prefs = rememberSettingsState()
    var groupIndex by remember { mutableStateOf(0) }

    val navFocusList = remember { List(SETTINGS_GROUPS.size) { FocusRequester() } }
    val contentFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = GlassTokens.SafeMargin,
                end = GlassTokens.SafeMargin,
                top = GlassTokens.SpaceS,
                bottom = GlassTokens.SpaceXl,
            ),
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXl),
    ) {
        // 左：分组导航。
        Column(
            modifier = Modifier.width(420.dp),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            Text(
                text = "设置总览",
                color = GlassTokens.Ink,
                style = GlassTokens.TypeHeadline,
                modifier = Modifier.padding(bottom = GlassTokens.SpaceS),
            )
            SETTINGS_GROUPS.forEachIndexed { index, group ->
                SettingsGroupItem(
                    title = group,
                    selected = index == groupIndex,
                    focusRequester = if (index == 0) entryFocus ?: firstFocus else navFocusList[index],
                    onFocused = { groupIndex = index },
                    onClick = {
                        groupIndex = index
                        runCatching { contentFocus.requestFocus() }
                    },
                )
            }
        }

        // 右：分组内容。
        Box(
            modifier = Modifier.weight(1f).fillMaxSize(),
        ) {
            when (groupIndex) {
                0 -> ToggleGroup(
                    title = "播放",
                    rows = listOf(
                        SettingsToggleRow("自动续播", "当前歌单播放完毕后，自动推荐并连播相似曲目", prefs.autoContinue, { prefs.autoContinue = it }),
                        SettingsToggleRow("播放时保持屏幕常亮", "全屏歌词或可视化界面展示期间阻止电视进入休眠", prefs.keepScreenOn, { prefs.keepScreenOn = it }),
                        SettingsToggleRow("启动时恢复上次播放", "打开 VinyllaTV 时自动加载上次退出前的播放队列与进度", prefs.resumeOnLaunch, { prefs.resumeOnLaunch = it }),
                        SettingsToggleRow("跳过前奏 3 秒", "自动识别并跳过部分现场版或长前奏曲目的前 3 秒空白", prefs.skipIntro, { prefs.skipIntro = it }),
                    ),
                    contentFocus = contentFocus,
                )

                1 -> ValueGroup(
                    title = "音质",
                    rows = listOf(
                        SettingsValueRow("默认音质", "优先使用母带或无损 FLAC 音轨输出至电视或功放", prefs.quality, { prefs.quality = it }),
                        SettingsValueRow("弱网降级档位", "无线网络波动或缓冲缓慢时切换到的音质", prefs.fallbackQuality, { prefs.fallbackQuality = it }),
                    ),
                    contentFocus = contentFocus,
                )

                2 -> ToggleGroup(
                    title = "外观与动效",
                    rows = listOf(
                        SettingsToggleRow("显示遥控器提示条", "在屏幕右下角常驻显示方向键、确定与返回操作指引", prefs.showRemoteHint, { prefs.showRemoteHint = it }),
                        SettingsToggleRow("极光背景动效", "关闭后背景光斑静止，可降低低端机型功耗", prefs.auroraMotion, { prefs.auroraMotion = it }),
                    ),
                    contentFocus = contentFocus,
                )

                3 -> SourceGroup(
                    sources = sources,
                    bannerText = bannerText,
                    bannerIsError = bannerIsError,
                    onDismissBanner = dismissBanner,
                    onImport = {
                        importLauncher.launch(arrayOf("text/*", "application/javascript", "*/*"))
                    },
                    importing = importing,
                    onToggle = { id, enabled -> scope.launch { sourceManager.setEnabled(id, enabled) } },
                    onCheck = { id -> scope.launch { sourceManager.check(id) } },
                    onRemove = { id -> scope.launch { sourceManager.remove(id) } },
                    contentFocus = contentFocus,
                )

                else -> GlassStateCard(
                    title = "诊断与关于",
                    description = "音源自检表格与版本信息在二期补完。",
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        if (entryFocus == null) runCatching { firstFocus.requestFocus() }
    }
}

/** 设置左侧分组。 */
private val SETTINGS_GROUPS = listOf("播放设置", "音质与缓存", "外观与动效", "音源管理", "诊断与关于")

@Composable
private fun SettingsGroupItem(
    title: String,
    selected: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }

    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .focusScale(focused)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(GlassTokens.RadiusPill),
        tier = if (selected) GlassTier.L3 else GlassTier.L2,
        focused = focused,
        contentPadding = GlassTokens.SpaceL,
    ) {
        Text(
            text = title,
            color = if (selected || focused) GlassTokens.PrimaryStart else GlassTokens.Ink,
            style = GlassTokens.TypeCardTitle,
        )
    }
}

/** 开关行。 */
private data class SettingsToggleRow(
    val title: String,
    val description: String,
    val checked: Boolean,
    val onCheckedChange: (Boolean) -> Unit,
)

/** 取值行（点击在几个固定值之间轮换）。 */
private data class SettingsValueRow(
    val title: String,
    val description: String,
    val value: String,
    val onValueChange: (String) -> Unit,
)

@Composable
private fun ToggleGroup(
    title: String,
    rows: List<SettingsToggleRow>,
    contentFocus: FocusRequester,
) {
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
        Text(text = title, color = GlassTokens.Ink, style = GlassTokens.TypeHeadline)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
            itemsIndexed(rows, key = { _, row -> row.title }) { index, row ->
                SettingsRow(
                    title = row.title,
                    description = row.description,
                    focusRequester = if (index == 0) contentFocus else null,
                    onClick = { row.onCheckedChange(!row.checked) },
                ) {
                    GlassSwitch(checked = row.checked)
                }
            }
        }
    }
}

@Composable
private fun ValueGroup(
    title: String,
    rows: List<SettingsValueRow>,
    contentFocus: FocusRequester,
) {
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
        Text(text = title, color = GlassTokens.Ink, style = GlassTokens.TypeHeadline)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
            itemsIndexed(rows, key = { _, row -> row.title }) { index, row ->
                SettingsRow(
                    title = row.title,
                    description = row.description,
                    focusRequester = if (index == 0) contentFocus else null,
                    onClick = {
                        val options = QUALITY_OPTIONS
                        val next = options[(options.indexOf(row.value) + 1).mod(options.size)]
                        row.onValueChange(next)
                    },
                ) {
                    Text(
                        text = "${row.value} ›",
                        color = GlassTokens.PrimaryStart,
                        style = GlassTokens.TypeBodyLarge,
                    )
                }
            }
        }
    }
}

private val QUALITY_OPTIONS = listOf("无损 FLAC", "高码率 320k", "标准 128k")

@Composable
private fun SettingsRow(
    title: String,
    description: String,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }

    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .focusScale(focused)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        tier = GlassTier.L2,
        focused = focused,
        contentPadding = GlassTokens.SpaceL,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (focused) GlassTokens.PrimaryStart else GlassTokens.Ink,
                    style = GlassTokens.TypeBodyLarge,
                )
                Text(
                    text = description,
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeCaption,
                )
            }
            Spacer(modifier = Modifier.width(GlassTokens.SpaceL))
            trailing()
        }
    }
}

/** 音源管理分组：真实的 SourceManager 列表 + 导入入口。 */
@Composable
private fun SourceGroup(
    sources: List<SourceInfo>,
    bannerText: String?,
    bannerIsError: Boolean,
    onDismissBanner: () -> Unit,
    onImport: () -> Unit,
    importing: Boolean,
    onToggle: (String, Boolean) -> Unit,
    onCheck: (String) -> Unit,
    onRemove: (String) -> Unit,
    contentFocus: FocusRequester,
) {
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
        Text(text = "音源管理", color = GlassTokens.Ink, style = GlassTokens.TypeHeadline)

        if (bannerText != null) {
            MessageBanner(
                text = bannerText,
                isError = bannerIsError,
                onDismiss = onDismissBanner,
            )
        }

        if (sources.isEmpty()) {
            GlassListPlaceholder(
                text = "还没有已安装的音源，按「从本地导入脚本」添加",
                modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                items(sources, key = { it.id }) { info ->
                    SourceCard(
                        info = info,
                        onToggle = { onToggle(info.id, it) },
                        onCheck = { onCheck(info.id) },
                        onRemove = { onRemove(info.id) },
                    )
                }
            }
        }

        GlassButton(
            label = if (importing) "导入中…" else "从本地导入脚本",
            kind = GlassButtonKind.Primary,
            // 内容区入口焦点固定挂在导入按钮上：音源卡片内部按钮较多，
            // 从导航区进来时先落在一个确定的位置，再上下找具体操作。
            focusRequester = contentFocus,
            enabled = !importing,
            onClick = onImport,
        )
    }
}

/**
 * 消息横幅：导入失败原文或导入成功提示。
 * 长文本（脚本报错可能几百字）限最大高度、可竖向滚动；可聚焦，确定键 =「知道了」。
 */
@Composable
private fun MessageBanner(
    text: String,
    isError: Boolean,
    onDismiss: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }

    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .focusScale(focused)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onDismiss),
        focused = focused,
        tier = GlassTier.L1,
        contentPadding = GlassTokens.SpaceL,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isError) "导入失败" else "提示",
                    style = GlassTokens.TypeBodyLarge,
                    color = if (isError) GlassTokens.Danger else GlassTokens.Ink,
                )
                Text(
                    text = text,
                    style = GlassTokens.TypeCaption,
                    color = GlassTokens.InkMuted,
                    modifier = Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(top = GlassTokens.SpaceXs),
                )
            }
            Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
            GlassButton(label = "知道了", kind = GlassButtonKind.Text, onClick = onDismiss)
        }
    }
}

@Composable
private fun SourceCard(
    info: SourceInfo,
    onToggle: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onRemove: () -> Unit,
) {
    // 卡片本身不可聚焦（焦点落在卡片内的「自检 / 启停 / 删除」上），所以不需要焦点态。
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        tier = GlassTier.L2,
        contentPadding = GlassTokens.SpaceL,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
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
                GlassChip(
                    label = if (info.enabled) "已启用" else "已停用",
                    tone = if (info.enabled) GlassTokens.Success else GlassTokens.InkMuted,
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
                    color = if (result.ok) GlassTokens.Success else GlassTokens.Danger,
                    modifier = Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                GlassButton(label = "自检", onClick = onCheck)
                GlassButton(
                    label = if (info.enabled) "停用" else "启用",
                    onClick = { onToggle(!info.enabled) },
                )
                GlassButton(label = "删除", onClick = onRemove)
            }
        }
    }
}

/** 设置页的本地偏好状态；接 DataStore 时整体替换来源。 */
private class SettingsPrefs {
    var autoContinue by mutableStateOf(false)
    var keepScreenOn by mutableStateOf(true)
    var resumeOnLaunch by mutableStateOf(true)
    var skipIntro by mutableStateOf(false)
    var quality by mutableStateOf("无损 FLAC")
    var fallbackQuality by mutableStateOf("高码率 320k")
    var showRemoteHint by mutableStateOf(true)
    var auroraMotion by mutableStateOf(true)
}

@Composable
private fun rememberSettingsState(): SettingsPrefs = remember { SettingsPrefs() }
