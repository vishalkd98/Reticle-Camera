package local.reticle.camera.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.reticle.camera.camera.VideoBitrateEstimator
import local.reticle.camera.camera.VideoCodecOption
import local.reticle.camera.camera.VideoCombo
import local.reticle.camera.camera.VideoFps
import local.reticle.camera.camera.VideoQualityPreset
import local.reticle.camera.camera.VideoResolution
import local.reticle.camera.ui.components.DotMatrixText
import local.reticle.camera.ui.theme.ReticleColors

@Composable
fun VideoConfigOverlay(
  supportedCombos: List<VideoCombo>,
  selectedCombo: VideoCombo?,
  qualityPreset: VideoQualityPreset,
  selectedCodec: VideoCodecOption,
  hasHevcEncoder: Boolean,
  stabilizationEnabled: Boolean,
  stabilizationSupported: Boolean,
  audioEnabled: Boolean,
  onSelectCombo: (VideoCombo) -> Unit,
  onSelectQuality: (VideoQualityPreset) -> Unit,
  onSelectCodec: (VideoCodecOption) -> Unit,
  onToggleStabilization: () -> Unit,
  onToggleAudio: () -> Unit,
  onDismiss: () -> Unit,
) {
  val activeRes = selectedCombo?.resolution ?: VideoResolution.FHD_1080P
  val activeFps = selectedCombo?.fps ?: VideoFps.FPS_30
  val estMbPerMin = VideoBitrateEstimator.estimatedMbPerMin(activeRes, activeFps, qualityPreset, audioEnabled)

  val supportedResolutions = VideoResolution.entries.filter { res ->
    supportedCombos.any { it.resolution == res }
  }
  val fpsForSelectedRes = supportedCombos
    .filter { it.resolution == activeRes }
    .sortedBy { it.fps.value }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.62f))
      .clickable(onClick = onDismiss),
    contentAlignment = Alignment.BottomCenter,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp)
        .navigationBarsPadding()
        .padding(bottom = 16.dp)
        .clip(RoundedCornerShape(24.dp))
        .background(ReticleColors.Surface)
        .border(1.dp, ReticleColors.HairlineStrong, RoundedCornerShape(24.dp))
        .clickable(enabled = false, onClick = {})
        .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          DotMatrixText(
            text = "VIDEO",
            dotSize = 2.dp,
            dotSpacing = 0.8.dp,
            color = ReticleColors.White,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Box(
            modifier = Modifier
              .size(6.dp)
              .clip(CircleShape)
              .background(ReticleColors.Red),
          )
        }
        Box(
          modifier = Modifier
            .clip(CircleShape)
            .background(ReticleColors.SurfaceRaised)
            .border(1.dp, ReticleColors.Hairline, CircleShape)
            .clickable(onClick = onDismiss)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
          Text(
            text = "DONE",
            color = ReticleColors.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            letterSpacing = 1.sp,
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      // Resolution (only supported resolutions shown)
      SheetLabel("RESOLUTION")
      Spacer(modifier = Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        supportedResolutions.forEach { res ->
          val active = res == activeRes
          ChipButton(
            label = res.label,
            active = active,
            onClick = {
              val matching = supportedCombos.filter { it.resolution == res }
              val target = matching.firstOrNull { it.fps == activeFps } ?: matching.firstOrNull()
              target?.let(onSelectCombo)
            },
            modifier = Modifier.weight(1f),
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Frame rate (only supported FPS for the selected resolution)
      SheetLabel("FRAME RATE")
      Spacer(modifier = Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        fpsForSelectedRes.forEach { combo ->
          val active = combo.key == selectedCombo?.key
          val suffix = if (combo.isHighSpeed) " HS" else ""
          ChipButton(
            label = "${combo.fps.label} FPS$suffix",
            active = active,
            onClick = { onSelectCombo(combo) },
            modifier = Modifier.weight(1f),
          )
        }
      }
      if (selectedCombo?.isHighSpeed == true) {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "High-speed mode disables simultaneous photo snap and EIS.",
          color = ReticleColors.Muted,
          fontFamily = FontFamily.Monospace,
          fontSize = 9.sp,
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Bitrate Quality + estimated MB/min
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SheetLabel("QUALITY / BITRATE")
        Text(
          text = "~$estMbPerMin MB/MIN",
          color = ReticleColors.White,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.SemiBold,
          fontSize = 10.sp,
          letterSpacing = 0.8.sp,
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VideoQualityPreset.entries.forEach { preset ->
          val mb = VideoBitrateEstimator.estimatedMbPerMin(activeRes, activeFps, preset, audioEnabled)
          ChipButton(
            label = "${preset.label} · ${mb}MB",
            active = preset == qualityPreset,
            onClick = { onSelectQuality(preset) },
            modifier = Modifier.weight(1f),
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Codec (honest about CameraX Recorder limitation)
      SheetLabel("CODEC")
      Spacer(modifier = Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChipButton(
          label = "H.264",
          active = selectedCodec == VideoCodecOption.H264,
          onClick = { onSelectCodec(VideoCodecOption.H264) },
          modifier = Modifier.weight(1f),
        )
        ChipButton(
          label = if (hasHevcEncoder) "H.265 · STEP 2" else "H.265 N/A",
          active = false,
          enabled = hasHevcEncoder,
          onClick = { onSelectCodec(VideoCodecOption.H265) },
          modifier = Modifier.weight(1f),
        )
      }
      Text(
        text = "CameraX Recorder saves H.264 directly; HEVC switching arrives with the Media3 pipeline in #2.",
        color = ReticleColors.Dim,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        modifier = Modifier.padding(top = 4.dp),
      )

      Spacer(modifier = Modifier.height(14.dp))

      // Stabilization & Audio toggles
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ToggleTile(
          label = "STABILIZATION",
          statusText = when {
            !stabilizationSupported -> "N/A"
            selectedCombo?.isHighSpeed == true -> "OFF (HS)"
            stabilizationEnabled -> "ON"
            else -> "OFF"
          },
          active = stabilizationEnabled && stabilizationSupported && selectedCombo?.isHighSpeed != true,
          enabled = stabilizationSupported && selectedCombo?.isHighSpeed != true,
          onClick = onToggleStabilization,
          modifier = Modifier.weight(1f),
        )
        ToggleTile(
          label = "AUDIO",
          statusText = if (audioEnabled) "ON" else "OFF",
          active = audioEnabled,
          enabled = true,
          onClick = onToggleAudio,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun SheetLabel(text: String) {
  Text(
    text = text,
    color = ReticleColors.Muted,
    fontFamily = FontFamily.Monospace,
    fontSize = 9.sp,
    letterSpacing = 1.4.sp,
  )
}

@Composable
private fun ChipButton(
  label: String,
  active: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  Box(
    modifier = modifier
      .alpha(if (enabled) 1f else 0.45f)
      .clip(RoundedCornerShape(12.dp))
      .background(if (active) ReticleColors.White else ReticleColors.SurfaceRaised)
      .border(1.dp, if (active) ReticleColors.White else ReticleColors.Hairline, RoundedCornerShape(12.dp))
      .clickable(enabled = enabled, onClick = onClick)
      .padding(vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = if (active) ReticleColors.Black else ReticleColors.White,
      fontFamily = FontFamily.Monospace,
      fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
      fontSize = 10.sp,
      letterSpacing = 0.6.sp,
    )
  }
}

@Composable
private fun ToggleTile(
  label: String,
  statusText: String,
  active: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .alpha(if (enabled) 1f else 0.45f)
      .clip(RoundedCornerShape(12.dp))
      .background(ReticleColors.SurfaceRaised)
      .border(1.dp, if (active) ReticleColors.White else ReticleColors.Hairline, RoundedCornerShape(12.dp))
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 11.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      color = ReticleColors.White,
      fontFamily = FontFamily.Monospace,
      fontSize = 9.sp,
      letterSpacing = 0.8.sp,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (active) {
        Box(
          modifier = Modifier
            .size(5.dp)
            .clip(CircleShape)
            .background(ReticleColors.Red),
        )
        Spacer(modifier = Modifier.width(4.dp))
      }
      Text(
        text = statusText,
        color = if (active) ReticleColors.White else ReticleColors.Muted,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 9.sp,
      )
    }
  }
}
