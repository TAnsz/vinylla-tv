package com.vinylla.tv

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 底部播放条数值契约（稿值见 design-spec-from-html.md:39，px÷2）：
 * 条体内容高 28dp、整条约 40dp；缩略图 28dp；进度条 4dp；右区按钮 40dp。
 * 断言对象 = designsystem 的 NowPlayingBarSpec（组件实现直接引用该 spec）。
 */
class NowPlayingBarContractTest {

    /** 稿 56px → 28dp 缩略图。 */
    @Test
    fun `thumbnail is 28dp`() = assertEquals(28f, com.vinylla.tv.designsystem.NowPlayingBarSpec.THUMBNAIL.value)

    /** 稿 8px → 4dp 进度条高。 */
    @Test
    fun `progress bar is 4dp`() = assertEquals(4f, com.vinylla.tv.designsystem.NowPlayingBarSpec.PROGRESS.value)

    /** 稿 80px → 40dp 右区按钮。 */
    @Test
    fun `bar buttons are 40dp`() = assertEquals(40f, com.vinylla.tv.designsystem.NowPlayingBarSpec.BUTTON.value)

    /** 稿 40px → 20dp 按钮图标。 */
    @Test
    fun `bar button icon is 20dp`() = assertEquals(20f, com.vinylla.tv.designsystem.NowPlayingBarSpec.BUTTON_ICON.value)

    /** 条体上下 padding 6dp ×2 + 内容 28dp = 整条约 40dp。 */
    @Test
    fun `bar total height is about 40dp`() {
        val spec = com.vinylla.tv.designsystem.NowPlayingBarSpec
        assertEquals(40f, spec.BAR_VERTICAL_PADDING.value * 2 + spec.THUMBNAIL.value)
    }

    /** 左区文字块与缩略图间距 10dp；右区按钮间距 10dp。 */
    @Test
    fun `spacing between thumb and text and between buttons is 10dp`() {
        val spec = com.vinylla.tv.designsystem.NowPlayingBarSpec
        assertEquals(10f, spec.THUMB_TEXT_GAP.value)
        assertEquals(10f, spec.BUTTON_GAP.value)
    }
}
