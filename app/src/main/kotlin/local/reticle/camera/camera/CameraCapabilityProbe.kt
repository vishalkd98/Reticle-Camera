package local.reticle.camera.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.MediaRecorder
import android.os.Build
import android.util.Range
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.DynamicRange
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.Quality
import androidx.camera.video.Recorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

data class CameraProbeReport(
  val deviceModel: String,
  val deviceHardware: String,
  val osDisplay: String,
  val androidRelease: String,
  val sdkInt: Int,
  val cameras: List<CameraDetail>,
  val summary: ProbeSummary,
) {
  fun toTextReport(): String = buildString {
    appendLine("RETICLE CAMERA2 PROBE REPORT")
    appendLine("============================")
    appendLine("Device: $deviceModel ($deviceHardware)")
    appendLine("Build: $osDisplay")
    appendLine("Android: $androidRelease (API $sdkInt)")
    appendLine("Cameras exposed to 3rd-party apps: ${cameras.size}")
    appendLine()
    appendLine("SUMMARY")
    appendLine("-------")
    appendLine("Rear main camera ID: ${summary.rearMainCameraId ?: "NONE"}")
    appendLine("Rear ultrawide mode: ${summary.ultrawideSupport}")
    appendLine("Rear zoom range: ${summary.rearZoomRangeText}")
    appendLine("Front camera ID: ${summary.frontCameraId ?: "NONE"}")
    appendLine("Rear 4K30 (CameraX): ${summary.rear4k30.yesNo()}")
    appendLine("Rear 1080p60 FPS range: ${summary.rear1080p60.yesNo()}")
    appendLine("Rear 1080p120 high-speed: ${summary.rear1080p120.yesNo()}")
    appendLine("Front 1080p60 FPS range: ${summary.front1080p60.yesNo()}")
    appendLine("Manual ISO (rear main): ${summary.manualIso.yesNo()}")
    appendLine("Manual Shutter (rear main): ${summary.manualShutter.yesNo()}")
    appendLine("Manual Focus (rear main): ${summary.manualFocusMain.yesNo()}")
    appendLine("Manual Focus (ultrawide): ${summary.manualFocusUltrawide.yesNo()}")
    appendLine("Manual WB / CCM (rear main): ${summary.manualWb.yesNo()}")
    appendLine("OIS (rear main): ${summary.oisMain.yesNo()}")
    appendLine("Flash (rear main): ${summary.flashMain.yesNo()}")
    appendLine("RAW DNG (rear main): ${summary.rawMain.yesNo()}")
    appendLine()
    cameras.forEach { cam ->
      appendLine("CAMERA ID ${cam.id}${if (cam.isPhysicalSubCamera) " [PHYSICAL SUB-CAMERA]" else ""}")
      appendLine("  Facing: ${cam.facing}")
      appendLine("  Hardware level: ${cam.hardwareLevel}")
      if (cam.physicalIds.isNotEmpty()) {
        appendLine("  Logical sub-cameras: ${cam.physicalIds.joinToString(", ")}")
      }
      appendLine("  Focal lengths (mm): ${cam.focalLengthsMm.joinToString(", ").ifEmpty { "n/a" }}")
      appendLine("  Apertures (f/): ${cam.apertures.joinToString(", ").ifEmpty { "n/a" }}")
      appendLine("  Sensor pixel array: ${cam.pixelArray ?: "n/a"} (${cam.megapixels?.let { "%.1f MP".format(it) } ?: "n/a"})")
      appendLine("  Sensor physical size (mm): ${cam.physicalSizeMm ?: "n/a"}")
      appendLine("  Zoom ratio range: ${cam.zoomRange?.let { "%.2fx - %.2fx".format(it.lower, it.upper) } ?: "n/a"}")
      appendLine("  ISO range: ${cam.isoRange?.let { "${it.lower} - ${it.upper}" } ?: "unsupported"}")
      appendLine("  Shutter range: ${cam.exposureTimeRangeNs?.let { "${formatExposure(it.lower)} - ${formatExposure(it.upper)}" } ?: "unsupported"}")
      appendLine("  Min focus distance: ${cam.minFocusDistance?.let { if (it <= 0f) "0.0 (FIXED FOCUS)" else "%.2f diopters (AF/MF)".format(it) } ?: "n/a"}")
      appendLine("  EV comp: ${cam.evRangeText ?: "n/a"}")
      appendLine("  OIS modes: ${cam.oisModes.joinToString(", ").ifEmpty { "NONE" }}")
      appendLine("  Flash: ${cam.hasFlash.yesNo()}")
      appendLine("  AWB modes: ${cam.awbModes.joinToString(", ").ifEmpty { "n/a" }}")
      appendLine("  Capabilities: ${cam.capabilities.joinToString(", ").ifEmpty { "n/a" }}")
      appendLine("  CameraX video qualities: ${cam.cameraXVideoQualities.joinToString(", ").ifEmpty { "n/a" }}")
      appendLine("  AE target FPS ranges: ${cam.fpsRanges.joinToString(", ").ifEmpty { "n/a" }}")
      if (cam.highSpeedVideoConfigs.isNotEmpty()) {
        appendLine("  High-speed video: ${cam.highSpeedVideoConfigs.joinToString("; ")}")
      }
      appendLine("  Top JPEG 4:3: ${cam.topJpeg4x3 ?: "n/a"}")
      appendLine("  Top JPEG 16:9: ${cam.topJpeg16x9 ?: "n/a"}")
      appendLine("  Top JPEG 1:1: ${cam.topJpeg1x1 ?: "n/a"}")
      appendLine("  Top Video sizes: ${cam.topVideoSizes.joinToString(", ").ifEmpty { "n/a" }}")
      appendLine("  RAW sizes: ${cam.rawSizes.take(3).joinToString(", ").ifEmpty { "NONE" }}")
      appendLine()
    }
  }
}

