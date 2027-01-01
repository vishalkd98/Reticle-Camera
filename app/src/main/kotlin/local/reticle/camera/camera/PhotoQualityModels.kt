package local.reticle.camera.camera

import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.util.Size

enum class JpegQualityOption(val label: String, val qualityValue: Int, val detail: String) {
  HIGH("HIGH", 95, "95% · Largest, sharpest"),
  MEDIUM("MED", 82, "82% · Balanced"),
  LOW("LOW", 62, "62% · Compact files"),
}

data class HighResCapability(
  val supports50Mp: Boolean,
  val isUltraHighResMode: Boolean,
  val maxStandardSize: Size?,
  val maxUltraResSize: Size?,
  val reason: String,
) {
  val best50MpSize: Size?
    get() = when {
      maxUltraResSize != null && maxUltraResSize.megapixels() >= 40.0 -> maxUltraResSize
      maxStandardSize != null && maxStandardSize.megapixels() >= 40.0 -> maxStandardSize
      else -> null
    }

  val standardLabel: String
    get() = maxStandardSize?.let { "${it.width}×${it.height} (%.1fMP)".format(it.megapixels()) } ?: "12MP"

  val ultraLabel: String
    get() = best50MpSize?.let { "${it.width}×${it.height} (%.1fMP)".format(it.megapixels()) } ?: "N/A"
}

object HighResDetector {

  fun inspect(cameraManager: CameraManager, cameraId: String?): HighResCapability {
    if (cameraId == null) {
      return HighResCapability(false, false, null, null, "Camera not ready")
    }
    return runCatching {
      val chars = cameraManager.getCameraCharacteristics(cameraId)
      val standardMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
      val maxStandard = standardMap?.getOutputSizes(ImageFormat.JPEG)
        ?.maxByOrNull { it.width.toLong() * it.height.toLong() }

      val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toList().orEmpty()
      val hasUltraCap = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR)

      val maxResMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION)
      val maxUltra = maxResMap?.getOutputSizes(ImageFormat.JPEG)
        ?.maxByOrNull { it.width.toLong() * it.height.toLong() }

      val ultraMp = maxUltra?.megapixels() ?: 0.0
      val stdMp = maxStandard?.megapixels() ?: 0.0

      when {
        ultraMp >= 40.0 -> HighResCapability(
          supports50Mp = true,
          isUltraHighResMode = true,
          maxStandardSize = maxStandard,
          maxUltraResSize = maxUltra,
          reason = "Available via max-resolution sensor mode (${maxUltra!!.width}×${maxUltra.height})",
        )
        stdMp >= 40.0 -> HighResCapability(
          supports50Mp = true,
          isUltraHighResMode = false,
          maxStandardSize = maxStandard,
          maxUltraResSize = maxUltra,
          reason = "Available in standard JPEG stream (${maxStandard!!.width}×${maxStandard.height})",
        )
        else -> {
          val capNote = if (hasUltraCap) "no ≥40MP JPEG stream" else "ULTRA_HIGH_RESOLUTION_SENSOR not exposed"
          val maxText = maxStandard?.let { "${it.width}×${it.height} (%.1fMP)".format(stdMp) } ?: "unknown"
          HighResCapability(
            supports50Mp = false,
            isUltraHighResMode = false,
            maxStandardSize = maxStandard,
            maxUltraResSize = maxUltra,
            reason = "Not exposed to 3rd-party apps ($capNote). Max JPEG: $maxText.",
          )
        }
      }
    }.getOrElse {
      HighResCapability(false, false, null, null, "Could not query Camera2 sensor modes.")
    }
  }
}

fun Size.megapixels(): Double = (width.toLong() * height.toLong()) / 1_000_000.0
