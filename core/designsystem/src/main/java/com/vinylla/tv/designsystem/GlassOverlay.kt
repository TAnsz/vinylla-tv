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
 * 设计稿口径：弹层与抽屉 260ms 位移 + 淡入；背景压白 10%，**不用黑遮罩**。
 *
 * 返回键先关弹层，由 [onDismiss] 回调，外层负责把焦点还给触发按钮。
 * 进场焦点由调用方在 [content] 内部自行 requestFocus（一个 FocusRequester 只能挂一个节点）。
 *
 * @param alignEnd true=右侧抽屉；false=居中弹层。
 */
@Composable
fun GlassOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!visible) return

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
                // 压白 10%：不用黑遮罩，玻璃后面仍然是亮色极光。
                .background(GlassTokens.GlassWhite.copy(alpha = 0.10f))
                // 用 pointerInput 而不是 clickable：clickable 会让整层变成可聚焦节点，
                // 抢走内容区的焦点。
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                        onDismiss()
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
