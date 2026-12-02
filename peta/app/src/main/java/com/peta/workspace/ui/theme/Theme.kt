package com.peta.workspace.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val GrokBlack = Color(0xFF000000)
val GrokSurface = Color(0xFF111111)
val GrokSurfaceHigh = Color(0xFF1A1A1A)
val GrokBorder = Color(0xFF262626)
val GrokText = Color(0xFFF5F5F5)
val GrokSubtext = Color(0xFF8E8E93)
val GrokBlue = Color(0xFF1D9BF0)
val GrokGreen = Color(0xFF00BA7C)
val GrokRed = Color(0xFFF4212E)
val GrokAmber = Color(0xFFFFB020)
val GrokCodeBg = Color(0xFF0A0A0A)

data class PetaColors(
    val bg: Color = GrokBlack,
    val surface: Color = GrokSurface,
    val surfaceHigh: Color = GrokSurfaceHigh,
    val border: Color = GrokBorder,
    val text: Color = GrokText,
    val subtext: Color = GrokSubtext,
    val accent: Color = GrokBlue,
    val green: Color = GrokGreen,
    val red: Color = GrokRed,
    val amber: Color = GrokAmber,
    val codeBg: Color = GrokCodeBg,
    val dark: Boolean = true
)

val LocalPetaColors = staticCompositionLocalOf { PetaColors() }

private val DarkScheme = darkColorScheme(
    primary = GrokBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF12314A),
    onPrimaryContainer = Color(0xFFD6EBFF),
    secondary = GrokGreen,
    background = GrokBlack,
    onBackground = GrokText,
    surface = GrokSurface,
    onSurface = GrokText,
    surfaceVariant = GrokSurfaceHigh,
    onSurfaceVariant = GrokSubtext,
    outline = GrokBorder,
    error = GrokRed
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF0F7BD8),
    background = Color.White,
    onBackground = Color(0xFF0F0F0F),
    surface = Color(0xFFF7F7F8),
    onSurface = Color(0xFF0F0F0F),
    surfaceVariant = Color(0xFFECECEC),
    onSurfaceVariant = Color(0xFF606060),
    outline = Color(0xFFDDDDDD)
)

@Composable
fun PetaTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    val base = if (dark) PetaColors() else PetaColors(
        bg = Color.White, surface = Color(0xFFF7F7F8), surfaceHigh = Color(0xFFECECEC),
        border = Color(0xFFDDDDDD), text = Color(0xFF0F0F0F), subtext = Color(0xFF606060),
        accent = Color(0xFF0F7BD8), codeBg = Color(0xFFF3F3F3), dark = false
    )
    CompositionLocalProvider(LocalPetaColors provides base) {
        MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
    }
}

val MaterialTheme.peta: PetaColors
    @Composable get() = LocalPetaColors.current