data class ProbeSummary(
  val rearMainCameraId: String?,
  val ultrawideCameraId: String?,
  val ultrawideViaZoom: Boolean,
  val ultrawideSupport: String,
  val rearZoomRangeText: String,
  val frontCameraId: String?,
  val rear4k30: Boolean,
  val rear1080p60: Boolean,
  val rear1080p120: Boolean,
  val front1080p60: Boolean,
  val manualIso: Boolean,
  val manualShutter: Boolean,
  val manualFocusMain: Boolean,
  val manualFocusUltrawide: Boolean,
  val manualWb: Boolean,
  val oisMain: Boolean,
  val flashMain: Boolean,
  val rawMain: Boolean,
)

data class CameraDetail(
  val id: String,
  val isPhysicalSubCamera: Boolean,
  val facing: String,
  val hardwareLevel: String,
  val physicalIds: List<String>,
  val focalLengthsMm: List<Float>,
  val apertures: List<Float>,
  val pixelArray: String?,
  val megapixels: Double?,
  val physicalSizeMm: String?,
  val zoomRange: Range<Float>?,
  val isoRange: Range<Int>?,
  val exposureTimeRangeNs: Range<Long>?,
  val minFocusDistance: Float?,
  val evRangeText: String?,
  val oisModes: List<String>,
  val hasFlash: Boolean,
  val awbModes: List<String>,
  val capabilities: List<String>,
  val cameraXVideoQualities: List<String>,
  val fpsRanges: List<String>,
  val highSpeedVideoConfigs: List<String>,
  val topJpeg4x3: String?,
  val topJpeg16x9: String?,
  val topJpeg1x1: String?,
  val topVideoSizes: List<String>,
  val rawSizes: List<String>,
)

data class LensOption(
  val cameraId: String,
  val label: String,
  val isFront: Boolean,
  val minZoom: Float,
  val maxZoom: Float,
  val hasManualFocus: Boolean,
)

object CameraCapabilityProbe {

