package com.codr.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.codr.app.R

val Mono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

/** Colours the Material scheme doesn't have a slot for. */
@Immutable
data class Extra(
    val muted: Color,
    val line: Color,
    val codeBg: Color,
    val codeText: Color,
    val keyword: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val call: Color,
    val success: Color,
    val warn: Color,
    val error: Color,
    val streak: Color,
    val streakOff: Color,
)

private val LightExtra = Extra(
    muted = Color(0xFF6B675F),
    line = Color(0xFFE2DDD3),
    codeBg = Color(0xFFF0ECE4),
    codeText = Color(0xFF26241F),
    keyword = Color(0xFFB4381A),
    string = Color(0xFF2E7D4F),
    number = Color(0xFF7A4FB0),
    comment = Color(0xFF8D887E),
    call = Color(0xFF1F5FA8),
    success = Color(0xFF2E7D4F),
    warn = Color(0xFFA86A00),
    error = Color(0xFFC0362C),
    streak = Color(0xFFE8572A),
    streakOff = Color(0xFFE6E1D8),
)

private val DarkExtra = Extra(
    muted = Color(0xFFA29D93),
    line = Color(0xFF34322E),
    codeBg = Color(0xFF1A1917),
    codeText = Color(0xFFE6E2DA),
    keyword = Color(0xFFFF8A5C),
    string = Color(0xFF8CCB9B),
    number = Color(0xFFC3A6F0),
    comment = Color(0xFF7D786F),
    call = Color(0xFF7DB4F0),
    success = Color(0xFF7CC892),
    warn = Color(0xFFE8B25A),
    error = Color(0xFFFF7B70),
    streak = Color(0xFFFF7A4D),
    streakOff = Color(0xFF2C2A27),
)

val LocalExtra = staticCompositionLocalOf { LightExtra }

private val LightScheme = lightColorScheme(
    primary = Color(0xFFE0501F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFBE0D3),
    onPrimaryContainer = Color(0xFF4A1505),
    secondary = Color(0xFF3D5A80),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE6DA),
    onSecondaryContainer = Color(0xFF1C1B19),
    background = Color(0xFFF7F5F0),
    onBackground = Color(0xFF1C1B19),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1B19),
    surfaceVariant = Color(0xFFEFEBE4),
    onSurfaceVariant = Color(0xFF4D4A44),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF3F0EA),
    surfaceContainerHighest = Color(0xFFEDE9E1),
    surfaceContainerLow = Color(0xFFFBFAF7),
    outline = Color(0xFFD8D2C7),
    outlineVariant = Color(0xFFE6E1D8),
    error = Color(0xFFC0362C),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFFF7A4D),
    onPrimary = Color(0xFF2A0C02),
    primaryContainer = Color(0xFF4A2112),
    onPrimaryContainer = Color(0xFFFFDCCD),
    secondary = Color(0xFF9DB7DA),
    onSecondary = Color(0xFF0D1B2C),
    secondaryContainer = Color(0xFF34312C),
    onSecondaryContainer = Color(0xFFECE9E3),
    background = Color(0xFF131312),
    onBackground = Color(0xFFECE9E3),
    surface = Color(0xFF1C1B19),
    onSurface = Color(0xFFECE9E3),
    surfaceVariant = Color(0xFF262522),
    onSurfaceVariant = Color(0xFFC4BFB6),
    surfaceContainer = Color(0xFF1C1B19),
    surfaceContainerHigh = Color(0xFF242320),
    surfaceContainerHighest = Color(0xFF2B2926),
    surfaceContainerLow = Color(0xFF181816),
    outline = Color(0xFF3A3834),
    outlineVariant = Color(0xFF2E2C29),
    error = Color(0xFFFF7B70),
)

private val Type = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontFamily = Mono, fontFeatureSettings = NO_LIGATURES, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelSmall = t.labelSmall.copy(fontFamily = Mono, letterSpacing = 0.5.sp, fontFeatureSettings = NO_LIGATURES),
        bodyLarge = t.bodyLarge.copy(lineHeight = 25.sp),
    )
}

/** Ligatures off: beginners should see `<=` and `++`, not merged symbols. */
const val NO_LIGATURES = "liga 0, calt 0"

val CodeStyle = TextStyle(fontFamily = Mono, fontSize = 13.5.sp, lineHeight = 20.sp, fontFeatureSettings = NO_LIGATURES)

/** Small colour square per language, so courses are easy to tell apart. */
fun languageColor(language: String): Color = when (language) {
    "luau" -> Color(0xFF2F8CEB)
    "python" -> Color(0xFF3A73A8)
    "javascript" -> Color(0xFFE2C230)
    "html" -> Color(0xFFE0532F)
    "java" -> Color(0xFFD9822B)
    "cpp" -> Color(0xFF5D8FC9)
    "csharp" -> Color(0xFF8E4F94)
    else -> Color.Gray
}

@Composable
fun CodrTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalExtra provides if (dark) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = Type,
            content = content,
        )
    }
}

val extra: Extra
    @Composable get() = LocalExtra.current
