package com.vinylla.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import com.vinylla.tv.designsystem.GlassTokens

/**
 * 亮色极光配色：与 [GlassTokens] 同源。
 *
 * `tv-material3` 只有 dark 工厂函数（没有 lightColorScheme），这里用同一个工厂
 * 传入亮色值即可——页面文字一律显式指定 [GlassTokens] 里的颜色，
 * 这套 scheme 只兜住 `tv-material3` 组件的默认取用，避免掉回 Material 默认深色。
 */
private val VinyllaLightColors = darkColorScheme(
    primary = GlassTokens.PrimaryStart,
    onPrimary = GlassTokens.OnPrimary,
    secondary = GlassTokens.SecondaryStart,
    onSecondary = GlassTokens.OnPrimary,
    background = GlassTokens.Canvas,
    onBackground = GlassTokens.Ink,
    surface = GlassTokens.GlassWhite,
    onSurface = GlassTokens.Ink,
    surfaceVariant = Color(0xFFE9ECFA),
    onSurfaceVariant = GlassTokens.InkMuted,
)

@Composable
fun VinyllaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VinyllaLightColors,
        typography = VinyllaTypography,
        content = content,
    )
}
