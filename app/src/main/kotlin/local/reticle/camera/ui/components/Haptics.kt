package local.reticle.camera.ui.components

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

object ReticleHaptics {

  private fun vibrator(context: Context): Vibrator? {
    val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
    return manager?.defaultVibrator?.takeIf { it.hasVibrator() }
  }

  fun tick(view: View, enabled: Boolean) {
    if (!enabled) return
    val v = vibrator(view.context)
    if (v != null && v.areEffectsSupported(VibrationEffect.EFFECT_TICK).firstOrNull() == Vibrator.VIBRATION_EFFECT_SUPPORT_YES) {
      v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
    } else {
      view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
  }

  fun capture(view: View, enabled: Boolean) {
    if (!enabled) return
    val v = vibrator(view.context)
    if (v != null) {
      runCatching {
        v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
      }.onFailure {
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
      }
    } else {
      view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
  }

  fun countdownPulse(view: View, enabled: Boolean, finalTick: Boolean) {
    if (!enabled) return
    val v = vibrator(view.context)
    if (v != null) {
      val duration = if (finalTick) 45L else 20L
      val amp = if (finalTick) 190 else 110
      runCatching {
        v.vibrate(VibrationEffect.createOneShot(duration, amp))
      }.onFailure {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
      }
    } else {
      view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
  }
}
