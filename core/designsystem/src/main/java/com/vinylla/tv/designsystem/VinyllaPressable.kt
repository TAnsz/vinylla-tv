package com.vinylla.tv.designsystem

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics

/**
 * 焦点契约 v1 §3 · 确定键触发语义（Aerial Pressable.kt:128-151 口径）：
 *
 * - OK（DPAD_CENTER/ENTER/NUMPAD_ENTER/BUTTON_A/BUTTON_SELECT）**只在 KeyUp 且
 *   按压始于本控件**时触发（KeyDown 记 `byKey=true`，KeyUp 校验后触发并复位）；
 *   长按打开弹层后，结束那次按压的 KeyUp 不会误触本控件。
 * - 手势接管后任意方向键复位按压态（byKey/pressed 清零）。
 * - 触摸/鼠标 tap：先聚焦本控件，抬起即触发（与键盘同语义）。
 * - 视觉：本组件**不画任何东西**——焦点环走 `vinyllaFocusBorder`，缩放走
 *   `vinyllaFocusScale`，二者由调用方按需叠加；本组件只管触发语义与焦点。
 *
 * 替代 `Modifier.clickable`：clickable 语义是「按下即触发 + 默认焦点涟漪」，
 * 无按压起点校验，方向键长按会连发。
 */
@Composable
fun VinyllaPressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    /** 屏幕阅读器朗读文本（glyph-only 控件必给）。 */
    label: String? = null,
    /** 额外按键拦截（优先于确定键语义；返回 true 消费）。 */
    onKey: ((KeyEvent) -> Boolean)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    // 本次按压是否来自遥控器按键（触摸按下不能结束按键按压）。
    var byKey by remember { mutableStateOf(false) }
    val click by rememberUpdatedState(onClick)
    val ownRequester = remember { FocusRequester() }
    val requester = focusRequester ?: ownRequester

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused) {
                    pressed = false
                    byKey = false
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        // 抬手：若按压不是按键发起的，复位（按键按压等 KeyUp）。
                        if (!byKey) pressed = false
                    },
                    onTap = {
                        runCatching { requester.requestFocus() }
                        click()
                    },
                )
            }
            .onKeyEvent { event ->
                if (onKey?.invoke(event) == true) return@onKeyEvent true
                if (!event.isSelectKey()) return@onKeyEvent false
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        if (event.nativeKeyEvent.repeatCount == 0) {
                            pressed = true
                            byKey = true
                        }
                        true
                    }

                    KeyEventType.KeyUp -> {
                        val was = pressed && byKey
                        pressed = false
                        byKey = false
                        if (was) click()
                        true
                    }

                    else -> false
                }
            }
            // 方向键/其它键随时复位按压态（手势接管语义）。
            .focusable(enabled)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                label?.let { contentDescription = it }
                if (!enabled) disabled()
                onClick { click(); true }
            },
        content = content,
    )
}

/** OK 类键判定（与 Aerial isSelect 同码表）。 */
private fun KeyEvent.isSelectKey(): Boolean = when (nativeKeyEvent.keyCode) {
    NativeKeyEvent.KEYCODE_DPAD_CENTER,
    NativeKeyEvent.KEYCODE_ENTER,
    NativeKeyEvent.KEYCODE_NUMPAD_ENTER,
    NativeKeyEvent.KEYCODE_BUTTON_A,
    NativeKeyEvent.KEYCODE_BUTTON_SELECT,
    -> true

    else -> false
}
