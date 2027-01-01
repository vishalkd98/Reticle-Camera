package local.reticle.camera.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import local.reticle.camera.camera.ProCapabilities
import local.reticle.camera.camera.ProSettings
import local.reticle.camera.camera.WbPreset
import local.reticle.camera.ui.theme.ReticleColors
import kotlin.math.roundToInt

@Composable
fun ProControlPanel(
  capabilities: ProCapabilities,
  settings: ProSettings,
  activeTab: String,
  onSelectTab: (String) -> Unit,
  onSetIso: (Int?) -> Unit,
  onSetShutter: (Long?) -> Unit,
  onSetWb: (WbPreset) -> Unit,
  onSetFocus: (Float?) -> Unit,
  onReset: () -> Unit,
  modifier: Modifier = Modifier,
) {
  // Only show tabs this lens actually exposes!
  val tabs = buildList {
    if (capabilities.supportsManualExposure) {
      add("ISO")
      add("S")
    }
    if (capabilities.availableWbPresets.size > 1) {
      add("WB")
    }
    if (capabilities.supportsManualFocus) {
      add("MF")
    }
  }

  if (tabs.isEmpty()) {
    Box(
      modifier = modifier
        .padding(horizontal = 24.dp)
        .clip(CircleShape)
        .background(Color.Black.copy(alpha = 0.6f))
        .border(1.dp, ReticleColors.Hairline, CircleShape)
        .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
      Text(
        text = "MANUAL CONTROLS NOT EXPOSED ON THIS LENS",
        color = ReticleColors.Muted,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        letterSpacing = 0.8.sp,
      )
    }
    return
  }

  val currentTab = if (activeTab in tabs) activeTab else tabs.first()

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .clip(RoundedCornerShape(18.dp))
      .background(Color.Black.copy(alpha = 0.68f))
      .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
      .padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Parameter value selector row
    when (currentTab) {
      "ISO" -> {
        val range = capabilities.isoRange
        val stops = buildList {
          add(null)
          if (range != null) {
            listOf(50, 100, 200, 400, 800, 1600, 3200, 6400)
              .filter { it in range.lower..range.upper }
              .forEach { add(it) }
          }
        }
        LazyRow(
          contentPadding = PaddingValues(horizontal = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(stops) { iso ->
            ValueChip(
              label = iso?.toString() ?: "AUTO",
              active = settings.iso == iso,
              onClick = { onSetIso(iso) },
            )
          }
        }
      }
      "S" -> {
        val range = capabilities.exposureTimeRangeNs
        val stops = buildList {
          add(null)
          if (range != null) {
            ProSettings.SHUTTER_STOPS_NS
              .filter { it in range.lower..range.upper }
              .forEach { add(it) }
          }
        }
        LazyRow(
          contentPadding = PaddingValues(horizontal = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(stops) { ns ->
            ValueChip(
              label = ProSettings.formatShutter(ns),
              active = settings.shutterNs == ns,
              onClick = { onSetShutter(ns) },
            )
          }
        }
      }
      "WB" -> {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(capabilities.availableWbPresets) { wb ->
            ValueChip(
              label = wb.label,
              active = settings.wbPreset == wb,
              onClick = { onSetWb(wb) },
            )
          }
        }
      }
      "MF" -> {
        val maxD = capabilities.minFocusDistance.coerceAtLeast(0.1f)
        val isAuto = settings.focusDistance == null
        val sliderVal = ((settings.focusDistance ?: 0f) / maxD).coerceIn(0f, 1f)
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ValueChip(
            label = "AF",
            active = isAuto,
            onClick = { onSetFocus(null) },
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("∞", color = ReticleColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
          Slider(
            value = sliderVal,
            onValueChange = { frac -> onSetFocus((frac * maxD).coerceIn(0f, maxD)) },
            modifier = Modifier
              .weight(1f)
              .padding(horizontal = 6.dp),
            colors = SliderDefaults.colors(
              thumbColor = ReticleColors.Red,
              activeTrackColor = ReticleColors.White,
              inactiveTrackColor = Color.White.copy(alpha = 0.25f),
            ),
          )
          Text(
            text = if (isAuto) "AF" else "${((1f - sliderVal) * 100).roundToInt()}%",
            color = ReticleColors.White,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            modifier = Modifier.width(28.dp),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Bottom tabs + Reset button
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        tabs.forEach { tab ->
          val active = tab == currentTab
          val hasOverride = when (tab) {
            "ISO" -> settings.iso != null
            "S" -> settings.shutterNs != null
            "WB" -> settings.wbPreset != WbPreset.AUTO
            "MF" -> settings.focusDistance != null
            else -> false
          }
          val valueLabel = when (tab) {
            "ISO" -> settings.iso?.toString() ?: "A"
            "S" -> settings.shutterNs?.let { ProSettings.formatShutter(it) } ?: "A"
            "WB" -> settings.wbPreset.label
            "MF" -> if (settings.focusDistance == null) "AF" else "MF"
            else -> ""
          }
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable { onSelectTab(tab) }
              .padding(horizontal = 8.dp, vertical = 3.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (hasOverride) {
                Box(
                  modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(ReticleColors.Red),
                )
                Spacer(modifier = Modifier.width(3.dp))
              }
              Text(
                text = "$tab $valueLabel",
                color = if (active) ReticleColors.White else ReticleColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                fontSize = 9.sp,
                letterSpacing = 0.6.sp,
              )
            }
          }
        }
      }

      Text(
        text = "RESET",
        color = ReticleColors.Muted,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        letterSpacing = 0.8.sp,
        modifier = Modifier
          .clip(CircleShape)
          .clickable(onClick = onReset)
          .padding(horizontal = 8.dp, vertical = 4.dp),
      )
    }
  }
}

@Composable
private fun ValueChip(
  label: String,
  active: Boolean,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .clip(CircleShape)
      .background(if (active) ReticleColors.White else ReticleColors.SurfaceRaised)
      .border(1.dp, if (active) ReticleColors.White else ReticleColors.Hairline, CircleShape)
      .clickable(onClick = onClick)
      .padding(horizontal = 11.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = if (active) ReticleColors.Black else ReticleColors.White,
      fontFamily = FontFamily.Monospace,
      fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
      fontSize = 10.sp,
    )
  }
}
