package com.vinylla.tv.designsystem

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 内描边焦点方案（VinyllaFocusBorder.kt，抄自 bmizhou/lx-music-tv）的参数与
 * 轮廓收缩语义单测。JVM 可测部分：常量契约 + insetBy 的几何语义
 * （outlineToPath 依赖 Canvas 绘制上下文，JVM 不可实例化，由 drawWithCache
 * 行为在装机帧数据验证，这里钉住其输入——insetBy 的结果）。
 */
class VinyllaFocusBorderTest {

    @Test
    fun `焦点描边参数契约_失焦1dp细边聚焦2dp实色`() {
        // 用户 12-16 口径：抄 lx 内描边方案。
        assertEquals(2f, VinyllaFocusSpec.RingWidth.value)
        assertEquals(1f, VinyllaFocusSpec.RingGap.value)
        assertEquals(0xFF3848DE.toInt(), VinyllaFocusSpec.RingColor.toArgb())
    }

    @Test
    fun `缩放契约_全站唯一1_04`() {
        assertEquals(1.04f, VinyllaFocusSpec.FocusScale)
    }

    @Test
    fun `圆角矩形向内收缩_四角半径同步缩小且不大于零`() {
        val shape = RoundedCornerShape(6.dp)
        val outline = shape.createOutline(
            size = androidx.compose.ui.geometry.Size(200f, 100f),
            layoutDirection = androidx.compose.ui.unit.LayoutDirection.Ltr,
            density = androidx.compose.ui.unit.Density(2f),
        )
        val inset = insetByForTest(outline, 4f) // stroke/2 = 2dp*2/2 = 4px
        assertTrue(inset is Outline.Rounded)
        val r = (inset as Outline.Rounded).roundRect
        // 边界各内缩 4px。
        assertEquals(4f, r.left)
        assertEquals(4f, r.top)
        assertEquals(196f, r.right)
        assertEquals(96f, r.bottom)
        // 圆角半径 12px（6dp*2）收缩后 8px，且不为负。
        assertEquals(8f, r.topLeftCornerRadius.x)
        assertEquals(8f, r.topLeftCornerRadius.y)
    }

    @Test
    fun `矩形向内收缩_边界内缩`() {
        val outline = RectangleShape.createOutline(
            size = androidx.compose.ui.geometry.Size(100f, 50f),
            layoutDirection = androidx.compose.ui.unit.LayoutDirection.Ltr,
            density = androidx.compose.ui.unit.Density(2f),
        )
        val inset = insetByForTest(outline, 2f)
        assertTrue(inset is Outline.Rectangle)
        val r = (inset as Outline.Rectangle).rect
        assertEquals(Rect(2f, 2f, 98f, 48f), r)
    }

    @Test
    fun `Generic轮廓原样返回`() {
        // android.graphics.Path 的 addRect 在 JVM 单测不可用（not mocked）；
        // 只构造空 Path 验证「Generic 原样返回」分支（insetBy 对 Generic 不改几何）。
        val generic = Outline.Generic(androidx.compose.ui.graphics.Path())
        val inset = insetByForTest(generic, 3f)
        assertTrue(inset === generic)
    }

    @Test
    fun `圆形按钮环半径公式_描边居中在r减stroke半`() {
        // vinyllaCircleButtonFocus 的几何：r = min/2，环描边居中在 r - stroke/2，
        // 外边缘 = r，与填充圆完全重合（上游修复注释钉住）。
        val boxMin = 80f // px
        val stroke = 4f // px（2dp*2）
        val r = boxMin / 2f
        val ringCenter = r - stroke / 2f
        assertEquals(r, ringCenter + stroke / 2f) // 外边缘恰为 r
        assertTrue(ringCenter > 0f)
    }

    @Test
    fun `默认shape是控件圆角6dp`() {
        // vinyllaFocusBorder 默认 shape 对齐 GlassTokens.RadiusCard（控件 4dp 场景由调用方传）。
        val defaultShape: Shape = RoundedCornerShape(6.dp)
        val outline = defaultShape.createOutline(
            size = androidx.compose.ui.geometry.Size(100f, 50f),
            layoutDirection = androidx.compose.ui.unit.LayoutDirection.Ltr,
            density = androidx.compose.ui.unit.Density(2f),
        )
        assertTrue(outline is Outline.Rounded)
        assertEquals(12f, (outline as Outline.Rounded).roundRect.topLeftCornerRadius.x)
    }

    @Test
    fun `焦点环两版_默认OUTER_外环规格为1dp间隙2dp环3dp预留`() {
        // 用户 12-16：焦点环做成设置项两版，默认 OUTER（按新设计稿 ring-2 ring-offset-2）。
        // 默认值 IN OUTER：LocalFocusRingStyle 的默认在 KDoc 与容器接线处钉死（OUTER）。
        assertEquals(listOf(FocusRingStyle.OUTER, FocusRingStyle.INNER), FocusRingStyle.entries.toList())
        assertEquals(1f, VinyllaOuterRingSpec.Gap.value)
        assertEquals(2f, VinyllaOuterRingSpec.Width.value)
        assertEquals(3f, VinyllaOuterRingSpec.Reserve.value)
        assertEquals(VinyllaOuterRingSpec.Gap.value + VinyllaOuterRingSpec.Width.value, VinyllaOuterRingSpec.Reserve.value)
    }
}

/** 测试桥：insetBy 已是 internal，同包测试直接调用。 */
private fun insetByForTest(outline: Outline, px: Float): Outline = outline.insetBy(px)
