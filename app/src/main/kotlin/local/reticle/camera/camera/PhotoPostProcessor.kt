package local.reticle.camera.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin/Android Bitmap post-processor for:
 * 1) Exact aspect-ratio crop (4:3, 16:9, 1:1)
 * 2) Effect / .cube LUT baking (already implemented in PhotoEffectBaker)
 * 3) Minimal monochrome custom-text + date watermark
 */
object PhotoPostProcessor {

  fun cropToAspectRatio(src: Bitmap, ratio: PhotoAspectRatio): Bitmap {
    val targetLandscapeRatio = ratio.ratioValue ?: return src
    val w = src.width
    val h = src.height
    val isPortrait = h >= w
    val desiredRatio = if (isPortrait) 1f / targetLandscapeRatio else targetLandscapeRatio
    val currentRatio = w.toFloat() / h.toFloat()

    if (abs(currentRatio - desiredRatio) < 0.025f) return src

    val cropW: Int
    val cropH: Int
    if (currentRatio > desiredRatio) {
      cropH = h
      cropW = (h * desiredRatio).roundToInt().coerceIn(1, w)
    } else {
      cropW = w
      cropH = (w / desiredRatio).roundToInt().coerceIn(1, h)
    }

    val left = (w - cropW) / 2
    val top = (h - cropH) / 2
    return Bitmap.createBitmap(src, left, top, cropW, cropH)
  }

  fun applyWatermark(src: Bitmap, settings: WatermarkSettings): Bitmap {
    if (!settings.enabled) return src
    val cleanText = settings.text.trim()
    val dateStr = if (settings.includeDate) {
      SimpleDateFormat("yyyy.MM.dd · HH:mm", Locale.US).format(Date())
    } else ""
    if (cleanText.isEmpty() && dateStr.isEmpty()) return src

    val out = src.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(out)
    val minSide = min(out.width, out.height).toFloat()
    val barHeight = (minSide * 0.082f).coerceIn(56f, 340f)
    val padX = barHeight * 0.55f

    // Subtle dark editorial footer strip anchored cleanly at the bottom edge.
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(185, 8, 8, 10)
      style = Paint.Style.FILL
    }
    canvas.drawRect(0f, out.height - barHeight, out.width.toFloat(), out.height.toFloat(), bgPaint)

    // Signature tiny red pip dot on the left.
    val dotR = barHeight * 0.085f
    val cy = out.height - barHeight / 2f
    val redPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(255, 43, 43)
      style = Paint.Style.FILL
    }
    canvas.drawCircle(padX + dotR, cy, dotR, redPaint)

    val mainTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      textSize = barHeight * 0.29f
      letterSpacing = 0.08f
    }
    val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(200, 220, 220, 225)
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
      textSize = barHeight * 0.24f
      letterSpacing = 0.05f
      textAlign = Paint.Align.RIGHT
    }

    val textBounds = Rect()
    if (cleanText.isNotEmpty()) {
      mainTextPaint.getTextBounds(cleanText, 0, cleanText.length, textBounds)
      canvas.drawText(
        cleanText.uppercase(Locale.US),
        padX + dotR * 3.6f,
        cy + textBounds.height() / 2f - 1f,
        mainTextPaint,
      )
    }
    if (dateStr.isNotEmpty()) {
      datePaint.getTextBounds(dateStr, 0, dateStr.length, textBounds)
      canvas.drawText(
        dateStr,
        out.width - padX,
        cy + textBounds.height() / 2f - 1f,
        datePaint,
      )
    }
    return out
  }
}
