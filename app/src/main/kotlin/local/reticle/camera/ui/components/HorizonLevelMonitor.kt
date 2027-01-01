package local.reticle.camera.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Low-pass filtered roll angle (in degrees, 0 = perfectly level) for the horizon level overlay.
 * Automatically ignores near-flat table orientation (when |z| dominates gravity) so it doesn't spin wildly.
 */
@Composable
fun rememberHorizonRollDegrees(enabled: Boolean): State<Float> {
  val context = LocalContext.current
  val rollState = remember { mutableFloatStateOf(Float.NaN) }

  DisposableEffect(context, enabled) {
    if (!enabled) {
      rollState.floatValue = Float.NaN
      return@DisposableEffect onDispose {}
    }

    val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
      ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    if (sm == null || sensor == null) {
      rollState.floatValue = Float.NaN
      return@DisposableEffect onDispose {}
    }

    var filteredRoll = 0f
    var initialized = false

    val listener = object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent) {
        val gx = event.values[0]
        val gy = event.values[1]
        val gz = event.values[2]
        val planar = sqrt(gx * gx + gy * gy)
        val total = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(0.01f)
        // Hide horizon indicator when phone is lying flat face-up/down.
        if (planar / total < 0.30f) {
          rollState.floatValue = Float.NaN
          return
        }
        val rawDeg = Math.toDegrees(atan2(-gx.toDouble(), gy.toDouble())).toFloat()
        // Map roll so nearest 90° cardinal shows tilt relative to horizon (-45..+45).
        val relative = when {
          rawDeg in -45f..45f -> rawDeg
          rawDeg > 45f && rawDeg <= 135f -> rawDeg - 90f
          rawDeg < -45f && rawDeg >= -135f -> rawDeg + 90f
          rawDeg > 135f -> rawDeg - 180f
          else -> rawDeg + 180f
        }
        if (!initialized) {
          filteredRoll = relative
          initialized = true
        } else {
          filteredRoll += (relative - filteredRoll) * 0.16f
        }
        rollState.floatValue = filteredRoll
      }

      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
    onDispose { sm.unregisterListener(listener) }
  }

  return rollState
}
