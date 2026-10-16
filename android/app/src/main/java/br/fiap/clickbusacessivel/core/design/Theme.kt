package br.fiap.clickbusacessivel.core.design

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat

/** Preferencias de acessibilidade escolhidas na tela de Perfil. */
data class AccessibilityPrefs(
    val largeText: Boolean = false,
    val reduceMotion: Boolean = false,
    val speakResponses: Boolean = true,
    val preferVoiceInput: Boolean = false
)

val LocalAccessibilityPrefs = staticCompositionLocalOf { AccessibilityPrefs() }

private val LightScheme = lightColorScheme(
    primary = ClickBusBrand.ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = ClickBusBrand.VioletTint,
    onPrimaryContainer = ClickBusBrand.VioletDeep,
    secondary = ClickBusBrand.EndeavourBlue,
    onSecondary = Color.White,
    secondaryContainer = ClickBusBrand.BlueTint,
    onSecondaryContainer = Color(0xFF04375F),
    tertiary = FiapBrand.Magenta,
    onTertiary = Color.White,
    tertiaryContainer = FiapBrand.MagentaTint,
    onTertiaryContainer = FiapBrand.MagentaText,
    background = AppColors.SurfaceMuted,
    onBackground = AppColors.Ink,
    surface = AppColors.Surface,
    onSurface = AppColors.Ink,
    surfaceVariant = Color(0xFFF1EFF4),
    onSurfaceVariant = AppColors.InkMuted,
    outline = AppColors.Border,
    outlineVariant = AppColors.Divider,
    error = AppColors.Error,
    onError = Color.White,
    errorContainer = AppColors.ErrorTint,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkScheme = darkColorScheme(
    primary = ClickBusBrand.Mauve,
    onPrimary = Color(0xFF2C0646),
    primaryContainer = Color(0xFF4A0F79),
    onPrimaryContainer = Color(0xFFF3E7FF),
    secondary = Color(0xFF9EC5F2),
    onSecondary = Color(0xFF04294B),
    secondaryContainer = Color(0xFF0B3F6B),
    onSecondaryContainer = Color(0xFFDCEBFA),
    tertiary = Color(0xFFFFB1C6),
    onTertiary = Color(0xFF54001A),
    background = Color(0xFF121016),
    onBackground = Color(0xFFEDE9F2),
    surface = Color(0xFF1B1820),
    onSurface = Color(0xFFEDE9F2),
    surfaceVariant = Color(0xFF2A262F),
    onSurfaceVariant = Color(0xFFCFC7D8),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(Dimens.radiusSmall),
    small = RoundedCornerShape(Dimens.radiusSmall),
    medium = RoundedCornerShape(Dimens.radiusMedium),
    large = RoundedCornerShape(Dimens.radiusLarge),
    extraLarge = RoundedCornerShape(Dimens.radiusLarge)
)

@Composable
fun ClickBusAcessivelTheme(
    prefs: AccessibilityPrefs = AccessibilityPrefs(),
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // "Aumentar texto" aplica 1,25x alem da escala do sistema, sem quebrar o layout.
    val scale = if (prefs.largeText) 1.25f else 1f
    val typography = AppTypography.scaled(scale)
    val scheme = if (darkTheme) DarkScheme else LightScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        val context = LocalContext.current
        SideEffect {
            val window = (context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    CompositionLocalProvider(LocalAccessibilityPrefs provides prefs) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = AppShapes,
            content = content
        )
    }
}

private fun androidx.compose.material3.Typography.scaled(factor: Float): androidx.compose.material3.Typography {
    fun androidx.compose.ui.text.TextStyle.aumentar() =
        copy(fontSize = fontSize * factor, lineHeight = lineHeight * factor)
    return copy(
        displayLarge = displayLarge.aumentar(),
        displayMedium = displayMedium.aumentar(),
        headlineLarge = headlineLarge.aumentar(),
        headlineMedium = headlineMedium.aumentar(),
        headlineSmall = headlineSmall.aumentar(),
        titleLarge = titleLarge.aumentar(),
        titleMedium = titleMedium.aumentar(),
        titleSmall = titleSmall.aumentar(),
        bodyLarge = bodyLarge.aumentar(),
        bodyMedium = bodyMedium.aumentar(),
        bodySmall = bodySmall.aumentar(),
        labelLarge = labelLarge.aumentar(),
        labelMedium = labelMedium.aumentar(),
        labelSmall = labelSmall.aumentar()
    )
}
