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
}
