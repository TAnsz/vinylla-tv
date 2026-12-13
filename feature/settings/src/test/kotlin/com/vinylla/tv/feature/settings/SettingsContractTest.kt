package com.vinylla.tv.feature.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 设置页契约单测：数值、字号下限、说明行不会裁字、发布说明按段落切分不丢字。
 */
class SettingsContractTest {

    @Test
    fun `安全边 圆角 焦点环 行间距符合契约`() {
        assertEquals(24, SETTINGS_SAFE_MARGIN_DP)
        assertEquals(12, SETTINGS_RADIUS_DP)
        assertEquals(2, SETTINGS_FOCUS_RING_DP)
        assertEquals(12, SETTINGS_ROW_SPACING_DP)
        assertEquals(24f, SettingsTokens.SafeMargin.value)
        assertEquals(12f, SettingsTokens.Radius.value)
        assertEquals(2f, SettingsTokens.FocusRingWidth.value)
        assertEquals(2f, SettingsTokens.FocusRingOffset.value)
        assertEquals(12f, SettingsTokens.RowSpacing.value)
        assertEquals(16f, SettingsTokens.BlockGap.value)
    }

    @Test
    fun `字号不低于14sp且按契约分级`() {
        assertEquals(14, MIN_FONT_SP)
        assertEquals(24f, SettingsTokens.TypePageTitle.fontSize.value)
        assertEquals(20f, SettingsTokens.TypeSection.fontSize.value)
        assertEquals(18f, SettingsTokens.TypeRowTitle.fontSize.value)
        assertEquals(14f, SettingsTokens.TypeMeta.fontSize.value)
        listOf(
            SettingsTokens.TypePageTitle,
            SettingsTokens.TypeSection,
            SettingsTokens.TypeRowTitle,
            SettingsTokens.TypeMeta,
        ).forEach { style ->
            assertTrue(style.fontSize.value >= MIN_FONT_SP, "字号 ${style.fontSize.value} 小于 14sp")
        }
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
