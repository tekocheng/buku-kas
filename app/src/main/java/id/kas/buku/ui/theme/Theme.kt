package id.kas.buku.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class LedgerColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val hairline: Color,
    val mutedText: Color,
)

private val LightLedgerColors = LedgerColors(
    income = Color(0xFF14633E),
    incomeContainer = Color(0xFFE6F3EC),
    expense = Color(0xFFA62C2B),
    expenseContainer = Color(0xFFFBEAEA),
    hairline = Color(0xFFDDE2DC),
    mutedText = Color(0xFF505A56),
)

private val DarkLedgerColors = LedgerColors(
    income = Color(0xFF6FD3A0),
    incomeContainer = Color(0xFF162A22),
    expense = Color(0xFFF08A86),
    expenseContainer = Color(0xFF2E1919),
    hairline = Color(0xFF2A3330),
    mutedText = Color(0xFFA8B3AE),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0F5C52),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDFEFEA),
    onPrimaryContainer = Color(0xFF0B3E37),
    secondary = Color(0xFF42524D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6ECE8),
    onSecondaryContainer = Color(0xFF1B2421),
    background = Color(0xFFF7F8F5),
    onBackground = Color(0xFF141918),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141918),
    surfaceVariant = Color(0xFFEEF1ED),
    onSurfaceVariant = Color(0xFF505A56),
    outline = Color(0xFF6F7A75),
    outlineVariant = Color(0xFFDDE2DC),
    error = Color(0xFFA62C2B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBEAEA),
    onErrorContainer = Color(0xFF6E1A19),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF58B8A7),
    onPrimary = Color(0xFF0B1A17),
    primaryContainer = Color(0xFF173630),
    onPrimaryContainer = Color(0xFFC8EDE6),
    secondary = Color(0xFFB3C2BC),
    onSecondary = Color(0xFF19221F),
    secondaryContainer = Color(0xFF26302D),
    onSecondaryContainer = Color(0xFFE1E9E5),
    background = Color(0xFF101413),
    onBackground = Color(0xFFEDF2EF),
    surface = Color(0xFF171D1B),
    onSurface = Color(0xFFEDF2EF),
    surfaceVariant = Color(0xFF202825),
    onSurfaceVariant = Color(0xFFA8B3AE),
    outline = Color(0xFF6D7974),
    outlineVariant = Color(0xFF2A3330),
    error = Color(0xFFF08A86),
    onError = Color(0xFF2D0B0A),
    errorContainer = Color(0xFF2E1919),
    onErrorContainer = Color(0xFFFAD3D1),
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
)

val LocalLedgerColors = staticCompositionLocalOf { LightLedgerColors }

val MaterialTheme.ledgerColors: LedgerColors
    @Composable get() = LocalLedgerColors.current

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
fun BukuKasTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        useDynamic && darkTheme -> dynamicDarkColorScheme(context)
        useDynamic && !darkTheme -> dynamicLightColorScheme(context)
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val baseLedger = if (darkTheme) DarkLedgerColors else LightLedgerColors
    val ledgerColors = if (useDynamic) {
        // Harmonize neutral borders/text with Monet while keeping income/expense distinct.
        baseLedger.copy(
            hairline = colorScheme.outlineVariant,
            mutedText = colorScheme.onSurfaceVariant,
        )
    } else {
        baseLedger
    }

    CompositionLocalProvider(LocalLedgerColors provides ledgerColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
