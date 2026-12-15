package com.ikcu.campusquest.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val IkcuRed = Color(0xFF9E1B32)
private val IkcuDark = Color(0xFF1E293B)
private val IkcuGold = Color(0xFFD97706)
private val SurfaceBg = Color(0xFFF8FAFC)

private val LightColors = lightColorScheme(
    primary = IkcuRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD9),
    onPrimaryContainer = Color(0xFF41000B),
    secondary = IkcuDark,
    onSecondary = Color.White,
    tertiary = IkcuGold,
    background = SurfaceBg,
    surface = Color.White,
    onSurface = Color(0xFF0F172A)
)

@Composable
fun CampusQuestTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}
