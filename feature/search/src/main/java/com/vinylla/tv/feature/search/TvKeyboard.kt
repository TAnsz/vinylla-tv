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
import com.vinylla.tv.designsystem.focusIndicatorOuter

/**
 * 电视键盘的输入状态：只读光标 + 字符插入 / 退格 / 清空。
 *
 * 拆成独立的状态持有者，是因为搜索页要把「搜索框」放在页顶（占 60% 宽）、
 * 「键盘网格」放在左栏（占 55%），两块不在同一个 Column 里，但共用同一份文本。
 */
internal class TvKeyboardState(
    initial: String,
    private val onTextChange: (String) -> Unit,
) {
    var value by mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
        private set

    /** 外部文本变化（如手机扫码回填、清空）时同步光标位置。 */
    fun syncFromExternal(text: String) {
        if (text != value.text) {
            value = TextFieldValue(text, TextRange(text.length))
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
}

/** 记住输入状态并跟随外部文本变化。 */
@Composable
internal fun rememberTvKeyboardState(
    initial: String,
    onTextChange: (String) -> Unit,
): TvKeyboardState {
    val state = remember { TvKeyboardState(initial, onTextChange) }
    LaunchedEffect(initial) { state.syncFromExternal(initial) }
    return state
}

/**
 * 搜索框（solid 药丸）：高度 48dp，底 [SearchTokens.Container]，放大镜图标 24dp，
 * 占位文案「搜索歌曲、歌手、专辑」18sp；焦点态 2dp 主色环外偏 2dp。
 *
 * 只读（readOnly）：电视上没有输入法，文本只能由下方键盘写入。
 * 方向键：↓ 交给调用方（进键盘首格），↑ 交给调用方（去播放条）。
 */
@Composable
internal fun TvSearchField(
    state: TvKeyboardState,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    onDown: (() -> Unit)? = null,
    onUp: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SearchTokens.SearchFieldHeight / 2)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(SearchTokens.FocusSlot)
            .focusIndicatorOuter(focused = focused, shape = shape, outerOffset = SearchTokens.FocusRingOffset),
    ) {
        BasicTextField(
            value = state.value,
            onValueChange = { /* 输入一律由键盘按键驱动，这里不接收系统 IME 写入 */ },
            readOnly = true,
            modifier = Modifier
                .fillMaxWidth()
                .height(SearchTokens.SearchFieldHeight)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                // 只读输入框会把方向键当光标移动吃掉，↓ / ↑ 在这里拦下来交给调用方。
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
                },
            textStyle = SearchTokens.TypeRowTitle.copy(color = SearchTokens.Ink),
            cursorBrush = SolidColor(SearchTokens.Primary),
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
                        .height(SearchTokens.SearchFieldHeight)
                        .clip(shape)
                        .background(if (focused) SearchTokens.ContainerHigh else SearchTokens.Container)
                        .padding(horizontal = SearchTokens.SpaceLg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 图标本体 24dp、垂直居中（图标偏上/偏左的老问题在这里定死）。
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = if (focused) SearchTokens.Primary else SearchTokens.InkMuted,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(SearchTokens.Gutter))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (state.value.text.isEmpty()) {
                            Text(
                                text = "搜索歌曲、歌手、专辑",
                                color = SearchTokens.InkMuted,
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
}

/**
 * 按键网格：固定 10 列 × 4 行、键高 48dp、间距 8dp。
 *
 * 焦点边界（[keyboardFocusTarget] 是唯一判定处，单测覆盖）：
 *  首行 ↑ 回搜索框；末行 ↓ 交给结果列表；首列 ← / 末列 → 吞掉——四个方向都不越出键盘。
 *
 * @param resultsFocus 键盘末行 ↓ 的落点（结果列表第一条）。
 * @param firstKeyFocus 键盘首格的 requester（搜索框 ↓ 的落点由调用方持有并传进来）。
 */
@Composable
internal fun TvKeyboardGrid(
    state: TvKeyboardState,
    fieldFocus: FocusRequester,
    resultsFocus: FocusRequester?,
    firstKeyFocus: FocusRequester,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember { keyRows() }
    val flat = remember(rows) { rows.flatten() }

    LazyVerticalGrid(
        columns = GridCells.Fixed(KEY_COLUMNS),
        modifier = modifier
            .fillMaxWidth()
            // 4 行固定，恰好放得下；禁掉滚动避免方向键误触。
            .height(
                (SearchTokens.KeyHeight + SearchTokens.FocusSlot * 2 + SearchTokens.KeyGap) * KEY_ROWS -
                    SearchTokens.KeyGap,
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
                        is TvKey.Char -> state.insert(key.text)
                        TvKey.Space -> state.insert(" ")
                        TvKey.Backspace -> state.backspace()
                        TvKey.Clear -> state.clear()
                        TvKey.Submit -> onSubmit()
                    }
                },
            )
        }
    }
}

/**
 * 独立键盘（搜索框 + 键盘网格）——给弹层里的命名输入用（library 的「新建/重命名」）。
 * 搜索页自己的布局是「搜索框在页顶、键盘在左栏」，所以走 [TvSearchField] + [TvKeyboardGrid]。
 *
 * @param onFieldDown 搜索框 ↓ 的自定义落点（如「确认」按钮）；不传则落到键盘首格。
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
    val state = rememberTvKeyboardState(initial, onTextChange)
    val firstKeyFocus = remember { FocusRequester() }

    Column(modifier = modifier) {
        TvSearchField(
            state = state,
            focusRequester = inputFocus,
            onDown = onFieldDown ?: {
                runCatching { firstKeyFocus.requestFocus() }
                Unit
            },
            onUp = onFieldUp,
        )
        Spacer(modifier = Modifier.height(SearchTokens.Gutter))
        TvKeyboardGrid(
            state = state,
            fieldFocus = inputFocus,
            resultsFocus = resultsFocus,
            firstKeyFocus = firstKeyFocus,
            onSubmit = onSubmit,
            modifier = Modifier,
        )
        Spacer(modifier = Modifier.height(SearchTokens.SpaceXs))
        Text(
            text = "支持英文 / 数字；中文请用手机扫码在网页端输入",
            color = SearchTokens.InkMuted,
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
    "ZXCVBNM".map { TvKey.Char(it.toString()) } + TvKey.Backspace + TvKey.Clear + TvKey.Submit,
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

/**
 * 单个键：底 [SearchTokens.Container]、圆角 12dp、键面文字 16sp / 图标 20dp 居中；
 * 焦点态底色转 [SearchTokens.ContainerHigh] + 2dp 主色环（外偏 2dp），不填满主色。
 */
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
    val shape = RoundedCornerShape(SearchTokens.RadiusCard)
    val icon = key.icon

    // 外层留 4dp 槽位：焦点环外偏 2dp + 描边 2dp，不被网格或父容器裁掉。
    Box(
        modifier = Modifier
            .height(SearchTokens.KeyHeight + SearchTokens.FocusSlot * 2)
            .padding(SearchTokens.FocusSlot)
            .focusIndicatorOuter(focused = focused, shape = shape, outerOffset = SearchTokens.FocusRingOffset)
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
                containerColor = SearchTokens.Container,
                contentColor = SearchTokens.Ink,
                focusedContainerColor = SearchTokens.ContainerHigh,
                focusedContentColor = SearchTokens.Ink,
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
                    // 图标本体 20dp，在 48dp 键内水平垂直都居中。
                    Icon(
                        imageVector = icon,
                        contentDescription = key.contentDescription,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

