package dev.itsinmyears.audioshortcut.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Extended semantic colors that maintain >= 7:1 contrast across light and dark modes
 * for distinct Phone Speaker, Hearing Aids, call-warning, and status states.
 */
@Immutable
data class AccessibleSemanticColors(
    val phoneSpeakerFill: Color,
    val onPhoneSpeakerFill: Color,
    val hearingAidsFill: Color,
    val onHearingAidsFill: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val warningBorder: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val successBorder: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val errorBorder: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val infoBorder: Color,
    val cardBorder: Color,
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF003B73),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCEEFF),
    onPrimaryContainer = Color(0xFF001C3A),
    secondary = Color(0xFF004D40),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4F3EB),
    onSecondaryContainer = Color(0xFF002620),
    tertiary = Color(0xFF3E2723),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0B0E14),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0B0E14),
    surfaceVariant = Color(0xFFEFF3F8),
    onSurfaceVariant = Color(0xFF121923),
    outline = Color(0xFF3A4556),
    outlineVariant = Color(0xFF546275),
    error = Color(0xFF9B0014),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE8EA),
    onErrorContainer = Color(0xFF540008),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF85CCFF),
    onPrimary = Color(0xFF001A33),
    primaryContainer = Color(0xFF003466),
    onPrimaryContainer = Color(0xFFEAF4FF),
    secondary = Color(0xFF69EAC8),
    onSecondary = Color(0xFF00241B),
    secondaryContainer = Color(0xFF004235),
    onSecondaryContainer = Color(0xFFE5FFF8),
    tertiary = Color(0xFFFFD599),
    onTertiary = Color(0xFF2B1700),
    background = Color(0xFF0B0E14),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF111620),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1B2332),
    onSurfaceVariant = Color(0xFFECF1F8),
    outline = Color(0xFF9FB0C7),
    outlineVariant = Color(0xFF7D90A9),
    error = Color(0xFFFF949E),
    onError = Color(0xFF3B0007),
    errorContainer = Color(0xFF4D000B),
    onErrorContainer = Color(0xFFFFE5E8),
)

private val LightSemanticColors = AccessibleSemanticColors(
    phoneSpeakerFill = Color(0xFF003B73),
    onPhoneSpeakerFill = Color(0xFFFFFFFF),
    hearingAidsFill = Color(0xFF004D40),
    onHearingAidsFill = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFFF2D6),
    onWarningContainer = Color(0xFF452200),
    warningBorder = Color(0xFF8A4400),
    successContainer = Color(0xFFDCF6E6),
    onSuccessContainer = Color(0xFF003317),
    successBorder = Color(0xFF005C2B),
    errorContainer = Color(0xFFFDE8EA),
    onErrorContainer = Color(0xFF540008),
    errorBorder = Color(0xFF9B0014),
    infoContainer = Color(0xFFDCEEFF),
    onInfoContainer = Color(0xFF001C3A),
    infoBorder = Color(0xFF003B73),
    cardBorder = Color(0xFF3A4556),
)

private val DarkSemanticColors = AccessibleSemanticColors(
    phoneSpeakerFill = Color(0xFF85CCFF),
    onPhoneSpeakerFill = Color(0xFF001A33),
    hearingAidsFill = Color(0xFF69EAC8),
    onHearingAidsFill = Color(0xFF00241B),
    warningContainer = Color(0xFF3D2400),
    onWarningContainer = Color(0xFFFFE9BF),
    warningBorder = Color(0xFFFFC866),
    successContainer = Color(0xFF003819),
    onSuccessContainer = Color(0xFFD4FFE5),
    successBorder = Color(0xFF6EEBA8),
    errorContainer = Color(0xFF4D000B),
    onErrorContainer = Color(0xFFFFE5E8),
    errorBorder = Color(0xFFFF949E),
    infoContainer = Color(0xFF003466),
    onInfoContainer = Color(0xFFEAF4FF),
    infoBorder = Color(0xFF85CCFF),
    cardBorder = Color(0xFF9FB0C7),
)

/** Typography scaled strictly in `sp` with generous line heights for 200% font scaling. */
private val AccessibleTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleLarge = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleMedium = TextStyle(
        fontSize = 18.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Bold,
    ),
    labelMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
    ),
)

private val LocalAccessibleSemanticColors = staticCompositionLocalOf { LightSemanticColors }

/** Accessor for semantic high-contrast colors inside [AccessibleTheme]. */
object AccessibleThemeTokens {
    val colors: AccessibleSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAccessibleSemanticColors.current
}

/** High-contrast Material 3 theme supporting light/dark modes and 200% system font scaling. */
@Composable
fun AccessibleTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalAccessibleSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AccessibleTypography,
            content = content,
        )
    }
}
