package com.bilimusic.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.bilimusic.player.R

/** 默认主题色（夜紫），其它主题通过 LocalPalette / MaterialTheme 取值 */
val AccentPurple = Color(0xFFB388FF)
val IceBlue = Color(0xFF81D4FA)
val BiliPink = Color(0xFFFF8FB1)
val BiliBlue = IceBlue

val BgTop = Color(0xFF2A1B4A)
val BgMid = Color(0xFF161C36)
val BgDeep = Color(0xFF0D1224)
val CardPurple = Color(0xFF3A2760)
val CardBlue = Color(0xFF1A2444)
val GlassOverlay = Color(0x6B1A1A24)

val TextPrimary = Color(0xFFE0E0E8)
val TextSecondary = Color(0xFFA8A6C0)

val TitleFont = FontFamily(Font(R.font.zcool_kuaile, FontWeight.Normal))

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontFamily = TitleFont, fontSize = 32.sp),
    headlineMedium = TextStyle(fontFamily = TitleFont, fontSize = 26.sp),
    titleLarge = TextStyle(fontFamily = TitleFont, fontSize = 22.sp),
    titleMedium = TextStyle(fontFamily = TitleFont, fontSize = 18.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 21.sp),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp)
)

@Composable
fun BiliMusicTheme(content: @Composable () -> Unit) {
    val palette by ThemeController.state.collectAsState()
    val colors = darkColorScheme(
        primary = palette.accent,
        onPrimary = Color(0xFF1B1030),
        secondary = palette.ice,
        onSecondary = Color(0xFF06202B),
        background = palette.bgDeep,
        onBackground = TextPrimary,
        surface = palette.cardB,
        onSurface = TextPrimary,
        surfaceVariant = palette.cardA,
        onSurfaceVariant = TextSecondary,
        outline = Color(0xFF3A3560),
        error = Color(0xFFFF6B8A)
    )
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(
            colorScheme = colors,
            typography = AppTypography,
            content = content
        )
    }
}
