package com.vinylla.tv.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassButtonKind
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassOverlay
import com.vinylla.tv.designsystem.vinyllaFocusBorder
import com.vinylla.tv.designsystem.vinyllaFocusScale
/**
 * 更新弹层：居中面板，状态机随 [state] 变。
 *
 * - Checking：说明文字，无按钮（关闭也允许）。
 * - Available：新版本号 + 发布说明（**按段落换行、限高可滚、全文可读**）+「下载」。
 * - Downloading：进度条 +「取消」。
 * - Ready：「安装」+「取消」；安装引导文案写明系统会弹安装确认。
 * - Error：失败原文 +「重试」+「关闭」。
 *
 * 焦点：主按钮（下载/安装/重试）优先获得初始焦点；发布说明区可聚焦，
 * ↑↓ 先把长文滚完，滚到底才把焦点交出去。
 *
 * @param restoreFocus 关闭后焦点归还的目标（「检查更新」行）。
 */
@Composable
fun UpdateDialog(
    state: UpdateUiState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    restoreFocus: FocusRequester? = null,
) {
    val primaryFocus = remember { FocusRequester() }
    LaunchedEffect(state.readyToInstall, state.availableVersion, state.error) {
        runCatching { primaryFocus.requestFocus() }
    }

    GlassOverlay(visible = true, onDismiss = onDismiss, restoreFocus = restoreFocus) {
        Surface(
            modifier = modifier.padding(GlassTokens.SafeMargin).widthIn(max = 640.dp),
            shape = RoundedCornerShape(GlassTokens.RadiusCard),
            colors = SurfaceDefaults.colors(
                containerColor = GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
            ),
        ) {
            Column(
                modifier = Modifier.padding(GlassTokens.SpaceL),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                Text(text = "软件更新", color = GlassTokens.Ink, style = GlassTokens.TypeSection, maxLines = 1)

                when {
                    state.checking -> {
                        Text(
                            text = "正在检查更新…",
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeCaption,
                        )
                        DialogButtonRow {
                            GlassButton(label = "关闭", onClick = onDismiss)
                        }
                    }

                    state.error != null -> {
                        // 失败原文原样显示，不改写、不截断。
                        NotesPanel(text = state.error)
                        DialogButtonRow {
                            GlassButton(
                                label = "重试",
                                // 契约 v2：重试是补救动作，不是唯一主行动，次级样式即可
                                // （总管点名的违规项之一）。
                                focusRequester = primaryFocus,
                                onClick = onRetry,
                            )
                            Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                            GlassButton(label = "关闭", onClick = onDismiss)
                        }
                    }

                    state.downloading -> {
                        Text(
                            text = "正在下载新版本… ${state.progressPercent}%",
                            color = GlassTokens.Ink,
                            style = GlassTokens.TypeCaption,
                        )
                        DownloadProgress(percent = state.progressPercent)
                        DialogButtonRow {
                            GlassButton(label = "取消", onClick = onCancelDownload)
                        }
                    }

                    state.readyToInstall -> {
                        Text(
                            text = "下载完成，可以安装",
                            color = GlassTokens.Ink,
                            style = GlassTokens.TypeRow,
                        )
                        // 安装引导：不承诺静默，遥控器用户自己确认。
                        Text(
                            text = "系统会弹出安装确认，用遥控器选择「安装」。",
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeCaption,
                        )
                        DialogButtonRow {
                            GlassButton(
                                label = "安装",
                                kind = GlassButtonKind.Primary,
                                focusRequester = primaryFocus,
                                onClick = onInstallUpdate,
                            )
                            Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                            GlassButton(label = "取消", onClick = onDismiss)
                        }
                    }

                    state.availableVersion != null -> {
                        Text(
                            text = "发现新版本 ${state.availableVersion}" +
                                (state.sizeText?.let { " · $it" } ?: ""),
                            color = GlassTokens.Ink,
                            style = GlassTokens.TypeRow,
                        )
                        NotesPanel(text = state.notes.orEmpty())
                        DialogButtonRow {
                            GlassButton(
                                label = "下载",
                                kind = GlassButtonKind.Primary,
                                focusRequester = primaryFocus,
                                onClick = onStartDownload,
                            )
                            Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                            GlassButton(label = "关闭", onClick = onDismiss)
                        }
                    }
                }
            }
        }
    }
}

/** 弹层按钮行：右对齐。 */
@Composable
private fun DialogButtonRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

/**
 * 发布说明 / 错误原文：按段落切分（[notesParagraphs]）、每段 14sp 完整换行、限高滚动。
 *
 * 可以聚焦：聚焦后 ↑↓ 先滚文本，滚到底才把焦点交给上下相邻控件——
 * 电视上没有手指，不能滚的东西等于看不见。
 */
@Composable
private fun NotesPanel(text: String) {
    if (text.isBlank()) return
    val paragraphs = remember(text) { notesParagraphs(text) }
    val scroll = rememberScrollState()
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)
    val lineStep = 60f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(GlassTokens.SpaceXs)
            .vinyllaFocusBorder(focused = focused, shape = shape),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 260.dp)
                .clip(shape)
                .background(GlassTokens.SurfaceL1)
                .onFocusChanged { focused = it.isFocused }
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) {
                        false
                    } else {
                        when (event.key) {
                            Key.DirectionDown -> if (scroll.value < scroll.maxValue) {
                                scroll.dispatchRawDelta(lineStep * 2)
                                true
                            } else {
                                false
                            }

                            Key.DirectionUp -> if (scroll.value > 0) {
                                scroll.dispatchRawDelta(-lineStep * 2)
                                true
                            } else {
                                false
                            }

                            else -> false
                        }
                    }
                }
                .semantics { contentDescription = "发布说明，可上下滚动阅读全文" },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(GlassTokens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                paragraphs.forEach { paragraph ->
                    Text(
                        text = paragraph,
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeCaption,
                    )
                }
            }
        }
    }
}

/** 下载进度条：细条主色渐变，纯展示不可聚焦。 */
@Composable
private fun DownloadProgress(percent: Int) {
    val fraction = (percent.coerceIn(0, 100)) / 100f
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(shape)
            .background(GlassTokens.SurfaceL1),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(6.dp)
                .clip(shape)
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(GlassTokens.PrimaryStart, GlassTokens.SecondaryStart),
                    ),
                ),
        )
    }
}
