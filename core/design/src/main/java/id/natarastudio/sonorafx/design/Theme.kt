package id.natarastudio.sonorafx.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

val Purple = Color(0xFF6C55D9)
val Cyan = Color(0xFF35C6D8)
val Navy = Color(0xFF101321)

private val Dark = darkColorScheme(
    primary = Color(0xFFB4A4FF), onPrimary = Color(0xFF1D1147), primaryContainer = Color(0xFF3F2F8F), onPrimaryContainer = Color(0xFFEAE4FF),
    secondary = Cyan, onSecondary = Color(0xFF00363D), secondaryContainer = Color(0xFF12454F), onSecondaryContainer = Color(0xFFC4F4FB),
    background = Navy, onBackground = Color(0xFFEDEEF7), surface = Navy, onSurface = Color(0xFFEDEEF7),
    surfaceVariant = Color(0xFF232844), onSurfaceVariant = Color(0xFFC9CCE0),
    surfaceContainer = Color(0xFF181C2F), surfaceContainerHigh = Color(0xFF1F243A), surfaceContainerHighest = Color(0xFF272C46),
)

private val Light = lightColorScheme(
    primary = Color(0xFF523BC2), primaryContainer = Color(0xFFE6E0FF), onPrimaryContainer = Color(0xFF190A52),
    secondary = Color(0xFF006874), secondaryContainer = Color(0xFFC4F4FB), background = Color(0xFFFAF9FF), surface = Color(0xFFFAF9FF),
)

val LocalEnglish = staticCompositionLocalOf { false }
val LocalLargeButtons = staticCompositionLocalOf { false }

/** Pilih teks Indonesia atau Inggris sesuai pengaturan bahasa. */
@Composable
fun tr(id: String, en: String): String = if (LocalEnglish.current) en else id

@Composable
fun SonoraTheme(theme: String, textScale: Float, english: Boolean, largeButtons: Boolean, content: @Composable () -> Unit) {
    val dark = when (theme) { "light" -> false; "system" -> isSystemInDarkTheme(); else -> true }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalEnglish provides english,
        LocalLargeButtons provides largeButtons,
        LocalDensity provides Density(density.density, density.fontScale * textScale),
    ) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
