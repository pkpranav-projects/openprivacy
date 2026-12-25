package dev.momentum.daily.core.design

import android.app.Activity
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.momentum.daily.domain.AppearanceMode

/** Design tokens from §07 — contrast checked for light and dark sky palettes. */
object MomentumColors {
    val LightSurface = Color(0xFFF6F8FD)
    val LightElevated = Color(0xFFFFFFFF)
    val LightInk = Color(0xFF152942)
    val LightSecondaryInk = Color(0xFF485D77)
    val LightPrimary = Color(0xFF2457C5)
    val LightPrimaryShade = Color(0xFF1A4196)
    val LightBelly = Color(0xFFDCE8FF)
    val LightCloud = Color(0xFFE6EEF9)
    val LightBorder = Color(0xFFD6DFEE)
    val LightRestAccent = Color(0xFF22696A)
    val LightRestContainer = Color(0xFFDDF1F0)
    val LightSuccess = Color(0xFF1D6B4A)
    val LightSuccessContainer = Color(0xFFDCF2E7)
    val LightWarningContainer = Color(0xFFFFF1D6)

    val DarkSurface = Color(0xFF0E192A)
    val DarkElevated = Color(0xFF192B42)
    val DarkInk = Color(0xFFEFF5FF)
    val DarkSecondaryInk = Color(0xFFB7C8DF)
    val DarkPrimary = Color(0xFFA9C8FF)
    val DarkPrimaryShade = Color(0xFF74A2F0)
    val DarkBelly = Color(0xFF2B4366)
    val DarkCloud = Color(0xFF243852)
    val DarkBorder = Color(0xFF2A3E59)
    val DarkRestAccent = Color(0xFF7ED1D0)
    val DarkRestContainer = Color(0xFF1A3A3E)
    val DarkSuccess = Color(0xFF7CD9AC)
    val DarkSuccessContainer = Color(0xFF193C30)
    val DarkWarningContainer = Color(0xFF3A3220)

    /** Decorative star gold — ALWAYS pair with dark ink (#152942), never small white text! */
    val StarGold = Color(0xFFFFBD55)
    val StarGoldInk = Color(0xFF152942)
}

data class MomentumExtraColors(
    val isDark: Boolean,
    val kiteWing: Color,
    val kiteWingShade: Color,
    val kiteBelly: Color,
    val kiteEye: Color,
    val kiteCloud: Color,
    val starGold: Color,
    val starInk: Color,
    val restAccent: Color,
    val restContainer: Color,
    val success: Color,
    val successContainer: Color,
    val warningContainer: Color,
    val subtleBorder: Color,
    val elevatedCard: Color,
)

private val LightExtras = MomentumExtraColors(
    isDark = false,
    kiteWing = MomentumColors.LightPrimary,
    kiteWingShade = MomentumColors.LightPrimaryShade,
    kiteBelly = MomentumColors.LightBelly,
    kiteEye = MomentumColors.LightInk,
    kiteCloud = MomentumColors.LightCloud,
    starGold = MomentumColors.StarGold,
    starInk = MomentumColors.StarGoldInk,
    restAccent = MomentumColors.LightRestAccent,
    restContainer = MomentumColors.LightRestContainer,
    success = MomentumColors.LightSuccess,
    successContainer = MomentumColors.LightSuccessContainer,
    warningContainer = MomentumColors.LightWarningContainer,
    subtleBorder = MomentumColors.LightBorder,
    elevatedCard = MomentumColors.LightElevated,
)

