// Lama by Its2Pawan
package com.itspawan.lama.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.itspawan.lama.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itspawan.lama.core.ThemePreset

// Custom Lama fonts bundled in res/font (OFL, see LICENSES.md)
val LamaPixel = FontFamily(Font(R.font.lama_pixel))
val LamaDisplay = FontFamily(Font(R.font.lama_display, FontWeight.Black))
val LamaBody = FontFamily(Font(R.font.lama_body), Font(R.font.lama_body_bold, FontWeight.Bold))
val LamaMono = FontFamily(Font(R.font.lama_mono, FontWeight.Bold))

fun fontFor(name: String): FontFamily = when (name) {
    "Lama Pixel" -> LamaPixel
    "Lama Display" -> LamaDisplay
    "Lama Mono", "Mono" -> LamaMono
    "Serif" -> FontFamily.Serif
    else -> LamaBody
}

val LamaFonts = listOf("Lama Body", "Lama Display", "Lama Pixel", "Lama Mono", "Serif")

@Composable
fun LamaTheme(preset: ThemePreset, content: @Composable () -> Unit) {
    val accent = Color(preset.accent)
    val scheme = darkColorScheme(
        primary = accent, onPrimary = Color.White,
        background = Color(preset.background), onBackground = Color.White,
        surface = Color(preset.surface), onSurface = Color.White,
        surfaceVariant = Color(0xFF17111F), onSurfaceVariant = Color(0xFFCFC6DB),
        outline = Color(0xFF332845), primaryContainer = accent.copy(alpha = 0.22f),
        secondary = accent, onSecondary = Color.White,
        secondaryContainer = Color(0xFF1D1529), onSecondaryContainer = Color.White,
        tertiary = accent, onTertiary = Color.White,
        tertiaryContainer = Color(0xFF1D1529), onTertiaryContainer = Color.White,
        onPrimaryContainer = Color.White,
        errorContainer = Color(0xFF3A0D16), onErrorContainer = Color(0xFFFFDAD6),
        surfaceDim = Color(0xFF07040C), surfaceBright = Color(0xFF241A33),
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0E0916),
        surfaceContainer = Color(0xFF140E1E), surfaceContainerHigh = Color(0xFF1B1328),
        surfaceContainerHighest = Color(0xFF241A33),
        inverseSurface = Color.White, inverseOnSurface = Color.Black,
        inversePrimary = accent
    )
    MaterialTheme(colorScheme = scheme,
        typography = Typography(
            displayLarge = Typography().displayLarge.copy(fontFamily = LamaDisplay),
            headlineLarge = Typography().headlineLarge.copy(fontFamily = LamaDisplay),
            headlineMedium = Typography().headlineMedium.copy(fontFamily = LamaDisplay),
            titleLarge = Typography().titleLarge.copy(fontFamily = LamaDisplay),
            headlineSmall = Typography().headlineSmall.copy(fontFamily = LamaDisplay),
            titleMedium = Typography().titleMedium.copy(fontFamily = LamaDisplay),
            bodyLarge = Typography().bodyLarge.copy(fontFamily = fontFor(preset.font), fontSize = 16.sp, lineHeight = 23.sp),
            bodyMedium = Typography().bodyMedium.copy(fontFamily = fontFor(preset.font), fontSize = 15.sp, lineHeight = 21.sp),
            bodySmall = Typography().bodySmall.copy(fontFamily = fontFor(preset.font), fontSize = 13.sp, lineHeight = 18.sp),
            labelLarge = Typography().labelLarge.copy(fontFamily = fontFor(preset.font), fontSize = 15.sp),
            labelMedium = Typography().labelMedium.copy(fontFamily = fontFor(preset.font), fontSize = 13.sp)),
        shapes = Shapes(extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(32.dp))) {
        // MaterialTheme alone does not set LocalContentColor (it defaults to
        // black), so plain Text on our dark background rendered black-on-dark.
        // Surface + explicit provider make every default text/icon white.
        Surface(color = scheme.background, contentColor = scheme.onBackground) {
            CompositionLocalProvider(LocalContentColor provides scheme.onBackground) {
                content()
            }
        }
    }
}

val AccentSwatches = listOf(0xFF9B30FF, 0xFF2E9BE6, 0xFF44BD32, 0xFFFFB020, 0xFFFF5C7A, 0xFF9B7BFF, 0xFFFFFFFF, 0xFF00D6C9)
val BuiltInThemes = listOf(
    ThemePreset("Lama Violet", 0xFF9B30FF),
    ThemePreset("Midnight Sky", 0xFF2E9BE6),
    ThemePreset("Emerald Night", 0xFF44BD32),
    ThemePreset("Amber Forge", 0xFFFFB020),
    ThemePreset("Rose Void", 0xFFFF5C7A),
    ThemePreset("Violet Deep", 0xFF9B7BFF)
)