  @OptIn(ExperimentalCamera2Interop::class)
  suspend fun runProbe(context: Context): CameraProbeReport = withContext(Dispatchers.IO) {
    val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val provider = runCatching { ProcessCameraProvider.awaitInstance(context) }.getOrNull()
    val cameraXQualitiesById = mutableMapOf<String, List<String>>()

    provider?.availableCameraInfos?.forEach { info ->
      val camId = runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull() ?: return@forEach
      val videoCaps = Recorder.getVideoCapabilities(info)
      val supported = videoCaps.getSupportedQualities(DynamicRange.SDR)
        .map { qualityLabel(it) }
      cameraXQualitiesById[camId] = supported
    }

    val topLevelIds = manager.cameraIdList.toList()
    val visited = linkedSetOf<String>()
    val details = mutableListOf<CameraDetail>()

    for (id in topLevelIds) {
      if (visited.add(id)) {
        val chars = manager.getCameraCharacteristics(id)
        val detail = inspectCamera(id, isPhysicalSubCamera = false, chars, cameraXQualitiesById[id].orEmpty())
        details += detail

        // Also inspect any hidden physical sub-cameras reported by a logical camera.
        val physicalIds = runCatching { chars.physicalCameraIds.toList() }.getOrDefault(emptyList())
        for (pid in physicalIds) {
          if (visited.add(pid)) {
            runCatching {
              val pChars = manager.getCameraCharacteristics(pid)
              details += inspectCamera(pid, isPhysicalSubCamera = true, pChars, cameraXQualitiesById[pid].orEmpty())
            }
          }
        }
      }
    }

    val topRear = details.filter { !it.isPhysicalSubCamera && it.facing == "BACK" }
    val rearMain = topRear.firstOrNull { it.capabilities.contains("LOGICAL_MULTI_CAMERA") }
      ?: topRear.maxByOrNull { it.megapixels ?: 0.0 }
      ?: topRear.firstOrNull()

    val front = details.firstOrNull { !it.isPhysicalSubCamera && it.facing == "FRONT" }

    val ultrawideViaZoom = (rearMain?.zoomRange?.lower ?: 1.0f) < 0.85f
    val separateUltrawide = topRear
      .filter { it.id != rearMain?.id }
      .minByOrNull { it.focalLengthsMm.minOrNull() ?: Float.MAX_VALUE }
      ?.takeIf {
        val mainFocal = rearMain?.focalLengthsMm?.minOrNull() ?: 4.5f
        val thisFocal = it.focalLengthsMm.minOrNull() ?: 99f
        thisFocal < mainFocal * 0.85f
      }

    val physicalUltrawide = details
      .filter { it.facing == "BACK" && it.id != rearMain?.id }
      .minByOrNull { it.focalLengthsMm.minOrNull() ?: Float.MAX_VALUE }

    val ultrawideSupport = when {
      ultrawideViaZoom -> "LOGICAL ZOOM (${"%.2f".format(rearMain!!.zoomRange!!.lower)}x via ID ${rearMain.id})"
      separateUltrawide != null -> "SEPARATE CAMERA ID ${separateUltrawide.id}"
      physicalUltrawide != null -> "HIDDEN PHYSICAL ID ${physicalUltrawide.id} (not directly selectable)"
      else -> "NOT EXPOSED"
    }

    val rear4k30 = rearMain?.cameraXVideoQualities?.contains("UHD 4K") == true ||
      rearMain?.topVideoSizes?.any { it.startsWith("3840x2160") } == true

    val rear1080p60 = rearMain?.fpsRanges?.any { it.contains("60") } == true
    val rear1080p120 = rearMain?.highSpeedVideoConfigs?.any {
      it.contains("1920x1080") && (it.contains("120") || it.contains("240"))
    } == true
    val front1080p60 = front?.fpsRanges?.any { it.contains("60") } == true

    val hasManualSensor = rearMain?.capabilities?.contains("MANUAL_SENSOR") == true
    val hasManualPost = rearMain?.capabilities?.contains("MANUAL_POST_PROCESSING") == true

    val summary = ProbeSummary(
      rearMainCameraId = rearMain?.id,
      ultrawideCameraId = separateUltrawide?.id,
      ultrawideViaZoom = ultrawideViaZoom,
      ultrawideSupport = ultrawideSupport,
      rearZoomRangeText = rearMain?.zoomRange?.let { "%.2fx - %.2fx".format(it.lower, it.upper) } ?: "n/a",
      frontCameraId = front?.id,
      rear4k30 = rear4k30,
      rear1080p60 = rear1080p60,
      rear1080p120 = rear1080p120,
      front1080p60 = front1080p60,
      manualIso = hasManualSensor && rearMain?.isoRange != null,
      manualShutter = hasManualSensor && rearMain?.exposureTimeRangeNs != null,
      manualFocusMain = (rearMain?.minFocusDistance ?: 0f) > 0f,
      manualFocusUltrawide = ((separateUltrawide ?: physicalUltrawide)?.minFocusDistance ?: 0f) > 0f,
      manualWb = hasManualPost,
      oisMain = rearMain?.oisModes?.contains("ON") == true,
      flashMain = rearMain?.hasFlash == true,
      rawMain = rearMain?.capabilities?.contains("RAW") == true && rearMain.rawSizes.isNotEmpty(),
    )

    CameraProbeReport(
      deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
      deviceHardware = "${Build.DEVICE} / ${Build.HARDWARE}",
      osDisplay = Build.DISPLAY,
      androidRelease = Build.VERSION.RELEASE,
      sdkInt = Build.VERSION.SDK_INT,
      cameras = details,
      summary = summary,
    )
  }

