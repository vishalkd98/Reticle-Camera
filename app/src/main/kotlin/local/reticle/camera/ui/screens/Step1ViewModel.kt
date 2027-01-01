package local.reticle.camera.ui.screens

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import local.reticle.camera.camera.CameraCapabilityProbe
import local.reticle.camera.camera.CameraPreset
import local.reticle.camera.camera.CameraProbeReport
import local.reticle.camera.camera.CubeLut
import local.reticle.camera.camera.CubeLutRepository
import local.reticle.camera.camera.JpegQualityOption
import local.reticle.camera.camera.LensOption
import local.reticle.camera.camera.PhotoAspectRatio
import local.reticle.camera.camera.PresetRepository
import local.reticle.camera.camera.ProSettings
import local.reticle.camera.camera.RecordingPhase
import local.reticle.camera.camera.ReticleCameraController
import local.reticle.camera.camera.SavedLutEntry
import local.reticle.camera.camera.VideoBitrateEstimator
import local.reticle.camera.camera.VideoCodecOption
import local.reticle.camera.camera.VideoCombo
import local.reticle.camera.camera.VideoFps
import local.reticle.camera.camera.VideoQualityPreset
import local.reticle.camera.camera.VideoResolution
import local.reticle.camera.camera.WatermarkSettings
import local.reticle.camera.camera.WbPreset
import local.reticle.camera.camera.gl.ReticleSurfaceProcessor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Step1UiState(
  val hasCameraPermission: Boolean = false,
  val hasAudioPermission: Boolean = false,
  val showProbeScreen: Boolean = false,
  val showSettingsSheet: Boolean = false,
  val showVideoConfigSheet: Boolean = false,
  val showPhotoQualitySheet: Boolean = false,
  val showPresetsSheet: Boolean = false,
  val isProbing: Boolean = false,
  val probeReport: CameraProbeReport? = null,
  val lensOptions: List<LensOption> = emptyList(),
  val selectedLensIndex: Int = 0,
  val preferFrontFallback: Boolean = false,
  val cameraMode: CameraMode = CameraMode.PHOTO,
  val flashSetting: FlashSetting = FlashSetting.OFF,
  val timerSetting: TimerSetting = TimerSetting.OFF,
  val countdownRemaining: Int = 0,
  // Aspect ratio & photo quality
  val aspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_4_3,
  val isHighRes50MpSelected: Boolean = false,
  val jpegQuality: JpegQualityOption = JpegQualityOption.HIGH,
  // Pro mode controls
  val proSettings: ProSettings = ProSettings(),
  val activeProTab: String = "ISO",
  // Live Effects & .cube LUT state
  val effectsStripOpen: Boolean = false,
  val selectedEffectId: String = "none",
  val selectedEffectLabel: String = "OFF",
  val effectStrength: Float = 1.0f,
  val savedLuts: List<SavedLutEntry> = emptyList(),
  val activeLut: CubeLut? = null,
  // Presets & watermark
  val presets: List<CameraPreset> = emptyList(),
  val activePresetId: String? = null,
  val watermark: WatermarkSettings = WatermarkSettings(),
  // Viewfinder guides & haptics
  val showGrid: Boolean = true,
  val showLevel: Boolean = true,
  val hapticsEnabled: Boolean = true,
  // Video recording state
  val selectedVideoCombo: VideoCombo? = null,
  val videoQualityPreset: VideoQualityPreset = VideoQualityPreset.HIGH,
  val selectedVideoCodec: VideoCodecOption = VideoCodecOption.H264,
  val hasHevcEncoder: Boolean = VideoBitrateEstimator.hasHardwareHevcEncoder(),
  val stabilizationEnabled: Boolean = true,
  val audioEnabled: Boolean = true,
  val isCapturing: Boolean = false,
  val shutterFlashToken: Int = 0,
  val lastPhotoUri: Uri? = null,
  val lastPhotoThumb: Bitmap? = null,
  val statusMessage: String? = null,
) {
  val selectedLens: LensOption?
    get() = lensOptions.getOrNull(selectedLensIndex)

  val hasActiveEffect: Boolean
    get() = selectedEffectId != "none"

  val resolutionBadge: String
    get() = when (cameraMode) {
      CameraMode.VIDEO -> selectedVideoCombo?.badge ?: "1080·30"
      CameraMode.PHOTO -> aspectRatio.label
      CameraMode.PRO -> "${aspectRatio.label}·M"
    }
}

