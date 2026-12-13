package com.vinylla.tv.feature.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 设置页契约单测：数值按设计系统 tokens（px ÷ 2）、字号按 TV 可读性下限、
 * 发布说明按段落切分不丢字。
 */
class SettingsContractTest {

    @Test
    fun `安全边 圆角 间距按设计系统 tokens`() {
        assertEquals(24, SETTINGS_SAFE_MARGIN_DP)   // margin 48px ÷ 2
        assertEquals(6, SETTINGS_RADIUS_CARD_DP)    // rounded-xl 12px ÷ 2
        assertEquals(4, SETTINGS_RADIUS_CONTROL_DP) // rounded-lg 8px ÷ 2
        assertEquals(10, SETTINGS_GROUP_GAP_DP)     // gap-space-md 20px ÷ 2
        assertEquals(24f, SettingsTokens.Margin.value)
        assertEquals(6f, SettingsTokens.RadiusCard.value)
        assertEquals(4f, SettingsTokens.RadiusControl.value)
        assertEquals(10f, SettingsTokens.SpaceMd.value)
        assertEquals(16f, SettingsTokens.SpaceLg.value)
        assertEquals(12f, SettingsTokens.Gutter.value)
        assertEquals(4f, SettingsTokens.SpaceXs.value)
        assertEquals(6f, SettingsTokens.SpaceSm.value)
        assertEquals(24f, SettingsTokens.SpaceXl.value)
    }

    @Test
    fun `字号按 TV 可读性下限取`() {
        // 稿值：headline-lg 40px→20sp、title-md 20px→10sp、body-md 18px→9sp、label-lg 16px→8sp、label-md 14px→7sp
        // 采用值：20 / 16 / 14 / 12 / 11（下限规则）
        assertEquals(FLOOR_PAGE_TITLE_SP.toFloat(), SettingsTokens.TypePageTitle.fontSize.value)
        assertEquals(FLOOR_SECTION_SP.toFloat(), SettingsTokens.TypeSection.fontSize.value)
        assertEquals(FLOOR_ROW_TITLE_SP.toFloat(), SettingsTokens.TypeRowTitle.fontSize.value)
        assertEquals(FLOOR_BODY_SP.toFloat(), SettingsTokens.TypeBody.fontSize.value)
        assertEquals(FLOOR_META_SP.toFloat(), SettingsTokens.TypeMeta.fontSize.value)
        assertEquals(26f, SettingsTokens.TypePageTitle.lineHeight.value)
        assertEquals(21f, SettingsTokens.TypeSection.lineHeight.value)
        assertEquals(20f, SettingsTokens.TypeRowTitle.lineHeight.value)
        assertEquals(16f, SettingsTokens.TypeBody.lineHeight.value)
        assertEquals(15f, SettingsTokens.TypeMeta.lineHeight.value)
    }

    @Test
    fun `组内行高度按稿 36dp`() {
        assertEquals(36, SETTINGS_ROW_MIN_HEIGHT_DP) // min-h 72px ÷ 2
        assertEquals(36f, SettingsTokens.RowMinHeight.value)
        // 两行文本（标题 + 说明）放得下：上下内边距 4dp + 14sp 行高 20 + 11sp 行高 15
        val twoLines = SettingsTokens.SpaceXs.value * 2 +
            SettingsTokens.TypeRowTitle.lineHeight.value +
            SettingsTokens.TypeMeta.lineHeight.value
        assertTrue(twoLines <= 44f, "两行内容 $twoLines 过高")
    }

    @Test
    fun `说明文字行高不小于字号`() {
        assertTrue(SettingsTokens.TypeMeta.lineHeight.value >= SettingsTokens.TypeMeta.fontSize.value)
        assertTrue(SettingsTokens.TypeBody.lineHeight.value >= SettingsTokens.TypeBody.fontSize.value)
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