  fun deriveLensOptions(report: CameraProbeReport): List<LensOption> {
    val options = mutableListOf<LensOption>()
    val s = report.summary
    val byId = report.cameras.associateBy { it.id }

    s.ultrawideCameraId?.let { id ->
      val cam = byId[id]
      options += LensOption(
        cameraId = id,
        label = "0.6x",
        isFront = false,
        minZoom = cam?.zoomRange?.lower ?: 1f,
        maxZoom = cam?.zoomRange?.upper ?: 1f,
        hasManualFocus = (cam?.minFocusDistance ?: 0f) > 0f,
      )
    }

    s.rearMainCameraId?.let { id ->
      val cam = byId[id]
      options += LensOption(
        cameraId = id,
        label = if (s.ultrawideViaZoom) "BACK" else "1x",
        isFront = false,
        minZoom = cam?.zoomRange?.lower ?: 1f,
        maxZoom = cam?.zoomRange?.upper ?: 1f,
        hasManualFocus = (cam?.minFocusDistance ?: 0f) > 0f,
      )
    }

    s.frontCameraId?.let { id ->
      val cam = byId[id]
      options += LensOption(
        cameraId = id,
        label = "FRONT",
        isFront = true,
        minZoom = cam?.zoomRange?.lower ?: 1f,
        maxZoom = cam?.zoomRange?.upper ?: 1f,
        hasManualFocus = (cam?.minFocusDistance ?: 0f) > 0f,
      )
    }

    return options
  }

  private fun inspectCamera(
    id: String,
    isPhysicalSubCamera: Boolean,
    chars: CameraCharacteristics,
    cameraXQualities: List<String>,
  ): CameraDetail {
    val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
      CameraCharacteristics.LENS_FACING_BACK -> "BACK"
      CameraCharacteristics.LENS_FACING_FRONT -> "FRONT"
      CameraCharacteristics.LENS_FACING_EXTERNAL -> "EXTERNAL"
      else -> "UNKNOWN"
    }

    val hwLevel = when (chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
      CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
      CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
      CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
      CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
      CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
      else -> "UNKNOWN"
    }

