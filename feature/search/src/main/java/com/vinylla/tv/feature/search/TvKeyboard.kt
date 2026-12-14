@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.vinylla.tv.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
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
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.focusRingOuter
import com.vinylla.tv.designsystem.FocusKey
import com.vinylla.tv.designsystem.FocusRegistry
import com.vinylla.tv.designsystem.vinyllaFocusScale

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
 * 搜索框（solid 药丸）：高度 48dp，底 [GlassTokens.SurfaceL2]，放大镜图标 24dp，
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
    /** BACK：搜索框上再按返回 = 离开本页（回 rail）；不传则交给上层默认处理。 */
    onBack: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SearchFieldHeight / 2)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(GlassTokens.SpaceXs)
            .focusRingOuter(focused = focused, shape = shape),
    ) {
        BasicTextField(
            value = state.value,
            onValueChange = { /* 输入一律由键盘按键驱动，这里不接收系统 IME 写入 */ },
            readOnly = true,
            modifier = Modifier
                .fillMaxWidth()
                .height(SearchFieldHeight)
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

                            // BACK 不许被静默吞掉：搜索框上是「离开本页」，没接就放行给上层。
                            Key.Back -> {
                                onBack?.invoke()
                                onBack != null
                            }

                            else -> false
                        }
                    }
                },
            textStyle = GlassTokens.TypeRow.copy(color = GlassTokens.Ink),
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
                        .height(SearchFieldHeight)
                        .clip(shape)
                        .background(if (focused) GlassTokens.SurfaceL3 else GlassTokens.SurfaceL2)
                        .padding(horizontal = GlassTokens.SpaceL),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 图标本体 24dp、垂直居中（图标偏上/偏左的老问题在这里定死）。
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = if (focused) GlassTokens.PrimaryStart else GlassTokens.InkMuted,
                        modifier = Modifier.size(GlassTokens.IconLg),
                    )
                    Spacer(modifier = Modifier.width(GlassTokens.SpaceM))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (state.value.text.isEmpty()) {
                            Text(
                                text = "搜索歌曲、歌手、专辑",
                                color = GlassTokens.InkMuted,
                                style = GlassTokens.TypeRow,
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
 * 按键网格（按设计稿 `search.png`）：QWERTY 三行 + 空格行，
 * 键高 48dp、键间距 4dp，行内按 10 个单位列分配宽度并居中——
 * 字符键 1 单位、退格 3、空格 7、「搜索」3。
 *
 * 焦点边界（[keyboardNavTable] 是唯一判定处，单测覆盖）：
 *  首行 ↑ 回搜索框；末行 ↓ 交给结果列表；行首 ← / 行末 → 停住——四个方向都不越出键盘。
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
    /** 可选注册表（契约 §2）：传了就把 40 个键登记成 `页:key:r*10+c`，不传保持组件内生成。 */
    registry: FocusRegistry? = null,
    page: String = "keyboard",
) {
    val rows = remember { keyRows() }
    val gap = GlassTokens.SpaceXs

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // 一个「单位列」宽度：10 个单位 + 9 个键间距铺满可用宽度。
        val unit = (maxWidth - gap * (KEY_COLUMNS - 1)) / KEY_COLUMNS
        // 显式焦点链：每个键一个 requester，四方向目标由纯函数 [keyboardNavTable] 算出。
        // 不用几何导航——四行键宽不同又整行居中，上下两行的列不重叠，↑ 会找不到目标。
        val keyFocus = remember(rows, registry, page) {
            rows.mapIndexed { row, keys ->
                keys.mapIndexed { column, _ ->
                    val key = FocusKey.of(page, "key", row * KEY_COLUMNS + column)
                    registry?.let { reg -> reg.requester(key) ?: reg.newRequester(key) } ?: FocusRequester()
                }
            }
        }
        val navTable = remember(rows, unit, gap) {
            keyboardNavTable(keyWidthUnits(rows), unit.value, gap.value)
        }

        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            rows.forEachIndexed { rowIndex, keys ->
                val units = keys.sumOf { keyUnits(it) }
                // 不足 10 单位的行（ASDF 9 / ZXCV+退格 10）左右居中。
                // 居中量走纯函数 [keyRowLeading]（含「Spacer 自己吃一格 gap」的修正），单测可核。
                val leadingWidth = keyRowLeading(unit = unit, gap = gap, units = units)
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    if (leadingWidth > 0.dp) {
                        Spacer(modifier = Modifier.width(leadingWidth))
                    }
                    keys.forEachIndexed { column, key ->
                        val span = keyUnits(key)
                        KeyCell(
                            key = key,
                            nav = navTable[rowIndex][column],
                            width = unit * span + gap * (span - 1),
                            focusRequester = if (rowIndex == 0 && column == 0) firstKeyFocus else keyFocus[rowIndex][column],
                            focusGrid = keyFocus,
                            firstKeyFocus = firstKeyFocus,
                            fieldFocus = fieldFocus,
                            resultsFocus = resultsFocus,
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
    /** 可选注册表（契约 §2）；默认 null 时行为与原来完全一致（library 复用它不受影响）。 */
    registry: FocusRegistry? = null,
    page: String = "keyboard",
) {
    val state = rememberTvKeyboardState(initial, onTextChange)
    // 传了注册表：input 与首键都登记进本页表；没传：维持组件内生成（library 复用零改动）。
    val fieldRequester = remember(registry, page, inputFocus) {
        registry?.let { reg ->
            val key = FocusKey.of(page, "input", 0)
            reg.requester(key) ?: reg.newRequester(key)
        } ?: inputFocus
    }
    val firstKeyFocus = remember(registry, page) {
        registry?.let { reg ->
            val key = FocusKey.of(page, "key", 0)
            reg.requester(key) ?: reg.newRequester(key)
        } ?: FocusRequester()
    }

    Column(modifier = modifier) {
        TvSearchField(
            state = state,
            focusRequester = fieldRequester,
            onDown = onFieldDown ?: {
                runCatching { firstKeyFocus.requestFocus() }
                Unit
            },
            onUp = onFieldUp,
        )
        Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
        TvKeyboardGrid(
            state = state,
            fieldFocus = fieldRequester,
            resultsFocus = resultsFocus,
            firstKeyFocus = firstKeyFocus,
            onSubmit = onSubmit,
            modifier = Modifier,
            registry = registry,
            page = page,
        )
        Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
        Text(
            text = "支持英文；中文请用手机扫码在网页端输入",
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeCaption,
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
        TvKey.Backspace -> Icons.AutoMirrored.Rounded.Backspace
        TvKey.Clear -> Icons.Rounded.Clear
        TvKey.Submit -> Icons.Rounded.Search
        is TvKey.Char -> null
    }

/**
 * 键盘网格（按稿：QWERTY 三行 + 空格行）；行序即焦点上下的行走顺序。
 *
 * 稿中没有数字行和独立的「清空」键：清空在页顶工具栏，提交用空格行右侧的「搜索」键
 * （稿里空格键整行铺满，这里让出 3 个单位给提交，否者搜索词没有提交入口）。
 */
internal fun keyRows(): List<List<TvKey>> = listOf(
    "QWERTYUIOP".map { TvKey.Char(it.toString()) },
    "ASDFGHJKL".map { TvKey.Char(it.toString()) },
    "ZXCVBNM".map { TvKey.Char(it.toString()) } + TvKey.Backspace,
    listOf(TvKey.Space, TvKey.Submit),
)

/** 键宽度（以 10 单位栅格计）：字符键 1、退格 3、空格 7、「搜索」3。 */
internal fun keyUnits(key: TvKey): Int = when (key) {
    is TvKey.Char -> 1
    TvKey.Backspace -> 3
    TvKey.Space -> 7
    TvKey.Submit -> 3
    TvKey.Clear -> 1
}

/**
 * 把 [keyboardNavTable] 算好的四方向目标挂到**键节点自己的** focusProperties 上：
 * 首行 ↑ → 搜索框、末行 ↓ → 结果面板，行首/行尾 ←/→ 停住（Cancel，不吞事件）。
 *
 * 注意：这个函数必须作用在焦点节点那条修饰符链上（`focusRequester` 之后、`clickable` 之前），
 * 挂在外面包一层的 Box 上不会生效。
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal fun FocusProperties.applyKeyNav(
    nav: KeyNav,
    requesterAt: (KeyPos) -> FocusRequester,
    fieldFocus: FocusRequester,
    resultsFocus: FocusRequester?,
) {
    // 上下：表里算好的目标（首行 null → 搜索框，末行 null → 结果面板）。
    up = nav.up?.let(requesterAt) ?: fieldFocus
    down = nav.down?.let(requesterAt) ?: (resultsFocus ?: FocusRequester.Cancel)
    // 左右：行首/行尾停住（Cancel = 不动焦点，只是不跳走，事件不吞）。
    left = nav.left?.let(requesterAt) ?: FocusRequester.Cancel
    right = nav.right?.let(requesterAt) ?: FocusRequester.Cancel
}

/**
 * 单个键：底 [GlassTokens.SurfaceL2]、圆角 12dp、键面文字 16sp / 图标 20dp 居中；
 * 焦点态底色转 [GlassTokens.SurfaceL3] + 2dp 主色环（外偏 2dp），不填满主色。
 */
@Composable
private fun KeyCell(
    key: TvKey,
    nav: KeyNav,
    width: androidx.compose.ui.unit.Dp,
    focusRequester: FocusRequester,
    focusGrid: List<List<FocusRequester>>,
    firstKeyFocus: FocusRequester,
    fieldFocus: FocusRequester,
    resultsFocus: FocusRequester?,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)
    val icon = key.icon
    // (0,0) 的节点挂的是 firstKeyFocus，表里的目标也要指回同一个实例。
    val requesterAt: (KeyPos) -> FocusRequester = { pos ->
        if (pos.row == 0 && pos.column == 0) firstKeyFocus else focusGrid[pos.row][pos.column]
    }

    // 外层留 4dp 槽位：焦点环外偏 2dp + 描边 2dp，不被网格或父容器裁掉。
    Box(
        modifier = Modifier
            .width(width)
            .height(SearchKeyHeight + GlassTokens.SpaceXs * 2)
            .padding(GlassTokens.SpaceXs),
    ) {
        // 契约 §3：确定键走 VinyllaPressable；四方向目标仍由 [applyKeyNav] 显式绑定。
        PressableSurface(
            onClick = onClick,
            shape = shape,
            focused = focused,
            onFocusedChange = { focused = it },
            modifier = Modifier
                .fillMaxWidth()
                .height(SearchKeyHeight)
                // focusProperties 必须挂在**焦点节点自己**这条链上、且在 clickable 之前：
                // 挂在外面包一层的 Box 上不会生效（上一版就是这么失效的——首行 ↑ 回搜索框
                // 和行首 ← 停住两条规则根本没落到键节点上）。
                .focusProperties { applyKeyNav(nav, requesterAt, fieldFocus, resultsFocus) },
            focusRequester = focusRequester,
            label = key.contentDescription,
            colors = androidx.tv.material3.SurfaceDefaults.colors(
                containerColor = if (focused) GlassTokens.SurfaceL3 else GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
            ),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().height(SearchKeyHeight),
                contentAlignment = Alignment.Center,
            ) {
                if (icon == null) {
                    Text(text = (key as TvKey.Char).text, style = GlassTokens.TypeRow, maxLines = 1)
                } else {
                    // 图标本体 20dp，在 48dp 键内水平垂直都居中。
                    Icon(
                        imageVector = icon,
                        contentDescription = key.contentDescription,
                        modifier = Modifier.size(GlassTokens.IconMd),
                    )
                }
            }
        }
    }
}
