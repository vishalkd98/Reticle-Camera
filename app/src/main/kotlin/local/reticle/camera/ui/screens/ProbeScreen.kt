package local.reticle.camera.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import local.reticle.camera.camera.CameraDetail
import local.reticle.camera.ui.components.DotMatrixText
import local.reticle.camera.ui.theme.ReticleColors
import kotlin.math.roundToInt

@Composable
fun ProbeScreen(viewModel: Step1ViewModel) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val report = uiState.probeReport

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(ReticleColors.Black)
      .statusBarsPadding()
      .navigationBarsPadding(),
  ) {
    // Header
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        ActionPill(label = "←", onClick = { viewModel.closeProbe() })
        Spacer(modifier = Modifier.width(12.dp))
        DotMatrixText(
          text = "PROBE",
          dotSize = 2.dp,
          dotSpacing = 0.8.dp,
          color = ReticleColors.White,
        )
      }

      if (report != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ActionPill(
            label = "COPY",
            accent = true,
            onClick = {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cm.setPrimaryClip(ClipData.newPlainText("Reticle Camera2 Probe", report.toTextReport()))
              viewModel.notifyCopied()
            },
          )
          ActionPill(
            label = "SAVE",
            onClick = { viewModel.saveProbeReportToDownloads(context.applicationContext) },
          )
        }
      }
    }

    if (uiState.statusMessage != null) {
      Box(
        modifier = Modifier
          .padding(horizontal = 20.dp, vertical = 4.dp)
          .clip(CircleShape)
          .background(ReticleColors.RedDim)
          .border(1.dp, ReticleColors.Red, CircleShape)
          .padding(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Text(
          text = uiState.statusMessage.orEmpty(),
          color = ReticleColors.White,
          fontFamily = FontFamily.Monospace,
          fontSize = 10.sp,
          letterSpacing = 1.sp,
        )
      }
    }

    if (report == null) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
          text = if (uiState.isProbing) "SCANNING CAMERA2 API..." else "NO REPORT YET",
          color = ReticleColors.Muted,
          fontFamily = FontFamily.Monospace,
          fontSize = 12.sp,
          letterSpacing = 1.2.sp,
        )
      }
      return
    }

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Spacer(modifier = Modifier.height(4.dp))
        SectionCard(title = "DEVICE") {
          KeyValueRow("MODEL", report.deviceModel)
          KeyValueRow("HARDWARE", report.deviceHardware)
          KeyValueRow("BUILD", report.osDisplay)
          KeyValueRow("ANDROID", "${report.androidRelease} (API ${report.sdkInt})")
          KeyValueRow("EXPOSED IDS", report.cameras.size.toString())
        }
      }

      item {
        val s = report.summary
        SectionCard(title = "SUMMARY FOR STEP 2") {
          KeyValueRow("ULTRAWIDE 0.6x", s.ultrawideSupport, highlight = s.ultrawideViaZoom || s.ultrawideCameraId != null)
          KeyValueRow("ZOOM RANGE", s.rearZoomRangeText)
          KeyValueRow("REAR 4K30", if (s.rear4k30) "YES" else "NO", highlight = s.rear4k30)
          KeyValueRow("REAR 1080p60", if (s.rear1080p60) "YES" else "NO", highlight = s.rear1080p60)
          KeyValueRow("REAR 1080p120", if (s.rear1080p120) "YES" else "NO", highlight = s.rear1080p120)
          KeyValueRow("FRONT 1080p60", if (s.front1080p60) "YES" else "NO", highlight = s.front1080p60)
          KeyValueRow("MANUAL ISO", if (s.manualIso) "YES" else "NO", highlight = s.manualIso)
          KeyValueRow("MANUAL SHUTTER", if (s.manualShutter) "YES" else "NO", highlight = s.manualShutter)
          KeyValueRow("MANUAL FOCUS (1x)", if (s.manualFocusMain) "YES" else "NO", highlight = s.manualFocusMain)
          KeyValueRow("MANUAL FOCUS (0.6x)", if (s.manualFocusUltrawide) "YES" else "FIXED", highlight = s.manualFocusUltrawide)
          KeyValueRow("MANUAL WB / CCM", if (s.manualWb) "YES" else "NO", highlight = s.manualWb)
          KeyValueRow("OIS (MAIN)", if (s.oisMain) "YES" else "NO", highlight = s.oisMain)
          KeyValueRow("FLASH (MAIN)", if (s.flashMain) "YES" else "NO", highlight = s.flashMain)
          KeyValueRow("RAW DNG (MAIN)", if (s.rawMain) "YES" else "NO", highlight = s.rawMain)
        }
      }

      items(report.cameras, key = { it.id }) { cam ->
        CameraDetailCard(cam)
      }

      item {
        Spacer(modifier = Modifier.height(20.dp))
      }
    }
  }
}

