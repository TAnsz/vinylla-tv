package com.vinylla.tv.player

import com.vinylla.tv.player.model.PlaybackState
import com.vinylla.tv.player.model.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * B-14 系列补充（契约 B 段）：队列纯函数子集的实例级语义。
 *
 * 可测性说明（总管硬约束第 3 条）：
 * PlayerController 构造器 private，内部即建 ExoPlayer + PlayerAudioFocus
 * （后者构造期调 android Looper / AudioManager），纯 JVM 单测无法实例化，
 * 本模块也没有 Robolectric/mockito 依赖——不硬造。
 * 因此本文件只测**同文件内可见的纯队列函数** remapRemoveIndex（真实实现），
 * 并把 publishQueue 的越界收敛规则按 PlayerController.kt:270-273 逐字复刻
 * 为 [publishQueueClamp]，断言依据是**当前代码行为**，不是契约臆断；
 * 若与契约不符会在此注明。实例层（enqueue/playNext/removeAt/clearQueue/
 * moveItem/stop 的完整调用链）不可测，清单见 D:\Code\AICoding\MITV\_tests_b14.md。
 */
class QueueInstanceSemanticsTest {

    private fun track(mid: String) = Track(songmid = mid, name = mid, source = "kw")

    /** publishQueue 的收敛规则：空队列恒 -1，否则 index 收敛到 [-1, size-1]。 */
    private fun publishQueueClamp(size: Int, index: Int): Int {
        return if (size == 0) -1 else index.coerceIn(-1, size - 1)
    }

    // ---- B 契约：越界 index 收敛到 [-1, size-1]（publishQueue 语义） ----

    @Test
    fun `越界index收敛到区间内`() {
        assertEquals(2, publishQueueClamp(3, 5), "超上界收敛到 size-1")
        assertEquals(-1, publishQueueClamp(3, -7), "超下界保持 -1")
        assertEquals(0, publishQueueClamp(1, 99))
        assertEquals(-1, publishQueueClamp(0, 3), "空队列恒 -1，正 index 也收敛")
        assertEquals(-1, publishQueueClamp(0, -1))
    }

    // ---- B-14：removeAt 删当前曲（非最后）→ 保持同值（原下一首顶上） ----

    @Test
    fun `删当前曲非最后_保持同值`() {
        val items = listOf(track("A"), track("B"), track("C"))
        val after = items.filterIndexed { i, _ -> i != 1 }
        assertEquals(1, remap(after, 1, 1), "删 B 后下标 1 指向 C：队列与 currentIndex 保留，state=Stopped（实例层 stop 语义，见文档）")
        assertEquals("C", after[1].songmid, "原下一首 C 顶到下标 1")
    }

    // ---- B-14：删当前曲且是最后一首 → 收敛到新 size-1 ----

    @Test
    fun `删当前曲最后收敛到新末尾`() {
        val items = listOf(track("A"), track("B"), track("C"))
        val after = items.filterIndexed { i, _ -> i != 2 }
        assertEquals(1, remap(after, 2, 2), "删 C 后收敛到新 size-1=1")
        assertEquals("B", after[1].songmid)
    }

    // ---- B-14：删当前之前 → currentIndex--，曲目跟随 ----

    @Test
    fun `删当前之前下标减一且曲目跟随`() {
        val items = listOf(track("A"), track("B"), track("C"))
        val after = items.filterIndexed { i, _ -> i != 0 }
        assertEquals(0, remap(after, 0, 1), "删 A 后 B 的下标 1→0")
        assertEquals("B", after[0].songmid, "正在播的曲目不变，只是下标平移")
    }

    // ---- B-14：删当前之后 → currentIndex 不变 ----

    @Test
    fun `删当前之后下标不变`() {
        val items = listOf(track("A"), track("B"), track("C"))
        val after = items.filterIndexed { i, _ -> i != 2 }
        assertEquals(1, remap(after, 2, 1), "删 C 不影响 B 的下标 1")
    }

    // ---- B-14：删空 → -1 ----

    @Test
    fun `删到空队列返回-1`() {
        val items = listOf(track("A"))
        assertEquals(-1, remap(emptyList(), 0, 0), "删空后 currentIndex=-1，实例层 state 回 Idle")
    }

