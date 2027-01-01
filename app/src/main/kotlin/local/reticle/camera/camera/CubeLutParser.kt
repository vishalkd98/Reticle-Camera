package local.reticle.camera.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor
import kotlin.math.roundToInt

data class CubeLut(
  val id: String,
  val name: String,
  val size: Int,
  /** RGB floats length = size * size * size * 3, indexed by ((b * size + g) * size + r) * 3 */
  val data: FloatArray,
  val filePath: String? = null,
) {
  /**
   * Packs the 3D LUT into a 2D atlas bitmap of width (size * size) and height (size).
   * Blue slice index goes along X tiles; green goes along Y; red goes along X within each tile.
   * Works on ALL OpenGL ES 2.0 / 3.0 GPUs without requiring GL_TEXTURE_3D.
   */
  fun toAtlasBitmap(): Bitmap {
    val w = size * size
    val h = size
    val pixels = IntArray(w * h)
    for (b in 0 until size) {
      for (g in 0 until size) {
        val rowOffset = g * w + b * size
        for (r in 0 until size) {
          val i = ((b * size + g) * size + r) * 3
          val ri = (data[i].coerceIn(0f, 1f) * 255f).roundToInt()
          val gi = (data[i + 1].coerceIn(0f, 1f) * 255f).roundToInt()
          val bi = (data[i + 2].coerceIn(0f, 1f) * 255f).roundToInt()
          pixels[rowOffset + r] = Color.rgb(ri, gi, bi)
        }
      }
    }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
  }

  /**
   * Optional RGBA byte buffer directly matching OpenGL glTexImage2D(GL_RGBA, GL_UNSIGNED_BYTE).
   */
  fun toAtlasRgbaBytes(): ByteBuffer {
    val w = size * size
    val h = size
    val buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
    for (g in 0 until size) {
      for (b in 0 until size) {
        for (r in 0 until size) {
          val i = ((b * size + g) * size + r) * 3
          buf.put((data[i].coerceIn(0f, 1f) * 255f).roundToInt().toByte())
          buf.put((data[i + 1].coerceIn(0f, 1f) * 255f).roundToInt().toByte())
          buf.put((data[i + 2].coerceIn(0f, 1f) * 255f).roundToInt().toByte())
          buf.put(255.toByte())
        }
      }
    }
    buf.position(0)
    return buf
  }
}

data class SavedLutEntry(
  val id: String,
  val name: String,
  val file: File,
)

object CubeLutRepository {
  private fun lutDir(context: Context): File = File(context.filesDir, "luts").apply { mkdirs() }

  fun listSavedLuts(context: Context): List<SavedLutEntry> {
    return lutDir(context)
      .listFiles { f -> f.isFile && f.extension.equals("cube", ignoreCase = true) }
      .orEmpty()
      .sortedBy { it.name.lowercase() }
      .map { file ->
        SavedLutEntry(
          id = "lut_${file.name}",
          name = file.nameWithoutExtension.take(10).uppercase(),
          file = file,
        )
      }
  }

  suspend fun importFromUri(context: Context, uri: Uri, displayName: String?): Result<CubeLut> =
    withContext(Dispatchers.IO) {
      runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use {
          it.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("Could not read selected file.")

        val baseName = (displayName ?: "custom_lut.cube")
          .replace(Regex("[^A-Za-z0-9._-]"), "_")
          .let { if (it.endsWith(".cube", ignoreCase = true)) it else "$it.cube" }

        val parsed = CubeLutParser.parse(
          id = "lut_$baseName",
          name = baseName.removeSuffix(".cube").removeSuffix(".CUBE").take(10).uppercase(),
          text = raw,
        )

        val target = File(lutDir(context), baseName)
        target.writeText(raw, Charsets.UTF_8)
        parsed.copy(filePath = target.absolutePath)
      }
    }

