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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
// 焦点跟随：列表是 Column+verticalScroll，焦点移动不会自动滚，需手动 bringIntoView。
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.FocusStyle
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassListRow
import com.vinylla.tv.designsystem.GlassSectionHeader
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.source.model.SourceInfo
import com.vinylla.tv.source.SourceManager
import kotlinx.coroutines.launch

/** 设置页玻璃卡片的柔和渐变底，给模糊提供透光层次。 */
private val SettingsPalette = listOf(
    listOf(Color(0xFF2A3550), Color(0xFF141B2E)),
    listOf(Color(0xFF3A2A50), Color(0xFF1B1430)),
    listOf(Color(0xFF1E4A44), Color(0xFF0F2422)),
    listOf(Color(0xFF4A3A22), Color(0xFF241C10)),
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
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sourceManager = remember { SourceManager.get(context) }
    val sources by sourceManager.sources.collectAsState()
    val lastImportError by sourceManager.lastImportError.collectAsState()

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

    val firstFocus = remember { FocusRequester() }
    val bannerFocus = remember { FocusRequester() }
    // 入口焦点：外层（Tab 行 Down 键）传入的 entryFocus 优先，否则用页内兜底。
    val entry = entryFocus ?: firstFocus

    DeviceScaleBox(modifier = modifier) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GlassTokens.Background)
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
            title = "设置 · 音源管理",
            subtitle = "上下移动焦点，左右切换启用，确定键执行操作",
        )

        bannerText?.let { text ->
            MessageBanner(
                text = text,
                isError = bannerIsError,
                focusRequester = bannerFocus,
                focused = bannerFocused,
                onFocusChanged = { bannerFocused = it },
                onDismiss = dismissBanner,
            )
        }

        if (sources.isEmpty()) {
            GlassListPlaceholder(text = "还没有已安装的音源，按「从本地导入脚本」添加")
        } else {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                sources.forEachIndexed { index, info ->
                    SourceRow(
                        index = index,
                        info = info,
                        focusRequester = if (index == 0) entry else null,
                        onToggle = { enabled ->
                            scope.launch { sourceManager.setEnabled(info.id, enabled) }
                        },
                        onCheck = {
                            // check() 是挂起函数，结果写回 SourceInfo.checkResult，行内直接展示原文。
                            scope.launch { sourceManager.check(info.id) }
                        },
                        onRemove = {
                            scope.launch { sourceManager.remove(info.id) }
                        },
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))

        ImportButton(
            focusRequester = if (sources.isEmpty()) entry else null,
            onClick = {
                importLauncher.launch(arrayOf("text/*", "application/javascript", "*/*"))
            },
            enabled = !importing,
        )
    }
    }

    // entry 焦点始终挂接（列表首行或导入按钮），避免横幅占屏时初始焦点无处可挂；
    // 请求焦点做异常兜底（composable 尚未上屏时 requestFocus 会抛）。
    LaunchedEffect(Unit) {
        runCatching { entry.requestFocus() }
    }
    LaunchedEffect(bannerText, bannerIsError) {
        // 出现失败原因时把焦点交给横幅，保证遥控器用户第一时间可读到并可确认。
        if (bannerIsError) runCatching { bannerFocus.requestFocus() }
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
            .focusable()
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
                    color = if (isError) GlassTokens.OnGlass else GlassTokens.OnGlass,
                )
                Text(
                    text = text,
                    style = GlassTokens.TypeCaption,
                    color = GlassTokens.OnGlassMuted,
                    modifier = Modifier
                        .heightIn(max = 120.dp)
                        .verticalScroll(scroll)
                        .padding(top = GlassTokens.SpaceXs),
                )
                Text(
                    text = "确定键 · 知道了",
                    style = GlassTokens.TypeCaption,
                    color = GlassTokens.OnGlassMuted,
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
            .focusable()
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
                            color = GlassTokens.OnGlass,
                        )
                        Text(
                            text = "v${info.version} · ${info.author}",
                            style = GlassTokens.TypeCaption,
                            color = GlassTokens.OnGlassMuted,
                        )
                    }
                    Text(
                        text = if (info.enabled) "已启用" else "已停用",
                        style = GlassTokens.TypeBody,
                        color = if (info.enabled) GlassTokens.OnGlass else GlassTokens.OnGlassMuted,
                    )
                }

                if (info.registeredSources.isNotEmpty()) {
                    Text(
                        text = "平台：${info.registeredSources.joinToString(" / ")}",
                        style = GlassTokens.TypeCaption,
                        color = GlassTokens.OnGlassMuted,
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
                        color = if (result.ok) GlassTokens.OnGlass else GlassTokens.OnGlassMuted,
                        modifier = Modifier
                            .heightIn(max = 220.dp)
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
            .focusable()
            .clickable(onClick = onClick),
        focused = focused,
        focusStyle = FocusStyle.BORDER,
        contentPadding = GlassTokens.SpaceM,
        backdrop = {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(SettingsPalette[0])))
        },
    ) {
        Text(text = text, style = GlassTokens.TypeBody, color = GlassTokens.OnGlass)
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
            .focusable()
            .clickable(enabled = enabled, onClick = onClick),
        focused = focused,
        focusStyle = FocusStyle.BORDER,
        contentPadding = GlassTokens.SpaceM,
        backdrop = {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(SettingsPalette[1])))
        },
    ) {
        Text(text = "从本地导入脚本", style = GlassTokens.TypeBodyLarge, color = GlassTokens.OnGlass)
    }
}
