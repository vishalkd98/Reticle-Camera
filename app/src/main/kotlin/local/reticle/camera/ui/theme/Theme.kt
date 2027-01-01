package local.reticle.camera.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkScheme = darkColorScheme(
  primary = ReticleColors.White,
  onPrimary = ReticleColors.Black,
  secondary = ReticleColors.Red,
  onSecondary = ReticleColors.White,
  background = ReticleColors.Black,
  onBackground = ReticleColors.White,
  surface = ReticleColors.Surface,
  onSurface = ReticleColors.White,
  surfaceVariant = ReticleColors.SurfaceRaised,
  onSurfaceVariant = ReticleColors.Muted,
  outline = ReticleColors.Hairline,
)

@Composable
fun ReticleTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = DarkScheme,
    typography = ReticleTypography,
    content = content,
  )
}
