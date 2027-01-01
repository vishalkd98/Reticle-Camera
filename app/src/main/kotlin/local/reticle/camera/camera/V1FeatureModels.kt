package local.reticle.camera.camera

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.net.Uri
import android.util.Range
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

enum class PhotoAspectRatio(val label: String, val ratioValue: Float?) {
  RATIO_4_3("4:3", 4f / 3f),
  RATIO_16_9("16:9", 16f / 9f),
  RATIO_1_1("1:1", 1f);

  fun next(): PhotoAspectRatio = when (this) {
    RATIO_4_3 -> RATIO_16_9
    RATIO_16_9 -> RATIO_1_1
    RATIO_1_1 -> RATIO_4_3
  }
}

enum class WbPreset(val label: String, val camera2Mode: Int) {
  AUTO("AUTO", CameraMetadata.CONTROL_AWB_MODE_AUTO),
  DAY("DAY", CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT),
  CLOUDY("CLD", CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT),
  SHADE("SHD", CameraMetadata.CONTROL_AWB_MODE_SHADE),
  INCAND("INC", CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT),
  FLUOR("FLU", CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT),
}

data class ProCapabilities(
  val supportsManualExposure: Boolean = false,
  val isoRange: Range<Int>? = null,
  val exposureTimeRangeNs: Range<Long>? = null,
  val supportsManualFocus: Boolean = false,
  val minFocusDistance: Float = 0f,
  val availableWbPresets: List<WbPreset> = listOf(WbPreset.AUTO),
  val evRange: Range<Int>? = null,
  val evStep: Float = 0f,
  val zoomMin: Float = 1f,
  val zoomMax: Float = 1f,
) {
  val hasLogicalUltrawide: Boolean get() = zoomMin < 0.85f
  val supports2xZoom: Boolean get() = zoomMax >= 2.0f
  val hasAnyProControl: Boolean
    get() = supportsManualExposure || supportsManualFocus || availableWbPresets.size > 1
}

data class ProSettings(
  val iso: Int? = null,             // null = Auto
  val shutterNs: Long? = null,      // null = Auto
  val wbPreset: WbPreset = WbPreset.AUTO,
  val focusDistance: Float? = null, // null = Auto AF (0f = infinity, max = macro)
) {
  val isAnyManualExposure: Boolean get() = iso != null || shutterNs != null

  companion object {
    val SHUTTER_STOPS_NS = listOf(
      250_000L,        // 1/4000s
      500_000L,        // 1/2000s
      1_000_000L,      // 1/1000s
      2_000_000L,      // 1/500s
      4_000_000L,      // 1/250s
      8_000_000L,      // 1/125s
      16_666_667L,     // 1/60s
      33_333_333L,     // 1/30s
      66_666_667L,     // 1/15s
      125_000_000L,    // 1/8s
      250_000_000L,    // 1/4s
      500_000_000L,    // 1/2s
      1_000_000_000L,  // 1s
      2_000_000_000L,  // 2s
      4_000_000_000L,  // 4s
    )

    fun formatShutter(ns: Long?): String {
      if (ns == null || ns <= 0L) return "AUTO"
      val sec = ns / 1_000_000_000.0
      return if (sec >= 0.5) {
        if (sec % 1.0 < 0.05) "${sec.roundToInt()}s" else "%.1fs".format(sec)
      } else {
        "1/${(1.0 / sec).roundToInt().coerceAtLeast(1)}"
      }
    }
  }
}

data class WatermarkSettings(
  val enabled: Boolean = false,
  val text: String = "RETICLE · NOTHING (2A)",
  val includeDate: Boolean = true,
)