class Step1ViewModel : ViewModel() {

  val cameraController = ReticleCameraController()

  private val _uiState = MutableStateFlow(Step1UiState())
  val uiState: StateFlow<Step1UiState> = _uiState.asStateFlow()

  private var probeStarted = false
  private var assetsLoaded = false
  private var countdownJob: Job? = null
  private var statusJob: Job? = null

  override fun onCleared() {
    cameraController.release()
    super.onCleared()
  }

  fun onPermissionChanged(context: Context, cameraGranted: Boolean, audioGranted: Boolean) {
    _uiState.update { it.copy(hasCameraPermission = cameraGranted, hasAudioPermission = audioGranted) }
    if (!assetsLoaded) {
      assetsLoaded = true
      refreshSavedLuts(context.applicationContext)
      val savedPresets = PresetRepository.loadAll(context.applicationContext)
      _uiState.update { it.copy(presets = savedPresets) }
    }
    if (cameraGranted) {
      if (!probeStarted) {
        probeStarted = true
        runProbe(context.applicationContext)
      }
      loadLatestReticleMedia(context.applicationContext)
    }
  }

  fun onAudioPermissionResult(granted: Boolean, appContext: Context, startVideoAfter: Boolean) {
    _uiState.update {
      it.copy(
        hasAudioPermission = granted,
        audioEnabled = if (granted) it.audioEnabled else false,
      )
    }
    if (!granted && startVideoAfter) {
      showStatus("MIC DENIED · RECORDING SILENT")
    }
    if (startVideoAfter) {
      beginVideoRecording(appContext, withAudio = granted && _uiState.value.audioEnabled)
    }
  }

  fun runProbe(appContext: Context) {
    if (_uiState.value.isProbing) return
    _uiState.update { it.copy(isProbing = true) }
    viewModelScope.launch {
      val report = runCatching { CameraCapabilityProbe.runProbe(appContext) }.getOrNull()
      if (report != null) {
        val options = CameraCapabilityProbe.deriveLensOptions(report)
        val defaultIdx = options.indexOfFirst { !it.isFront && it.cameraId == report.summary.rearMainCameraId }
          .takeIf { it >= 0 } ?: 0
        _uiState.update {
          it.copy(
            isProbing = false,
            probeReport = report,
            lensOptions = options,
            selectedLensIndex = defaultIdx,
          )
        }
      } else {
        _uiState.update { it.copy(isProbing = false, statusMessage = "PROBE FAILED") }
      }
    }
  }

  fun syncActiveVideoCombo(supported: List<VideoCombo>) {
    if (supported.isEmpty()) return
    val current = _uiState.value.selectedVideoCombo
    if (current != null && supported.any { it.key == current.key }) return
    val preferred = supported.firstOrNull { it.resolution == VideoResolution.FHD_1080P && it.fps == VideoFps.FPS_30 }
      ?: supported.first()
    _uiState.update { it.copy(selectedVideoCombo = preferred) }
  }

  fun setCameraMode(mode: CameraMode) {
    if (cameraController.recordingPhase.value != RecordingPhase.IDLE) {
      cameraController.stopRecording()
    }
    if (_uiState.value.countdownRemaining > 0) cancelCountdown()
    _uiState.update { state ->
      val adjustedFlash = if (mode == CameraMode.VIDEO && state.flashSetting != FlashSetting.TORCH) {
        FlashSetting.OFF
      } else state.flashSetting
      state.copy(
        cameraMode = mode,
        flashSetting = adjustedFlash,
        showVideoConfigSheet = false,
        showPhotoQualitySheet = false,
        showPresetsSheet = false,
      )
    }
    cameraController.applyProSettings(_uiState.value.proSettings, isProMode = mode == CameraMode.PRO)
  }

