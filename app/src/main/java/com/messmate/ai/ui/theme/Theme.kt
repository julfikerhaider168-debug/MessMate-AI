package com.messmate.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Midnight = darkColorScheme(
    primary = Color(0xFFB8CBFF), onPrimary = Color(0xFF172F57),
    secondary = Color(0xFFB8D7CF), onSecondary = Color(0xFF18372F),
    tertiary = Color(0xFFE4C4FF), background = Color(0xFF0A1018),
    surface = Color(0xFF121B27), surfaceVariant = Color(0xFF1D2A39),
    primaryContainer = Color(0xFF203656), onPrimaryContainer = Color(0xFFDCE7FF),
    error = Color(0xFFFFB4AB)
)
private val Pearl = lightColorScheme(
    primary = Color(0xFF315B96), onPrimary = Color.White,
    secondary = Color(0xFF45675F), tertiary = Color(0xFF76538D),
    background = Color(0xFFF4F7FB), surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE8EDF5), primaryContainer = Color(0xFFDDE9FC),
    onPrimaryContainer = Color(0xFF142E54)
)

@Composable
fun MessMateTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) Midnight else Pearl, content = content)
}
