package local.reticle.camera.ui.components

import android.view.OrientationEventListener
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Tracks physical device rotation with hysteresis so camera icons rotate smoothly
 * into 0 / 90 / 180 / 270 degrees without recreating the Activity or jittering.
 *
 * Uses continuous shortest-path angle accumulation so 270° -> 0° animates +90° instead of -270°.
 */
@Composable
fun rememberIconRotationDegrees(): State<Float> {
  val context = LocalContext.current
  var snappedOrientation by remember { mutableIntStateOf(0) }
  var continuousTarget by remember { mutableFloatStateOf(0f) }

  DisposableEffect(context) {
    val listener = object : OrientationEventListener(context) {
      override fun onOrientationChanged(orientation: Int) {
        if (orientation == ORIENTATION_UNKNOWN) return
        val next = when {
          orientation in 315..359 || orientation in 0..44 -> 0
          orientation in 45..134 -> 270   // phone rotated clockwise -> icon turns counter-clockwise
          orientation in 135..224 -> 180
          orientation in 225..314 -> 90   // phone rotated counter-clockwise -> icon turns clockwise
          else -> snappedOrientation
        }
        // Extra hysteresis buffer to avoid flicker right near the 45° diagonal
        val distFromCurrent = circularDistance(orientation, when (snappedOrientation) {
          270 -> 90
          90 -> 270
          else -> snappedOrientation
        })
        if (next != snappedOrientation && distFromCurrent > 62) {
          val rawDelta = ((next - (continuousTarget % 360f)) + 540f) % 360f - 180f
          continuousTarget += rawDelta
          snappedOrientation = next
        }
      }
    }
    if (listener.canDetectOrientation()) {
      listener.enable()
    }
    onDispose {
      listener.disable()
    }
  }

  return animateFloatAsState(
    targetValue = continuousTarget,
    animationSpec = spring(
      dampingRatio = Spring.DampingRatioNoBouncy,
      stiffness = Spring.StiffnessMediumLow,
    ),
    label = "iconRotation",
  )
}

private fun circularDistance(a: Int, b: Int): Int {
  val diff = kotlin.math.abs(a - b) % 360
  return minOf(diff, 360 - diff)
}