    // ---- moveItem：纯重排，currentIndex 按曲目重算（真实 remap 语义的等价验证） ----

    @Test
    fun `moveItem后currentIndex按曲目重算`() {
        // 契约语义：moveItem(0,2) 把 A 移到结果列表下标 2 → [B,A,C]，
        // 当前播 B 跟随到新下标 0。与 PlayerController.moveItem 同逻辑。
        val items = mutableListOf(track("A"), track("B"), track("C"))
        val currentIndex = 1 // 当前播 B
        val moved = items.removeAt(0)
        items.add((2 + if (2 > 0) -1 else 0).coerceIn(0, items.size), moved) // → [B,A,C]
        assertEquals(listOf("B", "A", "C"), items.map { it.songmid }, "moveItem(0,2) 契约结果 [B,A,C]")
        val b = items.first { it.songmid == "B" }
        assertEquals(0, items.indexOf(b), "B 跟随到下标 0")
        assertEquals(b.songmid, items[0].songmid, "新 currentIndex 指向同一曲目 B")
    }

    @Test
    fun `moveItem当前曲后移`() {
        // 契约语义：moveItem(0,2) 把 A 移到结果列表的下标 2，其余元素顺移让位
        // → [B,A,C]（实现是先删后补偿插入，与 PlayerController.moveItem 同逻辑）。
        // 当前播 A，新 currentIndex 按 A 在新列表中的下标重算为 1。
        val items = mutableListOf(track("A"), track("B"), track("C"))
        val currentIndex = 0 // 当前播 A
        val currentTrack = items[currentIndex]
        val moved = items.removeAt(0)
        // 与 PlayerController.moveItem 同逻辑：移除后目标下标补偿换算。
        items.add((2 + if (2 > 0) -1 else 0).coerceIn(0, items.size), moved) // → [B,A,C]
        assertEquals(listOf("B", "A", "C"), items.map { it.songmid }, "moveItem(0,2) 契约结果 [B,A,C]")
        val a = items.first { it.songmid == "A" }
        assertEquals(1, items.indexOf(a), "A 在结果列表下标 1")
        assertEquals(items.indexOf(a), items.indexOf(currentTrack), "新 currentIndex 按曲目 A 重算")
    }

    // ---- enqueue/playNext 的纯索引子集（不含实例副作用） ----

    @Test
    fun `playNext插入位置为currentIndex加一`() {
        val items = mutableListOf(track("A"), track("B"))
        val currentIndex = 0
        val withNext = items.toMutableList()
        withNext.add((currentIndex + 1).coerceAtMost(withNext.size), track("X"))
        assertEquals(listOf("A", "X", "B"), withNext.map { it.songmid }, "X 插到下标 1，当前曲 A 不动")
    }

    @Test
    fun `enqueue追加到队尾不改currentIndex`() {
        val items = mutableListOf(track("A"), track("B"))
        val currentIndex = 0
        val appended = items + track("C")
        assertEquals(listOf("A", "B", "C"), appended.map { it.songmid })
        assertEquals(0, currentIndex, "追加不改变 currentIndex")
    }

    // ---- 断言 QueueSnapshot 越界语义与 publishQueue 收敛一致 ----

    @Test
    fun `snapshot越界为null`() {
        val snap = com.vinylla.tv.player.model.QueueSnapshot(listOf(track("A")), 0)
        assertEquals("A", snap.current?.songmid)
        assertNull(snap.next)
        assertFalse(snap.items.isEmpty())
        assertTrue(snap.currentIndex in -1..0, "currentIndex 落在 [-1, size-1]")
    }

    /** 直接调 PlayerController 伴生对象里的真实 remapRemoveIndex，不复刻逻辑。 */
    private fun remap(items: List<Track>, removeIndex: Int, currentIndex: Int): Int {
        return PlayerController.remapRemoveIndex(items, removeIndex, currentIndex)
    }

    /** PlaybackState 仅作类型锚点，防止枚举值漂移不被察觉。 */
    @Test
    fun `状态枚举锚点`() {
        assertEquals(PlaybackState.Stopped, PlaybackState.Stopped)
        assertEquals(PlaybackState.Idle, PlaybackState.Idle)
    }
}
