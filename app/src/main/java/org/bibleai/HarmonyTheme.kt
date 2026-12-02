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
import androidx.compose.ui.unit.sp

val Midnight = Color(0xFF081A46)
val RoyalBlue = Color(0xFF28558B)
val LuminousCyan = Color(0xFF9CE1ED)
private val Periwinkle = Color(0xFFCAD0FA)
private val Snow = Color(0xFFF6FAFF)

val HarmonyDark = darkColorScheme(
    primary = LuminousCyan, onPrimary = Midnight,
    primaryContainer = RoyalBlue, onPrimaryContainer = Snow,
    secondary = Color(0xFFB2D6FF), onSecondary = Midnight,
    secondaryContainer = Color(0xFF344F76), onSecondaryContainer = Snow,
    tertiary = Periwinkle, onTertiary = Midnight,
    tertiaryContainer = Color(0xFF4B4F75), onTertiaryContainer = Snow,
    background = Color(0xFF1D304C), onBackground = Snow, surface = Color(0xFF1D304C), onSurface = Snow,
    surfaceVariant = Color(0xFF354D6D), onSurfaceVariant = Color(0xFFD6E3F4),
    surfaceContainerLowest = Color(0xFF182A44), surfaceContainerLow = Color(0xFF253A57),
    surfaceContainer = Color(0xFF2B4261), surfaceContainerHigh = Color(0xFF324A69),
    surfaceContainerHighest = Color(0xFF3B5576), outline = Color(0xFFA9BBD3)
)
val HarmonyLight = lightColorScheme(
    primary = Color(0xFF006678), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDF6FA), onPrimaryContainer = Midnight,
    secondary = RoyalBlue, onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EEFC), onSecondaryContainer = Midnight,
    tertiary = Color(0xFF514885), tertiaryContainer = Color(0xFFEDE9FA), onTertiaryContainer = Midnight,
    background = Snow, onBackground = Midnight, surface = Snow, onSurface = Midnight,
    surfaceVariant = Color(0xFFE7EFF9), onSurfaceVariant = Color(0xFF344766),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF0F6FD),
    surfaceContainer = Color(0xFFEAF2FB), surfaceContainerHigh = Color(0xFFE6EFFA),
    surfaceContainerHighest = Color(0xFFE0ECF9), outline = Color(0xFF617590)
)

private val materialTypography = Typography()
val HarmonyTypography = Typography(
    headlineLarge = materialTypography.headlineLarge.copy(fontSize = 24.sp, lineHeight = 30.sp),
    headlineMedium = materialTypography.headlineMedium.copy(fontSize = 22.sp, lineHeight = 28.sp),
    headlineSmall = materialTypography.headlineSmall.copy(fontSize = 20.sp, lineHeight = 26.sp),
    titleLarge = materialTypography.titleLarge.copy(fontSize = 19.sp, lineHeight = 26.sp),
    bodyLarge = materialTypography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
)
val HarmonyReadingText = HarmonyTypography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 28.sp)

@Composable
fun HarmonyBanner() {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(Brush.horizontalGradient(listOf(Color(0xFF244470), RoyalBlue))).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.divine_harmony), contentDescription = null,
            modifier = Modifier.weight(0.43f).heightIn(max = 154.dp).aspectRatio(1f).clip(RoundedCornerShape(10.dp)))
        Text("Walk in faith.", modifier = Modifier.weight(0.57f), color = Snow,
            style = MaterialTheme.typography.headlineMedium, fontFamily = FontFamily.Serif)
    }
}
