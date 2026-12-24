package it.numa.b10

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

/** Stessa palette del riquadro dell'orologio: verde per i comandi, azzurro per quelli sensibili. */
object B10Colors {
    val Green = Color(0xFF7BD88F)
    val GreenDark = Color(0xFF0E3A1C)
    val GreenContainer = Color(0xFF1B3D26)
    val Blue = Color(0xFF8AB4F8)
    val BlueDark = Color(0xFF0B2A4F)
    val BlueContainer = Color(0xFF173A53)
    val Background = Color(0xFF0F1216)
    val Surface = Color(0xFF171B21)
    val SurfaceHigh = Color(0xFF1F252C)
    val Outline = Color(0xFF3A424C)
    val Text = Color(0xFFE3E6EA)
    val TextDim = Color(0xFF9AA3AD)
    val Warn = Color(0xFFFFB86B)
    val Error = Color(0xFFFF8A80)
}

private val Scheme = darkColorScheme(
    primary = B10Colors.Green, onPrimary = B10Colors.GreenDark,
    primaryContainer = B10Colors.GreenContainer, onPrimaryContainer = B10Colors.Green,
    secondary = B10Colors.Blue, onSecondary = B10Colors.BlueDark,
    secondaryContainer = B10Colors.BlueContainer, onSecondaryContainer = Color(0xFFCFE6FF),
    background = B10Colors.Background, onBackground = B10Colors.Text,
    surface = B10Colors.Surface, onSurface = B10Colors.Text,
    surfaceVariant = B10Colors.SurfaceHigh, onSurfaceVariant = B10Colors.TextDim,
    surfaceContainer = B10Colors.Surface, surfaceContainerHigh = B10Colors.SurfaceHigh,
    outline = B10Colors.Outline, outlineVariant = B10Colors.Outline,
    error = B10Colors.Error,
)

@Composable
fun B10Theme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Scheme,
        shapes = Shapes(
            small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}