    val physicalIds = runCatching { chars.physicalCameraIds.toList().sorted() }.getOrDefault(emptyList())
    val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList().orEmpty()
    val apertures = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.toList().orEmpty()
    val pixelArraySize = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
    val megapixels = pixelArraySize?.let { (it.width.toLong() * it.height.toLong()) / 1_000_000.0 }
    val physicalSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)

    val zoomRange = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
    val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
    val exposureRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
    val minFocusDistance = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)

    val evRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
    val evStep = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)
    val evRangeText = if (evRange != null && evStep != null && evStep.toFloat() > 0f) {
      val minEv = evRange.lower * evStep.toFloat()
      val maxEv = evRange.upper * evStep.toFloat()
      "%.1f to +%.1f EV (step %s)".format(minEv, maxEv, evStep)
    } else null

    val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
      ?.map {
        when (it) {
          CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON -> "ON"
          CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF -> "OFF"
          else -> "MODE_$it"
        }
      }.orEmpty()

    val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

    val awbModes = chars.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
      ?.map { awbLabel(it) }.orEmpty()

    val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
      ?.map { capabilityLabel(it) }.orEmpty()

    val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
      ?.map { "[${it.lower}-${it.upper}]" }.orEmpty()

    val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
    val jpegSizes = runCatching { map?.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty() }.getOrDefault(emptyList())
    val rawSizes = runCatching { map?.getOutputSizes(ImageFormat.RAW_SENSOR)?.toList().orEmpty() }
      .getOrDefault(emptyList())
      .sortedByDescending { it.width.toLong() * it.height.toLong() }
      .map { "${it.width}x${it.height}" }

    val videoSizes = runCatching { map?.getOutputSizes(MediaRecorder::class.java)?.toList().orEmpty() }
      .getOrDefault(emptyList())
      .sortedByDescending { it.width.toLong() * it.height.toLong() }
      .take(6)
      .map { "${it.width}x${it.height}" }

    val highSpeedConfigs = runCatching {
      val sizes = map?.highSpeedVideoSizes.orEmpty()
      sizes.sortedByDescending { it.width.toLong() * it.height.toLong() }
        .mapNotNull { sz ->
          val ranges = map?.getHighSpeedVideoFpsRangesFor(sz).orEmpty()
            .map { "${it.lower}-${it.upper}fps" }
            .distinct()
          if (ranges.isEmpty()) null else "${sz.width}x${sz.height} @ ${ranges.joinToString("/")}"
        }
    }.getOrDefault(emptyList())

    return CameraDetail(
      id = id,
      isPhysicalSubCamera = isPhysicalSubCamera,
      facing = facing,
      hardwareLevel = hwLevel,
      physicalIds = physicalIds,
      focalLengthsMm = focalLengths,
      apertures = apertures,
      pixelArray = pixelArraySize?.let { "${it.width}x${it.height}" },
      megapixels = megapixels,
      physicalSizeMm = physicalSize?.let { "%.2f x %.2f".format(it.width, it.height) },
      zoomRange = zoomRange,
      isoRange = isoRange,
      exposureTimeRangeNs = exposureRange,
      minFocusDistance = minFocusDistance,
      evRangeText = evRangeText,
      oisModes = oisModes,
      hasFlash = hasFlash,
      awbModes = awbModes,
      capabilities = caps,
      cameraXVideoQualities = cameraXQualities,
      fpsRanges = fpsRanges,
      highSpeedVideoConfigs = highSpeedConfigs,
      topJpeg4x3 = bestSizeForAspect(jpegSizes, 4f / 3f)?.let { "${it.width}x${it.height}" },
      topJpeg16x9 = bestSizeForAspect(jpegSizes, 16f / 9f)?.let { "${it.width}x${it.height}" },
      topJpeg1x1 = bestSizeForAspect(jpegSizes, 1f)?.let { "${it.width}x${it.height}" },
      topVideoSizes = videoSizes,
      rawSizes = rawSizes,
    )
  }

  private fun bestSizeForAspect(sizes: List<Size>, targetRatio: Float): Size? {
    return sizes
      .filter { sz ->
        val r = sz.width.toFloat() / sz.height.toFloat()
        abs(r - targetRatio) < 0.04f
      }
      .maxByOrNull { it.width.toLong() * it.height.toLong() }
  }

  private fun capabilityLabel(cap: Int): String = when (cap) {
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE -> "BACKWARD_COMPATIBLE"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR -> "MANUAL_SENSOR"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING -> "MANUAL_POST_PROCESSING"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW -> "RAW"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_PRIVATE_REPROCESSING -> "PRIVATE_REPROCESSING"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_READ_SENSOR_SETTINGS -> "READ_SENSOR_SETTINGS"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE -> "BURST_CAPTURE"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_YUV_REPROCESSING -> "YUV_REPROCESSING"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT -> "DEPTH_OUTPUT"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO -> "CONSTRAINED_HIGH_SPEED_VIDEO"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MOTION_TRACKING -> "MOTION_TRACKING"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA -> "LOGICAL_MULTI_CAMERA"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MONOCHROME -> "MONOCHROME"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_DYNAMIC_RANGE_TEN_BIT -> "10BIT_HDR"
    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_STREAM_USE_CASE -> "STREAM_USE_CASE"
    else -> "CAP_$cap"
  }

  private fun awbLabel(mode: Int): String = when (mode) {
    CameraMetadata.CONTROL_AWB_MODE_OFF -> "OFF"
    CameraMetadata.CONTROL_AWB_MODE_AUTO -> "AUTO"
    CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT -> "INCAND"
    CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT -> "FLUOR"
    CameraMetadata.CONTROL_AWB_MODE_WARM_FLUORESCENT -> "WARM_F"
    CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT -> "DAY"
    CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT -> "CLOUDY"
    CameraMetadata.CONTROL_AWB_MODE_TWILIGHT -> "TWILIGHT"
    CameraMetadata.CONTROL_AWB_MODE_SHADE -> "SHADE"
    else -> "AWB_$mode"
  }

  private fun qualityLabel(quality: Quality): String = when (quality) {
    Quality.UHD -> "UHD 4K"
    Quality.FHD -> "FHD 1080p"
    Quality.HD -> "HD 720p"
    Quality.SD -> "SD 480p"
    else -> quality.toString()
  }
}

private fun Boolean.yesNo(): String = if (this) "YES" else "NO"

private fun formatExposure(ns: Long): String {
  if (ns <= 0L) return "0s"
  val sec = ns / 1_000_000_000.0
  return if (sec >= 0.5) {
    "%.2fs".format(sec)
  } else {
    val denom = (1.0 / sec).roundToInt().coerceAtLeast(1)
    "1/${denom}s"
  }
}
