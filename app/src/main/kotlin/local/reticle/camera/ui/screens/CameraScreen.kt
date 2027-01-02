package local.reticle.camera.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.viewfinder.core.FocusState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import local.reticle.camera.camera.BindConfig
import local.reticle.camera.camera.PhotoAspectRatio
import local.reticle.camera.camera.RecordingPhase
import local.reticle.camera.camera.SavedLutEntry
import local.reticle.camera.ui.components.DotMatrixText
import local.reticle.camera.ui.components.EffectsRingsIcon
import local.reticle.camera.ui.components.FlashIcon
import local.reticle.camera.ui.components.FlipArrowsIcon
import local.reticle.camera.ui.components.MicToggleIcon
import local.reticle.camera.ui.components.PauseBarsIcon
import local.reticle.camera.ui.components.PlayTriangleIcon
import local.reticle.camera.ui.components.ReticleHaptics
import local.reticle.camera.ui.components.SettingsSliderIcon
import local.reticle.camera.ui.components.SnapshotIcon
import local.reticle.camera.ui.components.TimerIcon
import local.reticle.camera.ui.components.rememberHorizonRollDegrees
import local.reticle.camera.ui.components.rememberIconRotationDegrees
import local.reticle.camera.ui.theme.ReticleColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
  viewModel: Step1ViewModel,
  onRequestCameraPermission: () -> Unit,
  onRequestAudioPermission: () -> Unit,
  onImportCubeLut: () -> Unit,
  onExportPresets: () -> Unit,
  onImportPresets: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val surfaceRequest by viewModel.cameraController.surfaceRequest.collectAsStateWithLifecycle()
  val hasFlashUnit by viewModel.cameraController.hasFlashUnit.collectAsStateWithLifecycle()
  val isTorchOn by viewModel.cameraController.isTorchOn.collectAsStateWithLifecycle()
  val zoomRatio by viewModel.cameraController.zoomRatio.collectAsStateWithLifecycle()
  val evIndex by viewModel.cameraController.exposureIndex.collectAsStateWithLifecycle()
  val proCaps by viewModel.cameraController.proCapabilities.collectAsStateWithLifecycle()
  val highResCap by viewModel.cameraController.highResCapability.collectAsStateWithLifecycle()
  val supportedCombos by viewModel.cameraController.supportedVideoCombos.collectAsStateWithLifecycle()
  val stabSupported by viewModel.cameraController.isStabilizationSupported.collectAsStateWithLifecycle()
  val canTakeSnapshot by viewModel.cameraController.canTakeSnapshot.collectAsStateWithLifecycle()
  val recordingPhase by viewModel.cameraController.recordingPhase.collectAsStateWithLifecycle()
  val cameraError by viewModel.cameraController.errorMessage.collectAsStateWithLifecycle()

  val iconRotation by rememberIconRotationDegrees()
  val lifecycleOwner = LocalLifecycleOwner.current
  val context = LocalContext.current
  val view = LocalView.current

  if (!uiState.hasCameraPermission) {
    PermissionScreen(onRequestPermission = onRequestCameraPermission)
    return
  }

  val isVideoMode = uiState.cameraMode == CameraMode.VIDEO
  val isProMode = uiState.cameraMode == CameraMode.PRO
  val isRecordingOrPaused = recordingPhase != RecordingPhase.IDLE
  val targetCameraId = uiState.selectedLens?.cameraId
  val preferFront = uiState.selectedLens?.isFront ?: uiState.preferFrontFallback

  // Tap-to-focus ring + auto-hide EV bar state
  var focusOffset by remember { mutableStateOf<Offset?>(null) }
  var focusSuccess by remember { mutableStateOf<Boolean?>(null) }
  var showEvControl by remember { mutableStateOf(false) }

  LaunchedEffect(focusOffset, evIndex) {
    if (focusOffset != null) {
      delay(3600L)
      focusOffset = null
      showEvControl = false
    }
  }

  LaunchedEffect(supportedCombos) {
    viewModel.syncActiveVideoCombo(supportedCombos)
  }

  LaunchedEffect(
    lifecycleOwner,
    targetCameraId,
    preferFront,
    isVideoMode,
    uiState.selectedVideoCombo?.key,
    uiState.videoQualityPreset,
    uiState.stabilizationEnabled,
    uiState.hasActiveEffect,
    uiState.isHighRes50MpSelected,
    uiState.jpegQuality,
  ) {
    viewModel.cameraController.bind(
      appContext = context.applicationContext,
      lifecycleOwner = lifecycleOwner,
      config = BindConfig(
        targetCameraId = targetCameraId,
        preferFront = preferFront,
        isVideoMode = isVideoMode,
        isProMode = isProMode,
        videoCombo = uiState.selectedVideoCombo,
        videoQuality = uiState.videoQualityPreset,
        stabilizationEnabled = uiState.stabilizationEnabled,
        hasActiveEffect = uiState.hasActiveEffect,
        use50Mp = uiState.isHighRes50MpSelected,
        jpegQuality = uiState.jpegQuality,
        flashMode = uiState.flashSetting.cameraXMode,
        torchEnabled = uiState.flashSetting.usesTorch,
      ),
    )
  }

  val shutterBlink = remember { Animatable(0f) }
  LaunchedEffect(uiState.shutterFlashToken) {
    if (uiState.shutterFlashToken > 0) {
      shutterBlink.snapTo(0.75f)
      shutterBlink.animateTo(0f, animationSpec = tween(durationMillis = 170))
    }
  }

  val hasSeparateUltrawide = uiState.lensOptions.any { !it.isFront && it.label == "0.6x" }
  val canUltrawide = !preferFront && (proCaps.hasLogicalUltrawide || hasSeparateUltrawide)
  val isOnSeparateUw = uiState.selectedLens?.label == "0.6x"
  val displayZoom = if (isOnSeparateUw) 0.6f else zoomRatio

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(ReticleColors.Black),
  ) {
    // Full-screen edge-to-edge live viewfinder with built-in tap-to-focus & pinch-to-zoom!
    surfaceRequest?.let { request ->
      CameraXViewfinder(
        surfaceRequest = request,
        contentScale = ContentScale.Crop,
        isTapToFocusEnabled = true,
        isPinchToZoomEnabled = true,
        onTapToFocus = { tapOffset, focusState ->
          focusOffset = tapOffset
          showEvControl = proCaps.evRange != null && proCaps.evRange!!.upper > proCaps.evRange!!.lower
          focusSuccess = when (focusState) {
            FocusState.FOCUSED -> true
            FocusState.NOT_FOCUSED, FocusState.FAILED -> false
            else -> null
          }
          if (focusState == FocusState.STARTED) {
            ReticleHaptics.tick(view, uiState.hapticsEnabled)
          }
        },
        modifier = Modifier.fillMaxSize(),
      )
    }

    // Aspect ratio framing mask for WYSIWYG 1:1 / 4:3 framing in Photo/Pro modes
    if (!isVideoMode && uiState.aspectRatio != PhotoAspectRatio.RATIO_16_9) {
      AspectRatioFrameMask(
        aspectRatio = uiState.aspectRatio,
        modifier = Modifier.fillMaxSize(),
      )
    }

    // Rule-of-thirds overlay
    if (uiState.showGrid) {
      RuleOfThirdsGrid(modifier = Modifier.fillMaxSize())
    }

    // Live horizon level indicator (isolated sensor state so CameraScreen doesn't recompose)
    if (uiState.showLevel) {
      HorizonLevelOverlay(
        modifier = Modifier.align(Alignment.Center),
      )
    } else {
      CenterReticleMark(
        modifier = Modifier
          .size(34.dp)
          .align(Alignment.Center),
      )
    }

    // Tap-to-focus animated reticle ring
    focusOffset?.let { offset ->
      FocusReticleRing(
        offset = offset,
        focused = focusSuccess,
      )
    }

    // Top & bottom gradient scrims
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(140.dp)
        .align(Alignment.TopCenter)
        .background(
          Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)),
        ),
    )
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(380.dp)
        .align(Alignment.BottomCenter)
        .background(
          Brush.verticalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f), Color.Black.copy(alpha = 0.94f)),
          ),
        ),
    )

    if (shutterBlink.value > 0.01f) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(ReticleColors.Black.copy(alpha = shutterBlink.value)),
      )
    }

    // Countdown overlay
    AnimatedVisibility(
      visible = uiState.countdownRemaining > 0,
      enter = scaleIn(spring(stiffness = Spring.StiffnessMedium)) + fadeIn(tween(100)),
      exit = scaleOut(tween(120)) + fadeOut(tween(120)),
      modifier = Modifier.align(Alignment.Center),
    ) {
      Box(
        modifier = Modifier
          .size(120.dp)
          .clip(CircleShape)
          .background(Color.Black.copy(alpha = 0.55f))
          .border(1.5.dp, ReticleColors.White.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        AnimatedContent(
          targetState = uiState.countdownRemaining,
          transitionSpec = { (fadeIn(tween(90)) + scaleIn(initialScale = 1.25f)) togetherWith fadeOut(tween(90)) },
          label = "countdownDigit",
        ) { digit ->
          if (digit > 0) {
            DotMatrixText(
              text = digit.toString(),
              dotSize = 5.5.dp,
              dotSpacing = 2.dp,
              color = ReticleColors.White,
              modifier = Modifier.rotate(iconRotation),
            )
          }
        }
      }
    }

    cameraError?.let { err ->
      Box(
        modifier = Modifier
          .align(Alignment.Center)
          .padding(24.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(Color.Black.copy(alpha = 0.88f))
          .border(1.dp, ReticleColors.Red, RoundedCornerShape(14.dp))
          .padding(horizontal = 16.dp, vertical = 12.dp),
      ) {
        Text(
          text = err,
          color = ReticleColors.White,
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          textAlign = TextAlign.Center,
        )
      }
    }

    // --- TOP BAR ---
    if (isRecordingOrPaused) {
      RecordingTopBar(
        phase = recordingPhase,
        durationNanosFlow = viewModel.cameraController.recordingDurationNanos,
        bytesRecordedFlow = viewModel.cameraController.recordingBytes,
        audioEnabled = uiState.audioEnabled,
        hasFlashUnit = hasFlashUnit,
        torchOn = isTorchOn || uiState.flashSetting.usesTorch,
        iconRotation = iconRotation,
        onToggleMic = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.toggleAudio()
        },
        onToggleTorch = {
          if (hasFlashUnit) {
            ReticleHaptics.tick(view, uiState.hapticsEnabled)
            viewModel.cycleFlash(context.applicationContext)
          }
        },
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 12.dp, start = 16.dp, end = 16.dp),
      )
    } else {
      TopControlBar(
        uiState = uiState,
        hasFlashUnit = hasFlashUnit,
        isTorchOn = isTorchOn,
        can50Mp = highResCap?.supports50Mp == true,
        iconRotation = iconRotation,
        onFlashClick = {
          if (hasFlashUnit) {
            ReticleHaptics.tick(view, uiState.hapticsEnabled)
            viewModel.cycleFlash(context.applicationContext)
          }
        },
        onTimerClick = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.cycleTimer()
        },
        onResolutionClick = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.onResolutionPillClick()
        },
        onMegapixelClick = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.onMegapixelPillClick()
        },
        onSettingsClick = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.openSettings()
        },
        modifier = Modifier
          .align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(top = 10.dp, start = 14.dp, end = 14.dp),
      )
    }

    // Status pill
    AnimatedVisibility(
      visible = uiState.statusMessage != null,
      enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.94f),
      exit = fadeOut(tween(220)),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = 66.dp),
    ) {
      Box(
        modifier = Modifier
          .clip(CircleShape)
          .background(Color.Black.copy(alpha = 0.80f))
          .border(1.dp, ReticleColors.HairlineStrong, CircleShape)
          .padding(horizontal = 14.dp, vertical = 7.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(5.dp)
              .clip(CircleShape)
              .background(ReticleColors.Red),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = uiState.statusMessage.orEmpty(),
            color = ReticleColors.White,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
          )
        }
      }
    }

    // Exposure (EV) slider (appears on tap-to-focus or when active in Photo/Video)
    val evRange = proCaps.evRange
    val showEvBar = !isProMode && evRange != null && evRange.upper > evRange.lower && (showEvControl || evIndex != 0)
    AnimatedVisibility(
      visible = showEvBar,
      enter = fadeIn(tween(160)),
      exit = fadeOut(tween(200)),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = 106.dp, start = 36.dp, end = 36.dp),
    ) {
      if (evRange != null) {
        val evVal = evIndex * proCaps.evStep
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.62f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "EV",
            color = ReticleColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
          )
          Slider(
            value = evIndex.toFloat(),
            onValueChange = { viewModel.setExposureIndex(it.roundToInt()) },
            valueRange = evRange.lower.toFloat()..evRange.upper.toFloat(),
            modifier = Modifier
              .weight(1f)
              .padding(horizontal = 8.dp),
            colors = SliderDefaults.colors(
              thumbColor = ReticleColors.Red,
              activeTrackColor = ReticleColors.White,
              inactiveTrackColor = Color.White.copy(alpha = 0.25f),
            ),
          )
          Text(
            text = if (evVal >= 0f) "+%.1f".format(evVal) else "%.1f".format(evVal),
            color = ReticleColors.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            modifier = Modifier.width(36.dp),
            textAlign = TextAlign.End,
          )
        }
      }
    }

    // --- BOTTOM DECK ---
    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(bottom = 18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      if (!isRecordingOrPaused) {
        // Pro mode manual control bar (ISO / S / WB / MF — hides unsupported controls)
        AnimatedVisibility(
          visible = isProMode,
          enter = expandVertically(tween(180)) + fadeIn(tween(160)),
          exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
        ) {
          ProControlPanel(
            capabilities = proCaps,
            settings = uiState.proSettings,
            activeTab = uiState.activeProTab,
            onSelectTab = {
              ReticleHaptics.tick(view, uiState.hapticsEnabled)
              viewModel.setActiveProTab(it)
            },
            onSetIso = { viewModel.setProIso(it) },
            onSetShutter = { viewModel.setProShutter(it) },
            onSetWb = { viewModel.setProWb(it) },
            onSetFocus = { viewModel.setProFocus(it) },
            onReset = {
              ReticleHaptics.tick(view, uiState.hapticsEnabled)
              viewModel.resetProSettings()
            },
            modifier = Modifier.padding(bottom = 10.dp),
          )
        }

        // Quick row: Zoom (0.6x / 1x / 2x) · Stabilization (Video) · Presets · FX
        Row(
          horizontalArrangement = Arrangement.spacedBy(7.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (!preferFront) {
            ZoomButtonsPill(
              displayZoom = displayZoom,
              showUltrawide = canUltrawide,
              show2x = proCaps.supports2xZoom,
              iconRotation = iconRotation,
              onSelectZoom = { z ->
                ReticleHaptics.tick(view, uiState.hapticsEnabled)
                viewModel.onZoomShortcut(z)
              },
            )
          }

          if (isVideoMode && stabSupported && uiState.selectedVideoCombo?.isHighSpeed != true) {
            SmallChipPill(
              label = if (uiState.stabilizationEnabled) "STAB" else "NO EIS",
              active = uiState.stabilizationEnabled,
              onClick = {
                ReticleHaptics.tick(view, uiState.hapticsEnabled)
                viewModel.toggleStabilization()
              },
            )
          }

          SmallChipPill(
            label = if (uiState.activePresetId != null) {
              uiState.presets.firstOrNull { it.id == uiState.activePresetId }?.name?.take(6) ?: "PRESET"
            } else "PRESET",
            active = uiState.activePresetId != null,
            onClick = {
              ReticleHaptics.tick(view, uiState.hapticsEnabled)
              viewModel.openPresets()
            },
          )

          Row(
            modifier = Modifier
              .clip(CircleShape)
              .background(
                if (uiState.effectsStripOpen) ReticleColors.White else Color.Black.copy(alpha = 0.56f),
              )
              .border(
                1.dp,
                if (uiState.effectsStripOpen) ReticleColors.White else ReticleColors.HairlineStrong,
                CircleShape,
              )
              .clickable {
                ReticleHaptics.tick(view, uiState.hapticsEnabled)
                viewModel.toggleEffectsStrip()
              }
              .padding(horizontal = 10.dp, vertical = 6.dp)
              .semantics { contentDescription = "Toggle effects strip" },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            EffectsRingsIcon(
              active = uiState.hasActiveEffect,
              size = 14.dp,
              tint = if (uiState.effectsStripOpen) ReticleColors.Black else ReticleColors.White,
              modifier = Modifier.rotate(iconRotation),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = if (!uiState.hasActiveEffect) "FX" else uiState.selectedEffectLabel.take(5),
              color = if (uiState.effectsStripOpen) ReticleColors.Black else ReticleColors.White,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.SemiBold,
              fontSize = 9.sp,
              letterSpacing = 0.6.sp,
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Effect Strength slider (0–100%)
        AnimatedVisibility(
          visible = uiState.effectsStripOpen && uiState.hasActiveEffect,
          enter = expandVertically(tween(160)) + fadeIn(tween(150)),
          exit = shrinkVertically(tween(140)) + fadeOut(tween(120)),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 24.dp)
              .padding(bottom = 6.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.55f))
              .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
              .padding(horizontal = 14.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "STR",
              color = ReticleColors.Muted,
              fontFamily = FontFamily.Monospace,
              fontSize = 9.sp,
              letterSpacing = 1.sp,
            )
            Slider(
              value = uiState.effectStrength,
              onValueChange = { viewModel.updateEffectStrength(it) },
              modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
              colors = SliderDefaults.colors(
                thumbColor = ReticleColors.Red,
                activeTrackColor = ReticleColors.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
              ),
            )
            Text(
              text = "${(uiState.effectStrength * 100f).roundToInt()}%",
              color = ReticleColors.White,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              modifier = Modifier.width(34.dp),
              textAlign = TextAlign.End,
            )
          }
        }

        AnimatedVisibility(
          visible = uiState.effectsStripOpen,
          enter = expandVertically(tween(200)) + fadeIn(tween(180)),
          exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
        ) {
          EffectsPreviewStrip(
            selectedId = uiState.selectedEffectId,
            savedLuts = uiState.savedLuts,
            iconRotation = iconRotation,
            onSelectBuiltIn = { effect ->
              ReticleHaptics.tick(view, uiState.hapticsEnabled)
              viewModel.selectBuiltInEffect(effect)
            },
            onSelectLut = { entry ->
              ReticleHaptics.tick(view, uiState.hapticsEnabled)
              viewModel.selectSavedLut(entry)
            },
            onImportCube = {
              ReticleHaptics.tick(view, uiState.hapticsEnabled)
              onImportCubeLut()
            },
            modifier = Modifier.padding(bottom = 10.dp),
          )
        }

        ModeSelectorRow(
          selected = uiState.cameraMode,
          onSelect = { mode ->
            ReticleHaptics.tick(view, uiState.hapticsEnabled)
            viewModel.setCameraMode(mode)
          },
        )

        Spacer(modifier = Modifier.height(14.dp))
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        if (isRecordingOrPaused) {
          Box(
            modifier = Modifier
              .size(54.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.56f))
              .border(1.dp, ReticleColors.HairlineStrong, CircleShape)
              .clickable {
                ReticleHaptics.tick(view, uiState.hapticsEnabled)
                viewModel.togglePauseResume()
              }
              .semantics {
                contentDescription = if (recordingPhase == RecordingPhase.PAUSED) "Resume recording" else "Pause recording"
              },
            contentAlignment = Alignment.Center,
          ) {
            if (recordingPhase == RecordingPhase.PAUSED) {
              PlayTriangleIcon(modifier = Modifier.rotate(iconRotation))
            } else {
              PauseBarsIcon(modifier = Modifier.rotate(iconRotation))
            }
          }
        } else {
          GalleryThumbButton(
            bitmap = uiState.lastPhotoThumb,
            uri = uiState.lastPhotoUri,
            iconRotation = iconRotation,
            onClick = { uri ->
              val isVideo = uri.toString().contains("/video/")
              val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, if (isVideo) "video/mp4" else "image/jpeg")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
              }
              runCatching { context.startActivity(intent) }
            },
          )
        }

        MorphingShutterButton(
          mode = uiState.cameraMode,
          isCountingDown = uiState.countdownRemaining > 0,
          isRecording = isRecordingOrPaused,
          enabled = !uiState.isCapturing || isRecordingOrPaused,
          onClick = {
            viewModel.onShutterPressed(
              appContext = context.applicationContext,
              onNeedAudioPermission = onRequestAudioPermission,
              onCountdownTick = { isFinal ->
                ReticleHaptics.countdownPulse(view, uiState.hapticsEnabled, isFinal)
              },
              onTriggerCaptureHaptic = {
                ReticleHaptics.capture(view, uiState.hapticsEnabled)
              },
            )
          },
        )

        if (isRecordingOrPaused) {
          if (canTakeSnapshot) {
            Box(
              modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.56f))
                .border(1.dp, ReticleColors.HairlineStrong, CircleShape)
                .clickable {
                  viewModel.captureSnapshotDuringVideo(context.applicationContext) {
                    ReticleHaptics.capture(view, uiState.hapticsEnabled)
                  }
                }
                .semantics { contentDescription = "Take photo while recording" },
              contentAlignment = Alignment.Center,
            ) {
              SnapshotIcon(modifier = Modifier.rotate(iconRotation))
            }
          } else {
            Spacer(modifier = Modifier.size(54.dp))
          }
        } else {
          FlipCameraButton(
            isFrontActive = preferFront,
            iconRotation = iconRotation,
            onClick = {
              ReticleHaptics.tick(view, uiState.hapticsEnabled)
              viewModel.toggleFrontRear()
            },
          )
        }
      }
    }

    // Presets sheet
    AnimatedVisibility(
      visible = uiState.showPresetsSheet,
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(160)),
    ) {
      PresetsOverlay(
        presets = uiState.presets,
        activePresetId = uiState.activePresetId,
        onSaveCurrent = { name ->
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.saveCurrentAsPreset(context.applicationContext, name)
        },
        onApplyPreset = { preset ->
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.applyPreset(context.applicationContext, preset)
        },
        onDeletePreset = { id ->
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.deletePreset(context.applicationContext, id)
        },
        onExport = onExportPresets,
        onImport = onImportPresets,
        onDismiss = { viewModel.closePresets() },
      )
    }

    // Photo quality + aspect ratio sheet
    AnimatedVisibility(
      visible = uiState.showPhotoQualitySheet,
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(160)),
    ) {
      PhotoQualityOverlay(
        highRes = highResCap,
        is50MpSelected = uiState.isHighRes50MpSelected,
        jpegQuality = uiState.jpegQuality,
        aspectRatio = uiState.aspectRatio,
        onSelect50Mp = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.setUse50Mp(it)
        },
        onSelectJpegQuality = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.setJpegQuality(it)
        },
        onSelectAspectRatio = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.setAspectRatio(it)
        },
        onDismiss = { viewModel.closePhotoQuality() },
      )
    }

    // Video configuration sheet
    AnimatedVisibility(
      visible = uiState.showVideoConfigSheet,
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(160)),
    ) {
      VideoConfigOverlay(
        supportedCombos = supportedCombos,
        selectedCombo = uiState.selectedVideoCombo,
        qualityPreset = uiState.videoQualityPreset,
        selectedCodec = uiState.selectedVideoCodec,
        hasHevcEncoder = uiState.hasHevcEncoder,
        stabilizationEnabled = uiState.stabilizationEnabled,
        stabilizationSupported = stabSupported,
        audioEnabled = uiState.audioEnabled,
        onSelectCombo = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.selectVideoCombo(it)
        },
        onSelectQuality = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.selectVideoQuality(it)
        },
        onSelectCodec = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.selectVideoCodec(it)
        },
        onToggleStabilization = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.toggleStabilization()
        },
        onToggleAudio = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.toggleAudio()
        },
        onDismiss = { viewModel.closeVideoConfig() },
      )
    }

    // Settings sheet (Grid, Level, Haptics, Watermark, Presets, Probe)
    AnimatedVisibility(
      visible = uiState.showSettingsSheet,
      enter = fadeIn(tween(180)),
      exit = fadeOut(tween(160)),
    ) {
      SettingsOverlay(
        uiState = uiState,
        onToggleGrid = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.toggleGrid()
        },
        onToggleLevel = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.toggleLevel()
        },
        onToggleHaptics = {
          val willEnable = !uiState.hapticsEnabled
          viewModel.toggleHaptics()
          if (willEnable) ReticleHaptics.tick(view, true)
        },
        onToggleWatermark = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.toggleWatermark()
        },
        onToggleWatermarkDate = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.toggleWatermarkDate()
        },
        onUpdateWatermarkText = { viewModel.updateWatermarkText(it) },
        onOpenPresets = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.openPresets()
        },
        onOpenProbe = {
          ReticleHaptics.tick(view, uiState.hapticsEnabled)
          viewModel.openProbe()
        },
        onDismiss = { viewModel.closeSettings() },
      )
    }
  }
}

