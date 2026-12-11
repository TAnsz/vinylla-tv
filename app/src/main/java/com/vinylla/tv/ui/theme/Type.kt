package com.vinylla.tv.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Typography

/**
 * TV 字号：与 `GlassTokens` 的字阶一致（Display 60 / Headline 44 / Title 34 /
 * Body 20 / Caption 16），电视观看距离 3m 左右、逻辑分辨率 1920x1080。
 * 页面文字一律用 `GlassTokens.Type*`，这里只兜住 `tv-material3` 组件的默认取用。
 */
internal val VinyllaTypography = Typography(
    displayLarge = TextStyle(fontSize = 72.sp, lineHeight = 84.sp, fontWeight = FontWeight.Bold),
    displayMedium = TextStyle(fontSize = 60.sp, lineHeight = 72.sp, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontSize = 44.sp, lineHeight = 56.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 34.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 34.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 20.sp, lineHeight = 28.sp),
    labelLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
)
