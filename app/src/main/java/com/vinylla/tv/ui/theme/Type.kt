package com.vinylla.tv.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Typography

/**
 * TV 字号：与 `GlassTokens` 的字阶同源（Display 28 / Headline 21 / Title 18 /
 * Body 15 / Caption 13）。
 *
 * 口径见 GlassTokens 的「尺寸口径」：这台电视 UI 1920×1080 但 density 320（2.0x），
 * 屏幕实际只有 960×540 dp。设计稿的 px 值直接当 dp 用会整体放大一倍；
 * ÷2 之后 12-12 真机复看仍偏小，因此整体再放大一档。
 * 页面文字一律用 `GlassTokens.Type*`，这里只兜住 `tv-material3` 组件的默认取用。
 */
internal val VinyllaTypography = Typography(
    displayLarge = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
    displayMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
)
