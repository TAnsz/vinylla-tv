package com.vinylla.tv.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.DefaultGlassQualityPolicy
import com.vinylla.tv.designsystem.FocusStyle
import com.vinylla.tv.designsystem.GlassCapabilities
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassListRow
import com.vinylla.tv.designsystem.GlassSectionHeader
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.LocalGlassQualityPolicy
import com.vinylla.tv.source.SourceManager
import com.vinylla.tv.source.model.SourceInfo
import kotlinx.coroutines.launch

/**
 * 设置 · 音源管理页。
 *
 * 遥控器导航：进入时焦点落在第一行音源（或「从本地导入」按钮）；
 * D-pad 上下在行间移动；焦点行内左右切启用/停用开关；回车点「自检」/「导入」。
 * 焦点表现：描边 + 缩放 + 亮度一起上。
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sourceManager = remember { SourceManager.get(context) }
    val sources by sourceManager.sources.collectAsState()

    val policy = remember {
        DefaultGlassQualityPolicy(GlassCapabilities.recommendedLevel(context))
    }

    // 每行的操作提示，暂存一次自检失败时的 errorMessage 原文由行内直接展示。
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch { sourceManager.import(uri) }
        }
    }

    val firstFocus = remember { FocusRequester() }

    CompositionLocalProvider(LocalGlassQualityPolicy provides policy) {
        Column(
            modifier = modifier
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

            if (sources.isEmpty()) {
                GlassListPlaceholder(text = "还没有已安装的音源，按「从本地导入脚本」添加")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                    sources.forEachIndexed { index, info ->
                        SourceRow(
                            info = info,
                            focusRequester = if (index == 0) firstFocus else null,
                            onToggle = { enabled ->
                                scope.launch { sourceManager.setEnabled(info.id, enabled) }
                            },
                            onCheck = {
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
                focusRequester = if (sources.isEmpty()) firstFocus else null,
                onClick = {
                    importLauncher.launch(arrayOf("text/*", "application/javascript", "*/*"))
                },
            )
        }
    }

    LaunchedEffect(Unit) { firstFocus.requestFocus() }
}

@Composable
private fun SourceRow(
    info: SourceInfo,
    focusRequester: FocusRequester?,
    onToggle: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onRemove: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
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

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .onFocusChanged { focused = it.isFocused }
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
    ) {
        Text(text = text, style = GlassTokens.TypeBody, color = GlassTokens.OnGlass)
    }
}

@Composable
private fun ImportButton(focusRequester: FocusRequester?, onClick: () -> Unit) {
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
            .clickable(onClick = onClick),
        focused = focused,
        focusStyle = FocusStyle.BORDER,
        contentPadding = GlassTokens.SpaceM,
    ) {
        Text(text = "从本地导入脚本", style = GlassTokens.TypeBodyLarge, color = GlassTokens.OnGlass)
    }
}
