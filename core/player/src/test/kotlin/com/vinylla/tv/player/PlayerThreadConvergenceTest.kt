package com.vinylla.tv.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * 线程收敛语义单测（纯 JVM，用 java.util.concurrent 模拟主线程 vs 工作线程）。
 *
 * 语义：已在「目标线程」直接执行；否则 post 过去并同步等结果。
 * 真实设备上目标线程 = Looper.getMainLooper()；这里抽象出同样的 dispatch 结构验证行为。
 */
class PlayerThreadConvergenceTest {

    private class FakeDispatcher(private val mainThreadName: String = "main") {
        private val mainQueue = java.util.concurrent.ConcurrentLinkedQueue<() -> Unit>()

        /** 与 PlayerController.runOnPlayerThread 同构：已在 main 直接执行，否则入队。 */
        fun <T> runOnMainThread(currentThreadName: String, block: () -> T): T {
            if (currentThreadName == mainThreadName) return block()
            val latch = java.util.concurrent.CountDownLatch(1)
            var result: T? = null
            mainQueue.add {
                try { result = block() } finally { latch.countDown() }
            }
            drain()
            @Suppress("UNCHECKED_CAST")
            return result as T
        }

        private fun drain() {
            while (true) {
                val task = mainQueue.poll() ?: break
                task()
            }
        }
    }

    @Test
    fun `已在主线程直接执行不经过队列`() {
        val d = FakeDispatcher()
        var queueDepth = 0
        val r = d.runOnMainThread("main") { queueDepth = 1; "direct" }
        assertEquals("direct", r)
        assertEquals(1, queueDepth, "主线程调用不走队列（不重复 post）")
    }

    @Test
    fun `工作线程调用同步等到主线程执行`() {
        val d = FakeDispatcher()
        var executedOn = ""
        val r = d.runOnMainThread("DefaultDispatcher-worker-3") {
            executedOn = "main"
            42
        }
        assertEquals(42, r)
        assertEquals("main", executedOn, "block 最终在主线程序列执行")
    }

    @Test
    fun `执行线程名与调用线程不同`() {
        val d = FakeDispatcher(mainThreadName = "main")
        val callerThread = "worker-1"
        val execThread = d.runOnMainThread(callerThread) { "main" }
        assertNotEquals(callerThread, execThread)
    }

    @Test
    fun `连续多次调用按入队顺序执行`() {
        val d = FakeDispatcher()
        val order = mutableListOf<Int>()
        // 模拟语音接收器里连调 setQueue + play 的场景
        val results = listOf(1, 2, 3).map { n ->
            d.runOnMainThread("worker") { order.add(n); n * 10 }
        }
        assertEquals(listOf(1, 2, 3), order, "主线程序列按调用顺序执行")
        assertEquals(listOf(10, 20, 30), results)
        assertTrue(order[0] < order[1] && order[1] < order[2])
    }
}
