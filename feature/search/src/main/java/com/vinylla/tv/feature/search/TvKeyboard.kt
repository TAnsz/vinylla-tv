@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.vinylla.tv.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.GlassTokens

/**
 * 电视自绘 QWERTY 键盘。替代系统 IME：电视上没有输入法，
 * 遥控器方向键 + OK 直接在本组件内完成全部输入。
 *
 * 布局：LazyVerticalGrid 固定 10 列 × 4 行，键格 48dp。
 *  行1：1 2 3 4 5 6 7 8 9 0
 *  行2：Q W E R T Y U I O P
 *  行3：A S D F G H J K L 空格
 *  行4：Z X C V B N M 退格 清空 搜索（清空独立成键：电视上长按不可靠）
 *
 * 焦点边界（[keyboardFocusTarget] 是唯一判定处，单测覆盖）：
 *  行1 任意键 ↑ 回上方搜索读数框；行4 任意键 ↓ 交给结果列表；
 *  首列 ← 吞掉、末列 → 吞掉——四个方向都不越出键盘。
 *
 * 输入：OK 在光标处插字、光标随之后移（TextFieldValue + selection）；
 * 退格删光标前一个字符；输入过程不发任何网络请求，只有搜索键回调 [onSubmit]。
 *
 * 中文走手机扫码网页输入（键盘只支持英文 / 数字）。
 *
 * @param onFieldDown 读数框 ↓ 的自定义落点（如 library 的「确认」按钮）；不传则落到键盘首格。
 * @param onFieldUp   读数框 ↑：调用方把焦点交给顶部播放条（未接线时焦点不外逃）。
 * @param resultsFocus 键盘末行 ↓ 的落点（结果列表第一条）。
 */