@Composable
private fun ZoomButtonsPill(
  displayZoom: Float,
  showUltrawide: Boolean,
  show2x: Boolean,
  iconRotation: Float,
  onSelectZoom: (Float) -> Unit,
) {
  val stops = buildList {
    if (showUltrawide) add(0.6f to ".6")
    add(1.0f to "1x")
    if (show2x) add(2.0f to "2x")
  }
  Row(
    modifier = Modifier
      .clip(CircleShape)
      .background(Color.Black.copy(alpha = 0.56f))
      .border(1.dp, ReticleColors.HairlineStrong, CircleShape)
      .padding(3.dp),
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    stops.forEach { (value, label) ->
      val active = abs(displayZoom - value) < 0.25f ||
        (value == 2.0f && displayZoom >= 1.8f) ||
        (value == 0.6f && displayZoom < 0.85f)
      val shownLabel = if (active && value >= 1f && abs(displayZoom - value) >= 0.12f) {
        "%.1f".format(displayZoom)
      } else label
      Box(
        modifier = Modifier
          .clip(CircleShape)
          .background(if (active) ReticleColors.White else Color.Transparent)
          .clickable { onSelectZoom(value) }
          .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = shownLabel,
          color = if (active) ReticleColors.Black else ReticleColors.White,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          fontSize = 9.sp,
          modifier = Modifier.rotate(iconRotation),
        )
      }
    }
  }
}

