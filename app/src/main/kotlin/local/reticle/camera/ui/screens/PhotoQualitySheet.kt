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
import local.reticle.camera.camera.HighResCapability
import local.reticle.camera.camera.JpegQualityOption
import local.reticle.camera.camera.PhotoAspectRatio
import local.reticle.camera.ui.components.DotMatrixText
import local.reticle.camera.ui.theme.ReticleColors

@Composable
fun PhotoQualityOverlay(
  highRes: HighResCapability?,
  is50MpSelected: Boolean,
  jpegQuality: JpegQualityOption,
  aspectRatio: PhotoAspectRatio,
  onSelect50Mp: (Boolean) -> Unit,
  onSelectJpegQuality: (JpegQualityOption) -> Unit,
  onSelectAspectRatio: (PhotoAspectRatio) -> Unit,
  onDismiss: () -> Unit,
) {
  val can50Mp = highRes?.supports50Mp == true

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
            text = "PHOTO",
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

      // Aspect Ratio selector (4:3 / 16:9 / 1:1)
      Text(
        text = "ASPECT RATIO",
        color = ReticleColors.Muted,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        letterSpacing = 1.4.sp,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PhotoAspectRatio.entries.forEach { ratio ->
          val active = ratio == aspectRatio
          Box(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(12.dp))
              .background(if (active) ReticleColors.White else ReticleColors.SurfaceRaised)
              .border(1.dp, if (active) ReticleColors.White else ReticleColors.Hairline, RoundedCornerShape(12.dp))
              .clickable { onSelectAspectRatio(ratio) }
              .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = ratio.label,
              color = if (active) ReticleColors.Black else ReticleColors.White,
              fontFamily = FontFamily.Monospace,
              fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
              fontSize = 11.sp,
              letterSpacing = 0.8.sp,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Text(
        text = "SENSOR RESOLUTION",
        color = ReticleColors.Muted,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        letterSpacing = 1.4.sp,
      )
      Spacer(modifier = Modifier.height(8.dp))

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MpOptionCard(
          title = "12MP",
          subtitle = highRes?.standardLabel ?: "Pixel-binned",
          active = !is50MpSelected,
          enabled = true,
          onClick = { onSelect50Mp(false) },
          modifier = Modifier.weight(1f),
        )
        MpOptionCard(
          title = if (can50Mp) "50MP" else "50MP N/A",
          subtitle = if (can50Mp) (highRes?.ultraLabel ?: "Full sensor") else "Not exposed",
          active = is50MpSelected && can50Mp,
          enabled = can50Mp,
          onClick = { onSelect50Mp(true) },
          modifier = Modifier.weight(1f),
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = highRes?.reason ?: "Checking Camera2 maximum-resolution mode…",
        color = if (can50Mp) ReticleColors.OffWhite else ReticleColors.Muted,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        lineHeight = 14.sp,
      )

      Spacer(modifier = Modifier.height(16.dp))

      Text(
        text = "JPEG QUALITY",
        color = ReticleColors.Muted,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        letterSpacing = 1.4.sp,
      )
      Spacer(modifier = Modifier.height(8.dp))

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        JpegQualityOption.entries.forEach { opt ->
          val active = opt == jpegQuality
          Box(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(12.dp))
              .background(if (active) ReticleColors.White else ReticleColors.SurfaceRaised)
              .border(1.dp, if (active) ReticleColors.White else ReticleColors.Hairline, RoundedCornerShape(12.dp))
              .clickable { onSelectJpegQuality(opt) }
              .padding(vertical = 11.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(
                text = opt.label,
                color = if (active) ReticleColors.Black else ReticleColors.White,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.8.sp,
              )
              Text(
                text = "${opt.qualityValue}%",
                color = if (active) ReticleColors.Black.copy(alpha = 0.7f) else ReticleColors.Muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MpOptionCard(
  title: String,
  subtitle: String,
  active: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .alpha(if (enabled) 1f else 0.45f)
      .clip(RoundedCornerShape(14.dp))
      .background(if (active) ReticleColors.White else ReticleColors.SurfaceRaised)
      .border(1.dp, if (active) ReticleColors.White else ReticleColors.Hairline, RoundedCornerShape(14.dp))
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 12.dp),
  ) {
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
        text = title,
        color = if (active) ReticleColors.Black else ReticleColors.White,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        letterSpacing = 0.8.sp,
      )
    }
    Spacer(modifier = Modifier.height(3.dp))
    Text(
      text = subtitle,
      color = if (active) ReticleColors.Black.copy(alpha = 0.75f) else ReticleColors.Muted,
      fontFamily = FontFamily.Monospace,
      fontSize = 9.sp,
    )
  }
}
