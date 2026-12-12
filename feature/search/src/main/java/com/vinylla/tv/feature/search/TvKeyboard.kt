@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.vinylla.tv.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyDirectionDown
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.focusIndicator

/**
 * 电视自绘 QWERTY 键盘（契约 D 段）。替代系统 IME：电视上没有输入法，
 * 遥控器方向键 + OK 直接在本组件内完成全部输入。
 *
 * 布局：LazyVerticalGrid 固定 10 列 × 4 行，键格 48dp。
 *  行1：1 2 3 4 5 6 7 8 9 0（0 放在行尾第 10 列，符合「1-9 在前、0 收尾」的常规键盘习惯）
 *  行2：Q W E R T Y U I O P
 *  行3：A S D F G H J K L 空格
 *  行4：Z X C V B N M 退格 清空 搜索（清空独立成键：电视上长按不可靠）
 *
 * 焦点边界（等价于 tvbox 手写 dispatchKeyEvent 吞边界键的思路，用 focusProperties 实现）：
 *  行1 任意键按 ↑ 回到上方只读搜索框；第 0 列按 ← 吞掉；末行（行4）按 ↓ 吞掉。
 *
 * 输入：OK 在光标处插字、光标随之后移（TextFieldValue + selection）；
 * 退格删光标前一个字符；输入过程不发任何网络请求，只有搜索键回调 onSubmit。
 *
 * 中文本期不做：提示文案引导用户走手机扫码网页输入中文。
 *
 * @param initial    初始文本
 * @param onTextChange 文本变化回调（插字 / 删字 / 清空后携带最新全文）
 * @param onSubmit   搜索键回调，唯一触发搜索的入口
 * @param onDismiss  退出回调（预留：由调用方接返回逻辑）
 */
