package com.vinylla.tv

import com.vinylla.tv.designsystem.GlassTokens

/**
 * rail ↔ 内容区焦点状态机（纯逻辑，无 Compose 依赖，可单测）。
 *
 * 规则（总管 12-13 拍板）：
 * 1. rail 上 ↑/↓ = 只切页（onRailMove 返回新页号），焦点留在 rail 那一项，不进内容区；
 * 2. → 或确定 = 进内容区（enterContent），落该页首焦点；
 * 3. ← 从内容区回 rail，回到「进入前那一项」（lastRailIndex），不是第一项；
 * 4. Back 在内容区 = 回 rail（同项）；在 rail 根层 = 不退出 App（由外层双击退出逻辑接管）；
 * 5. 切页不重置焦点：页面焦点只在显式 enterContent 时交给页面；
 * 6. rail 内连续 ↓ 走完全部项，每停一项切页，焦点不出 rail。
 */
data class RailFocusState(
    /** 当前 rail 选中项（=当前页）。 */
    val selectedIndex: Int,
    /** 焦点是否在 rail 上（false = 在内容区）。 */
    val focusOnRail: Boolean,
    /** 最后一次「从内容区 ← 回 rail」应回到的项。 */
    val lastRailIndex: Int,
) {
    companion object {
        fun initial(initialIndex: Int = 0) = RailFocusState(
            selectedIndex = initialIndex,
            focusOnRail = true,
            lastRailIndex = initialIndex,
        )
    }

    /**
     * rail 上按 ↑/↓：切页、焦点留 rail。index 越界钳制，焦点不出 rail。
     * @param delta +1 下移，-1 上移。
     */
    fun onRailMove(delta: Int, itemCount: Int): RailFocusState {
        val next = (selectedIndex + delta).coerceIn(0, itemCount - 1)
        return copy(selectedIndex = next, focusOnRail = true, lastRailIndex = next)
    }

    /** rail 上按 → 或确定：进内容区（页面把焦点交给该页首焦点）。 */
    fun onEnterContent(): RailFocusState = copy(focusOnRail = false, lastRailIndex = selectedIndex)

    /** 内容区按 ←（最左列）或 Back：回 rail 的「上次那一项」。 */
    fun onBackToRail(): RailFocusState = copy(
        selectedIndex = lastRailIndex,
        focusOnRail = true,
    )

    /**
     * 「回 rail」的幂等动作（总管 12-16 BACK 回归修法）：
     * 已在 rail（focusOnRail=true）→ 原样返回（只把焦点落到当前项，不改页）；
     * 在内容区 → 回 lastRailIndex 并置 focusOnRail=true。
     * 容器 BACK / 各页出口都走它，任意位置按 BACK 一次就回 rail 当前项。
     */
    fun backToRail(): RailFocusState =
        if (focusOnRail) this else copy(selectedIndex = lastRailIndex, focusOnRail = true)

/** rail 根层按 Back：吃掉（不退出），状态不变。 */
fun onBackAtRail(): RailFocusState = this
}

/**
 * rail 焦点容器回调的「焦点事实」语义（总管 12-16 BACK 回归修法）：
 * - 某项获得焦点（index ≥ 0）→ focusOnRail = true；
 * - rail 容器整体失焦（index = -1）→ focusOnRail = false（不写 selected/lastRailIndex，
 *   避免状态机漂移：进内容后 rail 失焦必须反映为 focusOnRail=false，否则 BACK 回不了 rail）。
 * 纯函数，单测钉死（RailFocusStateTest）。
 */
fun RailFocusState.onRailFocusFact(index: Int): RailFocusState = if (index >= 0) {
    copy(selectedIndex = index, lastRailIndex = index, focusOnRail = true)
} else {
    copy(focusOnRail = false)
}

/**
 * 双击返回退出判定（纯函数，可单测）。
 *
 * 规则：rail 根层第一次按 Back → [SHOW_HINT]；窗口内（默认 2s）再按 → [EXIT]；
 * 超窗 → 重新 [SHOW_HINT]；内容区/弹层内（调用方自行判断）不透传、不走本函数。
 */
enum class ExitBackPressResult { SHOW_HINT, EXIT }

object ExitBackPress {
    /** 默认双击窗口：2000ms。 */
    const val WINDOW_MS = 2_000L

    /**
     * @param now 当前时间戳（SystemClock.elapsedRealtime()）。
     * @param lastPressAt 上一次按 Back 的时间戳；0 表示从未按过（或已超窗重置）。
     */
    fun maybeExit(now: Long, lastPressAt: Long, windowMs: Long = WINDOW_MS): ExitBackPressResult =
        if (lastPressAt > 0 && now - lastPressAt <= windowMs) {
            ExitBackPressResult.EXIT
        } else {
            ExitBackPressResult.SHOW_HINT
        }
}

/** rail 项标签高度预算的纯检查（防「播放列表」换行）：164dp 宽下 4 字 14sp 单行放得下。 */
object RailLayout {
    /** rail 宽度（稿 17.2% ≈165dp，取 4 的倍数）。 */
    const val RAIL_WIDTH_DP = 164

    /**
     * 标签可用宽：rail 宽 − 左右内边距(10×2) − 图标24 − 间距6 = 114dp；
     * 14sp 中文 4 字约 4×14=56sp 宽（< 114dp），单行放得下。
     */
    fun labelFitsOneLine(railWidthDp: Int = RAIL_WIDTH_DP, labelChars: Int = 4): Boolean {
        val labelWidth = labelChars * 14
        val available = railWidthDp - 20 - GlassTokens.IconLg.value.toInt() - 6
        return labelWidth <= available
    }
}

/**
 * 每页「首焦点 key」声明表（焦点契约：容器请求的 requester 必须挂在该页
 * 首个可聚焦控件上）。6 页全量声明、非空断言在单测钉死；
 * 挂载事实见 MainActivity 各页 entryFocus=contentFocus → 页内控件。
 */
object PageEntry {
    /** 页号 → 首焦点说明（页号与 MainActivity TAB_* 一致）。 */
    val ENTRY_KEYS: Map<Int, String> = mapOf(
        0 to "home:chips:0",            // 首页：平台 chip 首颗
        1 to "library:left:0",          // 播放列表：左栏首行
        2 to "playlist:playall:0",      // 歌单详情：「播放全部」
        3 to "toplist:cards:0",         // 榜单：首卡
        4 to "search:input:0",          // 搜索：搜索框
        5 to "settings:chips:0",        // 设置：音乐平台首 chip
    )

    fun keyFor(tab: Int): String? = ENTRY_KEYS[tab]
}
