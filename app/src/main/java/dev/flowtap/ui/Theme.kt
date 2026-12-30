package dev.flowtap.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.flowtap.model.StepType

/** Tinte + Mint: ein Werkzeug-Look fuer Automatisierung, kein Chat-Look. */
private val Dark = darkColorScheme(
    primary = Color(0xFF4DF0B4), onPrimary = Color(0xFF00241A),
    primaryContainer = Color(0xFF0F4A39), onPrimaryContainer = Color(0xFFB8FFE5),
    secondary = Color(0xFFFFC857), onSecondary = Color(0xFF2B1F00),
    secondaryContainer = Color(0xFF4A3908), onSecondaryContainer = Color(0xFFFFE9B3),
    tertiary = Color(0xFFA58BFF), onTertiary = Color(0xFF1B0B52),
    tertiaryContainer = Color(0xFF362A73), onTertiaryContainer = Color(0xFFE5DCFF),
    error = Color(0xFFFF6B6B), onError = Color(0xFF3B0000),
    background = Color(0xFF0B1120), onBackground = Color(0xFFE6EBF5),
    surface = Color(0xFF0B1120), onSurface = Color(0xFFE6EBF5),
    surfaceVariant = Color(0xFF18213A), onSurfaceVariant = Color(0xFFB4BED6),
    surfaceContainer = Color(0xFF121A2E), surfaceContainerHigh = Color(0xFF18213A),
    outline = Color(0xFF7C88A6), outlineVariant = Color(0xFF2A3554)
)

private val Light = lightColorScheme(
    primary = Color(0xFF007A57), onPrimary = Color.White,
    primaryContainer = Color(0xFFBFF5DF), onPrimaryContainer = Color(0xFF002117),
    secondary = Color(0xFF8A5F00), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE3A6), onSecondaryContainer = Color(0xFF2B1F00),
    tertiary = Color(0xFF5B45C9), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE5DCFF), onTertiaryContainer = Color(0xFF1B0B52),
    error = Color(0xFFC62828), onError = Color.White,
    background = Color(0xFFF2F5FB), onBackground = Color(0xFF0E1526),
    surface = Color(0xFFF2F5FB), onSurface = Color(0xFF0E1526),
    surfaceVariant = Color(0xFFE3E9F5), onSurfaceVariant = Color(0xFF3F4A66),
    surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFE9EEF8),
    outline = Color(0xFF68728C), outlineVariant = Color(0xFFCBD3E6)
)

private val Shapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private val Sans = FontFamily.SansSerif
private val Type = Typography(
    headlineLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.8).sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp)
)

@Composable
fun FlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        shapes = Shapes, typography = Type, content = content
    )
}

/** Kategorie eines Schritts - bestimmt Farbe und Symbol */
enum class StepCat(val label: String, val color: Color) {
    ACTION("Aktion", Color(0xFF4DF0B4)),
    WAIT("Warten", Color(0xFFFFC857)),
    LOGIC("Ablauf", Color(0xFFA58BFF)),
    DATA("Daten", Color(0xFF5CC8FF)),
    SYSTEM("System", Color(0xFFFF8F70))
}

object StepMeta {
    fun cat(t: StepType): StepCat = when (t) {
        StepType.TAP, StepType.TAP_IMAGE, StepType.SWIPE, StepType.LONG_PRESS, StepType.PINCH, StepType.TYPE_TEXT, StepType.TAP_NEW, StepType.COMBO, StepType.INV_CLEAN, StepType.SHOP_SCAN -> StepCat.ACTION
        StepType.WAIT, StepType.WAIT_COND -> StepCat.WAIT
        StepType.IF, StepType.LOOP, StepType.WHILE, StepType.BREAK, StepType.CALL, StepType.ENSURE, StepType.RETURN, StepType.STOP -> StepCat.LOGIC
        StepType.SET_VAR, StepType.ADD_VAR, StepType.OCR_TO_VAR, StepType.LOG, StepType.SNAP_TEXT -> StepCat.DATA
        StepType.BACK, StepType.HOME, StepType.LAUNCH_APP -> StepCat.SYSTEM
    }

    fun glyph(t: StepType): String = when (t) {
        StepType.TAP -> "◎"; StepType.TAP_IMAGE -> "🔍"; StepType.SWIPE -> "⇢"; StepType.LONG_PRESS -> "⏺"
        StepType.WAIT -> "⏳"; StepType.WAIT_COND -> "👁"; StepType.IF -> "⑂"; StepType.LOOP -> "↻"
        StepType.WHILE -> "⟳"; StepType.BREAK -> "⏏"; StepType.CALL -> "🧩"; StepType.ENSURE -> "🛡"
        StepType.RETURN -> "↩"; StepType.SET_VAR -> "="; StepType.ADD_VAR -> "+"; StepType.OCR_TO_VAR -> "123"
        StepType.BACK -> "◀"; StepType.HOME -> "⌂"; StepType.LAUNCH_APP -> "▶"; StepType.TYPE_TEXT -> "Aa"
        StepType.PINCH -> "⤢"; StepType.LOG -> "✎"; StepType.STOP -> "■"
        StepType.COMBO -> "⚔"; StepType.SNAP_TEXT -> "📌"; StepType.TAP_NEW -> "🎁"; StepType.INV_CLEAN -> "🎒"; StepType.SHOP_SCAN -> "🏪"
    }
}
