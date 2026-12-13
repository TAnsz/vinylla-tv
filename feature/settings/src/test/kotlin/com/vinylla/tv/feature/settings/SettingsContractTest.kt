package com.vinylla.tv.feature.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 设置页契约单测：数值按设计导出 HTML 的 tokens（px ÷ 2 = dp/sp）、
 * 说明行不会裁字、发布说明按段落切分不丢字。
 */
class SettingsContractTest {

    @Test
    fun `安全边 圆角 焦点环 间距按 HTML tokens 收敛`() {
        assertEquals(24, SETTINGS_SAFE_MARGIN_DP)
        assertEquals(6, SETTINGS_RADIUS_DP)
        assertEquals(1, SETTINGS_FOCUS_RING_DP)
        assertEquals(10, SETTINGS_ROW_SPACING_DP)
        assertEquals(24f, SettingsTokens.SafeMargin.value)
        assertEquals(6f, SettingsTokens.Radius.value)
        assertEquals(1f, SettingsTokens.FocusRingWidth.value)
        assertEquals(1f, SettingsTokens.FocusRingOffset.value)
        assertEquals(10f, SettingsTokens.RowSpacing.value)
        assertEquals(16f, SettingsTokens.BlockGap.value)
        assertEquals(6f, SettingsTokens.RowPaddingVertical.value)
    }

    @Test
    fun `字号按 HTML fontSize 收敛（px 除 2）`() {
        // headline-md 32px → 16sp；headline-sm 26px → 13sp；title-md 20px → 10sp；body-md 18px → 9sp
        assertEquals(16f, SettingsTokens.TypePageTitle.fontSize.value)
        assertEquals(20f, SettingsTokens.TypePageTitle.lineHeight.value)
        assertEquals(13f, SettingsTokens.TypeSection.fontSize.value)
        assertEquals(17f, SettingsTokens.TypeSection.lineHeight.value)
        assertEquals(10f, SettingsTokens.TypeRowTitle.fontSize.value)
        assertEquals(14f, SettingsTokens.TypeRowTitle.lineHeight.value)
        assertEquals(9f, SettingsTokens.TypeMeta.fontSize.value)
        assertEquals(13f, SettingsTokens.TypeMeta.lineHeight.value)
    }

    @Test
    fun `设置行高度足够放两行文本`() {
        assertEquals(72, SETTINGS_ROW_MIN_HEIGHT_DP)
        val contentHeight =
            SettingsTokens.RowPaddingVertical.value * 2 +
                SettingsTokens.TypeRowTitle.lineHeight.value +
                SettingsTokens.TitleMetaGap.value +
                SettingsTokens.TypeMeta.lineHeight.value
        assertTrue(contentHeight <= SettingsTokens.RowMinHeight.value, "行内容 $contentHeight 超出行高下限")
    }

    @Test
    fun `说明文字行高足够换行显示`() {
        // 14sp 说明的行高要 ≥ 字号，低于字号会压字（说明行不允许 maxLines=1 裁掉）。
        assertTrue(SettingsTokens.TypeMeta.lineHeight.value >= SettingsTokens.TypeMeta.fontSize.value)
    }

    @Test
    fun `发布说明按空行分段`() {
        val notes = "新增：\n- 搜索页两行不裁字\n- 设置页说明换行\n\n修复：\n- 更新弹窗发布说明可滚"
        val paragraphs = notesParagraphs(notes)
        assertEquals(2, paragraphs.size)
        assertEquals("新增：\n- 搜索页两行不裁字\n- 设置页说明换行", paragraphs[0])
        assertEquals("修复：\n- 更新弹窗发布说明可滚", paragraphs[1])
        // 切分不丢字：拼回去与原文一致（空行归一为 \n\n）。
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
