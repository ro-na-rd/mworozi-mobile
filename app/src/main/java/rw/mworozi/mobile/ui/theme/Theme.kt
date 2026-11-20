package rw.mworozi.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Green for farming, with the honey gold used by the web app for apiculture.
private val Green = Color(0xFF0F6B4B)
private val GreenContainer = Color(0xFFCDEBDD)
private val Gold = Color(0xFFCE8A24)
private val Surface = Color(0xFFFBFAF6)

private val MworoziColors = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = GreenContainer,
    secondary = Gold,
    background = Surface,
    surface = Surface,
)

@Composable
fun MworoziTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MworoziColors, content = content)
}