  fun cycleFlash(appContext: Context) {
    val state = _uiState.value
    val next = state.flashSetting.next(isVideoMode = state.cameraMode == CameraMode.VIDEO)
    _uiState.update { it.copy(flashSetting = next) }
    cameraController.setTorchEnabled(
      appContext = appContext,
      enabled = next.usesTorch,
      flashModeAfterDisable = next.cameraXMode,
    ) { ok, err ->
      if (next.usesTorch) {
        showStatus(if (ok) "TORCH · ON" else "TORCH ERR · ${err ?: "BLOCKED"}")
      } else {
        showStatus("FLASH · ${next.label}")
      }
    }
  }

  fun cycleTimer() {
    if (_uiState.value.countdownRemaining > 0) cancelCountdown()
    val next = _uiState.value.timerSetting.next()
    _uiState.update { it.copy(timerSetting = next) }
    showStatus("TIMER · ${next.label}")
  }

  fun cycleAspectRatio() {
    val next = _uiState.value.aspectRatio.next()
    _uiState.update { it.copy(aspectRatio = next, activePresetId = null) }
    showStatus("RATIO · ${next.label}")
  }

  fun setAspectRatio(ratio: PhotoAspectRatio) {
    _uiState.update { it.copy(aspectRatio = ratio, activePresetId = null) }
    showStatus("RATIO · ${ratio.label}")
  }

  // --- ZOOM (0.6x / 1x / 2x / pinch) ---
  fun onZoomShortcut(target: Float) {
    val state = _uiState.value
    val options = state.lensOptions
    val caps = cameraController.proCapabilities.value
    val currentLens = state.selectedLens

    if (target < 0.8f) {
      // If logical multi-cam exposes <0.85x zoom directly, just zoom!
      if (caps.hasLogicalUltrawide && currentLens?.isFront != true) {
        cameraController.setZoomRatio(target.coerceAtLeast(caps.zoomMin))
        return
      }
      // Otherwise switch to separate ultrawide camera ID if exposed.
      val uwIdx = options.indexOfFirst { !it.isFront && it.label == "0.6x" }
      if (uwIdx >= 0) {
        _uiState.update { it.copy(selectedLensIndex = uwIdx) }
      }
      return
    }

    // For 1x / 2x: if currently on a separate ultrawide ID, switch back to rear main first.
    if (currentLens?.isFront != true && currentLens?.label == "0.6x") {
      val mainId = state.probeReport?.summary?.rearMainCameraId
      val mainIdx = options.indexOfFirst { !it.isFront && it.cameraId == mainId }
      if (mainIdx >= 0) {
        _uiState.update { it.copy(selectedLensIndex = mainIdx) }
      }
    }
    cameraController.setZoomRatio(target)
  }

  fun setExposureIndex(index: Int) {
    cameraController.setExposureIndex(index)
  }

  // --- PRO MODE CONTROLS ---
  fun setActiveProTab(tab: String) {
    _uiState.update { it.copy(activeProTab = tab) }
  }

  fun setProIso(iso: Int?) {
    val next = _uiState.value.proSettings.copy(iso = iso)
    _uiState.update { it.copy(proSettings = next, activePresetId = null) }
    cameraController.applyProSettings(next, isProMode = _uiState.value.cameraMode == CameraMode.PRO)
  }

  fun setProShutter(ns: Long?) {
    val next = _uiState.value.proSettings.copy(shutterNs = ns)
    _uiState.update { it.copy(proSettings = next, activePresetId = null) }
    cameraController.applyProSettings(next, isProMode = _uiState.value.cameraMode == CameraMode.PRO)
  }

  fun setProWb(preset: WbPreset) {
    val next = _uiState.value.proSettings.copy(wbPreset = preset)
    _uiState.update { it.copy(proSettings = next, activePresetId = null) }
    cameraController.applyProSettings(next, isProMode = _uiState.value.cameraMode == CameraMode.PRO)
    showStatus("WB · ${preset.label}")
  }

  fun setProFocus(distance: Float?) {
    val next = _uiState.value.proSettings.copy(focusDistance = distance)
    _uiState.update { it.copy(proSettings = next, activePresetId = null) }
    cameraController.applyProSettings(next, isProMode = _uiState.value.cameraMode == CameraMode.PRO)
  }

