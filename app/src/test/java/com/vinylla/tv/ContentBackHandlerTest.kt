package com.vinylla.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentBackHandlerTest {

    private val h1: () -> Boolean = { true }
    private val h2: () -> Boolean = { false }

    @Test
    fun `active tab registers a new handler`() {
        assertSame(h1, assignContentBackHandler(null, TAB_SEARCH, TAB_SEARCH, h1))
    }

    @Test
    fun `active tab registering null clears the handler`() {
        assertNull(assignContentBackHandler(h1, TAB_SEARCH, TAB_SEARCH, null))
    }

    @Test
    fun `late callback from non-active tab cannot overwrite the new page handler`() {
        // leave search → switch to rank detail (registered h2); stale search dispose sends null.
        assertSame(h2, assignContentBackHandler(h2, TAB_SEARCH, TAB_RANK, null))
        assertSame(h2, assignContentBackHandler(h2, TAB_SEARCH, TAB_RANK, h1))
    }

    @Test
    fun `rank tab registers and clears its own handler`() {
        assertSame(h1, assignContentBackHandler(null, TAB_RANK, TAB_RANK, h1))
        assertNull(assignContentBackHandler(h1, TAB_RANK, TAB_RANK, null))
    }

    @Test
    fun `handler result is reported truthfully`() {
        val active = assignContentBackHandler(null, TAB_SEARCH, TAB_SEARCH, h1)
        assertTrue(active?.invoke() == true)
        assertEquals(false, assignContentBackHandler(null, TAB_SEARCH, TAB_SEARCH, h2)?.invoke())
    }

    private companion object {
        // 与 MainActivity 的 tab 常量同值（那边是 private const，测试自带同值）。
        const val TAB_RANK = 3
        const val TAB_SEARCH = 4
    }
}