@Composable
private fun SmallChipPill(
  label: String,
  active: Boolean,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .clip(CircleShape)
      .background(if (active) ReticleColors.White else Color.Black.copy(alpha = 0.56f))
      .border(1.dp, if (active) ReticleColors.White else ReticleColors.HairlineStrong, CircleShape)
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (active) {
        Box(
          modifier = Modifier
            .size(4.dp)
            .clip(CircleShape)
            .background(ReticleColors.Red),
        )
        Spacer(modifier = Modifier.width(4.dp))
      }
      Text(
        text = label,
        color = if (active) ReticleColors.Black else ReticleColors.White,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 9.sp,
        letterSpacing = 0.5.sp,
      )
    }
  }
}

@Composable
private fun HorizonLevelOverlay(
  modifier: Modifier = Modifier,
) {
  val rollDegrees by rememberHorizonRollDegrees(enabled = true)
  if (rollDegrees.isNaN()) {
    CenterReticleMark(modifier = modifier.size(34.dp))
    return
  }
  val isLevel = abs(rollDegrees) <= 1.5f
  val lineColor = if (isLevel) ReticleColors.Red else Color.White.copy(alpha = 0.55f)
  Canvas(modifier = modifier.size(width = 128.dp, height = 40.dp)) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val arm = size.width * 0.22f
    val gap = 10.dp.toPx()
    // Fixed outer horizon reference ticks
    drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, cy), Offset(14.dp.toPx(), cy), 1.dp.toPx())
    drawLine(Color.White.copy(alpha = 0.35f), Offset(size.width - 14.dp.toPx(), cy), Offset(size.width, cy), 1.dp.toPx())
    // Tilted inner level line
    val rad = Math.toRadians(rollDegrees.toDouble())
    val dx = kotlin.math.cos(rad).toFloat()
    val dy = kotlin.math.sin(rad).toFloat()
    drawLine(
      color = lineColor,
      start = Offset(cx - dx * arm, cy - dy * arm),
      end = Offset(cx - dx * gap, cy - dy * gap),
      strokeWidth = if (isLevel) 2.dp.toPx() else 1.2.dp.toPx(),
      cap = StrokeCap.Round,
    )
    drawLine(
      color = lineColor,
      start = Offset(cx + dx * gap, cy + dy * gap),
      end = Offset(cx + dx * arm, cy + dy * arm),
      strokeWidth = if (isLevel) 2.dp.toPx() else 1.2.dp.toPx(),
      cap = StrokeCap.Round,
    )
    drawCircle(color = if (isLevel) ReticleColors.Red else Color.White.copy(alpha = 0.65f), radius = 2.dp.toPx(), center = Offset(cx, cy))
  }
}

