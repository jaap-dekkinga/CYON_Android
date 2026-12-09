package com.dekidea.cyon.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The iOS asset-catalog colours (Assets.xcassets/Colors), light and dark. */
@Immutable
data class CyonColors(
    val itemActive: Color,
    val itemPrimary: Color,
    val itemFavorite: Color,
    val itemTertiary: Color,
    val buttonDisabled: Color,
    val buttonBookmark: Color,
    val optionRed: Color,
    val optionGreen: Color,
)

private val Light = CyonColors(
    itemActive = Color(0xFF6254CA),
    itemPrimary = Color(0xFF181035),
    itemFavorite = Color(0xFFFD93A1),
    itemTertiary = Color(0xFFA9A7B4),
    buttonDisabled = Color(0xFFA9A7B4),
    buttonBookmark = Color(0xFF53B175),
    optionRed = Color(0xFF8C072C),
    optionGreen = Color(0xFF14C99F),
)

private val Dark = Light.copy(
    itemActive = Color(0xFF7666F2),
    itemPrimary = Color(0xFFD4CFE5),
    itemTertiary = Color(0xFF787780),
    buttonDisabled = Color(0xFF787780),
)

val LocalCyonColors = staticCompositionLocalOf { Light }

@Composable
fun CyonTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val cyon = if (dark) Dark else Light
    val scheme = if (dark) {
        darkColorScheme(primary = cyon.itemActive, secondary = cyon.itemFavorite, onSurface = cyon.itemPrimary)
    } else {
        lightColorScheme(primary = cyon.itemActive, secondary = cyon.itemFavorite, onSurface = cyon.itemPrimary)
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalCyonColors provides cyon) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

object Cyon {
    val colors: CyonColors @Composable get() = LocalCyonColors.current
}
