package local.reticle.camera.camera

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SessionConfig
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.TorchState
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.HighSpeedVideoSessionConfig
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import local.reticle.camera.camera.gl.ReticleCameraEffect
import local.reticle.camera.camera.gl.ReticleSurfaceProcessor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BindConfig(
  val targetCameraId: String?,
  val preferFront: Boolean,
  val isVideoMode: Boolean,
  val isProMode: Boolean,
  val videoCombo: VideoCombo?,
  val videoQuality: VideoQualityPreset,
  val stabilizationEnabled: Boolean,
  val hasActiveEffect: Boolean,
  val use50Mp: Boolean,
  val jpegQuality: JpegQualityOption,
  val flashMode: Int,
  val torchEnabled: Boolean,
)

/**
 * Complete CameraX + Camera2-interop controller for Reticle V1.0:
 * - Photo / Pro mode: Preview + ImageCapture (12MP / verified 50MP max-res + JPEG quality)
 * - Video mode: Preview + VideoCapture (+ concurrent photo snapshot in 30/60fps modes)
 * - Live OpenGL ES 2.0 CameraEffect (PREVIEW + VIDEO_CAPTURE) with 0–100% strength & .cube 3D LUTs
 * - Matching photo post-processor: aspect-ratio crop (4:3/16:9/1:1) + effect/LUT + watermark
 * - Zoom ratio (0.6x / 1x / 2x / pinch), EV exposure compensation, tap-to-focus
 * - Real Pro mode manual ISO, shutter speed, white balance, and manual focus
 * - Clean Torch / Flash handling without stuck Camera2 overrides
 */
class ReticleCameraController {

  private val _surfaceRequest = MutableStateFlow<SurfaceRequest?>(null)
  val surfaceRequest: StateFlow<SurfaceRequest?> = _surfaceRequest.asStateFlow()

  private val _boundCameraId = MutableStateFlow<String?>(null)
  val boundCameraId: StateFlow<String?> = _boundCameraId.asStateFlow()

  private val _hasFlashUnit = MutableStateFlow(false)
  val hasFlashUnit: StateFlow<Boolean> = _hasFlashUnit.asStateFlow()

  private val _isTorchOn = MutableStateFlow(false)
  val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()

  private val _zoomRatio = MutableStateFlow(1.0f)
  val zoomRatio: StateFlow<Float> = _zoomRatio.asStateFlow()

  private val _exposureIndex = MutableStateFlow(0)
  val exposureIndex: StateFlow<Int> = _exposureIndex.asStateFlow()

  private val _proCapabilities = MutableStateFlow(ProCapabilities())
  val proCapabilities: StateFlow<ProCapabilities> = _proCapabilities.asStateFlow()

  private val _highResCapability = MutableStateFlow<HighResCapability?>(null)
  val highResCapability: StateFlow<HighResCapability?> = _highResCapability.asStateFlow()

  private val _isStabilizationSupported = MutableStateFlow(false)
  val isStabilizationSupported: StateFlow<Boolean> = _isStabilizationSupported.asStateFlow()

  private val _supportedVideoCombos = MutableStateFlow<List<VideoCombo>>(emptyList())
  val supportedVideoCombos: StateFlow<List<VideoCombo>> = _supportedVideoCombos.asStateFlow()

  private val _canTakeSnapshot = MutableStateFlow(false)
  val canTakeSnapshot: StateFlow<Boolean> = _canTakeSnapshot.asStateFlow()

  private val _recordingPhase = MutableStateFlow(RecordingPhase.IDLE)
  val recordingPhase: StateFlow<RecordingPhase> = _recordingPhase.asStateFlow()

  private val _recordingDurationNanos = MutableStateFlow(0L)
  val recordingDurationNanos: StateFlow<Long> = _recordingDurationNanos.asStateFlow()

  private val _recordingBytes = MutableStateFlow(0L)
  val recordingBytes: StateFlow<Long> = _recordingBytes.asStateFlow()

  private val _errorMessage = MutableStateFlow<String?>(null)
  val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

  private val glProcessor = ReticleSurfaceProcessor()
  private val cameraEffect = ReticleCameraEffect(glProcessor)

