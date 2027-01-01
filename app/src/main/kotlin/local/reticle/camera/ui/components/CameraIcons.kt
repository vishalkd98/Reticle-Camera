package local.reticle.camera.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import local.reticle.camera.ui.screens.FlashSetting
import local.reticle.camera.ui.theme.ReticleColors

@Composable
fun FlashIcon(
  setting: FlashSetting,
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
  tint: Color = ReticleColors.White,
) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val stroke = 1.6.dp.toPx()

    val bolt = Path().apply {
      moveTo(w * 0.58f, h * 0.12f)
      lineTo(w * 0.24f, h * 0.54f)
      lineTo(w * 0.50f, h * 0.54f)
      lineTo(w * 0.42f, h * 0.88f)
      lineTo(w * 0.76f, h * 0.44f)
      lineTo(w * 0.50f, h * 0.44f)
      close()
    }

    when (setting) {
      FlashSetting.ON -> {
        drawPath(bolt, color = ReticleColors.Red)
      }
      FlashSetting.TORCH -> {
        drawPath(bolt, color = ReticleColors.White)
        drawCircle(
          color = ReticleColors.Red,
          radius = 2.6.dp.toPx(),
          center = Offset(w * 0.80f, h * 0.22f),
        )
      }
      FlashSetting.AUTO -> {
        drawPath(
          bolt,
          color = tint,
          style = Stroke(width = stroke, join = StrokeJoin.Round, cap = StrokeCap.Round),
        )
        drawCircle(
          color = ReticleColors.Red,
          radius = 2.1.dp.toPx(),
          center = Offset(w * 0.80f, h * 0.80f),
        )
      }
      FlashSetting.OFF -> {
        drawPath(
          bolt,
          color = tint.copy(alpha = 0.65f),
          style = Stroke(width = stroke, join = StrokeJoin.Round, cap = StrokeCap.Round),
        )
        drawLine(
          color = tint,
          start = Offset(w * 0.16f, h * 0.16f),
          end = Offset(w * 0.84f, h * 0.84f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
      }
    }
  }
}

@Composable
fun TimerIcon(
  active: Boolean,
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
  tint: Color = ReticleColors.White,
) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val stroke = 1.6.dp.toPx()
    val c = Offset(w * 0.5f, h * 0.56f)
    val r = w * 0.34f
    val drawColor = if (active) ReticleColors.Red else tint

    drawLine(
      color = drawColor,
      start = Offset(w * 0.38f, h * 0.12f),
      end = Offset(w * 0.62f, h * 0.12f),
      strokeWidth = stroke,
      cap = StrokeCap.Round,
    )
    drawLine(
      color = drawColor,
      start = Offset(w * 0.50f, h * 0.12f),
      end = Offset(w * 0.50f, h * 0.22f),
      strokeWidth = stroke,
      cap = StrokeCap.Round,
    )
    drawCircle(
      color = drawColor,
      radius = r,
      center = c,
      style = Stroke(width = stroke),
    )
    drawLine(
      color = drawColor,
      start = c,
      end = Offset(c.x, c.y - r * 0.62f),
      strokeWidth = stroke,
      cap = StrokeCap.Round,
    )
    if (active) {
      drawLine(
        color = drawColor,
        start = c,
        end = Offset(c.x + r * 0.45f, c.y + r * 0.1f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
      )
    }
  }
}

@Composable
fun SettingsSliderIcon(
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
  tint: Color = ReticleColors.White,
) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val stroke = 1.5.dp.toPx()
    val knobR = 2.1.dp.toPx()
    val ys = listOf(0.26f, 0.50f, 0.74f)
    val ks = listOf(0.68f, 0.32f, 0.58f)

    ys.forEachIndexed { idx, yf ->
      val y = h * yf
      val kx = w * ks[idx]
      drawLine(tint.copy(alpha = 0.75f), Offset(w * 0.14f, y), Offset(kx - knobR * 1.4f, y), stroke, StrokeCap.Round)
      drawLine(tint.copy(alpha = 0.75f), Offset(kx + knobR * 1.4f, y), Offset(w * 0.86f, y), stroke, StrokeCap.Round)
      drawCircle(color = if (idx == 1) ReticleColors.Red else tint, radius = knobR, center = Offset(kx, y))
    }
  }
}

@Composable
fun EffectsRingsIcon(
  active: Boolean,
  modifier: Modifier = Modifier,
  size: Dp = 16.dp,
  tint: Color = ReticleColors.White,
) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val r = w * 0.27f
    val stroke = 1.4.dp.toPx()
    drawCircle(tint, r, Offset(w * 0.38f, h * 0.56f), style = Stroke(stroke))
    drawCircle(if (active) ReticleColors.Red else tint, r, Offset(w * 0.62f, h * 0.56f), style = Stroke(stroke))
    drawCircle(if (active) ReticleColors.Red else tint, r, Offset(w * 0.50f, h * 0.34f), style = Stroke(stroke))
  }
}