@Composable
fun TvKeyboard(
    initial: String = "",
    onTextChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    inputFocus: FocusRequester = remember { FocusRequester() },
    onFieldDown: (() -> Unit)? = null,
    onFieldUp: (() -> Unit)? = null,
    resultsFocus: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val fieldFocus = inputFocus
    // 读数框 ↓ 的落点：键盘首格。只读输入框会把方向键当光标移动吃掉，
    // 所以这里显式送焦点，保证「搜索框 ↔ 键盘」这一段一定走得通。
    val firstKeyFocus = remember { FocusRequester() }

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
            onDown = onFieldDown ?: {
                // 兜底落点：键盘首格（requestFocus 在节点未上屏时会抛，这里吞掉不外溢）。
                runCatching { firstKeyFocus.requestFocus() }
                Unit
            },
            onUp = onFieldUp,
            modifier = Modifier.fillMaxWidth(),
        )

        val rows = remember { keyRows() }
        val flat = remember(rows) { rows.flatten() }
        LazyVerticalGrid(
            columns = GridCells.Fixed(KEY_COLUMNS),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SearchTokens.ColumnGap)
                // 4 行内容固定，恰好放得下，禁掉滚动避免方向键误触。
                // 每格含左右/上下各 2dp 的焦点环槽位，所以格子总高 = 键高 + 4dp。
                .height(
                    (SearchTokens.KeyHeight + SearchTokens.FocusRingWidth * 2) * KEY_ROWS +
                        SearchTokens.KeyGap * (KEY_ROWS - 1),
                ),
            horizontalArrangement = Arrangement.spacedBy(SearchTokens.KeyGap),
            verticalArrangement = Arrangement.spacedBy(SearchTokens.KeyGap),
            userScrollEnabled = false,
        ) {
            items(flat.size) { index ->
                val key = flat[index]
                KeyCell(
                    key = key,
                    row = index / KEY_COLUMNS,
                    column = index % KEY_COLUMNS,
                    fieldFocus = fieldFocus,
                    resultsFocus = resultsFocus,
                    focusRequester = if (index == 0) firstKeyFocus else null,
                    onClick = {
                        when (key) {
                            is TvKey.Char -> insert(key.text)
                            TvKey.Space -> insert(" ")
                            TvKey.Backspace -> backspace()
                            TvKey.Clear -> clear()
                            TvKey.Submit -> onSubmit()
                        }
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(SearchTokens.RowGap))
        Text(
            text = "支持英文 / 数字；中文请用手机扫码在网页端输入",
            color = GlassTokens.InkMuted,
            style = SearchTokens.TypeMeta,
            maxLines = 2,
        )
    }
}

/** 键的语义类型：字符键 + 四个功能键（图标键一律走 Icons，不放文字当图标）。 */
internal sealed class TvKey(val contentDescription: String) {
    data class Char(val text: String) : TvKey(text)
    object Space : TvKey("空格")
    object Backspace : TvKey("退格")
    object Clear : TvKey("清空")
    object Submit : TvKey("搜索")
}

/** 键面图标：功能键用图标，字符键没有图标。 */
internal val TvKey.icon: ImageVector?
    get() = when (this) {
        TvKey.Space -> Icons.Rounded.SpaceBar
        TvKey.Backspace -> Icons.Rounded.Backspace
        TvKey.Clear -> Icons.Rounded.Clear
        TvKey.Submit -> Icons.Rounded.Search
        is TvKey.Char -> null
    }

/** 键盘网格（10 列 × 4 行，共 40 键）；行序即焦点上下的行走顺序。 */
internal fun keyRows(): List<List<TvKey>> = listOf(
    listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { TvKey.Char(it) },
    "QWERTYUIOP".map { TvKey.Char(it.toString()) },
    "ASDFGHJKL".map { TvKey.Char(it.toString()) } + TvKey.Space,
    "ZXCVBNM".map { TvKey.Char(it.toString() ) } + TvKey.Backspace + TvKey.Clear + TvKey.Submit,
)

/**
 * 把 [keyboardFocusTarget] 的规则挂到 focusProperties 上：边界键一律吞掉，
 * 只有「首行 ↑」「末行 ↓」有跨区块落点。
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal fun FocusProperties.applyKeyboardBoundary(
    row: Int,
    column: Int,
    fieldFocus: FocusRequester,
    resultsFocus: FocusRequester?,
) {
    up = if (keyboardFocusTarget(row, column, down = false, right = null) == FocusTarget.Input) {
        fieldFocus
    } else {
        FocusRequester.Cancel
    }
    down = when (keyboardFocusTarget(row, column, down = true, right = null)) {
        FocusTarget.Results -> resultsFocus ?: FocusRequester.Cancel
        FocusTarget.Move -> FocusRequester.Default
        else -> FocusRequester.Cancel
    }
    left = if (keyboardFocusTarget(row, column, down = null, right = false) == FocusTarget.Stay) {
        FocusRequester.Cancel
    } else {
        FocusRequester.Default
    }
    right = if (keyboardFocusTarget(row, column, down = null, right = true) == FocusTarget.Stay) {
        FocusRequester.Cancel
    } else {
        FocusRequester.Default
    }
}

/** 只读读数框：关死系统 IME（readOnly），只负责显示文本和光标，输入全部走下方键盘。 */
@Composable
private fun SearchReadout(
    value: TextFieldValue,
    focusRequester: FocusRequester,
    onDown: (() -> Unit)?,
    onUp: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(SearchTokens.Radius)
    BasicTextField(
        value = value,
        onValueChange = { /* 输入一律由 TvKeyboard 按键驱动，这里不接收系统 IME 写入 */ },
        readOnly = true,
        modifier = modifier
            .height(48.dp)
            // 只读输入框获得焦点后方向键会被当光标移动吃掉，↓ / ↑ 在这里拦下来交给调用方
            // （↓ 进结果列表，↑ 回播放条）；其余方向键保持默认行为。
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when (event.key) {
                        Key.DirectionDown -> {
                            onDown?.invoke()
                            onDown != null
                        }

                        Key.DirectionUp -> {
                            onUp?.invoke()
                            onUp != null
                        }

                        else -> false
                    }
                }
            }
            .focusRequester(focusRequester),
        textStyle = SearchTokens.TypeRowTitle.copy(color = GlassTokens.Ink),
        cursorBrush = SolidColor(GlassTokens.PrimaryStart),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.None,
            autoCorrect = false,
        ),
        singleLine = true,
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(shape)
                    .background(GlassTokens.SurfaceL2)
                    .padding(horizontal = SearchTokens.ColumnGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = GlassTokens.PrimaryStart,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(SearchTokens.ColumnGap))
                Box(modifier = Modifier.weight(1f)) {
                    if (value.text.isEmpty()) {
                        Text(
                            text = "搜索歌曲 / 歌手 / 专辑",
                            color = GlassTokens.InkMuted,
                            style = SearchTokens.TypeRowTitle,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            }
        },
    )
}

@Composable
private fun KeyCell(
    key: TvKey,
    row: Int,
    column: Int,
    fieldFocus: FocusRequester,
    resultsFocus: FocusRequester?,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SearchTokens.Radius)
    val icon = key.icon

    // 外层留 4dp 槽位：焦点环外偏 2dp + 描边 2dp，不被网格或父容器裁掉。
    Box(
        modifier = Modifier
            .height(SearchTokens.KeyHeight + SearchTokens.FocusRingWidth * 2)
            .padding(SearchTokens.FocusRingWidth)
            .pageFocusRing(focused = focused, shape = shape)
            .focusProperties { applyKeyboardBoundary(row, column, fieldFocus, resultsFocus) },
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(SearchTokens.KeyHeight)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = key.contentDescription },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
                focusedContainerColor = GlassTokens.SurfaceL3,
                focusedContentColor = GlassTokens.PrimaryStart,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().height(SearchTokens.KeyHeight),
                contentAlignment = Alignment.Center,
            ) {
                if (icon == null) {
                    Text(text = (key as TvKey.Char).text, style = SearchTokens.TypeKey, maxLines = 1)
                } else {
                    Icon(imageVector = icon, contentDescription = key.contentDescription, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