  fun resetProSettings() {
    val next = ProSettings()
    _uiState.update { it.copy(proSettings = next, activePresetId = null) }
    cameraController.applyProSettings(next, isProMode = _uiState.value.cameraMode == CameraMode.PRO)
    showStatus("PRO · RESET TO AUTO")
  }

  // --- SHEETS ---
  fun onResolutionPillClick() {
    if (_uiState.value.cameraMode == CameraMode.VIDEO) {
      _uiState.update { it.copy(showVideoConfigSheet = true) }
    } else {
      _uiState.update { it.copy(showPhotoQualitySheet = true) }
    }
  }

  fun onMegapixelPillClick() {
    _uiState.update { it.copy(showPhotoQualitySheet = true) }
  }

  fun closePhotoQuality() {
    _uiState.update { it.copy(showPhotoQualitySheet = false) }
  }

  fun setUse50Mp(enable: Boolean) {
    val cap = cameraController.highResCapability.value
    if (enable && cap?.supports50Mp != true) {
      showStatus("50MP NOT EXPOSED BY PHONE")
      return
    }
    _uiState.update { it.copy(isHighRes50MpSelected = enable) }
    showStatus(if (enable) "50MP · FULL SENSOR" else "12MP · PIXEL-BINNED")
  }

  fun setJpegQuality(quality: JpegQualityOption) {
    _uiState.update { it.copy(jpegQuality = quality, activePresetId = null) }
    showStatus("JPEG · ${quality.label} (${quality.qualityValue}%)")
  }

  fun closeVideoConfig() {
    _uiState.update { it.copy(showVideoConfigSheet = false) }
  }

  fun selectVideoCombo(combo: VideoCombo) {
    _uiState.update { it.copy(selectedVideoCombo = combo) }
    showStatus("VIDEO · ${combo.badge}")
  }

  fun selectVideoQuality(preset: VideoQualityPreset) {
    _uiState.update { it.copy(videoQualityPreset = preset) }
    val combo = _uiState.value.selectedVideoCombo
    val mb = VideoBitrateEstimator.estimatedMbPerMin(
      combo?.resolution ?: VideoResolution.FHD_1080P,
      combo?.fps ?: VideoFps.FPS_30,
      preset,
      _uiState.value.audioEnabled,
    )
    showStatus("${preset.label} · ~$mb MB/MIN")
  }

  fun selectVideoCodec(codec: VideoCodecOption) {
    if (codec == VideoCodecOption.H265) {
      showStatus("H.265 · CAMERAX USES H.264")
      return
    }
    _uiState.update { it.copy(selectedVideoCodec = codec) }
  }

  fun toggleStabilization() {
    val next = !_uiState.value.stabilizationEnabled
    _uiState.update { it.copy(stabilizationEnabled = next) }
    showStatus("STABILIZATION · ${if (next) "ON" else "OFF"}")
  }

  fun toggleAudio() {
    val next = !_uiState.value.audioEnabled
    _uiState.update { it.copy(audioEnabled = next) }
    if (cameraController.recordingPhase.value != RecordingPhase.IDLE) {
      cameraController.setMuted(!next)
    }
    showStatus("AUDIO · ${if (next) "ON" else "OFF"}")
  }

  // --- LIVE EFFECTS & .CUBE LUTs ---
  fun toggleEffectsStrip() {
    _uiState.update { it.copy(effectsStripOpen = !it.effectsStripOpen) }
  }

  fun selectBuiltInEffect(effect: EffectOption) {
    val strength = _uiState.value.effectStrength
    _uiState.update {
      it.copy(
        selectedEffectId = effect.id,
        selectedEffectLabel = effect.label,
        activeLut = null,
        activePresetId = null,
      )
    }
    cameraController.updateEffect(effect.id, effect.glMode, strength, null)
    showStatus(if (effect == EffectOption.NONE) "EFFECT · OFF" else "${effect.label} · ${(strength * 100).toInt()}%")
  }