@Composable
fun TvKeyboard(
    initial: String = "",
    onTextChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    inputFocus: FocusRequester = remember { FocusRequester() },
    onFieldDown: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val fieldFocus = inputFocus

    // 外部清空（如调用方重置 query）时同步回本地光标态。
    LaunchedEffect(initial) {
        if (initial != value.text) {
            value = TextFieldValue(initial, TextRange(initial.length))
        }
    }

    fun insert(text: String) {
        val old = value.text
        val pos = value.selection.end.coerceIn(0, old.length)
        val new = old.substring(0, pos) + text + old.substring(pos)
        value = TextFieldValue(new, TextRange(pos + text.length))
        onTextChange(new)
    }

    fun backspace() {
        val old = value.text
        val start = value.selection.start.coerceIn(0, old.length)
        val end = value.selection.end.coerceIn(0, old.length)
        if (old.isEmpty()) return
        val new = when {
            start != end -> old.removeRange(start, end)
            end > 0 -> old.removeRange(end - 1, end)
            else -> return
        }
        val newPos = (if (start != end) start else end - 1).coerceIn(0, new.length)
        value = TextFieldValue(new, TextRange(newPos))
        onTextChange(new)
    }

    fun clear() {
        value = TextFieldValue("", TextRange(0))
        onTextChange("")
    }

    Column(modifier = modifier) {
        SearchReadout(
            value = value,
            focusRequester = fieldFocus,
            onDown = onFieldDown,
            modifier = Modifier.fillMaxWidth(),
        )

        val rows: List<List<KeySpec>> = remember { buildRows() }
        val keyHeight = 48.dp
        val keySpacing = 8.dp
        LazyVerticalGrid(
            columns = GridCells.Fixed(10),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                // 4 行内容固定，恰好放得下，不需要滚动，禁掉滚动避免方向键误触。
                .height(keyHeight * 4 + keySpacing * 3),
            horizontalArrangement = Arrangement.spacedBy(keySpacing),
            verticalArrangement = Arrangement.spacedBy(keySpacing),
            userScrollEnabled = false,
        ) {
            items(rows.flatten()) { key ->
                val index = rows.flatten().indexOf(key)
                KeyCell(
                    spec = key,
                    row = index / 10,
                    isFirstColumn = index % 10 == 0,
                    fieldFocus = fieldFocus,
                    onClick = {
                        when (key) {
                            is KeySpec.Char -> insert(key.text)
                            KeySpec.Space -> insert(" ")
                            KeySpec.Backspace -> backspace()
                            KeySpec.Clear -> clear()
                            KeySpec.Submit -> onSubmit()
                        }
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "支持英文 / 数字；中文请用手机扫码在网页端输入",
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeCaption,
        )
    }
}

private sealed class KeySpec(val label: String) {
    data class Char(val text: String) : KeySpec(text)
    object Space : KeySpec("空格")
    object Backspace : KeySpec("退格")
    object Clear : KeySpec("清空")
    object Submit : KeySpec("搜索")
}

private fun buildRows(): List<List<KeySpec>> = listOf(
    listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { KeySpec.Char(it) },
    "QWERTYUIOP".map { KeySpec.Char(it.toString()) },
    "ASDFGHJKL".map { KeySpec.Char(it.toString()) } + KeySpec.Space,
    "ZXCVBNM".map { KeySpec.Char(it.toString()) } + KeySpec.Backspace + KeySpec.Clear + KeySpec.Submit,
)

/** 只读读数框：关死系统 IME（readOnly），只负责显示文本和光标，输入全部走下方键盘。 */
@Composable
private fun SearchReadout(
    value: TextFieldValue,
    focusRequester: FocusRequester,
    onDown: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = { /* 输入一律由 TvKeyboard 按键驱动，这里不接收系统 IME 写入 */ },
        readOnly = true,
        modifier = modifier
            .height(40.dp)
            // 只读输入框获得焦点后方向键会被当光标移动吃掉，↓ 在这里拦下来交给调用方
            // （跳到结果第一行）；其余方向键保持默认行为。
            .onPreviewKeyEvent { event ->
                if (event.key == KeyDirectionDown && event.type == KeyEventType.KeyDown) {
                    onDown?.invoke()
                    onDown != null
                } else {
                    false
                }
            }
            .focusRequester(focusRequester),
        textStyle = GlassTokens.TypeBodyLarge.copy(color = GlassTokens.Ink),
        cursorBrush = SolidColor(GlassTokens.PrimaryStart),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.None,
            autoCorrect = false,
        ),
        singleLine = true,
        decorationBox = { inner ->
            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .background(
                        color = GlassTokens.SurfaceL2,
                        shape = RoundedCornerShape(GlassTokens.RadiusCard),
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                Text(text = "🔍", color = GlassTokens.PrimaryStart, style = GlassTokens.TypeBodyLarge)
                Spacer(modifier = Modifier.width(GlassTokens.SpaceS))
                Box(modifier = Modifier.weight(1f)) {
                    if (value.text.isEmpty()) {
                        Text(
                            text = "搜索歌曲 / 歌手 / 专辑",
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeBodyLarge,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
                Spacer(modifier = Modifier.width(GlassTokens.SpaceS))
            }
        },
    )
}

@Composable
private fun KeyCell(
    spec: KeySpec,
    row: Int,
    isFirstColumn: Boolean,
    fieldFocus: FocusRequester,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = Modifier
            .height(48.dp)
            .focusProperties {
                // 边界吞键：行1 ↑ 回搜索框；首列 ← 与末行 ↓ 吞掉，不让焦点逃出键盘。
                if (row == 0) up = fieldFocus
                if (isFirstColumn) left = FocusRequester.Cancel
                if (row == 3) down = FocusRequester.Cancel
            }
            .onFocusChanged { focused = it.isFocused }
            .focusIndicator(focused, RoundedCornerShape(GlassTokens.RadiusCard)),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(GlassTokens.RadiusCard)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = GlassTokens.SurfaceL2,
            contentColor = GlassTokens.Ink,
            focusedContainerColor = GlassTokens.SurfaceL3,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = spec.label, style = GlassTokens.TypeBodyLarge)
        }
    }
}