@Composable
private fun AspectRatioFrameMask(
  aspectRatio: PhotoAspectRatio,
  modifier: Modifier = Modifier,
) {
  val targetLandscape = aspectRatio.ratioValue ?: return
  BoxWithConstraints(modifier = modifier) {
    val w = constraints.maxWidth.toFloat()
    val h = constraints.maxHeight.toFloat()
    val portraitRatio = 1f / targetLandscape
    val desiredFrameH = (w / portraitRatio).coerceAtMost(h)
    val barH = ((h - desiredFrameH) / 2f).coerceAtLeast(0f)
    if (barH > 4f) {
      val barDp = with(LocalDensity.current) { barH.toDp() }
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(barDp)
          .align(Alignment.TopCenter)
          .background(Color.Black.copy(alpha = 0.42f)),
      )
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(barDp)
          .align(Alignment.BottomCenter)
          .background(Color.Black.copy(alpha = 0.42f)),
      )
    }
  }
}

@Composable
private fun FocusReticleRing(
  offset: Offset,
  focused: Boolean?,
) {
  val color = when (focused) {
    true -> ReticleColors.White
    false -> ReticleColors.Red
    null -> ReticleColors.White.copy(alpha = 0.78f)
  }
  val sizePx = with(LocalDensity.current) { 58.dp.toPx() }
  Box(
    modifier = Modifier
      .offset {
        IntOffset((offset.x - sizePx / 2f).roundToInt(), (offset.y - sizePx / 2f).roundToInt())
      }
      .size(58.dp)
      .border(1.5.dp, color, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .size(4.dp)
        .clip(CircleShape)
        .background(if (focused == false) ReticleColors.Red else ReticleColors.White),
    )
  }
}