  fun selectSavedLut(entry: SavedLutEntry) {
    viewModelScope.launch {
      val result = CubeLutRepository.loadLut(entry)
      result.onSuccess { lut ->
        val strength = _uiState.value.effectStrength
        _uiState.update {
          it.copy(
            selectedEffectId = lut.id,
            selectedEffectLabel = lut.name,
            activeLut = lut,
            activePresetId = null,
          )
        }
        cameraController.updateEffect(lut.id, ReticleSurfaceProcessor.MODE_LUT, strength, lut)
        showStatus("LUT · ${lut.name} (${lut.size}³)")
      }.onFailure { err ->
        showStatus("LUT ERR · ${(err.message ?: "INVALID").take(20).uppercase()}")
      }
    }
  }

  fun importCubeLut(appContext: Context, uri: Uri) {
    val displayName = queryDisplayName(appContext, uri)
    viewModelScope.launch {
      val result = CubeLutRepository.importFromUri(appContext, uri, displayName)
      result.onSuccess { lut ->
        refreshSavedLuts(appContext)
        val strength = _uiState.value.effectStrength
        _uiState.update {
          it.copy(
            selectedEffectId = lut.id,
            selectedEffectLabel = lut.name,
            activeLut = lut,
            effectsStripOpen = true,
            activePresetId = null,
          )
        }
        cameraController.updateEffect(lut.id, ReticleSurfaceProcessor.MODE_LUT, strength, lut)
        showStatus("IMPORTED · ${lut.name} (${lut.size}³)")
      }.onFailure { err ->
        showStatus("BAD .CUBE · ${(err.message ?: "ERROR").take(22).uppercase()}")
      }
    }
  }

  fun updateEffectStrength(value: Float) {
    val clamped = value.coerceIn(0f, 1f)
    val state = _uiState.value
    _uiState.update { it.copy(effectStrength = clamped, activePresetId = null) }
    val glMode = if (state.selectedEffectId.startsWith("lut_")) {
      ReticleSurfaceProcessor.MODE_LUT
    } else {
      EffectOption.entries.firstOrNull { it.id == state.selectedEffectId }?.glMode ?: ReticleSurfaceProcessor.MODE_NONE
    }
    cameraController.updateEffect(state.selectedEffectId, glMode, clamped, state.activeLut)
  }

  // --- PRESETS (save, one-tap switch, delete, export/import) ---
  fun openPresets() {
    _uiState.update { it.copy(showPresetsSheet = true, showSettingsSheet = false) }
  }

  fun closePresets() {
    _uiState.update { it.copy(showPresetsSheet = false) }
  }

  fun saveCurrentAsPreset(appContext: Context, rawName: String) {
    val name = rawName.trim().uppercase(Locale.US).take(16).ifBlank { "LOOK ${_uiState.value.presets.size + 1}" }
    val s = _uiState.value
    val preset = CameraPreset(
      name = name,
      effectId = s.selectedEffectId,
      effectStrength = s.effectStrength,
      aspectRatio = s.aspectRatio,
      evIndex = cameraController.exposureIndex.value,
      iso = s.proSettings.iso,
      shutterNs = s.proSettings.shutterNs,
      wbName = s.proSettings.wbPreset.name,
      focusDistance = s.proSettings.focusDistance,
      watermarkEnabled = s.watermark.enabled,
      watermarkText = s.watermark.text,
      watermarkDate = s.watermark.includeDate,
      jpegQualityName = s.jpegQuality.name,
    )
    val updated = s.presets + preset
    PresetRepository.saveAll(appContext, updated)
    _uiState.update { it.copy(presets = updated, activePresetId = preset.id) }
    showStatus("SAVED · $name")
  }

