package com.vinylla.tv.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.vinyllaFocusBorder
import com.vinylla.tv.designsystem.vinyllaFocusScale

/**
 * 确认按钮的语气：
 * - [Danger] 不可撤销的破坏性动作（删音源），error 实底 + 反白字；
 * - [Primary] 可恢复的清理动作（清缓存），主色实底 + 反白字；
 * - [Secondary] 取消类，`#dfe8ff` 底 + 墨色字。
 */
internal enum class ConfirmButtonTone { Danger, Primary, Secondary }

/**
 * 危险 / 清理操作二次确认弹层（稿：Stitch 项目 9925201602348650463，screen
 * `35cf8e2210b149b088d2b3f4a5b2b159`；数值由总管按稿下发）。
 *
 * 结构（全部硬边实色，零玻璃 / 零模糊 / 零半透明面板）：
 * ```
 * ┌ 弹层 480dp · #ffffff · 圆角 6dp · 1dp #c5c5d8 描边 · 内边距 24dp
 * │  标题 20sp 墨色
 * │  ␣12dp
 * │  正文 12sp 次色 #454655（最多两行）
 * │  ␣24dp
 * │                     [取消] ␣10dp [删除]
 * └
 * ```
 * 遮罩为 `Ink(#121C2D)` 实色 32%，即稿里的 rgba(18,28,45,0.32)，**不做模糊**。
 *
 * 焦点安全默认：进场焦点落 **取消**，绝不默认落危险按钮；
 * 弹层内「取消 ⇄ 删除」左右循环、上下不移动、不出弹层；
 * Back = 取消，同点遮罩关闭一样把焦点归还 [restoreFocus]（触发它的那个按钮）。
 * 确定键执行 [onConfirm] 后焦点归还 [confirmFocusAfter]（默认同 [restoreFocus]）——
 * 删除音源时触发按钮会随音源一起消失，所以那一处传音源页的固定锚点。
 *
 * 放在本模块内：designsystem 的 [com.vinylla.tv.designsystem.GlassOverlay] 遮罩是固定
 * 0.25 且属于「界面」的模块，本轮的 0.32 / 480dp / 独立按钮行都是本页语义，
 * 因此弹层外框在这里自持，不改 designsystem。
 *
 * @param restoreFocus 取消/返回时的焦点落点（触发控件）。
 * @param confirmFocusAfter 确认后的焦点落点；不传时同 [restoreFocus]。
 */
@Composable
internal fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    confirmTone: ConfirmButtonTone,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    restoreFocus: FocusRequester? = null,
    confirmFocusAfter: FocusRequester? = null,
) {
    val cancelFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    var cancelFocused by remember { mutableStateOf(false) }
    var confirmFocused by remember { mutableStateOf(false) }

    // 关闭（Back / 点遮罩 / 取消）：焦点回触发控件，再收起弹层。
    val dismissAndRestore = {
        restoreFocus?.let { runCatching { it.requestFocus() } }
        onDismiss()
    }

    // 确认：先执行回调，再把焦点从即将消失的按钮上搬走（默认回触发控件，删除类给固定锚点）。
    val confirmAndRestore = {
        onConfirm()
        val target = confirmFocusAfter ?: restoreFocus
        if (target != null) runCatching { target.requestFocus() }
    }

    // 安全默认：进场焦点落「取消」。
    LaunchedEffect(cancelFocus) { runCatching { cancelFocus.requestFocus() } }

    val panelShape = RoundedCornerShape(GlassTokens.RadiusCard)

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 稿 rgba(18,28,45,0.32)：Ink 实色 32%，无磨砂、无 blur。
            .background(GlassTokens.Ink.copy(alpha = ConfirmOverlayAlpha))
            // 用 pointerInput 而不是 clickable：clickable 会把整层变成焦点节点抢焦点。
            .pointerInput(Unit) { detectTapGestures { dismissAndRestore() } }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                    dismissAndRestore()
                    true
                } else {
                    false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                // 内容区吞点击，避免点弹层本身也关掉。
                .pointerInput(Unit) { detectTapGestures { } }
                .width(ConfirmDialogWidth)
                .clip(panelShape)
                .background(GlassTokens.SurfaceLowest)
                .border(
                    border = BorderStroke(
                        GlassTokens.StrokeWidth,
                        GlassTokens.StrokeColor,
                    ),
                    shape = panelShape,
                )
                .padding(ConfirmDialogPadding),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = title,
                    color = GlassTokens.Ink,
                    style = GlassTokens.TypeTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(ConfirmTitleGap))
                Text(
                    text = body,
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeBody,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(ConfirmActionGap))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(
                        space = ConfirmButtonGap,
                        alignment = Alignment.End,
                    ),
                ) {
                    ConfirmDialogButton(
                        label = "取消",
                        tone = ConfirmButtonTone.Secondary,
                        focused = cancelFocused,
                        onFocusChanged = { cancelFocused = it },
                        onClick = dismissAndRestore,
                        focusRequester = cancelFocus,
                        selfFocus = cancelFocus,
                        horizontalNeighbor = confirmFocus,
                    )
                    ConfirmDialogButton(
                        label = confirmLabel,
                        tone = confirmTone,
                        focused = confirmFocused,
                        onFocusChanged = { confirmFocused = it },
                        onClick = confirmAndRestore,
                        focusRequester = confirmFocus,
                        selfFocus = confirmFocus,
                        horizontalNeighbor = cancelFocus,
                    )
                }
            }
        }
    }
}

/**
 * 弹层内按钮：高 48dp、左右内边距 16dp、圆角 4dp；焦点环 2dp + 外偏 1dp + 放大 1.04。
 * 左右在「取消 / 主按钮」之间循环，上下原地不动——焦点不会漏到弹层外的页面。
 */
@Composable
private fun ConfirmDialogButton(
    label: String,
    tone: ConfirmButtonTone,
    focused: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onClick: () -> Unit,
    focusRequester: FocusRequester,
    selfFocus: FocusRequester,
    horizontalNeighbor: FocusRequester,
) {
    val shape = RoundedCornerShape(GlassTokens.RadiusChip)
    val containerColor = when (tone) {
        ConfirmButtonTone.Danger -> GlassTokens.Danger
        ConfirmButtonTone.Primary -> GlassTokens.PrimaryStart
        ConfirmButtonTone.Secondary -> GlassTokens.SurfaceL3
    }
    val contentColor = if (tone == ConfirmButtonTone.Secondary) GlassTokens.Ink else GlassTokens.OnPrimary

    Box(
        modifier = Modifier
            .vinyllaFocusScale(focused)
            .focusRequester(focusRequester)
            .focusProperties {
                left = horizontalNeighbor
                right = horizontalNeighbor
                up = selfFocus
                down = selfFocus
            }
            .onFocusChanged { onFocusChanged(it.isFocused) }
            .vinyllaFocusBorder(
                focused = focused,
                shape = shape,
            )
            .clip(shape)
            .background(containerColor)
            .clickable(onClick = onClick)
            .height(ConfirmButtonHeight)
            .padding(horizontal = ConfirmButtonHPadding)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = contentColor,
            style = GlassTokens.TypeRow,
            maxLines = 1,
        )
    }
}
