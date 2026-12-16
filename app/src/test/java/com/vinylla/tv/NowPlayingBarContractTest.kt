package com.vinylla.tv

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 底部播放栏数值契约（12-16 新版浮动胶囊；稿 settings-v4.html footer，px÷2→dp：
 * html 画布 1920 → dp = px÷2）。
 * 断言对象 = designsystem 的 NowPlayingBarSpec（组件实现直接引用该 spec）。
 */
class NowPlayingBarContractTest {

    private val spec = com.vinylla.tv.designsystem.NowPlayingBarSpec

    @Test
    fun `capsule height 48dp corner 8dp`() {
        assertEquals(48f, spec.BAR_HEIGHT.value) // h-24 = 96px → 48dp
        assertEquals(8f, spec.CORNER.value)       // rounded-2xl = 16px → 8dp
    }

    @Test
    fun `horizontal padding 20dp and section gap 16dp`() {
        assertEquals(20f, spec.HORIZONTAL_PADDING.value) // px-10 = 40px
        assertEquals(16f, spec.SECTION_GAP.value)        // gap-8 = 32px
    }

    @Test
    fun `thumbnail 32dp corner 6dp gap 8dp`() {
        assertEquals(32f, spec.THUMBNAIL.value)       // w-16 = 64px
        assertEquals(6f, spec.THUMBNAIL_CORNER.value) // rounded-xl = 12px
        assertEquals(8f, spec.THUMB_TEXT_GAP.value)   // gap-4 = 16px
        assertEquals(160f, spec.LEFT_WIDTH.value)     // w-[320px]
    }

    @Test
    fun `progress bar 3dp with max width 336dp and 8dp time gap`() {
        assertEquals(3f, spec.PROGRESS.value)           // h-1.5 = 6px
        assertEquals(336f, spec.PROGRESS_MAX_WIDTH.value) // max-w-2xl = 672px
        assertEquals(8f, spec.TIME_GAP.value)           // gap-4 = 16px
    }

    @Test
    fun `transport buttons 24dp play 28dp icon 16dp gap 8dp`() {
        assertEquals(24f, spec.BUTTON.value)       // w-12 = 48px
        assertEquals(28f, spec.PLAY_BUTTON.value)  // w-14 = 56px
        assertEquals(16f, spec.BUTTON_ICON.value)  // 稿 24px→12dp，按 IconSm 最小档 16dp
        assertEquals(8f, spec.BUTTON_GAP.value)    // gap-4 = 16px
    }

    @Test
    fun `floating capsule insets 12dp bottom and sides`() {
        assertEquals(12f, spec.BOTTOM_INSET.value) // bottom-6 = 24px
        assertEquals(12f, spec.SIDE_INSET.value)   // right-6 = 24px
    }
}
