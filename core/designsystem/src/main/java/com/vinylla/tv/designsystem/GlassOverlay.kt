package com.vinylla.tv.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/**
 * 弹层 / 抽屉的公共外框。
 *
 * 设计稿口径：弹层与抽屉 260ms 位移 + 淡入；背景压 Ink 25%，**不用黑遮罩**。
 *
 * 返回键先关弹层，由 [onDismiss] 回调。关闭后焦点归还：
 * 传 [restoreFocus]（触发按钮的 FocusRequester）则本组件在 Back/点遮罩关闭时
 * 统一 requestFocus 归还，调用方不必再自己接——这是六处「弹层关了焦点丢」
 * 缺口的统一修法；不传时行为同旧版（由调用方自行归还）。
 * 进场焦点由调用方在 [content] 内部自行 requestFocus（一个 FocusRequester 只能挂一个节点）。
 *
 * @param alignEnd true=右侧抽屉；false=居中弹层。
 * @param restoreFocus 弹层关闭后焦点归还的目标（触发按钮）。
 * @param scrimAlpha 遮罩浓度（Ink 的 alpha）；危险操作确认弹层按稿 0.32，默认 0.25。
 */
@Composable
fun GlassOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    restoreFocus: FocusRequester? = null,
    scrimAlpha: Float = 0.25f,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!visible) return

    // 归还焦点统一走这里：Back 与点遮罩两条关闭路径都会执行。
    val dismissAndRestore = {
        restoreFocus?.let { runCatching { it.requestFocus() } }
        onDismiss()
    }

    // 进入动效用「挂载后再置 true」驱动一次；关闭时外层直接移除，这里只管进场。
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }

    val enter = tween<Float>(GlassTokens.MotionOverlayMillis, easing = GlassMotionEasing)
    val enterOffset = tween<IntOffset>(GlassTokens.MotionOverlayMillis, easing = GlassMotionEasing)

    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(enter) + slideInHorizontally(enterOffset) { full ->
            if (alignEnd) full else 0
        },
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                // 中性半透明遮罩：让弹层内容从背景里明显浮出来。
                .background(GlassTokens.Ink.copy(alpha = scrimAlpha))
                // 用 pointerInput 而不是 clickable：clickable 会让整层变成可聚焦节点，
                // 抢走内容区的焦点。
                .pointerInput(Unit) { detectTapGestures { dismissAndRestore() } }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                        // 只在这里关一次；抽屉内容区不吞 Back（见下方内容区放行说明），
                        // 外层 Activity 的 Back 不会再收到（事件在此消费）。
                        dismissAndRestore()
                        true
                    } else {
                        false
                    }
                },
            contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .then(
                        if (alignEnd) {
                            // 设计稿抽屉宽 620px
                            Modifier.fillMaxHeight().width(310.dp)
                        } else {
                            Modifier
                        },
                    )
                    // 内容区吞掉点击，避免点内容也把弹层关掉。
                    .pointerInput(Unit) { detectTapGestures { } },
                content = content,
            )
        }
    }
}

