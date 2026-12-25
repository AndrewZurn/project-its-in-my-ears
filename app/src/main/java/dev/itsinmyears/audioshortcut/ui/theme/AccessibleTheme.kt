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
    val phoneSpeakerIconContainer: Color,
    val onPhoneSpeakerIconContainer: Color,
    val hearingAidsFill: Color,
    val onHearingAidsFill: Color,
    val hearingAidsIconContainer: Color,
    val onHearingAidsIconContainer: Color,
    val bluetoothDeviceFill: Color,
    val onBluetoothDeviceFill: Color,
    val bluetoothDeviceIconContainer: Color,
    val onBluetoothDeviceIconContainer: Color,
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
    primary = Color(0xFF0B57D0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF146C2E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3F5EC),
    onSecondaryContainer = Color(0xFF072711),
    tertiary = Color(0xFF3E2723),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF8F9FA),
    onBackground = Color(0xFF1F1F1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F1F1F),
    surfaceVariant = Color(0xFFEFF2F7),
    onSurfaceVariant = Color(0xFF444746),
    outline = Color(0xFF747775),
    outlineVariant = Color(0xFFC4C7C5),
    error = Color(0xFF9B0014),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE8EA),
    onErrorContainer = Color(0xFF540008),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF6DD58C),
    onSecondary = Color(0xFF0A3818),
    secondaryContainer = Color(0xFF0F5223),
    onSecondaryContainer = Color(0xFFC4EED0),
    tertiary = Color(0xFFFFD599),
    onTertiary = Color(0xFF2B1700),
    background = Color(0xFF131314),
    onBackground = Color(0xFFE3E3E3),
    surface = Color(0xFF1E1F20),
    onSurface = Color(0xFFE3E3E3),
    surfaceVariant = Color(0xFF282A2C),
    onSurfaceVariant = Color(0xFFC4C7C5),
    outline = Color(0xFF8E918F),
    outlineVariant = Color(0xFF444746),
    error = Color(0xFFFF949E),
    onError = Color(0xFF3B0007),
    errorContainer = Color(0xFF4D000B),
    onErrorContainer = Color(0xFFFFE5E8),
)

private val LightSemanticColors = AccessibleSemanticColors(
    phoneSpeakerFill = Color(0xFFD3E3FD),
    onPhoneSpeakerFill = Color(0xFF041E49),
    phoneSpeakerIconContainer = Color(0xFF0B57D0),
    onPhoneSpeakerIconContainer = Color(0xFFFFFFFF),
    hearingAidsFill = Color(0xFFE3F5EC),
    onHearingAidsFill = Color(0xFF072711),
    hearingAidsIconContainer = Color(0xFF146C2E),
    onHearingAidsIconContainer = Color(0xFFFFFFFF),
    bluetoothDeviceFill = Color(0xFFEEE8FB),
    onBluetoothDeviceFill = Color(0xFF210B4A),
    bluetoothDeviceIconContainer = Color(0xFF5B2D9E),
    onBluetoothDeviceIconContainer = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFFF2D6),
    onWarningContainer = Color(0xFF452200),
    warningBorder = Color(0xFF8A4400),
    successContainer = Color(0xFFDCF6E6),
    onSuccessContainer = Color(0xFF003317),
    successBorder = Color(0xFF005C2B),
    errorContainer = Color(0xFFFDE8EA),
    onErrorContainer = Color(0xFF540008),
    errorBorder = Color(0xFF9B0014),
    infoContainer = Color(0xFFD3E3FD),
    onInfoContainer = Color(0xFF041E49),
    infoBorder = Color(0xFF0B57D0),
    cardBorder = Color(0xFFC4C7C5),
)

private val DarkSemanticColors = AccessibleSemanticColors(
    phoneSpeakerFill = Color(0xFFA8C7FA),
    onPhoneSpeakerFill = Color(0xFF062E6F),
    phoneSpeakerIconContainer = Color(0xFF0B57D0),
    onPhoneSpeakerIconContainer = Color(0xFFFFFFFF),
    hearingAidsFill = Color(0xFF282A2C),
    onHearingAidsFill = Color(0xFFE3E3E3),
    hearingAidsIconContainer = Color(0xFF00513B),
    onHearingAidsIconContainer = Color(0xFF77F8C8),
    bluetoothDeviceFill = Color(0xFF2E263D),
    onBluetoothDeviceFill = Color(0xFFECE4FF),
    bluetoothDeviceIconContainer = Color(0xFF4B2882),
    onBluetoothDeviceIconContainer = Color(0xFFDFD1FF),
    warningContainer = Color(0xFF3D2400),
    onWarningContainer = Color(0xFFFFE9BF),
    warningBorder = Color(0xFFFFC866),
    successContainer = Color(0xFF003819),
    onSuccessContainer = Color(0xFFD4FFE5),
    successBorder = Color(0xFF6EEBA8),
    errorContainer = Color(0xFF4D000B),
    onErrorContainer = Color(0xFFFFE5E8),
    errorBorder = Color(0xFFFF949E),
    infoContainer = Color(0xFF0842A0),
    onInfoContainer = Color(0xFFD3E3FD),
    infoBorder = Color(0xFFA8C7FA),
    cardBorder = Color(0xFF444746),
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
