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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.reticle.camera.camera.CameraPreset
import local.reticle.camera.ui.components.DotMatrixText
import local.reticle.camera.ui.theme.ReticleColors
import kotlin.math.roundToInt

@Composable
fun PresetsOverlay(
  presets: List<CameraPreset>,
  activePresetId: String?,
  onSaveCurrent: (String) -> Unit,
  onApplyPreset: (CameraPreset) -> Unit,
  onDeletePreset: (String) -> Unit,
  onExport: () -> Unit,
  onImport: () -> Unit,
  onDismiss: () -> Unit,
) {
  var nameInput by remember { mutableStateOf("") }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = 0.65f))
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
            text = "PRESETS",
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

      // Save current settings + filter as a named preset
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = nameInput,
          onValueChange = { nameInput = it.take(16) },
          singleLine = true,
          placeholder = {
            Text(
              "PRESET NAME…",
              color = ReticleColors.Dim,
              fontFamily = FontFamily.Monospace,
              fontSize = 11.sp,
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
          modifier = Modifier.weight(1f),
        )
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ReticleColors.White)
            .clickable {
              onSaveCurrent(nameInput)
              nameInput = ""
            }
            .padding(horizontal = 16.dp, vertical = 16.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "SAVE",
            color = ReticleColors.Black,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 1.sp,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Export / Import row
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(ReticleColors.SurfaceRaised)
            .border(1.dp, ReticleColors.Hairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onExport)
            .padding(vertical = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "EXPORT FILE",
            color = ReticleColors.White,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
          )
        }
        Box(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(ReticleColors.SurfaceRaised)
            .border(1.dp, ReticleColors.Hairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onImport)
            .padding(vertical = 10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "IMPORT FILE",
            color = ReticleColors.White,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      if (presets.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "No presets saved yet. Pick an effect & settings, then tap SAVE.",
            color = ReticleColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 220.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(presets, key = { it.id }) { preset ->
            val active = preset.id == activePresetId
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (active) ReticleColors.White else ReticleColors.SurfaceRaised)
                .border(1.dp, if (active) ReticleColors.White else ReticleColors.Hairline, RoundedCornerShape(14.dp))
                .clickable { onApplyPreset(preset) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (active) {
                    Box(
                      modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(ReticleColors.Red),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                  }
                  Text(
                    text = preset.name,
                    color = if (active) ReticleColors.Black else ReticleColors.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                  )
                }
                Spacer(modifier = Modifier.height(2.dp))
                val fxLabel = if (preset.effectId.startsWith("lut_")) "LUT" else preset.effectId.uppercase()
                val wmLabel = if (preset.watermarkEnabled) " · WM" else ""
                Text(
                  text = "$fxLabel ${(preset.effectStrength * 100).roundToInt()}% · ${preset.aspectRatio.label}$wmLabel",
                  color = if (active) ReticleColors.Black.copy(alpha = 0.7f) else ReticleColors.Muted,
                  fontFamily = FontFamily.Monospace,
                  fontSize = 9.sp,
                )
              }
              Text(
                text = "DEL",
                color = if (active) ReticleColors.Red else ReticleColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                modifier = Modifier
                  .clip(CircleShape)
                  .clickable { onDeletePreset(preset.id) }
                  .padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }
      }
    }
  }
}
