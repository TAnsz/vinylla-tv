package com.vinylla.tv.feature.designdemo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.AuroraBackground
import com.vinylla.tv.designsystem.DefaultGlassQualityPolicy
import com.vinylla.tv.designsystem.vinyllaFocusBorder
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.FrameBudgetProbe
import com.vinylla.tv.designsystem.GlassCapabilities
import com.vinylla.tv.designsystem.GlassDowngradeReason
import com.vinylla.tv.designsystem.GlassLevel
import com.vinylla.tv.designsystem.GlassQualityPolicy
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.LocalGlassQualityPolicy
import com.vinylla.tv.designsystem.description
import kotlinx.coroutines.flow.collectLatest

/**
 * designsystem 演示屏：三档玻璃对比 + 焦点环 + 降档观测。
 *
 * 遥控器导航：进入时焦点落在第一张卡片；方向键在卡片间移动，
 * 「手动降档」按钮按一次降一档（只降不升，按到最低档后无效）。
 */
@Composable
fun DesignDemoScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val capabilities = GlassCapabilities
    val policy = remember {
        DefaultGlassQualityPolicy(GlassCapabilities.recommendedLevel(context))
    }
    val probe = remember { FrameBudgetProbe(policy) }
    var lastEventText by remember { mutableStateOf("尚无降档事件") }
    var probeOn by remember { mutableStateOf(false) }

    // 帧预算探针：只在手动打开时 attach，避免演示页本身拖慢界面。
    DisposableEffect(probeOn) {
        if (probeOn) probe.attach() else probe.detach()
        onDispose { probe.detach() }
    }

    LaunchedEffect(policy) {
        policy.lastEvent.collectLatest { event ->
            lastEventText = if (event == null) {
                "尚无降档事件"
            } else {
                "${event.from.name} -> ${event.to.name}（${event.reason.label}）"
            }
        }
    }

    DeviceScaleBox(modifier = modifier) {
        CompositionLocalProvider(LocalGlassQualityPolicy provides policy) {
            // 演示屏也走亮色极光画布，与正式页面同一套背景。
            AuroraBackground {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(GlassTokens.SafeMargin),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                ) {
                    DemoHeader(capabilities = capabilities, currentLevel = policy.level)

                    Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                        GlassLevel.entries.forEach { level ->
                            DemoCard(level = level, modifier = Modifier.width(160.dp))
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
Box(modifier = Modifier.size(110.dp, 60.dp).vinyllaFocusBorder(focused = true))
Box(modifier = Modifier.size(110.dp, 60.dp).vinyllaFocusBorder(focused = true, focusedWidth = 1.dp))
Box(modifier = Modifier.size(110.dp, 60.dp).vinyllaFocusBorder(focused = true, focusedColor = GlassTokens.PrimaryEnd))
Box(modifier = Modifier.size(110.dp, 60.dp).vinyllaFocusBorder(focused = false))
                        DowngradeButton(
                            policy = policy,
                            onClicked = { probeOn = !probeOn },
                            probeOn = probeOn,
                        )
                    }

                    Text(
                        text = "最近降档：$lastEventText",
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeBody,
                    )
                }
            }
        }
    }
}

@Composable
private fun DemoHeader(capabilities: GlassCapabilities, currentLevel: GlassLevel) {
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs)) {
        Text(
            text = "液态玻璃 · designsystem 演示",
            color = GlassTokens.Ink,
            style = GlassTokens.TypeSection,
        )
        Text(
            text = "当前档位 ${currentLevel.label}｜设备上限 ${capabilities.maxLevel().label}",
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeBody,
        )
        Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
        Text(
            text = currentLevel.description(),
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeCaption,
        )
    }
}

/** 一张固定档位的玻璃卡片，焦点落在它上面时显示焦点环。 */
@Composable
private fun DemoCard(level: GlassLevel, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }

    GlassSurface(
        modifier = modifier
            .height(90.dp)
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused }
            .focusable(),
        level = level,
        focused = focused,
        backdrop = { DemoBackdrop() },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs)) {
            Text(
                text = level.label,
                color = GlassTokens.Ink,
                style = GlassTokens.TypeTitle,
            )
            Text(
                text = level.description(),
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeCaption,
            )
        }
    }
}

/** 演示用的假背景：一张高饱和渐变图，用来区分「模糊」和「没模糊」。 */
@Composable
private fun DemoBackdrop() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF3A1C71),
                        Color(0xFFD76D77),
                        Color(0xFFFFAF7B),
                    ),
                ),
            ),
    )
}

/** 手动降档按钮：按一次降一档，同时切换帧预算探针。 */
@Composable
private fun DowngradeButton(
    policy: GlassQualityPolicy,
    onClicked: () -> Unit,
    probeOn: Boolean,
) {
    var focused by remember { mutableStateOf(false) }
    val nextLevel = when (policy.level) {
        GlassLevel.REALTIME_BLUR -> GlassLevel.PRE_BLUR
        GlassLevel.PRE_BLUR -> GlassLevel.GRADIENT
        GlassLevel.GRADIENT -> null
    }

    GlassSurface(
        modifier = Modifier
            .width(130.dp)
            .height(60.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable {
                onClicked()
                if (nextLevel != null) {
                    policy.requestLevel(nextLevel, GlassDowngradeReason.MANUAL)
                }
            },
        shape = RoundedCornerShape(GlassTokens.RadiusPill),
        focused = focused,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs)) {
            Text(
                text = if (nextLevel == null) "已是最低档" else "手动降档 → ${nextLevel.label}",
                color = GlassTokens.Ink,
                style = GlassTokens.TypeRow,
            )
            Text(
                text = if (probeOn) "帧预算探针：开" else "帧预算探针：关",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeCaption,
            )
        }
    }
}

