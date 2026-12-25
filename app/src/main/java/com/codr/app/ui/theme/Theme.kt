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

/** Nunito: a rounded, friendly typeface (variable font, SIL OFL). */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val Rounded = FontFamily(
    listOf(400, 600, 700, 800, 900).map { w ->
        Font(R.font.nunito, FontWeight(w), variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
            androidx.compose.ui.text.font.FontVariation.weight(w)))
    }
)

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
    val xp: Color,
    val level: Color,
    val teal: Color,
    /** Bars in the XP chart (checked against the card surface with the dataviz validator). */
    val chart: Color,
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
    success = Color(0xFF22A861),
    warn = Color(0xFFB86E00),
    error = Color(0xFFE5394F),
    streak = Color(0xFFFF8A00),
    streakOff = Color(0xFFEDE4D8),
    xp = Color(0xFFFFB020),
    level = Color(0xFF8E5CF7),
    teal = Color(0xFF12B5A6),
    chart = Color(0xFFD97A00),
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
    success = Color(0xFF4CD787),
    warn = Color(0xFFFFC14D),
    error = Color(0xFFFF6B7D),
    streak = Color(0xFFFF9A2E),
    streakOff = Color(0xFF332F38),
    xp = Color(0xFFFFC14D),
    level = Color(0xFFA585FF),
    teal = Color(0xFF2CCDBD),
    chart = Color(0xFFD98A10),
)

val LocalExtra = staticCompositionLocalOf { LightExtra }

private val LightScheme = lightColorScheme(
    primary = Color(0xFFFF6B2C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4D4),
    onPrimaryContainer = Color(0xFF4A1505),
    secondary = Color(0xFF3D5A80),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE6DA),
    onSecondaryContainer = Color(0xFF1C1B19),
    background = Color(0xFFFFF8F0),
    onBackground = Color(0xFF2B2522),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF2B2522),
    surfaceVariant = Color(0xFFEFEBE4),
    onSurfaceVariant = Color(0xFF4D4A44),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF3F0EA),
    surfaceContainerHighest = Color(0xFFEDE9E1),
    surfaceContainerLow = Color(0xFFFBFAF7),
    outline = Color(0xFFEADFD1),
    outlineVariant = Color(0xFFF1E8DC),
    error = Color(0xFFE5394F),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFFF7D45),
    onPrimary = Color(0xFF2A0C02),
    primaryContainer = Color(0xFF4A2112),
    onPrimaryContainer = Color(0xFFFFDCCD),
    secondary = Color(0xFF9DB7DA),
    onSecondary = Color(0xFF0D1B2C),
    secondaryContainer = Color(0xFF34312C),
    onSecondaryContainer = Color(0xFFECE9E3),
    background = Color(0xFF17151B),
    onBackground = Color(0xFFF3EEE9),
    surface = Color(0xFF222028),
    onSurface = Color(0xFFF3EEE9),
    surfaceVariant = Color(0xFF2B2832),
    onSurfaceVariant = Color(0xFFC4BFB6),
    surfaceContainer = Color(0xFF222028),
    surfaceContainerHigh = Color(0xFF2A2730),
    surfaceContainerHighest = Color(0xFF322F39),
    surfaceContainerLow = Color(0xFF1C1A21),
    outline = Color(0xFF38343F),
    outlineVariant = Color(0xFF2E2B34),
    error = Color(0xFFFF7B70),
)

private val Type = Typography().let { t ->
    fun r(x: androidx.compose.ui.text.TextStyle, w: FontWeight = FontWeight.SemiBold) = x.copy(fontFamily = Rounded, fontWeight = w)
    t.copy(
        displayLarge = r(t.displayLarge, FontWeight.Black),
        displayMedium = r(t.displayMedium, FontWeight.Black),
        displaySmall = r(t.displaySmall, FontWeight.Black).copy(letterSpacing = (-0.5).sp),
        headlineLarge = r(t.headlineLarge, FontWeight.ExtraBold),
        headlineMedium = r(t.headlineMedium, FontWeight.ExtraBold),
        headlineSmall = r(t.headlineSmall, FontWeight.ExtraBold),
        titleLarge = r(t.titleLarge, FontWeight.ExtraBold),
        titleMedium = r(t.titleMedium, FontWeight.Bold),
        titleSmall = r(t.titleSmall, FontWeight.Bold),
        bodyLarge = r(t.bodyLarge, FontWeight.SemiBold).copy(lineHeight = 25.sp),
        bodyMedium = r(t.bodyMedium, FontWeight.SemiBold),
        bodySmall = r(t.bodySmall, FontWeight.SemiBold),
        labelLarge = r(t.labelLarge, FontWeight.ExtraBold),
        labelMedium = r(t.labelMedium, FontWeight.Bold),
        labelSmall = r(t.labelSmall, FontWeight.ExtraBold).copy(letterSpacing = 0.8.sp),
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
    "gdscript" -> Color(0xFF3F86B5)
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
