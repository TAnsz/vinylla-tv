package com.vinylla.tv.feature.settings

import com.vinylla.tv.designsystem.GlassTokens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 设置页契约单测：数值只认 designsystem 的 [GlassTokens]（页面不再自带一份 tokens），
 * 另核「稿中无 token 档位」的页面布局常量与发布说明分段不丢字。
 */
class SettingsContractTest {

    @Test
    fun `安全边 圆角 间距只来自 GlassTokens`() {
        assertEquals(24f, GlassTokens.SafeMargin.value)  // margin 48px ÷ 2
        assertEquals(6f, GlassTokens.RadiusCard.value)   // rounded-xl 12px ÷ 2
        assertEquals(4f, GlassTokens.RadiusChip.value)   // rounded-lg 8px ÷ 2
        assertEquals(4f, GlassTokens.SpaceXs.value)
        assertEquals(6f, GlassTokens.SpaceM.value)
        assertEquals(16f, GlassTokens.SpaceL.value)
        assertEquals(24f, GlassTokens.SpaceXl.value)
    }

    @Test
    fun `页面布局常量按稿`() {
        assertEquals(36f, SettingsRowMinHeight.value)      // min-h 72px ÷ 2
        assertEquals(0.5f, SettingsDividerThickness.value) // 1px
        assertEquals(24f, SettingsChipMinHeight.value)     // min-h 48px ÷ 2
        assertEquals(560f, SettingsContentMaxWidth.value)  // max-w 1120px ÷ 2
        assertEquals(1f, PageFocusRingOffset.value)        // ring-offset-2 ÷ 2
    }

    @Test
    fun `字号只用六个命名档`() {
        assertEquals(20f, GlassTokens.TypeTitle.fontSize.value)   // 页面标题
        assertEquals(16f, GlassTokens.TypeSection.fontSize.value) // 区块标题
        assertEquals(14f, GlassTokens.TypeRow.fontSize.value)     // 行标题
        assertEquals(12f, GlassTokens.TypeBody.fontSize.value)    // 正文/说明
        assertEquals(11f, GlassTokens.TypeCaption.fontSize.value) // 元信息
    }

    @Test
    fun `组内行放得下标题与说明`() {
        val twoLines = GlassTokens.SpaceXs.value * 2 +
            GlassTokens.TypeRow.lineHeight.value +
            GlassTokens.TypeCaption.lineHeight.value
        assertTrue(twoLines <= 44f, "两行内容 $twoLines 过高")
        assertTrue(GlassTokens.TypeCaption.lineHeight.value >= GlassTokens.TypeCaption.fontSize.value)
        assertTrue(GlassTokens.TypeBody.lineHeight.value >= GlassTokens.TypeBody.fontSize.value)
    }

    @Test
    fun `发布说明按空行分段`() {
        val notes = "新增：\n- 搜索页两行不裁字\n- 设置页说明换行\n\n修复：\n- 更新弹窗发布说明可滚"
        val paragraphs = notesParagraphs(notes)
        assertEquals(2, paragraphs.size)
        assertEquals("新增：\n- 搜索页两行不裁字\n- 设置页说明换行", paragraphs[0])
        assertEquals("修复：\n- 更新弹窗发布说明可滚", paragraphs[1])
        assertEquals(notes, joinParagraphs(paragraphs))
    }

    @Test
    fun `单段落与空文本`() {
        assertEquals(listOf("只有一段"), notesParagraphs("只有一段"))
        assertEquals(emptyList(), notesParagraphs(""))
        assertEquals(emptyList(), notesParagraphs("   \n  \n"))
    }

    @Test
    fun `多空行与回车换行都归一`() {
        val paragraphs = notesParagraphs("A\r\n\r\n\r\nB")
        assertEquals(listOf("A", "B"), paragraphs)
        assertEquals("A\n\nB", joinParagraphs(paragraphs))
    }
}