  suspend fun loadLut(entry: SavedLutEntry): Result<CubeLut> = withContext(Dispatchers.IO) {
    runCatching {
      val text = entry.file.readText(Charsets.UTF_8)
      CubeLutParser.parse(entry.id, entry.name, text).copy(filePath = entry.file.absolutePath)
    }
  }

  fun deleteLut(entry: SavedLutEntry) {
    runCatching { entry.file.delete() }
  }
}

object CubeLutParser {
  fun parse(id: String, name: String, text: String): CubeLut {
    var lutSize = 0
    val floats = ArrayList<Float>(33 * 33 * 33 * 3)

    text.lineSequence().forEach { rawLine ->
      val line = rawLine.substringBefore('#').trim()
      if (line.isEmpty()) return@forEach

      val upper = line.uppercase()
      when {
        upper.startsWith("LUT_3D_SIZE") -> {
          lutSize = line.substringAfter(' ').trim().toIntOrNull()
            ?: error("Invalid LUT_3D_SIZE line.")
          if (lutSize < 2 || lutSize > 65) {
            error("Unsupported LUT_3D_SIZE: $lutSize (expected 2–65).")
          }
        }
        upper.startsWith("TITLE") ||
          upper.startsWith("DOMAIN_MIN") ||
          upper.startsWith("DOMAIN_MAX") ||
          upper.startsWith("LUT_1D_SIZE") -> {
          if (upper.startsWith("LUT_1D_SIZE")) {
            error("1D .cube LUTs are not supported — please import a 3D .cube LUT.")
          }
        }
        else -> {
          val parts = line.split(Regex("\\s+"))
          if (parts.size >= 3) {
            val r = parts[0].toFloatOrNull()
            val g = parts[1].toFloatOrNull()
            val b = parts[2].toFloatOrNull()
            if (r != null && g != null && b != null) {
              floats.add(r.coerceIn(0f, 1f))
              floats.add(g.coerceIn(0f, 1f))
              floats.add(b.coerceIn(0f, 1f))
            }
          }
        }
      }
    }

    if (lutSize == 0) error("Missing LUT_3D_SIZE in .cube file.")
    val expected = lutSize * lutSize * lutSize * 3
    if (floats.size < expected) {
      error("Incomplete .cube file: got ${floats.size / 3} entries, expected ${expected / 3}.")
    }

    return CubeLut(
      id = id,
      name = name,
      size = lutSize,
      data = floats.subList(0, expected).toFloatArray(),
    )
  }
}

/**
 * Exact matching CPU effect & 3D LUT baker for saved JPEG photos.
 * Keeps photo output consistent with the OpenGL shader running on live preview and recorded video.
 */
object PhotoEffectBaker {

  fun apply(
    src: Bitmap,
    effectId: String,
    strength: Float,
    lut: CubeLut?,
  ): Bitmap {
    val s = strength.coerceIn(0f, 1f)
    if (effectId == "none" || s <= 0.005f) return src
    if (effectId.startsWith("lut_") && lut == null) return src

    val w = src.width
    val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)