@Composable
private fun RecordingTopBar(
  phase: RecordingPhase,
  durationNanosFlow: kotlinx.coroutines.flow.StateFlow<Long>,
  bytesRecordedFlow: kotlinx.coroutines.flow.StateFlow<Long>,
  audioEnabled: Boolean,
  hasFlashUnit: Boolean,
  torchOn: Boolean,
  iconRotation: Float,
  onToggleMic: () -> Unit,
  onToggleTorch: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val durationNanos by durationNanosFlow.collectAsStateWithLifecycle()
  val bytesRecorded by bytesRecordedFlow.collectAsStateWithLifecycle()
  val totalSec = durationNanos / 1_000_000_000L
  val mm = totalSec / 60
  val ss = totalSec % 60
  val mb = bytesRecorded / (1024.0 * 1024.0)

  val pulse = rememberInfiniteTransition(label = "recPulse")
  val dotAlpha by pulse.animateFloat(
    initialValue = 1f,
    targetValue = if (phase == RecordingPhase.RECORDING) 0.25f else 1f,
    animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
    label = "recDotAlpha",
  )

  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(CircleShape)
      .background(Color.Black.copy(alpha = 0.65f))
      .border(1.dp, ReticleColors.Red.copy(alpha = 0.55f), CircleShape)
      .padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        modifier = Modifier
          .size(8.dp)
          .alpha(dotAlpha)
          .clip(CircleShape)
          .background(if (phase == RecordingPhase.PAUSED) ReticleColors.White else ReticleColors.Red),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = "%02d:%02d".format(mm, ss),
        color = ReticleColors.White,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        letterSpacing = 1.sp,
      )
      Spacer(modifier = Modifier.width(10.dp))
      Text(
        text = "%.1f MB".format(mb),
        color = ReticleColors.Muted,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
      if (hasFlashUnit) {
        TopIconPill(enabled = true, description = "Toggle torch", onClick = onToggleTorch) {
          FlashIcon(
            setting = if (torchOn) FlashSetting.TORCH else FlashSetting.OFF,
            modifier = Modifier.rotate(iconRotation),
          )
        }
      }
      TopIconPill(enabled = true, description = "Toggle microphone", onClick = onToggleMic) {
        MicToggleIcon(enabled = audioEnabled, modifier = Modifier.rotate(iconRotation))
      }
    }
  }
}

