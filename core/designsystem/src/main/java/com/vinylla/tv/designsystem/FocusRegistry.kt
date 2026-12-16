package com.vinylla.tv.designsystem

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester

/**
 * 焦点契约 v1 §1/§2/§4 · 单一焦点注册表（每页一张，控件不许自建 FocusRequester）。
 *
 * - **单一事实源**：焦点位置只有 `focusedKey` 一个字符串（格式 `页:列表:index`），
 *   row/index 全部从 key 派生；页面内禁止自存 focusedIndex。
 * - **单一注册表**：每页一张 `key → FocusRequester` 表；页面用 [rememberFocusRegistry]
 *   创建，控件经 [register] 挂 requester，经 [request] 请求焦点。
 * - **移动靠声明（§4）**：每个列表声明 `axis + itemCount + 跨区入口 key`
 *   （[DeclaredList]），禁止 onMoveLeft/onMoveRight 回调互跳；方向目标由
 *   [move] 按声明算出。
 * - **滚动不猜（§5）**：目标 offset 由 key 的 index 算出（[targetIndex]），
 *   配 LazyListState.scrollToItem 弹簧跟，不用 scrollIntoView/BringIntoView。
 *
 * 纯逻辑（无 Compose 状态依赖，可 JVM 单测）；key 解析在 [FocusKey]。
 */
class FocusRegistry(private val page: String) {

    private val requesters = LinkedHashMap<String, FocusRequester>()

    /** 挂载控件：key → requester（同 key 重复挂载以后者为准）。 */
    fun register(key: String, requester: FocusRequester) {
        requesters[key] = requester
    }

    /** 控件自建 requester 的唯一合法入口（挂进注册表）。 */
    fun newRequester(key: String): FocusRequester =
        FocusRequester().also { register(key, it) }

    /** 查 requester（未注册返回 null）。 */
    fun requester(key: String): FocusRequester? = requesters[key]

    /** 请求焦点：key 不存在时安全空操作。 */
    fun request(key: String) {
        runCatching { requesters[key]?.requestFocus() }
    }

    /** 当前页名。 */
    fun pageName(): String = page
}

/** @Composable 入口：每页一张注册表。 */
@Composable
fun rememberFocusRegistry(page: String): FocusRegistry = remember(page) { FocusRegistry(page) }

/**
 * 焦点 key（§1 单一事实源，格式 `页:列表:index`）。
 * 纯字符串工具，JVM 可单测。
 */
object FocusKey {
    fun of(page: String, list: String, index: Int): String = "$page:$list:$index"

    /** 解析失败（格式不符/负 index）返回 null。 */
    fun parse(key: String): Triple<String, String, Int>? {
        val parts = key.split(':')
        if (parts.size != 3) return null
        val index = parts[2].toIntOrNull() ?: return null
        if (index < 0) return null
        return Triple(parts[0], parts[1], index)
    }

    fun page(key: String): String? = parse(key)?.first
    fun list(key: String): String? = parse(key)?.second
    fun index(key: String): Int? = parse(key)?.third
}

/**
 * §4 移动靠声明：一个可滚动列表的声明（axis + itemCount + 跨区入口）。
 * 方向目标全部由 [FocusNav.move] 按声明算出，不做几何猜测。
 */
data class DeclaredList(
    /** 列表 id（key 中段），如 "results"、"keyboard"、"library-left"。 */
    val id: String,
    /** 主滚动轴：Vertical / Horizontal。 */
    val axis: Axis,
    /** 条目数（键盘场景 = 行数或列数，按 axis 语义）。 */
    val itemCount: Int,
    /** 每行条数（Grid/键盘用；=1 时退化为单列/单行列表）。 */
    val columnsPerRow: Int = 1,
    /** 跨区入口：本列表边缘按「离开轴」方向时要去的 key（null = 边界吞键）。 */
    val exitKeys: Map<Direction, String> = emptyMap(),
)

enum class Axis { Vertical, Horizontal }
enum class Direction { Up, Down, Left, Right }

/**
 * §4/§5 方向导航与滚动目标（纯函数，JVM 可单测）。
 */
object FocusNav {

    /**
     * 方向移动目标：返回新 key 或 null（该方向无目标 = 边界吞键）。
     * 单列列表：Up/Down 在列表内移，Left/Right 走 exitKeys；
     * 多列（键盘）：Left/Right 行内移动（clamp），Up/Down 换行（clamp），越界走 exitKeys。
     */
    fun move(current: String, delta: Direction, list: DeclaredList): String? {
        val parsed = FocusKey.parse(current) ?: return null
        val (_, listId, index) = parsed
        require(listId == list.id) { "key $current 不属于列表 ${list.id}" }
        val cols = list.columnsPerRow.coerceAtLeast(1)
        val atRowStart = index % cols == 0
        val atRowEnd = index % cols == cols - 1
        // 单列列表：左右无列表内移动，直接走跨区入口（未声明 = 吞键）。
        if (cols == 1 && (delta == Direction.Left || delta == Direction.Right)) {
            return list.exitKeys[delta]
        }
        // 多列网格：行首按 Left / 行尾按 Right 走跨区入口（不许跨行跳）。
        if (cols > 1 && delta == Direction.Left && atRowStart) return list.exitKeys[delta]
        if (cols > 1 && delta == Direction.Right && atRowEnd) return list.exitKeys[delta]
        val next: Int = when (delta) {
            Direction.Up -> index - cols
            Direction.Down -> index + cols
            Direction.Left -> index - 1
            Direction.Right -> index + 1
        }
        val inBounds = when (delta) {
            Direction.Up, Direction.Left -> next >= 0
            Direction.Down, Direction.Right -> next < list.itemCount
        }
        // 越界 = 走声明了的跨区入口；未声明 = 吞键。
        if (!inBounds) return list.exitKeys[delta]
        return FocusKey.of(parsed.first, list.id, next)
    }

    /** §5 滚动目标：按 key 的 index 算目标条目（不用 scrollIntoView 猜）。 */
    fun targetIndex(current: String): Int = FocusKey.index(current) ?: 0

    /** LazyList 滚动目标条目（§5：offset 由 key 算出，scrollToItem 弹簧跟）。 */
    fun scrollTarget(current: String, state: LazyListState): Int = targetIndex(current)
}

/**
 * 二级页（详情）→ 列表 BACK 的「是否刚从详情返回」状态机（纯逻辑，可单测）。
 *
 * 12-16 回归：rail ↑/↓ 切页进入列表页时焦点必须留在 rail；只有从详情页 BACK
 * 回列表的那一下，列表页才自动把焦点落到首项（保住「详情→列表→rail」三级退）。
 */
data class DetailReturnState(val wasInDetail: Boolean = false) {
    /** 收到详情态变化：detailOpen=true 时记下「打开过详情」。 */
    fun onDetail(detailOpen: Boolean): DetailReturnState =
        if (detailOpen) copy(wasInDetail = true) else this

    /** 当前是否刚回到列表：未在详情且此前打开过详情（详情→列表 BACK）。 */
    fun returningToList(detailOpen: Boolean): Boolean = !detailOpen && wasInDetail
}