  private var activeCamera: Camera? = null
  private var activeImageCapture: ImageCapture? = null
  private var activeVideoCapture: VideoCapture<Recorder>? = null
  private var activeRecording: Recording? = null
  private var torchObserver: Observer<Int>? = null
  private var zoomObserver: Observer<ZoomState>? = null

  @Volatile private var currentEffectId: String = "none"
  @Volatile private var currentEffectStrength: Float = 1.0f
  @Volatile private var currentLut: CubeLut? = null
  @Volatile private var currentTorchRequested: Boolean = false
  @Volatile private var currentIsProMode: Boolean = false
  @Volatile private var currentProSettings: ProSettings = ProSettings()

  fun updateEffect(effectId: String, glMode: Int, strength: Float, lut: CubeLut?) {
    currentEffectId = effectId
    currentEffectStrength = strength.coerceIn(0f, 1f)
    currentLut = lut
    glProcessor.setEffect(glMode, currentEffectStrength, lut)
  }

  fun setZoomRatio(ratio: Float) {
    val cam = activeCamera ?: return
    val state = cam.cameraInfo.zoomState.value
    val minZ = state?.minZoomRatio ?: 1f
    val maxZ = state?.maxZoomRatio ?: 1f
    cam.cameraControl.setZoomRatio(ratio.coerceIn(minZ, maxZ))
  }

  fun setExposureIndex(index: Int) {
    val cam = activeCamera ?: return
    val range = cam.cameraInfo.exposureState.exposureCompensationRange
    if (range.lower == 0 && range.upper == 0) return
    val clamped = index.coerceIn(range.lower, range.upper)
    _exposureIndex.value = clamped
    cam.cameraControl.setExposureCompensationIndex(clamped)
  }

  fun applyProSettings(settings: ProSettings, isProMode: Boolean) {
    currentProSettings = settings
    currentIsProMode = isProMode
    reconcileCamera2Options(flashModeAfterClear = activeImageCapture?.flashMode ?: ImageCapture.FLASH_MODE_OFF)
  }

  fun setFlashMode(mode: Int) {
    activeImageCapture?.flashMode = mode
  }

  @OptIn(ExperimentalCamera2Interop::class)
  fun setTorchEnabled(
    appContext: Context,
    enabled: Boolean,
    flashModeAfterDisable: Int = ImageCapture.FLASH_MODE_OFF,
    onResult: (Boolean, String?) -> Unit = { _, _ -> },
  ) {
    currentTorchRequested = enabled
    val camera = activeCamera ?: run {
      onResult(false, "Camera not ready")
      return
    }
    if (!camera.cameraInfo.hasFlashUnit()) {
      onResult(false, "No flash unit on this lens")
      return
    }

    val cam2Control = Camera2CameraControl.from(camera.cameraControl)
    val executor = ContextCompat.getMainExecutor(appContext)

    if (enabled) {
      activeImageCapture?.flashMode = ImageCapture.FLASH_MODE_OFF
      val clearFirst = cam2Control.clearCaptureRequestOptions()
      clearFirst.addListener(
        {
          val torchFuture = camera.cameraControl.enableTorch(true)
          torchFuture.addListener(
            {
              val xSucceeded = runCatching { torchFuture.get(); true }.getOrDefault(false)
              val stateOn = camera.cameraInfo.torchState.value == TorchState.ON
              if (xSucceeded && stateOn) {
                _isTorchOn.value = true
                onResult(true, null)
                return@addListener
              }
              val c2Future = cam2Control.setCaptureRequestOptions(buildCombinedOptions(forceTorch = true))
              c2Future.addListener(
                {
                  val c2Ok = runCatching { c2Future.get(); true }.getOrDefault(false)
                  _isTorchOn.value = xSucceeded || c2Ok
                  if (xSucceeded || c2Ok) {
                    onResult(true, null)
                  } else {
                    onResult(false, "Torch blocked by camera HAL")
                  }
                },
                executor,
              )
            },
            executor,
          )
        },
        executor,
      )
    } else {
      val torchOff = camera.cameraControl.enableTorch(false)
      torchOff.addListener(
        {
          reconcileCamera2Options(flashModeAfterClear = flashModeAfterDisable)
          _isTorchOn.value = false
          onResult(true, null)
        },
        executor,
      )
    }
  }

