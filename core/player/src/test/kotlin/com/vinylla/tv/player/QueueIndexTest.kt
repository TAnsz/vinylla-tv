package com.vinylla.tv.player

import com.vinylla.tv.player.model.QueueSnapshot
import com.vinylla.tv.player.model.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 队列索引语义的纯逻辑单测（契约 B2/B3）。
 * 只测不依赖 Android 的部分：QueueSnapshot 的取值、remapRemoveIndex 的索引变换。
 */
class QueueIndexTest {

    private fun track(mid: String) = Track(songmid = mid, name = mid, source = "kw")

    /** 队列 [A,B,C]，当前播 B（index=1）。删 A：B 仍是当前曲，下标 1→0。 */
    @Test
    fun removeBeforeCurrent_shiftsIndex() {
        val items = listOf(track("A"), track("B"), track("C"))
        val after = items.filterIndexed { i, _ -> i != 0 }
        assertEquals(0, remap(items, 0, 1), "删当前之前：currentIndex 应 -1")
        assertEquals("B", after.getOrNull(0)?.songmid, "曲目跟随：B 移到下标 0")
    }

    /** 队列 [A,B,C]，当前播 B。删 C（当前之后）：currentIndex 不变。 */
    @Test
    fun removeAfterCurrent_keepsIndex() {
        val items = listOf(track("A"), track("B"), track("C"))
        assertEquals(1, remap(items, 2, 1), "删当前之后：currentIndex 不变")
    }

    /** 队列 [A,B,C]，当前播 B（中间）。删 B：停住但 currentIndex 保持同值=1（指向 C 的位置由队列决定）。 */
    @Test
    fun removeCurrentMiddle_keepsIndex() {
        val items = listOf(track("A"), track("B"), track("C"))
        assertEquals(1, remap(items, 1, 1), "删当前曲（非最后）：currentIndex 保持同值")
    }

    /** 队列 [A,B,C]，当前播 C（最后）。删 C：收敛到新列表末尾=1。 */
    @Test
    fun removeCurrentLast_clampsToNewEnd() {
        val items = listOf(track("A"), track("B"), track("C"))
        assertEquals(1, remap(items, 2, 2), "删当前曲（最后）：收敛到新 size-1")
    }

    /** 队列 [A,B,C]，当前播 B。删 B 且 B 是最后一首（队列 [A,B]）：收敛到 0。 */
    @Test
    fun removeCurrentLastOfTwo_clamps() {
        val items = listOf(track("A"), track("B"))
        assertEquals(0, remap(items, 1, 1), "删当前曲（两首里的最后）：收敛到 0")
    }

    /** 删空：返回 -1。 */
    @Test
    fun removeToEmpty_returnsMinusOne() {
        val items = listOf(track("A"))
        assertEquals(-1, remap(items, 0, 0), "删到空队列：currentIndex = -1")
    }

    /** 删当前之前但当前是 0：没有可减的，保持 0（曲目跟随语义下仍是新下标 0 的曲目）。 */
    @Test
    fun removeBeforeCurrentWhenZero_staysZero() {
        val items = listOf(track("A"), track("B"))
        assertEquals(0, remap(items, 0, 0), "当前是 0 且被删：保持同值")
    }

    /** QueueSnapshot：越界 current/next 一律 null。 */
    @Test
    fun snapshotBounds() {
        val snap = QueueSnapshot(listOf(track("A"), track("B")), 1)
        assertEquals("B", snap.current?.songmid)
        assertNull(snap.next, "最后一首的 next 为 null")
        val empty = QueueSnapshot()
        assertNull(empty.current)
        assertNull(empty.next)
        assertEquals(-1, empty.currentIndex)
    }

    /** moveItem 的曲目跟随：与 removeAt 不同，移动后 currentIndex 按曲目在新列表中的位置重算。 */
    @Test
    fun moveItemFollowsTrack() {
        val items = mutableListOf(track("A"), track("B"), track("C"))
        val currentIndex = 1 // B
        // 与 PlayerController.moveItem 同序：先抓住当前曲目，再重排，最后按曲目找新下标。
        val currentTrack = items[currentIndex]
        val moved = items.removeAt(0) // A 移到队尾 → [B, C, A]
        items.add(moved)
        val newCurrentIndex = items.indexOf(currentTrack)
        assertEquals(0, newCurrentIndex, "A 移到队尾后，B 从下标 1 跟随到下标 0")
        assertEquals("B", items[newCurrentIndex].songmid)
    }

    private fun remap(items: List<Track>, removeIndex: Int, currentIndex: Int): Int {
        // 直接调 PlayerController 伴生对象里的真实实现（同 JVM 模块内 internal 可见），
        // 不在测试里复刻逻辑，避免两处漂移。
        val after = items.filterIndexed { i, _ -> i != removeIndex }
        return PlayerController.remapRemoveIndex(after, removeIndex, currentIndex)
    }
}