data class CameraPreset(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val effectId: String = "none",
  val effectStrength: Float = 1.0f,
  val aspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_4_3,
  val evIndex: Int = 0,
  val iso: Int? = null,
  val shutterNs: Long? = null,
  val wbName: String = WbPreset.AUTO.name,
  val focusDistance: Float? = null,
  val watermarkEnabled: Boolean = false,
  val watermarkText: String = "RETICLE · NOTHING (2A)",
  val watermarkDate: Boolean = true,
  val jpegQualityName: String = JpegQualityOption.HIGH.name,
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("effectId", effectId)
    put("effectStrength", effectStrength.toDouble())
    put("aspectRatio", aspectRatio.name)
    put("evIndex", evIndex)
    if (iso != null) put("iso", iso)
    if (shutterNs != null) put("shutterNs", shutterNs)
    put("wbName", wbName)
    if (focusDistance != null) put("focusDistance", focusDistance.toDouble())
    put("watermarkEnabled", watermarkEnabled)
    put("watermarkText", watermarkText)
    put("watermarkDate", watermarkDate)
    put("jpegQualityName", jpegQualityName)
  }

  companion object {
    fun fromJson(obj: JSONObject): CameraPreset {
      val aspect = runCatching { PhotoAspectRatio.valueOf(obj.optString("aspectRatio")) }
        .getOrDefault(PhotoAspectRatio.RATIO_4_3)
      return CameraPreset(
        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
        name = obj.optString("name").ifBlank { "PRESET" }.take(18),
        effectId = obj.optString("effectId", "none"),
        effectStrength = obj.optDouble("effectStrength", 1.0).toFloat().coerceIn(0f, 1f),
        aspectRatio = aspect,
        evIndex = obj.optInt("evIndex", 0),
        iso = if (obj.has("iso") && !obj.isNull("iso")) obj.optInt("iso") else null,
        shutterNs = if (obj.has("shutterNs") && !obj.isNull("shutterNs")) obj.optLong("shutterNs") else null,
        wbName = obj.optString("wbName", WbPreset.AUTO.name),
        focusDistance = if (obj.has("focusDistance") && !obj.isNull("focusDistance")) {
          obj.optDouble("focusDistance").toFloat()
        } else null,
        watermarkEnabled = obj.optBoolean("watermarkEnabled", false),
        watermarkText = obj.optString("watermarkText", "RETICLE · NOTHING (2A)"),
        watermarkDate = obj.optBoolean("watermarkDate", true),
        jpegQualityName = obj.optString("jpegQualityName", JpegQualityOption.HIGH.name),
      )
    }
  }
}

object PresetRepository {
  private fun file(context: Context): File = File(context.filesDir, "reticle_presets.json")

  fun loadAll(context: Context): List<CameraPreset> {
    val f = file(context)
    if (!f.exists()) return emptyList()
    return runCatching {
      val arr = JSONArray(f.readText(Charsets.UTF_8))
      (0 until arr.length()).mapNotNull { i ->
        arr.optJSONObject(i)?.let { CameraPreset.fromJson(it) }
      }
    }.getOrDefault(emptyList())
  }

  fun saveAll(context: Context, presets: List<CameraPreset>) {
    val arr = JSONArray()
    presets.forEach { arr.put(it.toJson()) }
    runCatching { file(context).writeText(arr.toString(2), Charsets.UTF_8) }
  }

  suspend fun exportToUri(context: Context, uri: Uri, presets: List<CameraPreset>): Result<Int> =
    withContext(Dispatchers.IO) {
      runCatching {
        val arr = JSONArray()
        presets.forEach { arr.put(it.toJson()) }
        val wrapper = JSONObject().apply {
          put("format", "reticle-presets-v1")
          put("count", presets.size)
          put("presets", arr)
        }
        context.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(wrapper.toString(2).toByteArray(Charsets.UTF_8))
        } ?: error("Cannot open output file.")
        presets.size
      }
    }

  suspend fun importFromUri(context: Context, uri: Uri): Result<List<CameraPreset>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val text = context.contentResolver.openInputStream(uri)?.use {
          it.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("Cannot read preset file.")
        val trimmed = text.trim()
        val arr = if (trimmed.startsWith("[")) {
          JSONArray(trimmed)
        } else {
          JSONObject(trimmed).getJSONArray("presets")
        }
        val imported = (0 until arr.length()).mapNotNull { i ->
          arr.optJSONObject(i)?.let { CameraPreset.fromJson(it).copy(id = UUID.randomUUID().toString()) }
        }
        if (imported.isEmpty()) error("No presets found in file.")
        imported
      }
    }
}

object ProCapabilityReader {
  fun read(chars: CameraCharacteristics?, zoomRange: Range<Float>?, evRange: Range<Int>?, evStep: Float): ProCapabilities {
    if (chars == null) {
      return ProCapabilities(
        evRange = evRange,
        evStep = evStep,
        zoomMin = zoomRange?.lower ?: 1f,
        zoomMax = zoomRange?.upper ?: 1f,
      )
    }
    val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toList().orEmpty()
    val hasManualSensor = caps.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
    val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
    val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
    val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
    val awbModes = chars.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)?.toSet().orEmpty()
    val wbList = WbPreset.entries.filter { awbModes.contains(it.camera2Mode) }.ifEmpty { listOf(WbPreset.AUTO) }

    return ProCapabilities(
      supportsManualExposure = hasManualSensor && isoRange != null && expRange != null,
      isoRange = isoRange,
      exposureTimeRangeNs = expRange,
      supportsManualFocus = minFocus > 0f,
      minFocusDistance = minFocus,
      availableWbPresets = wbList,
      evRange = evRange,
      evStep = evStep,
      zoomMin = zoomRange?.lower ?: 1f,
      zoomMax = zoomRange?.upper ?: 1f,
    )
  }
}
