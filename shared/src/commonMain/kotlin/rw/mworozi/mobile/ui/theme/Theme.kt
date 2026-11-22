package rw.mworozi.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// The web app's palette (mworozi-frontend/app/globals.css), so the phone and the web look like one product.
val Brand = Color(0xFF068ECE)
private val BrandHover = Color(0xFF0579B0)
val BrandText = Color(0xFF05729F)
private val BrandContainer = Color(0xFFD9EEF8)
val Success = Color(0xFF16A34A)
val SuccessText = Color(0xFF15803D)
val SuccessContainer = Color(0xFFDCF5E6)
val Warning = Color(0xFFD97706)
val WarningText = Color(0xFFB45309)
val WarningContainer = Color(0xFFFDF0DC)
private val Danger = Color(0xFFDC2626)
private val DangerContainer = Color(0xFFFDE7E7)
private val Ink = Color(0xFF09090B)
val Muted = Color(0xFF71717A)
private val Surface = Color(0xFFFAFAFA)
private val Border = Color(0xFFE4E4E7)

private val MworoziColors = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = BrandContainer,
    onPrimaryContainer = Ink,
    secondary = Success,
    onSecondary = Color.White,
    secondaryContainer = SuccessContainer,
    tertiary = Warning,
    tertiaryContainer = WarningContainer,
    error = Danger,
    errorContainer = DangerContainer,
    background = Color.White,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Surface,
    onSurfaceVariant = Muted,
    outline = Border,
)

private val MworoziTypography = Typography(
    headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = Muted),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
)

@Composable
fun MworoziTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MworoziColors, typography = MworoziTypography, content = content)
}
