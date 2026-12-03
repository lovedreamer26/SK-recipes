package com.sk.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.sk.app.data.settings.ThemeMode

// Палитра SK
val Pine = Color(0xFF263E30)
val Olive = Color(0xFF859477)
val Cream = Color(0xFFF4EDE0)
val Gold = Color(0xFFBCA578)
val Graphite = Color(0xFF18201C)

private val LightColors = lightColorScheme(
    primary = Pine,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD4E6D5),
    onPrimaryContainer = Color(0xFF10261A),
    secondary = Olive,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1E8DB),
    onSecondaryContainer = Color(0xFF253326),
    tertiary = Gold,
    onTertiary = Color(0xFF3A2F1B),
    tertiaryContainer = Color(0xFFF1E7CD),
    onTertiaryContainer = Color(0xFF3A2F1B),
    background = Cream,
    onBackground = Color(0xFF1A1C19),
    surface = Color(0xFFFBF6EC),
    onSurface = Color(0xFF1A1C19),
    surfaceVariant = Color(0xFFE6E0D1),
    onSurfaceVariant = Color(0xFF494A42),
    // Токены поверхностей M3: без них навигация и карточки получают
    // посторонний сиреневый оттенок из палитры Material по умолчанию.
    surfaceBright = Color(0xFFFBF6EC),
    surfaceDim = Color(0xFFE4DCCB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F1E5),
    surfaceContainer = Color(0xFFF1EADA),
    surfaceContainerHigh = Color(0xFFEBE3D1),
    surfaceContainerHighest = Color(0xFFE5DCC8),
    outline = Color(0xFF7A7B72),
    outlineVariant = Color(0xFFCDC9BC),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA7C9AE),
    onPrimary = Color(0xFF11301E),
    primaryContainer = Color(0xFF2C4A38),
    onPrimaryContainer = Color(0xFFC2E5C8),
    secondary = Color(0xFFA9BCA0),
    onSecondary = Color(0xFF22301E),
    secondaryContainer = Color(0xFF394731),
    onSecondaryContainer = Color(0xFFC5D8BB),
    tertiary = Color(0xFFD8C08C),
    onTertiary = Color(0xFF3A2F1B),
    tertiaryContainer = Color(0xFF55452A),
    onTertiaryContainer = Color(0xFFF5DFB0),
    background = Graphite,
    onBackground = Color(0xFFE6E3DA),
    surface = Color(0xFF1E2723),
    onSurface = Color(0xFFE6E3DA),
    surfaceVariant = Color(0xFF39423C),
    onSurfaceVariant = Color(0xFFC5C8BF),
    surfaceBright = Color(0xFF343D39),
    surfaceDim = Color(0xFF18201C),
    surfaceContainerLowest = Color(0xFF111714),
    surfaceContainerLow = Color(0xFF1A221E),
    surfaceContainer = Color(0xFF1E2723),
    surfaceContainerHigh = Color(0xFF28312D),
    surfaceContainerHighest = Color(0xFF333C38),
    outline = Color(0xFF8E9188),
    outlineVariant = Color(0xFF414A44),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC)
)

private val SkTypography = Typography(
    displaySmall = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun SkTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colors = if (dark) DarkColors else LightColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = colors.background.toArgb()
            window.navigationBarColor = colors.background.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = SkTypography,
        content = content
    )
}