  fun applyPreset(appContext: Context, preset: CameraPreset) {
    val wb = runCatching { WbPreset.valueOf(preset.wbName) }.getOrDefault(WbPreset.AUTO)
    val jq = runCatching { JpegQualityOption.valueOf(preset.jpegQualityName) }.getOrDefault(JpegQualityOption.HIGH)
    val pro = ProSettings(
      iso = preset.iso,
      shutterNs = preset.shutterNs,
      wbPreset = wb,
      focusDistance = preset.focusDistance,
    )
    val wm = WatermarkSettings(
      enabled = preset.watermarkEnabled,
      text = preset.watermarkText,
      includeDate = preset.watermarkDate,
    )

    _uiState.update {
      it.copy(
        aspectRatio = preset.aspectRatio,
        jpegQuality = jq,
        proSettings = pro,
        watermark = wm,
        effectStrength = preset.effectStrength,
        activePresetId = preset.id,
      )
    }
    cameraController.setExposureIndex(preset.evIndex)
    cameraController.applyProSettings(pro, isProMode = _uiState.value.cameraMode == CameraMode.PRO)

    if (preset.effectId.startsWith("lut_")) {
      val entry = _uiState.value.savedLuts.firstOrNull { it.id == preset.effectId }
      if (entry != null) {
        viewModelScope.launch {
          CubeLutRepository.loadLut(entry).onSuccess { lut ->
            _uiState.update { it.copy(selectedEffectId = lut.id, selectedEffectLabel = lut.name, activeLut = lut) }
            cameraController.updateEffect(lut.id, ReticleSurfaceProcessor.MODE_LUT, preset.effectStrength, lut)
          }
        }
      } else {
        cameraController.updateEffect("none", ReticleSurfaceProcessor.MODE_NONE, preset.effectStrength, null)
        _uiState.update { it.copy(selectedEffectId = "none", selectedEffectLabel = "OFF", activeLut = null) }
      }
    } else {
      val fx = EffectOption.entries.firstOrNull { it.id == preset.effectId } ?: EffectOption.NONE
      _uiState.update { it.copy(selectedEffectId = fx.id, selectedEffectLabel = fx.label, activeLut = null) }
      cameraController.updateEffect(fx.id, fx.glMode, preset.effectStrength, null)
    }
    showStatus("PRESET · ${preset.name}")
  }

  fun deletePreset(appContext: Context, presetId: String) {
    val updated = _uiState.value.presets.filterNot { it.id == presetId }
    PresetRepository.saveAll(appContext, updated)
    _uiState.update {
      it.copy(
        presets = updated,
        activePresetId = if (it.activePresetId == presetId) null else it.activePresetId,
      )
    }
    showStatus("PRESET DELETED")
  }

  fun exportPresets(appContext: Context, uri: Uri) {
    val list = _uiState.value.presets
    if (list.isEmpty()) {
      showStatus("NO PRESETS TO EXPORT")
      return
    }
    viewModelScope.launch {
      PresetRepository.exportToUri(appContext, uri, list)
        .onSuccess { count -> showStatus("EXPORTED $count PRESETS") }
        .onFailure { showStatus("EXPORT FAILED") }
    }
  }

  fun importPresets(appContext: Context, uri: Uri) {
    viewModelScope.launch {
      PresetRepository.importFromUri(appContext, uri)
        .onSuccess { imported ->
          val merged = _uiState.value.presets + imported
          PresetRepository.saveAll(appContext, merged)
          _uiState.update { it.copy(presets = merged) }
          showStatus("IMPORTED ${imported.size} PRESETS")
        }
        .onFailure { showStatus("INVALID PRESET FILE") }
    }
  }

  // --- WATERMARK ---
  fun toggleWatermark() {
    val next = _uiState.value.watermark.copy(enabled = !_uiState.value.watermark.enabled)
    _uiState.update { it.copy(watermark = next) }
  }

  fun toggleWatermarkDate() {
    val next = _uiState.value.watermark.copy(includeDate = !_uiState.value.watermark.includeDate)
    _uiState.update { it.copy(watermark = next) }
  }

  fun updateWatermarkText(text: String) {
    val next = _uiState.value.watermark.copy(text = text.take(36))
    _uiState.update { it.copy(watermark = next) }
  }

  // --- GUIDES & HAPTICS ---
  fun toggleGrid() {
    _uiState.update { it.copy(showGrid = !it.showGrid) }
  }

  fun toggleLevel() {
    _uiState.update { it.copy(showLevel = !it.showLevel) }
  }

  fun toggleHaptics() {
    _uiState.update { it.copy(hapticsEnabled = !it.hapticsEnabled) }
  }