  @OptIn(ExperimentalCamera2Interop::class)
  private fun buildCombinedOptions(forceTorch: Boolean): CaptureRequestOptions {
    val builder = CaptureRequestOptions.Builder()
    val caps = _proCapabilities.value
    val pro = currentProSettings

    if (currentIsProMode) {
      if (caps.supportsManualExposure && pro.isAnyManualExposure) {
        builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
        pro.iso?.let { iso ->
          val range = caps.isoRange
          val safeIso = if (range != null) iso.coerceIn(range.lower, range.upper) else iso
          builder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, safeIso)
        }
        pro.shutterNs?.let { ns ->
          val range = caps.exposureTimeRangeNs
          val safeNs = if (range != null) ns.coerceIn(range.lower, range.upper) else ns
          builder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, safeNs)
        }
      }
      if (caps.availableWbPresets.contains(pro.wbPreset)) {
        builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, pro.wbPreset.camera2Mode)
      }
      if (caps.supportsManualFocus && pro.focusDistance != null) {
        builder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
        builder.setCaptureRequestOption(
          CaptureRequest.LENS_FOCUS_DISTANCE,
          pro.focusDistance.coerceIn(0f, caps.minFocusDistance),
        )
      }
    }

    if (forceTorch) {
      builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
      builder.setCaptureRequestOption(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
    }

    return builder.build()
  }

  @OptIn(ExperimentalCamera2Interop::class)
  private fun reconcileCamera2Options(flashModeAfterClear: Int) {
    val camera = activeCamera ?: return
    val cam2Control = Camera2CameraControl.from(camera.cameraControl)
    val needsPro = currentIsProMode && (
      currentProSettings.isAnyManualExposure ||
        currentProSettings.wbPreset != WbPreset.AUTO ||
        currentProSettings.focusDistance != null
      )
    if (!needsPro && !currentTorchRequested) {
      cam2Control.clearCaptureRequestOptions()
      activeImageCapture?.flashMode = flashModeAfterClear
    } else {
      cam2Control.setCaptureRequestOptions(buildCombinedOptions(forceTorch = currentTorchRequested))
    }
  }

  @OptIn(ExperimentalCamera2Interop::class)
  suspend fun bind(
    appContext: Context,
    lifecycleOwner: LifecycleOwner,
    config: BindConfig,
  ) {
    _errorMessage.value = null
    currentIsProMode = config.isProMode
    currentTorchRequested = config.torchEnabled
    stopRecording()

    val provider = ProcessCameraProvider.awaitInstance(appContext)
    val selector = buildSelector(config.targetCameraId, config.preferFront)

    val previewCameraInfo = runCatching { selector.filter(provider.availableCameraInfos).firstOrNull() }.getOrNull()
    val camId = previewCameraInfo?.let { runCatching { Camera2CameraInfo.from(it).cameraId }.getOrNull() }
    val camManager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val chars = camId?.let { runCatching { camManager.getCameraCharacteristics(it) }.getOrNull() }
    val highRes = HighResDetector.inspect(camManager, camId)
    _highResCapability.value = highRes

    val videoCaps = previewCameraInfo?.let { Recorder.getVideoCapabilities(it) }
    val stabSupported = videoCaps?.isStabilizationSupported == true
    val combos = previewCameraInfo?.let { querySupportedVideoCombos(it) }.orEmpty()

    _isStabilizationSupported.value = stabSupported
    _supportedVideoCombos.value = combos

    val effectiveCombo = if (config.isVideoMode) {
      combos.firstOrNull { config.videoCombo != null && it.key == config.videoCombo.key }
        ?: combos.firstOrNull { it.resolution == VideoResolution.FHD_1080P && it.fps == VideoFps.FPS_30 }
        ?: combos.firstOrNull()
    } else null

    val isHighSpeedVideo = config.isVideoMode && effectiveCombo?.isHighSpeed == true
    val is4kVideo = config.isVideoMode && effectiveCombo?.resolution == VideoResolution.UHD_4K
    // Only attach the GPU CameraEffect when an effect or LUT is actually active.
    // When OFF, frames go zero-copy straight from ISP -> hardware H.264 encoder (silky 4K30!).
    val attachFx = config.hasActiveEffect && !isHighSpeedVideo

    val aspectStrategy = if (config.isVideoMode) {
      AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
    } else {
      AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
    }
    val previewResSelector = ResolutionSelector.Builder()
      .setAspectRatioStrategy(aspectStrategy)
      .build()

    val icResSelector = if (!config.isVideoMode && config.use50Mp && highRes.best50MpSize != null) {
      ResolutionSelector.Builder()
        .setResolutionStrategy(
          ResolutionStrategy(
            highRes.best50MpSize!!,
            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
          ),
        )
        .build()
    } else {
      previewResSelector
    }

    // For constrained high-speed video (120fps), let CameraX choose a valid preview surface size
    // and never enable preview stabilization (it causes HAL session validation failures).
    val previewBuilder = Preview.Builder()
    if (!isHighSpeedVideo) {
      previewBuilder.setResolutionSelector(previewResSelector)
      if (config.isVideoMode && config.stabilizationEnabled && stabSupported) {
        runCatching { previewBuilder.setPreviewStabilizationEnabled(true) }
      }
    }
    val preview = previewBuilder.build().apply {
      setSurfaceProvider { request -> _surfaceRequest.value = request }
    }

    val icBuilder = ImageCapture.Builder()
      .setCaptureMode(
        if (config.isVideoMode) ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
        else ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY,
      )
      .setJpegQuality(config.jpegQuality.qualityValue)
      .setFlashMode(if (config.torchEnabled) ImageCapture.FLASH_MODE_OFF else config.flashMode)
      .setResolutionSelector(icResSelector)

    if (!config.isVideoMode && config.use50Mp && highRes.supports50Mp && highRes.isUltraHighResMode) {
      Camera2Interop.Extender(icBuilder).setCaptureRequestOption(
        CaptureRequest.SENSOR_PIXEL_MODE,
        CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION,
      )
    }
    val imageCapture = icBuilder.build()

    var boundSession: SessionConfig? = null
    var videoCapture: VideoCapture<Recorder>? = null
    var snapshotAllowed = false

    try {
      val camera = if (config.isVideoMode && effectiveCombo != null) {
        val bitrate = VideoBitrateEstimator.videoBitrateBps(
          effectiveCombo.resolution,
          effectiveCombo.fps,
          config.videoQuality,
        )
        val recorder = Recorder.Builder()
          .setQualitySelector(QualitySelector.from(effectiveCombo.resolution.quality))
          .setTargetVideoEncodingBitRate(bitrate)
          .build()

        val vcBuilder = VideoCapture.Builder(recorder)
        if (config.stabilizationEnabled && stabSupported && !effectiveCombo.isHighSpeed) {
          vcBuilder.setVideoStabilizationEnabled(true)
        }
        val vc = vcBuilder.build()
        videoCapture = vc

        if (effectiveCombo.isHighSpeed) {
          snapshotAllowed = false
          val probeConfig = HighSpeedVideoSessionConfig.Builder(vc)
            .setPreview(preview)
            .setSlowMotionEnabled(false)
            .build()
          val validatedRanges = previewCameraInfo?.let {
            runCatching { it.getSupportedFrameRateRanges(probeConfig) }.getOrNull()
          }.orEmpty()
          val bestRange = validatedRanges.firstOrNull { it.upper == 120 && it.lower == 120 }
            ?: validatedRanges.firstOrNull { it.upper == 120 }
            ?: effectiveCombo.fpsRange

          val hsNormal = HighSpeedVideoSessionConfig.Builder(vc)
            .setPreview(preview)
            .setSlowMotionEnabled(false)
            .setFrameRateRange(bestRange)
            .build()
          try {
            val c = provider.bindToLifecycle(lifecycleOwner, selector, hsNormal)
            boundSession = hsNormal
            c
          } catch (_: Throwable) {
            runCatching { provider.unbind(hsNormal) }
            // Retry with slow-motion playback enabled (120fps captured, 30fps playback — required by many OEM HALs).
            val hsSlowMo = HighSpeedVideoSessionConfig.Builder(vc)
              .setPreview(preview)
              .setSlowMotionEnabled(true)
              .setFrameRateRange(bestRange)
              .build()
            try {
              val c = provider.bindToLifecycle(lifecycleOwner, selector, hsSlowMo)
              boundSession = hsSlowMo
              c
            } catch (hsErr: Throwable) {
              runCatching { provider.unbind(hsSlowMo) }
              _errorMessage.value = "120fps rejected by HAL: ${hsErr.message?.take(48) ?: "unsupported"}"
              val fallbackVideo = SessionConfig(
                useCases = listOf(preview, vc),
                frameRateRange = Range(30, 30),
              )
              boundSession = fallbackVideo
              provider.bindToLifecycle(lifecycleOwner, selector, fallbackVideo)
            }
          }
        } else {
          val activeEffects = if (attachFx) listOf(cameraEffect) else emptyList()
          // At 4K, skip the 3rd concurrent ImageCapture stream so Dimensity 7200 Pro stays silky smooth.
          if (is4kVideo) {
            val lean4kConfig = SessionConfig(
              useCases = listOf(preview, vc),
              frameRateRange = effectiveCombo.fpsRange,
              effects = activeEffects,
            )
            try {
              val c = provider.bindToLifecycle(lifecycleOwner, selector, lean4kConfig)
              boundSession = lean4kConfig
              snapshotAllowed = false
              c
            } catch (_: Throwable) {
              runCatching { provider.unbind(lean4kConfig) }
              val plain4k = SessionConfig(
                useCases = listOf(preview, vc),
                frameRateRange = effectiveCombo.fpsRange,
              )
              val c = provider.bindToLifecycle(lifecycleOwner, selector, plain4k)
              boundSession = plain4k
              snapshotAllowed = false
              c
            }
          } else {
            val fullConfig = SessionConfig(
              useCases = listOf(preview, vc, imageCapture),
              frameRateRange = effectiveCombo.fpsRange,
              effects = activeEffects,
            )
            try {
              val c = provider.bindToLifecycle(lifecycleOwner, selector, fullConfig)
              boundSession = fullConfig
              snapshotAllowed = true
              c
            } catch (_: Throwable) {
              runCatching { provider.unbind(fullConfig) }
              val videoOnlyFx = SessionConfig(
                useCases = listOf(preview, vc),
                frameRateRange = effectiveCombo.fpsRange,
                effects = activeEffects,
              )
              try {
                val c = provider.bindToLifecycle(lifecycleOwner, selector, videoOnlyFx)
                boundSession = videoOnlyFx
                snapshotAllowed = false
                c
              } catch (_: Throwable) {
                runCatching { provider.unbind(videoOnlyFx) }
                val plainVideo = SessionConfig(
                  useCases = listOf(preview, vc),
                  frameRateRange = effectiveCombo.fpsRange,
                )
                val c = provider.bindToLifecycle(lifecycleOwner, selector, plainVideo)
                boundSession = plainVideo
                snapshotAllowed = false
                c
              }
            }
          }
        }
      } else {
        val activeEffects = if (attachFx) listOf(cameraEffect) else emptyList()
        val photoConfig = SessionConfig(
          useCases = listOf(preview, imageCapture),
          effects = activeEffects,
        )
        try {
          val c = provider.bindToLifecycle(lifecycleOwner, selector, photoConfig)
          boundSession = photoConfig
          snapshotAllowed = true
          c
        } catch (_: Throwable) {
          runCatching { provider.unbind(photoConfig) }
          val plainPhoto = SessionConfig(preview, imageCapture)
          boundSession = plainPhoto
          snapshotAllowed = true
          provider.bindToLifecycle(lifecycleOwner, selector, plainPhoto)
        }
      }

      activeCamera = camera
      activeImageCapture = imageCapture
      activeVideoCapture = videoCapture
      _canTakeSnapshot.value = snapshotAllowed

      val hasFlash = camera.cameraInfo.hasFlashUnit()
      _hasFlashUnit.value = hasFlash

      val evState = camera.cameraInfo.exposureState
      val zoomState = camera.cameraInfo.zoomState.value
      val zoomRange = zoomState?.let { Range(it.minZoomRatio, it.maxZoomRatio) }
      _proCapabilities.value = ProCapabilityReader.read(
        chars = chars,
        zoomRange = zoomRange,
        evRange = evState.exposureCompensationRange,
        evStep = evState.exposureCompensationStep.toFloat(),
      )
      _exposureIndex.value = evState.exposureCompensationIndex

      val tObs = Observer<Int> { state -> _isTorchOn.value = (state == TorchState.ON) }
      torchObserver = tObs
      camera.cameraInfo.torchState.observe(lifecycleOwner, tObs)

      val zObs = Observer<ZoomState> { zs ->
        _zoomRatio.value = zs.zoomRatio
        val cur = _proCapabilities.value
        if (cur.zoomMin != zs.minZoomRatio || cur.zoomMax != zs.maxZoomRatio) {
          _proCapabilities.value = cur.copy(zoomMin = zs.minZoomRatio, zoomMax = zs.maxZoomRatio)
        }
      }
      zoomObserver = zObs
      camera.cameraInfo.zoomState.observe(lifecycleOwner, zObs)

      if (hasFlash && config.torchEnabled) {
        setTorchEnabled(appContext, true)
      } else {
        reconcileCamera2Options(flashModeAfterClear = config.flashMode)
      }

      _boundCameraId.value = runCatching { Camera2CameraInfo.from(camera.cameraInfo).cameraId }.getOrNull()
      awaitCancellation()
    } catch (t: Throwable) {
      if (t is kotlinx.coroutines.CancellationException) throw t
      _errorMessage.value = t.message ?: "Could not open camera."
    } finally {
      stopRecording()
      torchObserver?.let { obs -> activeCamera?.cameraInfo?.torchState?.removeObserver(obs) }
      zoomObserver?.let { obs -> activeCamera?.cameraInfo?.zoomState?.removeObserver(obs) }
      torchObserver = null
      zoomObserver = null
      activeCamera?.let { cam ->
        if (cam.cameraInfo.hasFlashUnit()) {
          runCatching { cam.cameraControl.enableTorch(false) }
        }
        runCatching { Camera2CameraControl.from(cam.cameraControl).clearCaptureRequestOptions() }
      }
      activeCamera = null
      activeImageCapture = null
      activeVideoCapture = null
      _hasFlashUnit.value = false
      _isTorchOn.value = false
      _canTakeSnapshot.value = false
      boundSession?.let { runCatching { provider.unbind(it) } }
    }
  }

  fun release() {
    stopRecording()
    glProcessor.release()
  }

  fun capturePhoto(
    appContext: Context,
    jpegQuality: JpegQualityOption,
    aspectRatio: PhotoAspectRatio,
    watermark: WatermarkSettings,
    onSaved: (Uri) -> Unit,
    onError: (String) -> Unit,
  ) {
    val ic = activeImageCapture ?: run {
      onError("Photo capture unavailable in this mode.")
      return
    }
    val effectIdSnapshot = currentEffectId
    val strengthSnapshot = currentEffectStrength
    val lutSnapshot = currentLut
    val needsEffect = effectIdSnapshot != "none" && strengthSnapshot > 0.005f
    val needsCrop = aspectRatio != PhotoAspectRatio.RATIO_4_3
    val needsWatermark = watermark.enabled
    val needsPostProcess = needsEffect || needsCrop || needsWatermark

    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
    val fileName = "RETICLE_$timestamp.jpg"

    val contentValues = ContentValues().apply {
      put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
      put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
      put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Reticle")
    }

    val outputOptions = ImageCapture.OutputFileOptions.Builder(
      appContext.contentResolver,
      MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
      contentValues,
    ).build()

    ic.takePicture(
      outputOptions,
      ContextCompat.getMainExecutor(appContext),
      object : ImageCapture.OnImageSavedCallback {
        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
          val uri = outputFileResults.savedUri
          if (uri == null) {
            onError("Saved with no URI.")
            return
          }
          if (!needsPostProcess) {
            onSaved(uri)
            return
          }
          CoroutineScope(Dispatchers.IO).launch {
            runCatching {
              postProcessSavedUri(
                appContext = appContext,
                uri = uri,
                aspectRatio = aspectRatio,
                effectId = effectIdSnapshot,
                strength = strengthSnapshot,
                lut = lutSnapshot,
                watermark = watermark,
                jpegQuality = jpegQuality,
              )
            }
            ContextCompat.getMainExecutor(appContext).execute { onSaved(uri) }
          }
        }

        override fun onError(exception: ImageCaptureException) {
          onError(exception.message ?: "Capture failed.")
        }
      },
    )
  }

  private fun postProcessSavedUri(
    appContext: Context,
    uri: Uri,
    aspectRatio: PhotoAspectRatio,
    effectId: String,
    strength: Float,
    lut: CubeLut?,
    watermark: WatermarkSettings,
    jpegQuality: JpegQualityOption,
  ) {
    val orientation = appContext.contentResolver.openInputStream(uri)?.use { stream ->
      runCatching {
        ExifInterface(stream).getAttributeInt(
          ExifInterface.TAG_ORIENTATION,
          ExifInterface.ORIENTATION_NORMAL,
        )
      }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    } ?: ExifInterface.ORIENTATION_NORMAL

    val raw = appContext.contentResolver.openInputStream(uri)?.use {
      BitmapFactory.decodeStream(it)
    } ?: return

    val upright = rotateBitmapIfNeeded(raw, orientation)
    val cropped = PhotoPostProcessor.cropToAspectRatio(upright, aspectRatio)
    val filtered = PhotoEffectBaker.apply(cropped, effectId, strength, lut)
    val finalBmp = PhotoPostProcessor.applyWatermark(filtered, watermark)

    appContext.contentResolver.openOutputStream(uri, "wt")?.use { out ->
      finalBmp.compress(Bitmap.CompressFormat.JPEG, jpegQuality.qualityValue, out)
    }

    if (finalBmp !== filtered) finalBmp.recycle()
    if (filtered !== cropped) filtered.recycle()
    if (cropped !== upright) cropped.recycle()
    if (upright !== raw) upright.recycle()
    raw.recycle()
  }

  private fun rotateBitmapIfNeeded(src: Bitmap, exifOrientation: Int): Bitmap {
    val matrix = Matrix()
    when (exifOrientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
      else -> return src
    }
    return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
  }

  @SuppressLint("MissingPermission")
  fun startRecording(
    appContext: Context,
    withAudio: Boolean,
    onStarted: () -> Unit,
    onFinalized: (Uri?, String?) -> Unit,
  ) {
    val vc = activeVideoCapture ?: run {
      onFinalized(null, "Video mode not ready.")
      return
    }
    if (activeRecording != null) return

    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val fileName = "RETICLE_VID_$timestamp.mp4"

    val contentValues = ContentValues().apply {
      put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
      put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
      put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/Reticle")
    }

    val outputOptions = MediaStoreOutputOptions.Builder(
      appContext.contentResolver,
      MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
    )
      .setContentValues(contentValues)
      .build()

    _recordingDurationNanos.value = 0L
    _recordingBytes.value = 0L

    val pending = vc.output.prepareRecording(appContext, outputOptions).apply {
      if (withAudio) withAudioEnabled()
    }

    activeRecording = pending.start(ContextCompat.getMainExecutor(appContext)) { event ->
      when (event) {
        is VideoRecordEvent.Start -> {
          _recordingPhase.value = RecordingPhase.RECORDING
          onStarted()
        }
        is VideoRecordEvent.Pause -> _recordingPhase.value = RecordingPhase.PAUSED
        is VideoRecordEvent.Resume -> _recordingPhase.value = RecordingPhase.RECORDING
        is VideoRecordEvent.Status -> {
          _recordingDurationNanos.value = event.recordingStats.recordedDurationNanos
          _recordingBytes.value = event.recordingStats.numBytesRecorded
        }
        is VideoRecordEvent.Finalize -> {
          _recordingPhase.value = RecordingPhase.IDLE
          _recordingDurationNanos.value = 0L
          _recordingBytes.value = 0L
          activeRecording = null
          if (event.hasError()) {
            onFinalized(null, event.cause?.message ?: "Recording failed (${event.error}).")
          } else {
            onFinalized(event.outputResults.outputUri, null)
          }
        }
      }
    }
  }

  fun pauseRecording() {
    if (_recordingPhase.value == RecordingPhase.RECORDING) activeRecording?.pause()
  }

  fun resumeRecording() {
    if (_recordingPhase.value == RecordingPhase.PAUSED) activeRecording?.resume()
  }

  fun setMuted(muted: Boolean) {
    activeRecording?.mute(muted)
  }

  fun stopRecording() {
    val rec = activeRecording
    activeRecording = null
    rec?.stop()
    if (rec == null) {
      _recordingPhase.value = RecordingPhase.IDLE
      _recordingDurationNanos.value = 0L
      _recordingBytes.value = 0L
    }
  }

  @OptIn(ExperimentalCamera2Interop::class)
  private fun querySupportedVideoCombos(cameraInfo: CameraInfo): List<VideoCombo> {
    val result = mutableListOf<VideoCombo>()
    val standardCaps = Recorder.getVideoCapabilities(cameraInfo)
    val standardResolutions = standardCaps.getSupportedQualities(DynamicRange.SDR)
      .mapNotNull { VideoResolution.fromQuality(it) }
      .sortedBy { it.ordinal }

    val chars = runCatching { Camera2CameraInfo.from(cameraInfo) }.getOrNull()
    val aeFpsRanges: List<Range<Int>> = chars?.getCameraCharacteristic(
      CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES,
    )?.toList().orEmpty()

    val supports30 = aeFpsRanges.any { it.upper == 30 } || aeFpsRanges.isEmpty()
    val supports60 = aeFpsRanges.any { it.lower <= 60 && it.upper == 60 }

    for (res in standardResolutions) {
      if (supports30) {
        val range30 = aeFpsRanges.firstOrNull { it.lower == 30 && it.upper == 30 } ?: Range(30, 30)
        result += VideoCombo(res, VideoFps.FPS_30, isHighSpeed = false, fpsRange = range30)
      }
      if (supports60 && res != VideoResolution.UHD_4K) {
        val range60 = aeFpsRanges.firstOrNull { it.lower == 60 && it.upper == 60 } ?: Range(60, 60)
        result += VideoCombo(res, VideoFps.FPS_60, isHighSpeed = false, fpsRange = range60)
      }
    }

    // High-speed 120fps discovery:
    // 1) Try CameraX Recorder.getHighSpeedVideoCapabilities
    // 2) ALSO directly inspect Camera2 SCALER_STREAM_CONFIGURATION_MAP.highSpeedVideoSizes
    //    because several MediaTek / Nothing OS builds expose 1080p120 there even when CameraX
    //    returns null/empty from getHighSpeedVideoCapabilities.
    val streamMap = chars?.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
    val hsSizes = runCatching { streamMap?.highSpeedVideoSizes.orEmpty() }.getOrDefault(emptyArray())

    val hsCaps = runCatching { Recorder.getHighSpeedVideoCapabilities(cameraInfo) }.getOrNull()
    val candidateHsResolutions = buildSet {
      hsCaps?.getSupportedQualities(DynamicRange.SDR)?.mapNotNullTo(this) { VideoResolution.fromQuality(it) }
      hsSizes.forEach { sz ->
        when {
          sz.width == 1920 && sz.height == 1080 -> add(VideoResolution.FHD_1080P)
          sz.width == 1280 && sz.height == 720 -> add(VideoResolution.HD_720P)
        }
      }
    }

    for (res in candidateHsResolutions) {
      val targetW = if (res == VideoResolution.FHD_1080P) 1920 else 1280
      val targetH = if (res == VideoResolution.FHD_1080P) 1080 else 720
      val matchingSize = hsSizes.firstOrNull { it.width == targetW && it.height == targetH }
      val hsRanges = if (matchingSize != null) {
        runCatching { streamMap?.getHighSpeedVideoFpsRangesFor(matchingSize).orEmpty() }.getOrDefault(emptyArray())
      } else emptyArray()
      val range120 = hsRanges.firstOrNull { it.upper == 120 && it.lower == 120 }
        ?: hsRanges.firstOrNull { it.upper == 120 }
        ?: aeFpsRanges.firstOrNull { it.upper == 120 }

      if (range120 != null && result.none { it.resolution == res && it.fps == VideoFps.FPS_120 }) {
        result += VideoCombo(res, VideoFps.FPS_120, isHighSpeed = true, fpsRange = range120)
      }
    }

    return result
  }

  @OptIn(ExperimentalCamera2Interop::class)
  private fun buildSelector(targetCameraId: String?, preferFront: Boolean): CameraSelector {
    if (targetCameraId != null) {
      return CameraSelector.Builder()
        .addCameraFilter { cameraInfos ->
          val exact = cameraInfos.filter { info ->
            runCatching { Camera2CameraInfo.from(info).cameraId == targetCameraId }.getOrDefault(false)
          }
          exact.ifEmpty { cameraInfos }
        }
        .build()
    }
    return if (preferFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
  }
}
