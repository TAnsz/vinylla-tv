package com.vinylla.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

/** 黑胶质感配色：近黑底 + 琥珀金强调色。 */
private val VinyllaDarkColors = darkColorScheme(
    primary = Color(0xFFE8B33C),
    onPrimary = Color(0xFF141414),
    secondary = Color(0xFFB9B9C6),
    onSecondary = Color(0xFF141414),
    background = Color(0xFF101014),
    onBackground = Color(0xFFF2F2F6),
    surface = Color(0xFF17171C),
    onSurface = Color(0xFFF2F2F6),
    surfaceVariant = Color(0xFF23232B),
    onSurfaceVariant = Color(0xFFB9B9C6),
)

@Composable
fun VinyllaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VinyllaDarkColors,
        typography = VinyllaTypography,
        content = content,
    )
}