@Composable
fun FlipArrowsIcon(
  isFrontActive: Boolean,
  modifier: Modifier = Modifier,
  size: Dp = 22.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round)
    drawArc(
      color = ReticleColors.White,
      startAngle = 210f,
      sweepAngle = 120f,
      useCenter = false,
      style = stroke,
    )
    drawArc(
      color = ReticleColors.White,
      startAngle = 30f,
      sweepAngle = 120f,
      useCenter = false,
      style = stroke,
    )
    drawCircle(
      color = if (isFrontActive) ReticleColors.Red else ReticleColors.White,
      radius = 2.4.dp.toPx(),
    )
  }
}

@Composable
fun GridFrameIcon(
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
  tint: Color = ReticleColors.White,
) {
  Canvas(modifier = modifier.size(size)) {
    val pad = this.size.width * 0.14f
    val s = this.size.width - pad * 2f
    val stroke = 1.3.dp.toPx()
    drawRoundRect(
      color = tint,
      topLeft = Offset(pad, pad),
      size = Size(s, s),
      cornerRadius = CornerRadius(2.dp.toPx()),
      style = Stroke(stroke),
    )
    drawLine(tint, Offset(pad + s / 3f, pad), Offset(pad + s / 3f, pad + s), stroke * 0.8f)
    drawLine(tint, Offset(pad + 2f * s / 3f, pad), Offset(pad + 2f * s / 3f, pad + s), stroke * 0.8f)
    drawLine(tint, Offset(pad, pad + s / 3f), Offset(pad + s, pad + s / 3f), stroke * 0.8f)
    drawLine(tint, Offset(pad, pad + 2f * s / 3f), Offset(pad + s, pad + 2f * s / 3f), stroke * 0.8f)
  }
}

@Composable
fun PauseBarsIcon(
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
  tint: Color = ReticleColors.White,
) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    drawRoundRect(
      color = tint,
      topLeft = Offset(w * 0.24f, h * 0.20f),
      size = Size(w * 0.18f, h * 0.60f),
      cornerRadius = CornerRadius(2.dp.toPx()),
    )
    drawRoundRect(
      color = tint,
      topLeft = Offset(w * 0.58f, h * 0.20f),
      size = Size(w * 0.18f, h * 0.60f),
      cornerRadius = CornerRadius(2.dp.toPx()),
    )
  }
}

@Composable
fun PlayTriangleIcon(
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
  tint: Color = ReticleColors.Red,
) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val path = Path().apply {
      moveTo(w * 0.28f, h * 0.18f)
      lineTo(w * 0.82f, h * 0.50f)
      lineTo(w * 0.28f, h * 0.82f)
      close()
    }
    drawPath(path, color = tint)
  }
}

@Composable
fun MicToggleIcon(
  enabled: Boolean,
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
  tint: Color = ReticleColors.White,
) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height
    val stroke = 1.5.dp.toPx()
    val drawColor = if (enabled) tint else tint.copy(alpha = 0.55f)
    drawRoundRect(
      color = drawColor,
      topLeft = Offset(w * 0.36f, h * 0.14f),
      size = Size(w * 0.28f, h * 0.44f),
      cornerRadius = CornerRadius(w * 0.14f),
      style = Stroke(stroke),
    )
    drawArc(
      color = drawColor,
      startAngle = 0f,
      sweepAngle = 180f,
      useCenter = false,
      topLeft = Offset(w * 0.22f, h * 0.28f),
      size = Size(w * 0.56f, h * 0.40f),
      style = Stroke(stroke, cap = StrokeCap.Round),
    )
    drawLine(drawColor, Offset(w * 0.50f, h * 0.68f), Offset(w * 0.50f, h * 0.86f), stroke, StrokeCap.Round)
    drawLine(drawColor, Offset(w * 0.34f, h * 0.86f), Offset(w * 0.66f, h * 0.86f), stroke, StrokeCap.Round)
    if (!enabled) {
      drawLine(ReticleColors.Red, Offset(w * 0.16f, h * 0.16f), Offset(w * 0.84f, h * 0.84f), stroke, StrokeCap.Round)
    }
  }
}

@Composable
fun SnapshotIcon(
  modifier: Modifier = Modifier,
  size: Dp = 20.dp,
  tint: Color = ReticleColors.White,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.6.dp.toPx()
    drawCircle(color = tint, radius = this.size.minDimension * 0.38f, style = Stroke(stroke))
    drawCircle(color = tint, radius = this.size.minDimension * 0.18f)
  }
}