  fun openSettings() {
    _uiState.update { it.copy(showSettingsSheet = true) }
  }

  fun closeSettings() {
    _uiState.update { it.copy(showSettingsSheet = false) }
  }

  fun selectLens(index: Int) {
    if (cameraController.recordingPhase.value != RecordingPhase.IDLE) return
    val options = _uiState.value.lensOptions
    if (index in options.indices) {
      _uiState.update { it.copy(selectedLensIndex = index) }
    }
  }

  fun toggleFrontRear() {
    if (cameraController.recordingPhase.value != RecordingPhase.IDLE) return
    if (_uiState.value.countdownRemaining > 0) cancelCountdown()
    val state = _uiState.value
    val options = state.lensOptions
    if (options.isEmpty()) {
      _uiState.update { it.copy(preferFrontFallback = !it.preferFrontFallback) }
      return
    }
    val current = state.selectedLens
    val targetFront = !(current?.isFront ?: false)
    val nextIdx = if (targetFront) {
      options.indexOfFirst { it.isFront }
    } else {
      val mainId = state.probeReport?.summary?.rearMainCameraId
      options.indexOfFirst { !it.isFront && it.cameraId == mainId }
        .takeIf { it >= 0 } ?: options.indexOfFirst { !it.isFront }
    }
    if (nextIdx >= 0) {
      _uiState.update { it.copy(selectedLensIndex = nextIdx) }
    }
  }

  fun openProbe() {
    _uiState.update {
      it.copy(
        showSettingsSheet = false,
        showVideoConfigSheet = false,
        showPhotoQualitySheet = false,
        showPresetsSheet = false,
        showProbeScreen = true,
      )
    }
  }

  fun closeProbe() {
    _uiState.update { it.copy(showProbeScreen = false) }
  }

  fun onShutterPressed(
    appContext: Context,
    onNeedAudioPermission: () -> Unit,
    onCountdownTick: (finalTick: Boolean) -> Unit,
    onTriggerCaptureHaptic: () -> Unit,
  ) {
    val state = _uiState.value
    if (state.cameraMode == CameraMode.VIDEO) {
      val phase = cameraController.recordingPhase.value
      if (phase != RecordingPhase.IDLE) {
        onTriggerCaptureHaptic()
        cameraController.stopRecording()
        return
      }
      if (state.audioEnabled && !state.hasAudioPermission) {
        onNeedAudioPermission()
        return
      }
      onTriggerCaptureHaptic()
      beginVideoRecording(appContext, withAudio = state.audioEnabled && state.hasAudioPermission)
      return
    }

    if (state.isCapturing) return
    if (state.countdownRemaining > 0) {
      cancelCountdown()
      showStatus("TIMER CANCELLED")
      return
    }

    val delaySeconds = state.timerSetting.seconds
    if (delaySeconds > 0) {
      countdownJob?.cancel()
      countdownJob = viewModelScope.launch {
        for (remaining in delaySeconds downTo 1) {
          _uiState.update { it.copy(countdownRemaining = remaining) }
          onCountdownTick(remaining == 1)
          delay(1000L)
        }
        _uiState.update { it.copy(countdownRemaining = 0) }
        onTriggerCaptureHaptic()
        capturePhotoInternal(appContext)
      }
    } else {
      onTriggerCaptureHaptic()
      capturePhotoInternal(appContext)
    }
  }

  fun togglePauseResume() {
    when (cameraController.recordingPhase.value) {
      RecordingPhase.RECORDING -> {
        cameraController.pauseRecording()
        showStatus("RECORDING PAUSED")
      }
      RecordingPhase.PAUSED -> {
        cameraController.resumeRecording()
        showStatus("RECORDING RESUMED")
      }
      RecordingPhase.IDLE -> Unit
    }
  }

  fun captureSnapshotDuringVideo(appContext: Context, onHaptic: () -> Unit) {
    if (_uiState.value.isCapturing) return
    onHaptic()
    capturePhotoInternal(appContext)
  }