@Composable
private fun CameraDetailCard(cam: CameraDetail) {
  val title = buildString {
    append("ID ${cam.id} · ${cam.facing}")
    if (cam.isPhysicalSubCamera) append(" [SUB]")
  }
  SectionCard(title = title) {
    KeyValueRow("HW LEVEL", cam.hardwareLevel, highlight = cam.hardwareLevel == "FULL" || cam.hardwareLevel == "LEVEL_3")
    if (cam.physicalIds.isNotEmpty()) {
      KeyValueRow("SUB-IDS", cam.physicalIds.joinToString(", "))
    }
    KeyValueRow("SENSOR", "${cam.pixelArray ?: "n/a"} (${cam.megapixels?.let { "%.1fMP".format(it) } ?: "n/a"})")
    KeyValueRow("FOCAL / f", "${cam.focalLengthsMm.joinToString(",") { "%.2fmm".format(it) }} / f/${cam.apertures.joinToString(",")}")
    KeyValueRow("ZOOM", cam.zoomRange?.let { "%.2fx – %.2fx".format(it.lower, it.upper) } ?: "n/a")
    KeyValueRow("ISO", cam.isoRange?.let { "${it.lower} – ${it.upper}" } ?: "NO")
    KeyValueRow("SHUTTER", cam.exposureTimeRangeNs?.let { "${fmtExp(it.lower)} – ${fmtExp(it.upper)}" } ?: "NO")
    KeyValueRow("FOCUS", cam.minFocusDistance?.let { if (it <= 0f) "FIXED (0)" else "%.2f D".format(it) } ?: "n/a")
    KeyValueRow("EV COMP", cam.evRangeText ?: "n/a")
    KeyValueRow("OIS", cam.oisModes.joinToString(", ").ifEmpty { "NONE" })
    KeyValueRow("CAMX VIDEO", cam.cameraXVideoQualities.joinToString(", ").ifEmpty { "NONE" })
    if (cam.highSpeedVideoConfigs.isNotEmpty()) {
      KeyValueRow("HIGH SPEED", cam.highSpeedVideoConfigs.joinToString("\n"))
    }
    KeyValueRow("FPS RANGES", cam.fpsRanges.joinToString(" ").ifEmpty { "n/a" })
    KeyValueRow("JPEG 4:3", cam.topJpeg4x3 ?: "n/a")
    KeyValueRow("JPEG 16:9", cam.topJpeg16x9 ?: "n/a")
    KeyValueRow("JPEG 1:1", cam.topJpeg1x1 ?: "n/a")
    KeyValueRow("RAW", cam.rawSizes.take(2).joinToString(", ").ifEmpty { "NONE" })
    KeyValueRow("AWB", cam.awbModes.joinToString(", ").ifEmpty { "n/a" })
  }
}

@Composable
private fun SectionCard(
  title: String,
  content: @Composable () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(ReticleColors.Surface)
      .border(1.dp, ReticleColors.Hairline, RoundedCornerShape(16.dp))
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(7.dp),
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
        text = title,
        color = ReticleColors.White,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 1.4.sp,
      )
    }
    Spacer(modifier = Modifier.height(2.dp))
    content()
  }
}

@Composable
private fun KeyValueRow(
  key: String,
  value: String,
  highlight: Boolean = false,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = key,
      color = ReticleColors.Muted,
      fontFamily = FontFamily.Monospace,
      fontSize = 10.sp,
      modifier = Modifier.weight(0.45f),
    )
    Text(
      text = value,
      color = if (highlight) ReticleColors.White else ReticleColors.OffWhite,
      fontFamily = FontFamily.Monospace,
      fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
      fontSize = 10.sp,
      modifier = Modifier.weight(0.55f),
    )
  }
}

@Composable
private fun ActionPill(
  label: String,
  accent: Boolean = false,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .clip(CircleShape)
      .background(if (accent) ReticleColors.White else ReticleColors.SurfaceRaised)
      .border(1.dp, if (accent) ReticleColors.White else ReticleColors.HairlineStrong, CircleShape)
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 7.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = if (accent) ReticleColors.Black else ReticleColors.White,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.SemiBold,
      fontSize = 10.sp,
      letterSpacing = 1.sp,
    )
  }
}

private fun fmtExp(ns: Long): String {
  if (ns <= 0L) return "0s"
  val sec = ns / 1_000_000_000.0
  return if (sec >= 0.5) {
    "%.2fs".format(sec)
  } else {
    "1/${(1.0 / sec).roundToInt().coerceAtLeast(1)}s"
  }
}
