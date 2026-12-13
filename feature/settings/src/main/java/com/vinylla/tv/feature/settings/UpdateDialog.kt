package com.vinylla.tv.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassButtonKind
import com.vinylla.tv.designsystem.GlassOverlay
import com.vinylla.tv.designsystem.GlassTokens

/**
 * 更新弹层：居中 M3 面板，状态机随 [state] 变。
 *
 * - Checking：说明文字，无按钮（关闭也允许）。
 * - Available：新版本号 + 发布说明（全文可滚）+「下载」。
 * - Downloading：进度条 +「取消」。
 * - Ready：「安装」+「取消」；安装引导文案写明系统会弹安装确认。
 * - Error：失败原文 +「重试」+「关闭」。
 *
 * 焦点：主按钮（下载/安装/重试）优先获得初始焦点。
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
) {
    val primaryFocus = remember { FocusRequester() }
    LaunchedEffect(state.readyToInstall, state.availableVersion, state.error) {
        runCatching { primaryFocus.requestFocus() }
    }

    GlassOverlay(visible = true, onDismiss = onDismiss) {
        Column(
            modifier = modifier
                .width(560.dp)
                .background(
                    color = GlassTokens.SurfaceL2,
                    shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                )
                .padding(GlassTokens.SpaceXl),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            Text(text = "软件更新", color = GlassTokens.Ink, style = GlassTokens.TypeTitle)

            when {
                state.checking -> {
                    Text(
                        text = "正在检查更新…",
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeBody,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        GlassButton(label = "关闭", onClick = onDismiss)
                    }
                }

                state.error != null -> {
                    // 失败原文原样显示，不改写。
                    ScrollableNotes(state.error)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        GlassButton(
                            label = "重试",
                            kind = GlassButtonKind.Primary,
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
                        style = GlassTokens.TypeBody,
                    )
                    DownloadProgress(percent = state.progressPercent)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        GlassButton(label = "取消", onClick = onCancelDownload)
                    }
                }

                state.readyToInstall -> {
                    Text(
                        text = "下载完成，可以安装",
                        color = GlassTokens.Ink,
                        style = GlassTokens.TypeBody,
                    )
                    // 安装引导：不承诺静默，遥控器用户自己确认。
                    Text(
                        text = "系统会弹出安装确认，用遥控器选择「安装」。",
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeCaption,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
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
                        style = GlassTokens.TypeBody,
                    )
                    ScrollableNotes(state.notes.orEmpty())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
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

/** 发布说明 / 错误原文：按行显示，限高滚动，全文可读不截断。 */
@Composable
private fun ScrollableNotes(text: String) {
    if (text.isBlank()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(RoundedCornerShape(GlassTokens.RadiusChip))
            .background(GlassTokens.SurfaceL1)
            .verticalScroll(rememberScrollState())
            .padding(GlassTokens.SpaceM),
    ) {
        text.lines().forEach { line ->
            Text(
                text = line.ifBlank { " " },
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeCaption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 下载进度条：细条主色渐变，纯展示不可聚焦。 */
@Composable
private fun DownloadProgress(percent: Int) {
    val fraction = (percent.coerceIn(0, 100)) / 100f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(GlassTokens.RadiusPill))
            .background(GlassTokens.InkMuted.copy(alpha = 0.16f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(5.dp)
                .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(GlassTokens.PrimaryStart, GlassTokens.SecondaryStart),
                    ),
                ),
        )
    }
}