private val DarkExtras = MomentumExtraColors(
    isDark = true,
    kiteWing = MomentumColors.DarkPrimary,
    kiteWingShade = MomentumColors.DarkPrimaryShade,
    kiteBelly = MomentumColors.DarkBelly,
    kiteEye = MomentumColors.DarkSurface,
    kiteCloud = MomentumColors.DarkCloud,
    starGold = MomentumColors.StarGold,
    starInk = MomentumColors.StarGoldInk,
    restAccent = MomentumColors.DarkRestAccent,
    restContainer = MomentumColors.DarkRestContainer,
    success = MomentumColors.DarkSuccess,
    successContainer = MomentumColors.DarkSuccessContainer,
    warningContainer = MomentumColors.DarkWarningContainer,
    subtleBorder = MomentumColors.DarkBorder,
    elevatedCard = MomentumColors.DarkElevated,
)

private val LightScheme: ColorScheme = lightColorScheme(
    primary = MomentumColors.LightPrimary,
    onPrimary = Color.White,
    primaryContainer = MomentumColors.LightBelly,
    onPrimaryContainer = MomentumColors.LightInk,
    secondary = MomentumColors.LightRestAccent,
    onSecondary = Color.White,
    secondaryContainer = MomentumColors.LightRestContainer,
    onSecondaryContainer = MomentumColors.LightInk,
    tertiary = MomentumColors.StarGold,
    onTertiary = MomentumColors.StarGoldInk,
    background = MomentumColors.LightSurface,
    onBackground = MomentumColors.LightInk,
    surface = MomentumColors.LightSurface,
    onSurface = MomentumColors.LightInk,
    surfaceVariant = MomentumColors.LightCloud,
    onSurfaceVariant = MomentumColors.LightSecondaryInk,
    surfaceContainerLowest = MomentumColors.LightElevated,
    surfaceContainerLow = MomentumColors.LightElevated,
    surfaceContainer = MomentumColors.LightElevated,
    surfaceContainerHigh = MomentumColors.LightCloud,
    outline = MomentumColors.LightBorder,
    outlineVariant = MomentumColors.LightBorder,
)

private val DarkScheme: ColorScheme = darkColorScheme(
    primary = MomentumColors.DarkPrimary,
    onPrimary = MomentumColors.DarkSurface,
    primaryContainer = MomentumColors.DarkBelly,
    onPrimaryContainer = MomentumColors.DarkInk,
    secondary = MomentumColors.DarkRestAccent,
    onSecondary = MomentumColors.DarkSurface,
    secondaryContainer = MomentumColors.DarkRestContainer,
    onSecondaryContainer = MomentumColors.DarkInk,
    tertiary = MomentumColors.StarGold,
    onTertiary = MomentumColors.StarGoldInk,
    background = MomentumColors.DarkSurface,
    onBackground = MomentumColors.DarkInk,
    surface = MomentumColors.DarkSurface,
    onSurface = MomentumColors.DarkInk,
    surfaceVariant = MomentumColors.DarkCloud,
    onSurfaceVariant = MomentumColors.DarkSecondaryInk,
    surfaceContainerLowest = MomentumColors.DarkSurface,
    surfaceContainerLow = MomentumColors.DarkElevated,
    surfaceContainer = MomentumColors.DarkElevated,
    surfaceContainerHigh = MomentumColors.DarkCloud,
    outline = MomentumColors.DarkBorder,
    outlineVariant = MomentumColors.DarkBorder,
)

val MomentumTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 24.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
)

val MomentumShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val LocalMomentumExtras = staticCompositionLocalOf { LightExtras }
val LocalReduceMotion = staticCompositionLocalOf { false }

object MomentumTheme {
    val extras: MomentumExtraColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMomentumExtras.current

    val reduceMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReduceMotion.current
}

@Composable
fun MomentumAppTheme(
    appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    inAppReduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (appearanceMode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    val context = LocalContext.current
    val systemAnimDisabled = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
    val reduceMotion = inAppReduceMotion || systemAnimDisabled
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    CompositionLocalProvider(
        LocalMomentumExtras provides if (dark) DarkExtras else LightExtras,
        LocalReduceMotion provides reduceMotion,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = MomentumTypography,
            shapes = MomentumShapes,
            content = content,
        )
    }
}
