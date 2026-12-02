package org.bibleai

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

val Midnight = Color(0xFF081A46)
val RoyalBlue = Color(0xFF0A3780)
val LuminousCyan = Color(0xFF65EAF8)
private val Periwinkle = Color(0xFFB2B8FF)
private val Snow = Color(0xFFF1F7FF)

val HarmonyDark = darkColorScheme(
    primary = LuminousCyan, onPrimary = Midnight,
    primaryContainer = RoyalBlue, onPrimaryContainer = Snow,
    secondary = Color(0xFF8BCAFF), onSecondary = Midnight,
    secondaryContainer = Color(0xFF173D75), onSecondaryContainer = Snow,
    tertiary = Periwinkle, onTertiary = Midnight,
    tertiaryContainer = Color(0xFF38386D), onTertiaryContainer = Snow,
    background = Midnight, onBackground = Snow, surface = Midnight, onSurface = Snow,
    surfaceVariant = Color(0xFF19355F), onSurfaceVariant = Color(0xFFC3D8F2),
    surfaceContainerLowest = Color(0xFF061333), surfaceContainerLow = Color(0xFF102753),
    surfaceContainer = Color(0xFF142E5A), surfaceContainerHigh = Color(0xFF193665),
    surfaceContainerHighest = Color(0xFF203E70), outline = Color(0xFF899FC4)
)
val HarmonyLight = lightColorScheme(
    primary = Color(0xFF006678), onPrimary = Color.White,
    primaryContainer = Color(0xFFADF3FC), onPrimaryContainer = Midnight,
    secondary = RoyalBlue, onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8E8FF), onSecondaryContainer = Midnight,
    tertiary = Color(0xFF514885), tertiaryContainer = Color(0xFFE4DFFF), onTertiaryContainer = Midnight,
    background = Snow, onBackground = Midnight, surface = Snow, onSurface = Midnight,
    surfaceVariant = Color(0xFFDCE9FA), onSurfaceVariant = Color(0xFF344766),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFEBF3FF),
    surfaceContainer = Color(0xFFE4EFFD), surfaceContainerHigh = Color(0xFFDDE9F9),
    surfaceContainerHighest = Color(0xFFD5E4F5), outline = Color(0xFF617590)
)

@Composable
fun HarmonyBanner() {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(Brush.horizontalGradient(listOf(Midnight, RoyalBlue))).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.divine_harmony), contentDescription = null,
            modifier = Modifier.weight(0.43f).heightIn(max = 154.dp).aspectRatio(1f).clip(RoundedCornerShape(10.dp)))
        Text("Walk in faith.", modifier = Modifier.weight(0.57f), color = Snow,
            style = MaterialTheme.typography.headlineMedium, fontFamily = FontFamily.Serif)
    }
}