@Composable
private fun TopControlBar(
  uiState: Step1UiState,
  hasFlashUnit: Boolean,
  isTorchOn: Boolean,
  can50Mp: Boolean,
  iconRotation: Float,
  onFlashClick: () -> Unit,
  onTimerClick: () -> Unit,
  onResolutionClick: () -> Unit,
  onMegapixelClick: () -> Unit,
  onSettingsClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(CircleShape)
      .background(Color.Black.copy(alpha = 0.50f))
      .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
      .padding(horizontal = 8.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    TopIconPill(
      enabled = hasFlashUnit,
      onClick = onFlashClick,
      description = "Flash ${uiState.flashSetting.label}",
    ) {
      val displaySetting = if (isTorchOn && uiState.flashSetting.usesTorch) FlashSetting.TORCH else uiState.flashSetting
      val shortTag = when (displaySetting) {
        FlashSetting.AUTO -> "A"
        FlashSetting.ON -> "ON"
        FlashSetting.TORCH -> "T"
        FlashSetting.OFF -> null
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .rotate(iconRotation)
          .alpha(if (hasFlashUnit) 1f else 0.30f),
      ) {
        FlashIcon(setting = displaySetting, size = 16.dp)
        if (shortTag != null) {
          Spacer(modifier = Modifier.width(2.dp))
          Text(
            text = shortTag,
            color = if (displaySetting == FlashSetting.TORCH || displaySetting == FlashSetting.ON) {
              ReticleColors.Red
            } else ReticleColors.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
          )
        }
      }
    }

    TopIconPill(
      enabled = uiState.cameraMode != CameraMode.VIDEO,
      onClick = onTimerClick,
      description = "Timer ${uiState.timerSetting.label}",
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .rotate(iconRotation)
          .alpha(if (uiState.cameraMode == CameraMode.VIDEO) 0.32f else 1f),
      ) {
        TimerIcon(active = uiState.timerSetting != TimerSetting.OFF)
        if (uiState.timerSetting != TimerSetting.OFF) {
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = "${uiState.timerSetting.seconds}s",
            color = ReticleColors.Red,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
          )
        }
      }
    }

    Box(
      modifier = Modifier
        .clip(CircleShape)
        .background(
          if (uiState.cameraMode == CameraMode.VIDEO) ReticleColors.White else Color.White.copy(alpha = 0.10f),
        )
        .clickable(onClick = onResolutionClick)
        .padding(horizontal = 10.dp, vertical = 6.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = uiState.resolutionBadge,
        color = if (uiState.cameraMode == CameraMode.VIDEO) ReticleColors.Black else ReticleColors.White,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        letterSpacing = 0.8.sp,
      )
    }

    Box(
      modifier = Modifier
        .clip(CircleShape)
        .background(
          if (uiState.isHighRes50MpSelected && can50Mp) ReticleColors.White else Color.White.copy(alpha = 0.10f),
        )
        .clickable(onClick = onMegapixelClick)
        .padding(horizontal = 10.dp, vertical = 6.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = if (uiState.isHighRes50MpSelected && can50Mp) "50MP" else "12MP",
        color = if (uiState.isHighRes50MpSelected && can50Mp) ReticleColors.Black else ReticleColors.White,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        letterSpacing = 0.6.sp,
      )
    }

    TopIconPill(enabled = true, onClick = onSettingsClick, description = "Camera settings") {
      SettingsSliderIcon(modifier = Modifier.rotate(iconRotation))
    }
  }
}

