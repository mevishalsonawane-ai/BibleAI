package org.bibleai

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Divine Harmony design tokens.
 *
 * Hymnal indigo carries the ink and the daily-verse hero. Lamp brass is the single accent:
 * it marks "where you are" (the current verse, the active tab, the next step of a service).
 * Peacock teal is for actions, kumkum rose for highlights, and the page is cool limewash
 * rather than cream so long passages in seven scripts stay crisp.
 */
object Harmony {
    val Indigo = Color(0xFF1C2B5A)
    val IndigoDeep = Color(0xFF10162B)
    val Brass = Color(0xFFC98A2B)
    val BrassInk = Color(0xFF7A4E0E)
    val Teal = Color(0xFF126B6B)
    val Rose = Color(0xFFB4435A)
    val Limewash = Color(0xFFF6F7F3)
    val OnIndigo = Color(0xFFF3F1EA)
}

@Immutable
data class HarmonyExtras(val lamp: Color, val highlight: Color, val onHighlight: Color, val hero: Color, val onHero: Color,
                         /** Rose, saffron, leaf, sky: the four highlight colours, readable in this theme. */
                         val highlights: List<Color> = listOf(highlight))

val highlightNames = listOf("Rose", "Saffron", "Leaf", "Sky")

val LocalHarmony = staticCompositionLocalOf {
    HarmonyExtras(Harmony.Brass, Color(0xFFF6DCE1), Color(0xFF4A1020), Harmony.Indigo, Harmony.OnIndigo)
}

private val LightExtras = HarmonyExtras(Harmony.Brass, Color(0xFFF6DCE1), Color(0xFF2A1A10), Harmony.Indigo, Harmony.OnIndigo,
    listOf(Color(0xFFF6DCE1), Color(0xFFFBE7B5), Color(0xFFD6EDD3), Color(0xFFD8E6F7)))
private val DarkExtras = HarmonyExtras(Color(0xFFE8B45E), Color(0xFF5B2333), Color(0xFFFFF4EC), Color(0xFF1B2548), Harmony.OnIndigo,
    listOf(Color(0xFF5B2333), Color(0xFF5A4410), Color(0xFF1F4A2A), Color(0xFF1E3A5F)))

val HarmonyLight = lightColorScheme(
    primary = Harmony.Teal, onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE8E4), onPrimaryContainer = Color(0xFF0B3838),
    secondary = Harmony.Indigo, onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE1F0), onSecondaryContainer = Harmony.Indigo,
    tertiary = Harmony.BrassInk, onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF5E3C2), onTertiaryContainer = Color(0xFF3D2800),
    background = Harmony.Limewash, onBackground = Color(0xFF1A2140),
    surface = Harmony.Limewash, onSurface = Color(0xFF1A2140),
    surfaceVariant = Color(0xFFE4E7EE), onSurfaceVariant = Color(0xFF4A5068),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF0F2ED),
    surfaceContainer = Color(0xFFEBEDE8), surfaceContainerHigh = Color(0xFFE5E8E3),
    surfaceContainerHighest = Color(0xFFDFE2DD),
    outline = Color(0xFF767B8F), outlineVariant = Color(0xFFC9CCD6),
    error = Color(0xFFB3261E),
)

val HarmonyDark = darkColorScheme(
    primary = Color(0xFF7FD0C8), onPrimary = Color(0xFF00302F),
    primaryContainer = Color(0xFF0F4F4F), onPrimaryContainer = Color(0xFFCFE8E4),
    secondary = Color(0xFFB9C3EA), onSecondary = Color(0xFF1C2B5A),
    secondaryContainer = Color(0xFF2C3A6B), onSecondaryContainer = Color(0xFFDDE1F0),
    tertiary = Color(0xFFE8B45E), onTertiary = Color(0xFF3D2800),
    tertiaryContainer = Color(0xFF5A3D0A), onTertiaryContainer = Color(0xFFF5E3C2),
    background = Harmony.IndigoDeep, onBackground = Color(0xFFE9EAF0),
    surface = Harmony.IndigoDeep, onSurface = Color(0xFFE9EAF0),
    surfaceVariant = Color(0xFF2A3150), onSurfaceVariant = Color(0xFFC3C7D9),
    surfaceContainerLowest = Color(0xFF0B1022), surfaceContainerLow = Color(0xFF151C35),
    surfaceContainer = Color(0xFF1A2240), surfaceContainerHigh = Color(0xFF222A4A),
    surfaceContainerHighest = Color(0xFF2B3456),
    outline = Color(0xFF8D93AD), outlineVariant = Color(0xFF3A4263),
)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun noto(weight: Int) = Font(R.font.noto_latin, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val InterfaceFont = FontFamily(noto(400), noto(500), noto(600), noto(700))

private val base = Typography()
val HarmonyTypography = Typography(
    displaySmall = base.displaySmall.copy(fontFamily = InterfaceFont, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
    headlineLarge = base.headlineLarge.copy(fontFamily = InterfaceFont, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
    headlineMedium = base.headlineMedium.copy(fontFamily = InterfaceFont, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp),
    headlineSmall = base.headlineSmall.copy(fontFamily = InterfaceFont, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleLarge = base.titleLarge.copy(fontFamily = InterfaceFont, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = base.titleMedium.copy(fontFamily = InterfaceFont, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = base.titleSmall.copy(fontFamily = InterfaceFont, fontWeight = FontWeight.Medium),
    bodyLarge = base.bodyLarge.copy(fontFamily = InterfaceFont, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = base.bodyMedium.copy(fontFamily = InterfaceFont, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = base.bodySmall.copy(fontFamily = InterfaceFont),
    labelLarge = base.labelLarge.copy(fontFamily = InterfaceFont, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium = base.labelMedium.copy(fontFamily = InterfaceFont, fontWeight = FontWeight.Medium),
    labelSmall = base.labelSmall.copy(fontFamily = InterfaceFont),
)

/** Scripture and lyrics: generous leading; English uses a serif, Indic scripts their own Noto face. */
fun readingStyle(languageTag: String?, size: Int = 19): TextStyle = TextStyle(
    fontFamily = if (languageTag == null || languageTag == "en") FontFamily.Serif else contentFont(languageTag),
    fontSize = size.sp,
    lineHeight = (size * if (languageTag == "en" || languageTag == null) 1.6f else 1.75f).sp,
)

val HarmonyReadingText: TextStyle get() = readingStyle("en", 18)

val HarmonyShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Composable
fun HarmonyTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    CompositionLocalProvider(LocalHarmony provides if (dark) DarkExtras else LightExtras) {
        MaterialTheme(colorScheme = if (dark) HarmonyDark else HarmonyLight, typography = HarmonyTypography,
            shapes = HarmonyShapes, content = content)
    }
}
