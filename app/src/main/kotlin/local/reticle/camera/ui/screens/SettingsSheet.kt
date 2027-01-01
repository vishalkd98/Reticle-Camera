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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.reticle.camera.ui.components.DotMatrixText
import local.reticle.camera.ui.theme.ReticleColors

@Composable
fun SettingsOverlay(
  uiState: Step1UiState,
  onToggleGrid: () -> Unit,
  onToggleLevel: () -> Unit,
  onToggleHaptics: () -> Unit,
  onToggleWatermark: () -> Unit,
  onToggleWatermarkDate: () -> Unit,
  onUpdateWatermarkText: (String) -> Unit,
  onOpenPresets: () -> Unit,
  onOpenProbe: () -> Unit,
  onDismiss: () -> Unit,
) {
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
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          DotMatrixText(
            text = "SETTINGS",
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

      Spacer(modifier = Modifier.height(14.dp))

      SettingsToggleRow(
        title = "RULE OF THIRDS GRID",
        subtitle = "Subtle 3×3 viewfinder guides",
        enabled = uiState.showGrid,
        onClick = onToggleGrid,
      )
      SettingsDivider()
      SettingsToggleRow(
        title = "HORIZON LEVEL",
        subtitle = "Live tilt indicator on viewfinder",
        enabled = uiState.showLevel,
        onClick = onToggleLevel,
      )
      SettingsDivider()
      SettingsToggleRow(
        title = "SHUTTER VIBRATION",
        subtitle = "Tactile click on capture and ticks",
        enabled = uiState.hapticsEnabled,
        onClick = onToggleHaptics,
      )
      SettingsDivider()
      SettingsToggleRow(
        title = "PHOTO WATERMARK",
        subtitle = "Custom text & date bar on saved photos",
        enabled = uiState.watermark.enabled,
        onClick = onToggleWatermark,
      )

      if (uiState.watermark.enabled) {
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = uiState.watermark.text,
          onValueChange = onUpdateWatermarkText,
          singleLine = true,
          label = {
            Text(
              "WATERMARK TEXT",
              color = ReticleColors.Muted,
              fontFamily = FontFamily.Monospace,
              fontSize = 9.sp,
            )
          },
          textStyle = TextStyle(
            color = ReticleColors.White,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
          ),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = ReticleColors.White,
            unfocusedBorderColor = ReticleColors.HairlineStrong,
            cursorColor = ReticleColors.Red,
            focusedContainerColor = ReticleColors.SurfaceRaised,
            unfocusedContainerColor = ReticleColors.SurfaceRaised,
          ),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        SettingsToggleRow(
          title = "INCLUDE DATE & TIME",
          subtitle = "Stamp yyyy.MM.dd · HH:mm on right",
          enabled = uiState.watermark.includeDate,
          onClick = onToggleWatermarkDate,
        )
      }

      SettingsDivider()
      Spacer(modifier = Modifier.height(10.dp))

      // Presets manager shortcut
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(ReticleColors.SurfaceRaised)
          .border(1.dp, ReticleColors.Hairline, RoundedCornerShape(14.dp))
          .clickable(onClick = onOpenPresets)
          .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "PRESETS (${uiState.presets.size})",
            color = ReticleColors.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            letterSpacing = 1.sp,
          )
          Text(
            text = "Save, switch, export & import camera looks",
            color = ReticleColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
          )
        }
        Text("→", color = ReticleColors.White, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Hardware Probe shortcut
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(ReticleColors.SurfaceRaised)
          .border(1.dp, ReticleColors.Hairline, RoundedCornerShape(14.dp))
          .clickable(onClick = onOpenProbe)
          .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (uiState.probeReport != null) ReticleColors.Red else ReticleColors.Dim),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "CAMERA2 HARDWARE PROBE",
              color = ReticleColors.White,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.SemiBold,
              fontSize = 11.sp,
              letterSpacing = 1.sp,
            )
          }
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = if (uiState.probeReport != null) {
              "${uiState.probeReport.cameras.size} camera IDs scanned · Copy or save report"
            } else {
              "Inspect exposed lenses, FPS, ISO, shutter & focus"
            },
            color = ReticleColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
          )
        }
        Text("→", color = ReticleColors.White, fontFamily = FontFamily.Monospace, fontSize = 14.sp)
      }

      Spacer(modifier = Modifier.height(14.dp))

      Text(
        text = "RETICLE V1.0 · NO INTERNET · NO ADS · DCIM/RETICLE",
        color = ReticleColors.Dim,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        letterSpacing = 1.1.sp,
      )
    }
  }
}

@Composable
private fun SettingsToggleRow(
  title: String,
  subtitle: String,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        color = ReticleColors.White,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 1.sp,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        color = ReticleColors.Muted,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
      )
    }

    Box(
      modifier = Modifier
        .clip(CircleShape)
        .background(if (enabled) ReticleColors.White else ReticleColors.SurfaceRaised)
        .border(1.dp, if (enabled) ReticleColors.White else ReticleColors.HairlineStrong, CircleShape)
        .padding(horizontal = 10.dp, vertical = 5.dp),
      contentAlignment = Alignment.Center,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (enabled) {
          Box(
            modifier = Modifier
              .size(5.dp)
              .clip(CircleShape)
              .background(ReticleColors.Red),
          )
          Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
          text = if (enabled) "ON" else "OFF",
          color = if (enabled) ReticleColors.Black else ReticleColors.Muted,
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          fontSize = 9.sp,
          letterSpacing = 1.sp,
        )
      }
    }
  }
}

@Composable
private fun SettingsDivider() {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(1.dp)
      .background(ReticleColors.Hairline),
  )
}