@Composable
private fun TopIconPill(
  enabled: Boolean,
  description: String,
  onClick: () -> Unit,
  content: @Composable () -> Unit,
) {
  Box(
    modifier = Modifier
      .widthIn(min = 38.dp)
      .height(38.dp)
      .clip(CircleShape)
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 6.dp)
      .semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    content()
  }
}

@Composable
private fun EffectsPreviewStrip(
  selectedId: String,
  savedLuts: List<SavedLutEntry>,
  iconRotation: Float,
  onSelectBuiltIn: (EffectOption) -> Unit,
  onSelectLut: (SavedLutEntry) -> Unit,
  onImportCube: () -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyRow(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(horizontal = 18.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(EffectOption.entries, key = { it.id }) { effect ->
      EffectTile(
        label = effect.label,
        active = selectedId == effect.id,
        brush = Brush.linearGradient(listOf(effect.swatchTop, effect.swatchMid, effect.swatchBottom)),
        isAddSlot = false,
        iconRotation = iconRotation,
        onClick = { onSelectBuiltIn(effect) },
      )
    }
    items(savedLuts, key = { it.id }) { entry ->
      EffectTile(
        label = entry.name,
        active = selectedId == entry.id,
        brush = Brush.linearGradient(listOf(Color(0xFF4F4F58), Color(0xFF2C2C32), Color(0xFF141416))),
        isAddSlot = false,
        badgeText = "LUT",
        iconRotation = iconRotation,
        onClick = { onSelectLut(entry) },
      )
    }
    item(key = "import_cube") {
      EffectTile(
        label = ".CUBE",
        active = false,
        brush = Brush.linearGradient(listOf(Color(0xFF2D2D30), Color(0xFF1A1A1C), Color(0xFF0A0A0B))),
        isAddSlot = true,
        iconRotation = iconRotation,
        onClick = onImportCube,
      )
    }
  }
}

@Composable
private fun EffectTile(
  label: String,
  active: Boolean,
  brush: Brush,
  isAddSlot: Boolean,
  iconRotation: Float,
  onClick: () -> Unit,
  badgeText: String? = null,
) {
  val borderColor by animateColorAsState(
    targetValue = if (active) ReticleColors.White else Color.White.copy(alpha = 0.16f),
    animationSpec = tween(160),
    label = "fxBorder",
  )
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .width(58.dp)
      .clickable(onClick = onClick),
  ) {
    Box(
      modifier = Modifier
        .size(54.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(brush)
        .border(if (active) 2.dp else 1.dp, borderColor, RoundedCornerShape(14.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val dotColor = Color.White.copy(alpha = if (isAddSlot) 0.28f else 0.16f)
        for (r in 1..4) {
          for (c in 1..4) {
            drawCircle(
              color = dotColor,
              radius = 1.dp.toPx(),
              center = Offset(size.width * c / 5f, size.height * r / 5f),
            )
          }
        }
      }
      if (isAddSlot) {
        Text(
          text = "+",
          color = ReticleColors.White,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Light,
          fontSize = 20.sp,
          modifier = Modifier.rotate(iconRotation),
        )
      } else if (badgeText != null) {
        Text(
          text = badgeText,
          color = ReticleColors.White.copy(alpha = 0.8f),
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          fontSize = 9.sp,
          modifier = Modifier.rotate(iconRotation),
        )
      }
      if (active) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(5.dp)
            .size(6.dp)
            .clip(CircleShape)
            .background(ReticleColors.Red),
        )
      }
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = label,
      color = if (active) ReticleColors.White else ReticleColors.Muted,
      fontFamily = FontFamily.Monospace,
      fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
      fontSize = 9.sp,
      letterSpacing = 0.6.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun ModeSelectorRow(
  selected: CameraMode,
  onSelect: (CameraMode) -> Unit,
) {
  Row(
    modifier = Modifier
      .clip(CircleShape)
      .background(Color.Black.copy(alpha = 0.44f))
      .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
      .padding(horizontal = 8.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    CameraMode.entries.forEach { mode ->
      val active = mode == selected
      val textColor by animateColorAsState(
        targetValue = if (active) ReticleColors.White else ReticleColors.Muted,
        animationSpec = tween(160),
        label = "modeText",
      )
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
          .clip(CircleShape)
          .clickable { onSelect(mode) }
          .padding(horizontal = 14.dp, vertical = 4.dp),
      ) {
        Text(
          text = mode.label,
          color = textColor,
          fontFamily = FontFamily.Monospace,
          fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
          fontSize = 11.sp,
          letterSpacing = 1.6.sp,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
          modifier = Modifier
            .size(if (active) 4.dp else 0.dp)
            .clip(CircleShape)
            .background(ReticleColors.Red),
        )
      }
    }
  }
}

@Composable
private fun MorphingShutterButton(
  mode: CameraMode,
  isCountingDown: Boolean,
  isRecording: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.90f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
    label = "shutterScale",
  )

  val innerSize by animateDpAsState(
    targetValue = when {
      isCountingDown || isRecording -> 30.dp
      mode == CameraMode.VIDEO -> 36.dp
      mode == CameraMode.PRO -> 64.dp
      else -> 68.dp
    },
    animationSpec = spring(stiffness = Spring.StiffnessMedium),
    label = "shutterInnerSize",
  )
  val innerCorner by animateDpAsState(
    targetValue = if (isCountingDown || isRecording) 8.dp else 40.dp,
    animationSpec = tween(160),
    label = "shutterInnerCorner",
  )
  val innerColor by animateColorAsState(
    targetValue = when {
      !enabled -> ReticleColors.Muted
      isCountingDown || isRecording || mode == CameraMode.VIDEO -> ReticleColors.Red
      mode == CameraMode.PRO -> Color.Transparent
      else -> ReticleColors.White
    },
    animationSpec = tween(180),
    label = "shutterInnerColor",
  )

  Box(
    modifier = Modifier
      .size(86.dp)
      .scale(scale)
      .clip(CircleShape)
      .border(2.5.dp, ReticleColors.White, CircleShape)
      .clickable(
        enabled = enabled,
        interactionSource = interaction,
        indication = null,
        onClick = onClick,
      )
      .semantics {
        contentDescription = when {
          isRecording -> "Stop recording"
          isCountingDown -> "Cancel countdown"
          mode == CameraMode.VIDEO -> "Start recording"
          else -> "Take photo"
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .size(innerSize)
        .clip(RoundedCornerShape(innerCorner))
        .background(innerColor)
        .then(
          if (mode == CameraMode.PRO && !isCountingDown && !isRecording) {
            Modifier.border(1.5.dp, ReticleColors.White.copy(alpha = 0.85f), CircleShape)
          } else Modifier,
        ),
      contentAlignment = Alignment.Center,
    ) {
      if (mode != CameraMode.VIDEO && !isCountingDown && !isRecording) {
        Box(
          modifier = Modifier
            .size(if (mode == CameraMode.PRO) 8.dp else 6.dp)
            .clip(CircleShape)
            .background(ReticleColors.Red),
        )
      }
    }
  }
}

@Composable
private fun GalleryThumbButton(
  bitmap: android.graphics.Bitmap?,
  uri: Uri?,
  iconRotation: Float,
  onClick: (Uri) -> Unit,
) {
  Box(
    modifier = Modifier
      .size(54.dp)
      .rotate(iconRotation)
      .clip(CircleShape)
      .background(Color.Black.copy(alpha = 0.52f))
      .border(1.dp, ReticleColors.HairlineStrong, CircleShape)
      .clickable(enabled = uri != null) { uri?.let(onClick) }
      .semantics { contentDescription = "Open last photo" },
    contentAlignment = Alignment.Center,
  ) {
    if (bitmap != null) {
      Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = "Last captured photo",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Box(
        modifier = Modifier
          .size(16.dp)
          .border(1.dp, ReticleColors.Muted, RoundedCornerShape(3.dp)),
      )
    }
  }
}

@Composable
private fun FlipCameraButton(
  isFrontActive: Boolean,
  iconRotation: Float,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .size(54.dp)
      .clip(CircleShape)
      .background(Color.Black.copy(alpha = 0.52f))
      .border(
        1.dp,
        if (isFrontActive) ReticleColors.Red else ReticleColors.HairlineStrong,
        CircleShape,
      )
      .clickable(onClick = onClick)
      .semantics { contentDescription = "Switch front or rear camera" },
    contentAlignment = Alignment.Center,
  ) {
    FlipArrowsIcon(
      isFrontActive = isFrontActive,
      modifier = Modifier.rotate(iconRotation),
    )
  }
}

@Composable
private fun RuleOfThirdsGrid(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val lineColor = Color.White.copy(alpha = 0.16f)
    val stroke = 0.8.dp.toPx()
    drawLine(lineColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), stroke)
    drawLine(lineColor, Offset(2f * size.width / 3f, 0f), Offset(2f * size.width / 3f, size.height), stroke)
    drawLine(lineColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), stroke)
    drawLine(lineColor, Offset(0f, 2f * size.height / 3f), Offset(size.width, 2f * size.height / 3f), stroke)
  }
}

