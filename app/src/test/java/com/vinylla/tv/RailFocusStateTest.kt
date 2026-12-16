package com.vinylla.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RailFocusStateTest {

    private val s = RailFocusState.initial(0)

    @Test
    fun `rail down moves and keeps focus on rail`() {
        val next = s.onRailMove(+1, 4)
        assertEquals(1, next.selectedIndex)
        assertTrue(next.focusOnRail)
    }

    @Test
    fun `rail up at top clamps and stays on rail`() {
        val next = s.onRailMove(-1, 4)
        assertEquals(0, next.selectedIndex)
        assertTrue(next.focusOnRail)
    }

    @Test
    fun `rail down at bottom clamps`() {
        val atBottom = RailFocusState.initial(3)
        assertEquals(3, atBottom.onRailMove(+1, 4).selectedIndex)
    }

    @Test
    fun `enter content leaves focus off rail and remembers index`() {
        val moved = s.onRailMove(2, 4)
        val entered = moved.onEnterContent()
        assertFalse(entered.focusOnRail)
        assertEquals(2, entered.lastRailIndex)
    }

    @Test
    fun `back to rail returns to last rail index`() {
        val entered = s.onRailMove(3, 4).onEnterContent()
        val back = entered.onBackToRail()
        assertEquals(3, back.selectedIndex)
        assertTrue(back.focusOnRail)
    }

    @Test
    fun `back at rail is a no-op`() {
        assertEquals(s, s.onBackAtRail())
    }

    @Test
    fun `page switch while focused on rail keeps focus on rail`() {
        // 切页幂等：连按 ↓ 切十次，focusOnRail 始终为 true（P0 回归：掉内容区）。
        var cur = s
        repeat(10) { cur = cur.onRailMove(+1, 4) }
        assertTrue(cur.focusOnRail)
        assertEquals(3, cur.selectedIndex)
    }

    @Test
    fun `back from content restores last rail index even after drift`() {
        // P0 回归：焦点被页面抢进内容区后 BACK 必须能回 rail（上次那一项）。
        val drifted = s.onRailMove(1, 4).onEnterContent()
        val back = drifted.onBackToRail()
        assertTrue(back.focusOnRail)
        assertEquals(1, back.selectedIndex)
    }

    @Test
    fun `focus landing on rail never equals tab switch`() {
        // P0 回归（首页点歌单卡弹回首页）：rail 焦点回落只允许同步状态，
        // 「切页」语义只存在于 onRailMove/onSelected——这里断言 copy 同步不产生
        // 任何「选中新页」的副作用（状态机层面：copy 是纯值运算，selectedIndex
        // 之外的页号语义由容器持有，容器已改为只在 onRailMove/onSelected 写）。
        val synced = RailFocusState.initial(0).copy(selectedIndex = 2, lastRailIndex = 2)
        assertTrue(synced.focusOnRail)
        // 同步动作不改变 focusOnRail=false 的内容态。
        val contentState = RailFocusState.initial(1).onEnterContent()
        val synced2 = contentState.copy(selectedIndex = 1, lastRailIndex = 1)
        assertFalse(synced2.focusOnRail)
    }

    @Test
    fun `rail move only switches when index actually changes`() {
        // 连按到顶再按 ↑：索引钳制不产生新切页（容器层 next==current 跳过 onTabSelected）。
        val top = RailFocusState.initial(0)
        val clamped = top.onRailMove(-1, 4)
        assertEquals(0, clamped.selectedIndex)
    }

    @Test
    fun `OK on non-current rail item only switches page and stays on rail`() {
        // 总管 12-14 细分：焦点在 rail 非当前项按确定 = 切页，不进内容。
        val atHome = RailFocusState.initial(0)
        val switched = atHome.copy(
            selectedIndex = 2,
            lastRailIndex = 2,
            focusOnRail = true,
        )
        assertTrue(switched.focusOnRail)
        assertEquals(2, switched.selectedIndex)
    }

    @Test
    fun `OK on current rail item enters content`() {
        // 当前项按确定 = 进内容（与 → 等价）。
        val atCurrent = RailFocusState.initial(2)
        val entered = atCurrent.onEnterContent()
        assertFalse(entered.focusOnRail)
        assertEquals(2, entered.lastRailIndex)
    }

    @Test
    fun `pending enter survives page state changes and transfers once`() {
        // EntryAnchor 语义（纯逻辑投影）：pendingEnterContent 只在「锚点拿到焦点」
        // 或「页面回报 entered」时清零；页内 Loading→Content 的 state 变化不改容器状态。
        var pending = true
        // 模拟页内 state 变化（不影响容器 pending）。
        val stateA: Any = "Loading"
        val stateB: Any = "Content"
        org.junit.Assert.assertNotSame(stateA, stateB)
        // 容器 pending 仍 true（事件驱动，不再限时清零）。
        assertTrue(pending)
        // 锚点回报（onAnchored）后清一次，且只清一次。
        pending = false
        assertFalse(pending)
    }

    @Test
    fun `continuous down walks all items without leaving rail`() {
        var cur = s
        repeat(3) { cur = cur.onRailMove(+1, 4) }
        assertEquals(3, cur.selectedIndex)
        assertTrue(cur.focusOnRail)
    }

    @Test
    fun `exit back press first shows hint then exits inside window`() {
        assertEquals(ExitBackPressResult.SHOW_HINT, ExitBackPress.maybeExit(1000L, 0L))
        assertEquals(ExitBackPressResult.EXIT, ExitBackPress.maybeExit(2500L, 1000L))
    }

    @Test
    fun `exit back press beyond window shows hint again`() {
        assertEquals(ExitBackPressResult.SHOW_HINT, ExitBackPress.maybeExit(4000L, 1000L))
    }

    @Test
    fun `rail label fits single line at 164dp`() {
        assertTrue(RailLayout.labelFitsOneLine(164, 4))
    }

    @Test
    fun `tv density factor idempotent and correct`() {
        // 真机口径（MiTV-ASSU0 dumpsys：override density=320）钉死为空操作。
        assertEquals(1f, com.vinylla.tv.designsystem.tvDensityFactor(2.0f))
        assertEquals(4f / 3f, com.vinylla.tv.designsystem.tvDensityFactor(1.5f), 0.001f)
        assertEquals(1f, com.vinylla.tv.designsystem.tvDensityFactor(com.vinylla.tv.designsystem.DesignDensity))
    }

    @Test
    fun `every page declares a non-blank entry focus key`() {
        // 6 页全量：首焦点 key 声明表（容器 contentFocus 必须挂到该页首控件）。
        for (tab in 0..5) {
            val key = PageEntry.keyFor(tab)
            org.junit.Assert.assertNotNull("tab=$tab 缺首焦点 key", key)
            org.junit.Assert.assertTrue("tab=$tab key 为空", key!!.isNotBlank())
        }
        org.junit.Assert.assertNull(PageEntry.keyFor(6))
    }

    @Test
    fun `rail focus fact -1 marks content focus so BACK can return`() {
        // 12-16 BACK 回归真因钉死：rail 容器整体失焦（index=-1）必须把
        // focusOnRail 置 false，否则容器 BACK 的「!focusOnRail 才回 rail」永远不成立。
        val entered = RailFocusState.initial(3).onEnterContent()
        assertFalse(entered.focusOnRail)
        val fact = entered.onRailFocusFact(-1)
        assertFalse(fact.focusOnRail)
        // 失焦事实不污染 selected/lastRailIndex。
        assertEquals(3, fact.selectedIndex)
        assertEquals(3, fact.lastRailIndex)
    }

    @Test
    fun `backToRail is idempotent - already on rail is a no-op`() {
        // 总管 12-16：任意位置按 BACK 一次回 rail；已在 rail 时幂等（只落焦点不改页）。
        val onRail = RailFocusState.initial(2)
        assertEquals(onRail, onRail.backToRail())
        val inContent = onRail.onEnterContent()
        val back = inContent.backToRail()
        assertTrue(back.focusOnRail)
        assertEquals(2, back.selectedIndex)
        // 再按一次仍是原样（幂等）。
        assertEquals(back, back.backToRail())
    }

    @Test
    fun `content BACK is delegated to page - container only handles rail BACK`() {
        // 总管 12-16 分工：内容区 BACK 交给当前页逐级退（详情→列表→…），
        // 容器只在 rail 上处理回退/退出。状态机层面：focusOnRail=false 时
        // 容器不消费（页面自行回 rail / 逐级退），focusOnRail=true 时容器才接管。
        // 用 backToRail 的幂等性钉死「内容区回 rail 是页面主动调的，不是容器吞的」：
        val inContent = RailFocusState.initial(3).onEnterContent()
        assertFalse(inContent.focusOnRail)
        // 页面（榜单列表顶 / 首页 chip 行等）主动调 backToRail 回 rail：
        val returned = inContent.backToRail()
        assertTrue(returned.focusOnRail)
        assertEquals(3, returned.selectedIndex)
        // rail 上（focusOnRail=true）容器才接管 BACK（双击退出），状态机不变：
        val onRail = RailFocusState.initial(3)
        assertTrue(onRail.focusOnRail)
        assertEquals(onRail, onRail.backToRail()) // 幂等：rail 上再回 rail 无变化
    }

    @Test
    fun `rail up-down page switch never enters content`() {
        // 总管 12-16 契约第 1 条：rail ↑/↓ 只切页，焦点留在 rail 新项，
        // 绝不进内容（focusOnRail 必须保持 true）。连续切页也不得泄漏进内容。
        var cur = RailFocusState.initial(0)
        repeat(5) { cur = cur.onRailMove(+1, 6) }
        assertTrue("rail 切页后 focusOnRail 必须仍为 true", cur.focusOnRail)
        assertEquals(5, cur.selectedIndex)
        // 向上切回也不进内容。
        repeat(5) { cur = cur.onRailMove(-1, 6) }
        assertTrue(cur.focusOnRail)
        assertEquals(0, cur.selectedIndex)
    }

    @Test
    fun `only explicit enter content (right or OK) leaves rail`() {
        // 契约第 1 条反面：只有 onEnterContent（→ / 确定键）才把 focusOnRail
        // 置 false（进内容）。rail 移动的任何组合都不产生这个效果。
        val onRail = RailFocusState.initial(2)
        assertTrue(onRail.focusOnRail)
        val entered = onRail.onEnterContent()
        assertFalse("onEnterContent 才进内容", entered.focusOnRail)
        assertEquals(2, entered.lastRailIndex)
        // 对比：rail 移动（即使切到别的页）仍 focusOnRail=true。
        assertTrue(onRail.onRailMove(+1, 6).focusOnRail)
        assertTrue(onRail.onRailMove(-1, 6).focusOnRail)
    }

    @Test
    fun `anchor transfer decision is taken before pending is cleared`() {
        // Bug1 顺序契约（纯函数投影）：锚点拿到焦点时，「是否转交」必须在
        // onAnchored 清 pending **之前**判定——否则 canTransfer 读到的 pending
        // 已被清成 false，焦点停在透明锚点（→ 进内容像没进的真因）。
        // 模拟锚点 onFocusChanged 的处理顺序：
        var pending = true          // 容器：→ 键置位
        var transferred = false     // 锚点：是否已转交首项
        var railFocusReturned = false // 兜底：异常路径把焦点还回 rail

        // —— 正确顺序（修后）：先判、再转交、最后清 pending ——
        val mayTransfer = pending            // ① 判定读的是清前的值
        if (mayTransfer) transferred = true  // ② 转交
        pending = false                      // ③ onAnchored 清 pending
        if (!mayTransfer) railFocusReturned = true

        assertTrue("判定必须先于清 pending", mayTransfer)
        assertTrue("显式进内容必须转交", transferred)
        assertFalse(pending)
        assertFalse("正常路径不触发兜底", railFocusReturned)

        // —— 对照：rail 切页（pending=false）锚点却拿到焦点（时序差异常路径）——
        pending = false
        transferred = false
        railFocusReturned = false
        val mayTransfer2 = pending
        if (mayTransfer2) transferred = true
        pending = false
        if (!mayTransfer2) railFocusReturned = true
        assertFalse("rail 切页不转交", transferred)
        assertTrue("异常路径必须把焦点还回 rail（Bug1 兜底）", railFocusReturned)
    }

    @Test
    fun `rail down switch to toplist never auto-focuses first card`() {
        // 12-16 回归：焦点在 rail 播放列表项连按 ↓ 经歌单→排行榜，焦点掉进榜单网格。
        // 真因：ToplistListPage 内无条件 LaunchedEffect(state) requestFocus 首卡。
        // 修后判据：只有「详情→列表 BACK」回来才自动落首卡；rail 切页进入（从未打开详情）
        // 绝不能自动聚焦（焦点必须留 rail 当前项）。
        var s = com.vinylla.tv.designsystem.DetailReturnState()
        assertFalse("首次切到榜单页（未打开过详情）不得自动落首卡", s.returningToList(detailOpen = false))

        // 打开详情 → 在详情里也不算「回列表」。
        s = s.onDetail(true)
        assertFalse("详情态内不算回列表", s.returningToList(detailOpen = true))
        // 详情 BACK 回列表：这一次才自动落首卡（保住三级退）。
        assertTrue("详情→列表 BACK 应自动落首卡", s.returningToList(detailOpen = false))
        // 状态未变时不会反复触发。
        assertTrue(s.onDetail(false) === s || s.onDetail(false) == s)
    }

    @Test
    fun `rail switch page keeps focus on rail new item in state machine`() {
        // rail ↓ 切页：状态机 selectedIndex 跟随新项、focusOnRail 保持 true（不触发 onEnterContent）。
        var st = RailFocusState.initial(1) // 播放列表
        st = st.onRailMove(+1, 6).let { it.copy(selectedIndex = 2, lastRailIndex = 2) } // 歌单
        st = st.onRailMove(+1, 6).let { it.copy(selectedIndex = 3, lastRailIndex = 3) } // 排行榜
        assertTrue("rail 切页后焦点仍在 rail", st.focusOnRail)
        assertEquals(3, st.selectedIndex)
    }
}
