package com.calculator.vault.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

@Immutable
data class VaultPalette(
    val isDark: Boolean,
    val bg: Color,
    val sidebar: Color,
    val header: Color,
    val panel: Color,
    val elevated: Color,
    val input: Color,
    val hover: Color,
    val active: Color,
    val border: Color,
    val text: Color,
    val textSec: Color,
    val textMuted: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSoft: Color,
    val accentText: Color,
    val bubbleOut: Color,
    val bubbleOutText: Color,
    val bubbleIn: Color,
    val bubbleInText: Color,
    val quoteBg: Color,
    val chipBg: Color,
    val chipActiveBg: Color,
    val chipActiveText: Color,
    val dayBg: Color,
    val tickRead: Color,
    val danger: Color,
    val dangerSoft: Color
)

val DarkVaultPalette = VaultPalette(
    isDark = true,
    bg = WaDarkBg,
    sidebar = WaDarkSidebar,
    header = WaDarkHeader,
    panel = WaDarkPanel,
    elevated = WaDarkElevated,
    input = WaDarkInput,
    hover = WaDarkHover,
    active = WaDarkActive,
    border = WaDarkBorder,
    text = WaDarkText,
    textSec = WaDarkTextSec,
    textMuted = WaDarkTextMuted,
    accent = WaAccent,
    accentHover = WaAccentHover,
    accentSoft = WaDarkAccentSoft,
    accentText = WaAccent,
    bubbleOut = WaDarkBubbleOut,
    bubbleOutText = WaDarkText,
    bubbleIn = WaDarkBubbleIn,
    bubbleInText = WaDarkText,
    quoteBg = WaDarkQuoteBg,
    chipBg = WaDarkChipBg,
    chipActiveBg = WaDarkChipActiveBg,
    chipActiveText = WaAccent,
    dayBg = WaDarkDayBg,
    tickRead = WaTickRead,
    danger = WaDarkDanger,
    dangerSoft = WaDarkDangerSoft
)

val LightVaultPalette = VaultPalette(
    isDark = false,
    bg = WaLightBg,
    sidebar = WaLightSidebar,
    header = WaLightHeader,
    panel = WaLightPanel,
    elevated = WaLightElevated,
    input = WaLightInput,
    hover = WaLightHover,
    active = WaLightActive,
    border = WaLightBorder,
    text = WaLightText,
    textSec = WaLightTextSec,
    textMuted = WaLightTextMuted,
    accent = WaAccent,
    accentHover = WaLightAccentHover,
    accentSoft = WaLightAccentSoft,
    accentText = WaLightAccentHover,
    bubbleOut = WaLightBubbleOut,
    bubbleOutText = WaLightText,
    bubbleIn = WaLightBubbleIn,
    bubbleInText = WaLightText,
    quoteBg = WaLightQuoteBg,
    chipBg = WaLightChipBg,
    chipActiveBg = WaLightChipActiveBg,
    chipActiveText = WaLightAccentHover,
    dayBg = WaLightDayBg,
    tickRead = WaTickRead,
    danger = WaLightDanger,
    dangerSoft = WaLightDangerSoft
)

val LocalVaultPalette = staticCompositionLocalOf { DarkVaultPalette }

private val DarkColorScheme = darkColorScheme(
    primary = WaAccent,
    onPrimary = Color.White,
    primaryContainer = WaDarkChipActiveBg,
    onPrimaryContainer = WaAccent,
    secondary = WaTickRead,
    background = WaDarkBg,
    onBackground = WaDarkText,
    surface = WaDarkSidebar,
    onSurface = WaDarkText,
    surfaceVariant = WaDarkHeader,
    onSurfaceVariant = WaDarkTextSec,
    outline = WaDarkBorder,
    error = WaDarkDanger,
    errorContainer = WaDarkDangerSoft
)

private val LightColorScheme = lightColorScheme(
    primary = WaAccent,
    onPrimary = Color.White,
    primaryContainer = WaLightChipActiveBg,
    onPrimaryContainer = WaLightAccentHover,
    secondary = WaTickRead,
    background = WaLightBg,
    onBackground = WaLightText,
    surface = WaLightSidebar,
    onSurface = WaLightText,
    surfaceVariant = WaLightHeader,
    onSurfaceVariant = WaLightTextSec,
    outline = WaLightBorder,
    error = WaLightDanger,
    errorContainer = WaLightDangerSoft
)

@Composable
fun CalcVaultTheme(
    darkTheme: Boolean = true,
    isRtl: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkVaultPalette else LightVaultPalette
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val direction = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalVaultPalette provides palette,
        LocalLayoutDirection provides direction
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CalcVaultTypography,
            content = content
        )
    }
}