@Composable
private fun CenterReticleMark(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val c = Offset(size.width / 2f, size.height / 2f)
    val gap = size.minDimension * 0.17f
    val arm = size.minDimension * 0.39f
    val tickColor = Color.White.copy(alpha = 0.38f)
    val stroke = 1.dp.toPx()

    drawLine(tickColor, Offset(c.x - arm, c.y), Offset(c.x - gap, c.y), stroke, StrokeCap.Round)
    drawLine(tickColor, Offset(c.x + gap, c.y), Offset(c.x + arm, c.y), stroke, StrokeCap.Round)
    drawLine(tickColor, Offset(c.x, c.y - arm), Offset(c.x, c.y - gap), stroke, StrokeCap.Round)
    drawLine(tickColor, Offset(c.x, c.y + gap), Offset(c.x, c.y + arm), stroke, StrokeCap.Round)
    drawCircle(color = ReticleColors.Red.copy(alpha = 0.85f), radius = 1.8.dp.toPx(), center = c)
  }
}

@Composable
private fun PermissionScreen(onRequestPermission: () -> Unit) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(ReticleColors.Black)
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(horizontal = 28.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.Start,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      DotMatrixText(
        text = "RETICLE",
        dotSize = 3.dp,
        dotSpacing = 1.1.dp,
        color = ReticleColors.White,
      )
      Spacer(modifier = Modifier.width(10.dp))
      Box(
        modifier = Modifier
          .size(8.dp)
          .clip(CircleShape)
          .background(ReticleColors.Red),
      )
    }

    Spacer(modifier = Modifier.height(24.dp))

    Text(
      text = "CAMERA ACCESS REQUIRED",
      color = ReticleColors.White,
      fontFamily = FontFamily.Monospace,
      fontSize = 13.sp,
      letterSpacing = 1.6.sp,
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = "Reticle needs the camera to preview and capture photos/video, inspect what your Nothing Phone (2a) exposes, and save files to DCIM/Reticle.\n\nNo internet permission. No ads. No tracking.",
      color = ReticleColors.Muted,
      fontFamily = FontFamily.Monospace,
      fontSize = 12.sp,
      lineHeight = 19.sp,
    )

    Spacer(modifier = Modifier.height(28.dp))

    Box(
      modifier = Modifier
        .clip(CircleShape)
        .background(ReticleColors.White)
        .clickable(onClick = onRequestPermission)
        .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
      Text(
        text = "ALLOW CAMERA",
        color = ReticleColors.Black,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        letterSpacing = 1.4.sp,
      )
    }
  }
}