    for (i in pixels.indices) {
      val c = pixels[i]
      val r = ((c ushr 16) and 0xFF) / 255f
      val g = ((c ushr 8) and 0xFF) / 255f
      val b = (c and 0xFF) / 255f

      var nr = r
      var ng = g
      var nb = b

      when {
        effectId == "bw" -> {
          val luma = 0.299f * r + 0.587f * g + 0.114f * b
          val contrasted = ((luma - 0.5f) * 1.18f + 0.5f).coerceIn(0f, 1f)
          nr = contrasted; ng = contrasted; nb = contrasted
        }
        effectId == "warm" -> {
          nr = (r * 1.09f + 0.03f).coerceIn(0f, 1f)
          ng = (g * 1.02f + 0.01f).coerceIn(0f, 1f)
          nb = (b * 0.86f).coerceIn(0f, 1f)
        }
        effectId == "cool" -> {
          nr = (r * 0.88f).coerceIn(0f, 1f)
          ng = (g * 1.01f).coerceIn(0f, 1f)
          nb = (b * 1.12f + 0.03f).coerceIn(0f, 1f)
        }
        effectId == "vintage" -> {
          val tr = 0.393f * r + 0.769f * g + 0.189f * b
          val tg = 0.349f * r + 0.686f * g + 0.168f * b
          val tb = 0.272f * r + 0.534f * g + 0.131f * b
          nr = (tr * 0.84f + r * 0.16f + 0.05f).coerceIn(0f, 1f)
          ng = (tg * 0.84f + g * 0.16f + 0.04f).coerceIn(0f, 1f)
          nb = (tb * 0.78f + b * 0.22f + 0.05f).coerceIn(0f, 1f)
        }
        effectId == "cinematic" -> {
          val luma = 0.299f * r + 0.587f * g + 0.114f * b
          val shadowW = (1f - luma).coerceIn(0f, 1f)
          val highW = luma.coerceIn(0f, 1f)
          nr = ((r - 0.5f) * 1.12f + 0.5f + highW * 0.07f - shadowW * 0.05f).coerceIn(0f, 1f)
          ng = ((g - 0.5f) * 1.08f + 0.5f + shadowW * 0.02f).coerceIn(0f, 1f)
          nb = ((b - 0.5f) * 1.08f + 0.5f + shadowW * 0.08f - highW * 0.05f).coerceIn(0f, 1f)
        }
        effectId.startsWith("lut_") && lut != null -> {
          val sz = lut.size
          val maxIdx = (sz - 1).toFloat()
          val rf = r * maxIdx
          val gf = g * maxIdx
          val bf = b * maxIdx
          val r0 = floor(rf).toInt().coerceIn(0, sz - 1)
          val g0 = floor(gf).toInt().coerceIn(0, sz - 1)
          val b0 = floor(bf).toInt().coerceIn(0, sz - 1)
          val r1 = (r0 + 1).coerceAtMost(sz - 1)
          val g1 = (g0 + 1).coerceAtMost(sz - 1)
          val b1 = (b0 + 1).coerceAtMost(sz - 1)
          val fr = rf - r0
          val fg = gf - g0
          val fb = bf - b0

          fun sample(ri: Int, gi: Int, bi: Int, ch: Int): Float =
            lut.data[((bi * sz + gi) * sz + ri) * 3 + ch]

          fun tri(ch: Int): Float {
            val c000 = sample(r0, g0, b0, ch)
            val c100 = sample(r1, g0, b0, ch)
            val c010 = sample(r0, g1, b0, ch)
            val c110 = sample(r1, g1, b0, ch)
            val c001 = sample(r0, g0, b1, ch)
            val c101 = sample(r1, g0, b1, ch)
            val c011 = sample(r0, g1, b1, ch)
            val c111 = sample(r1, g1, b1, ch)
            val c00 = c000 + (c100 - c000) * fr
            val c10 = c010 + (c110 - c010) * fr
            val c01 = c001 + (c101 - c001) * fr
            val c11 = c011 + (c111 - c011) * fr
            val c0 = c00 + (c10 - c00) * fg
            val c1 = c01 + (c11 - c01) * fg
            return c0 + (c1 - c0) * fb
          }
          nr = tri(0).coerceIn(0f, 1f)
          ng = tri(1).coerceIn(0f, 1f)
          nb = tri(2).coerceIn(0f, 1f)
        }
      }

      val outR = ((r + (nr - r) * s) * 255f).roundToInt().coerceIn(0, 255)
      val outG = ((g + (ng - g) * s) * 255f).roundToInt().coerceIn(0, 255)
      val outB = ((b + (nb - b) * s) * 255f).roundToInt().coerceIn(0, 255)
      pixels[i] = (c and 0xFF000000.toInt()) or (outR shl 16) or (outG shl 8) or outB
    }

    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
  }
}
