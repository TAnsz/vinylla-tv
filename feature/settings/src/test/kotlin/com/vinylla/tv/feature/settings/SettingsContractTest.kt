package com.vinylla.tv.feature.settings

import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.FocusRingStyle
import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
        assertEquals(240f, PhoneImportQrSize.value)        // 手机导入二维码现值
    }

    @Test
    fun `确认弹层常量按稿`() {
        assertEquals(480f, ConfirmDialogWidth.value)       // 弹层宽 480dp
        assertEquals(24f, ConfirmDialogPadding.value)      // 内边距 24dp
        assertEquals(12f, ConfirmTitleGap.value)           // 标题→正文 12dp
        assertEquals(24f, ConfirmActionGap.value)          // 正文→按钮行 24dp
        assertEquals(48f, ConfirmButtonHeight.value)       // 按钮高 48dp（TV 可点下限）
        assertEquals(16f, ConfirmButtonHPadding.value)     // 按钮左右内边距 16dp
        assertEquals(10f, ConfirmButtonGap.value)          // 按钮间距 10dp
        assertEquals(0.32f, ConfirmOverlayAlpha)           // rgba(18,28,45,0.32) 的 alpha
        // 按钮高不低于可点下限，圆角走控件档。
        assertTrue(ConfirmButtonHeight.value >= 48f, "按钮高 ${ConfirmButtonHeight.value} 低于 48dp")
        assertEquals(4f, GlassTokens.RadiusChip.value)     // 按钮圆角 4dp
        assertEquals(6f, GlassTokens.RadiusCard.value)     // 弹层圆角 6dp
        assertEquals(1f, GlassTokens.StrokeWidth.value)    // 弹层描边 1dp
        // 危险色必须是 designsystem 的 danger 档（#BA1A1A），不许页面自建 token。
        assertEquals(Color(0xFFBA1A1A), GlassTokens.Danger)
        // 正文用 Body 档 12sp、次色 InkMuted（#454655）；取消键底 #dfe8ff。
        assertEquals(12f, GlassTokens.TypeBody.fontSize.value)
        assertEquals(Color(0xFF454655), GlassTokens.InkMuted)
        assertEquals(Color(0xFFDFE8FF), GlassTokens.SurfaceL3)
        assertEquals(Color(0xFFFFFFFF), GlassTokens.SurfaceLowest)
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

    /**
     * 行点击的接线：这里只能测「弹层占用状态」这一层纯逻辑。
     *
     * UI 派发（tap / 确定键真的打到某个 Surface 上）在 JVM 单测里测不到：
     * 需要 Compose UI 测试 + 设备（或 Robolectric），本项目两模块都没有那套依赖，
     * 也不允许为了本轮临时加依赖。所以「行能不能被点开」的验证拆成两半：
     * ①库侧真因已用字节码确认（tv-material3 1.0.0 的可点 Surface 无 pointerInput，
     *   见 SettingsScreen.kt 里 SettingActionRow 的 KDoc）；
     * ②本页的接线逻辑（有弹层时行点击/返回键不接力）由下面这条守住。
     */
    @Test
    fun `弹层占用状态拦下行点击与返回键`() {
        assertFalse(SettingsOverlayState().anyOpen, "无弹层时行点击必须能接力")
        assertTrue(SettingsOverlayState(cacheLimitPicker = true).anyOpen)
        assertTrue(SettingsOverlayState(audioCacheConfirm = true).anyOpen)
        assertTrue(SettingsOverlayState(addressCacheConfirm = true).anyOpen)
        assertTrue(SettingsOverlayState(updateDialog = true).anyOpen)
        // 多个弹层同时标记也只算「占用」，不叠加、不互相抵消。
        assertTrue(
            SettingsOverlayState(audioCacheConfirm = true, updateDialog = true).anyOpen,
        )
    }

    /**
     * 契约 §5：设置页 LazyColumn 的滚动目标由行号算（不猜、不用 scrollIntoView）。
     * 卡序：音乐平台 0 / 音源管理 1 / 音质与缓存 2 / 播放列表与收藏 3 / 关于 4。
     */
    @Test
    fun `行索引到卡索引 首行 卡边界 末行`() {
        // 首行：音源管理属于卡 1
        assertEquals(1, settingsRowCardIndex(0))
        // 卡边界：缓存上限(1)/音频缓存(3)/取址缓存(4) 都在「音质与缓存」卡 2
        assertEquals(2, settingsRowCardIndex(1))
        assertEquals(2, settingsRowCardIndex(3))
        assertEquals(2, settingsRowCardIndex(4))
        // 检查更新属于「关于」卡（外观卡插在关于之前后，关于顺延到 5）
        assertEquals(SETTINGS_CARD_ABOUT, settingsRowCardIndex(2))
        assertEquals(5, settingsRowCardIndex(2))
        // 新卡「外观」里的「焦点环」行（行 5）→ 外观卡 4
        assertEquals(SETTINGS_CARD_APPEARANCE, settingsRowCardIndex(5))
        assertEquals(4, settingsRowCardIndex(5))
        // 越界行不越出卡范围
        assertEquals(SETTINGS_CARD_ABOUT, settingsRowCardIndex(99))
        assertEquals(6, SETTINGS_CARD_COUNT)
    }

    @Test
    fun `滚动目标随横幅是否显示整体后移`() {
        // 无横幅：item 序号 = 卡序号
        assertEquals(1, settingsScrollTarget(row = 0, bannerVisible = false))
        assertEquals(5, settingsScrollTarget(row = 2, bannerVisible = false))  // 关于卡顺延到 5
        assertEquals(4, settingsScrollTarget(row = 5, bannerVisible = false))  // 焦点环 → 外观卡 4
        // 有横幅：横幅占 0 号 item，卡整体 +1
        assertEquals(2, settingsScrollTarget(row = 0, bannerVisible = true))
        assertEquals(6, settingsScrollTarget(row = 2, bannerVisible = true))
        assertEquals(5, settingsScrollTarget(row = 5, bannerVisible = true))
        // 目标永远落在 6 张卡之内（0..5 或 1..6）
        for (row in 0..5) {
            val noBanner = settingsScrollTarget(row, bannerVisible = false)
            val withBanner = settingsScrollTarget(row, bannerVisible = true)
            assertTrue(noBanner in 0 until SETTINGS_CARD_COUNT, "row=$row 无横幅目标 $noBanner 越界")
            assertTrue(withBanner in 1..SETTINGS_CARD_COUNT, "row=$row 有横幅目标 $withBanner 越界")
        }
    }

    /** 外观卡「焦点环」：两版按钮（外环 / 内描边），默认 OUTER，选中态按当前值判定。 */
    @Test
    fun `焦点环两版选项 默认外环 选中按当前值`() {
        assertEquals(
            listOf(FocusRingStyle.OUTER to "外环", FocusRingStyle.INNER to "内描边"),
            FOCUS_RING_OPTIONS,
        )
        assertEquals(2, FOCUS_RING_OPTIONS.size)
        assertTrue(focusRingOptionSelected(FocusRingStyle.OUTER, current = FocusRingStyle.OUTER))
        assertFalse(focusRingOptionSelected(FocusRingStyle.INNER, current = FocusRingStyle.OUTER))
        assertTrue(focusRingOptionSelected(FocusRingStyle.INNER, current = FocusRingStyle.INNER))
        // 形状参数不外泄：designsystem 的枚举只有两版
        assertEquals(2, FocusRingStyle.entries.size)
    }

    @Test
    fun `列表底部留白覆盖常驻播放条`() {
        // 播放条约 40dp + 16dp 间隙 = 56dp，外加 24dp 安全边 → 末行不被底条压住
        assertEquals(56f, SettingsListBottomInset.value)
        assertTrue(GlassTokens.SafeMargin.value + SettingsListBottomInset.value >= 80f)
    }

    /**
     * 消息横幅搬进 VinyllaPressable 的 `onKey` 后，↑↓ 的拦截语义必须与原来的
     * onPreviewKeyEvent 一致：正文没到底/顶时先滚（消费），到了边界才放行焦点。
     */
    @Test
    fun `横幅方向键先滚正文到边界才放行`() {
        // 未到底：↓ 消费去滚动
        assertEquals(
            BannerKeyAction.ScrollDown,
            bannerKeyAction(down = true, up = false, atBottom = false, atTop = true),
        )
        // 已到底：↓ 放行，焦点才能走（否则长报错看不到最后一行）
        assertEquals(
            BannerKeyAction.Pass,
            bannerKeyAction(down = true, up = false, atBottom = true, atTop = false),
        )
        // 未到顶：↑ 消费去滚动
        assertEquals(
            BannerKeyAction.ScrollUp,
            bannerKeyAction(down = false, up = true, atBottom = false, atTop = false),
        )
        // 已到顶：↑ 放行
        assertEquals(
            BannerKeyAction.Pass,
            bannerKeyAction(down = false, up = true, atBottom = false, atTop = true),
        )
        // 不是方向键：一律放行（确定键交给 VinyllaPressable 的 KeyUp 语义）
        assertEquals(
            BannerKeyAction.Pass,
            bannerKeyAction(down = false, up = false, atBottom = false, atTop = false),
        )
    }
}