  private fun beginVideoRecording(appContext: Context, withAudio: Boolean) {
    cameraController.startRecording(
      appContext = appContext,
      withAudio = withAudio,
      onStarted = { showStatus("REC STARTED") },
      onFinalized = { uri, err ->
        if (err != null) {
          showStatus("REC ERR · ${err.take(24).uppercase()}")
        } else if (uri != null) {
          _uiState.update { it.copy(lastPhotoUri = uri) }
          showStatus("VIDEO SAVED · DCIM/RETICLE")
        }
      },
    )
  }

  private fun cancelCountdown() {
    countdownJob?.cancel()
    countdownJob = null
    _uiState.update { it.copy(countdownRemaining = 0) }
  }

  private fun capturePhotoInternal(appContext: Context) {
    if (_uiState.value.isCapturing) return
    _uiState.update {
      it.copy(isCapturing = true, shutterFlashToken = it.shutterFlashToken + 1)
    }
    val state = _uiState.value
    cameraController.capturePhoto(
      appContext = appContext,
      jpegQuality = state.jpegQuality,
      aspectRatio = state.aspectRatio,
      watermark = state.watermark,
      onSaved = { uri ->
        _uiState.update { it.copy(isCapturing = false, lastPhotoUri = uri) }
        showStatus("SAVED · DCIM/RETICLE")
        viewModelScope.launch {
          val thumb = decodeThumbnail(appContext, uri)
          if (thumb != null) _uiState.update { it.copy(lastPhotoThumb = thumb) }
        }
      },
      onError = { msg ->
        _uiState.update { it.copy(isCapturing = false) }
        showStatus("ERR · ${msg.take(28).uppercase()}")
      },
    )
  }

  private fun refreshSavedLuts(appContext: Context) {
    _uiState.update { it.copy(savedLuts = CubeLutRepository.listSavedLuts(appContext)) }
  }

  private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
      if (c.moveToFirst()) c.getString(0) else null
    }
  }.getOrNull()

  fun saveProbeReportToDownloads(appContext: Context) {
    val report = _uiState.value.probeReport ?: return
    viewModelScope.launch(Dispatchers.IO) {
      val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
      val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "reticle-camera2-probe-$stamp.txt")
        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/Reticle")
      }
      val uri = appContext.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
      if (uri != null) {
        val ok = runCatching {
          appContext.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(report.toTextReport().toByteArray(Charsets.UTF_8))
          } != null
        }.getOrDefault(false)
        showStatus(if (ok) "SAVED · DOWNLOAD/RETICLE" else "SAVE FAILED")
      } else {
        showStatus("SAVE FAILED")
      }
    }
  }

  fun notifyCopied() {
    showStatus("REPORT COPIED")
  }

  private fun showStatus(msg: String) {
    statusJob?.cancel()
    _uiState.update { it.copy(statusMessage = msg) }
    statusJob = viewModelScope.launch {
      delay(2200)
      _uiState.update { current ->
        if (current.statusMessage == msg) current.copy(statusMessage = null) else current
      }
    }
  }

  private fun loadLatestReticleMedia(appContext: Context) {
    viewModelScope.launch(Dispatchers.IO) {
      val projection = arrayOf(MediaStore.Images.Media._ID)
      val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
      val args = arrayOf("DCIM/Reticle%")
      val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"
      val uri = runCatching {
        appContext.contentResolver.query(
          MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
          projection,
          selection,
          args,
          sort,
        )?.use { cursor ->
          if (cursor.moveToFirst()) {
            ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cursor.getLong(0))
          } else null
        }
      }.getOrNull()

      if (uri != null) {
        val thumb = decodeThumbnail(appContext, uri)
        _uiState.update { it.copy(lastPhotoUri = uri, lastPhotoThumb = thumb) }
      }
    }
  }

  private suspend fun decodeThumbnail(appContext: Context, uri: Uri): Bitmap? =
    withContext(Dispatchers.IO) {
      runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use {
          BitmapFactory.decodeStream(it, null, bounds)
        }
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        val sample = generateSequence(1) { it * 2 }.first { maxDim / it <= 240 }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        appContext.contentResolver.openInputStream(uri)?.use {
          BitmapFactory.decodeStream(it, null, opts)
        }
      }.getOrNull()
    }
}
