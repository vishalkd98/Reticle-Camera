package local.reticle.camera.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import local.reticle.camera.ui.theme.ReticleColors

/**
 * Minimal 5x7 dot-matrix heading renderer.
 * Gives Reticle crisp dot-style headings with zero bundled third-party font dependencies.
 */
@Composable
fun DotMatrixText(
  text: String,
  modifier: Modifier = Modifier,
  dotSize: Dp = 2.2.dp,
  dotSpacing: Dp = 0.9.dp,
  letterSpacingCols: Int = 1,
  color: Color = ReticleColors.White,
  accentLastChar: Boolean = false,
  accentColor: Color = ReticleColors.Red,
) {
  val upper = text.uppercase()
  val rows = 7
  val colsPerChar = 5
  val totalCols = if (upper.isEmpty()) 0 else {
    upper.length * colsPerChar + (upper.length - 1) * letterSpacingCols
  }

  val density = LocalDensity.current
  val dotPx = with(density) { dotSize.toPx() }
  val pitchPx = with(density) { (dotSize + dotSpacing).toPx() }
  val widthDp = with(density) { (totalCols * pitchPx - dotSpacing.toPx()).coerceAtLeast(0f).toDp() }
  val heightDp = with(density) { (rows * pitchPx - dotSpacing.toPx()).coerceAtLeast(0f).toDp() }

  Canvas(
    modifier = modifier
      .size(width = widthDp, height = heightDp)
      .semantics { contentDescription = text },
  ) {
    val radius = dotPx / 2f
    upper.forEachIndexed { charIndex, ch ->
      val glyph = DotGlyphs.map[ch] ?: DotGlyphs.blank
      val startCol = charIndex * (colsPerChar + letterSpacingCols)
      val drawColor = if (accentLastChar && charIndex == upper.lastIndex) accentColor else color
      for (r in 0 until rows) {
        val rowBits = glyph[r]
        for (c in 0 until colsPerChar) {
          if (rowBits[c] == '#') {
            val cx = (startCol + c) * pitchPx + radius
            val cy = r * pitchPx + radius
            drawCircle(color = drawColor, radius = radius, center = Offset(cx, cy))
          }
        }
      }
    }
  }
}

private object DotGlyphs {
  val blank = listOf(".....", ".....", ".....", ".....", ".....", ".....", ".....")

  val map: Map<Char, List<String>> = mapOf(
    ' ' to blank,
    '.' to listOf(".....", ".....", ".....", ".....", ".....", "..#..", "..#.."),
    ':' to listOf(".....", "..#..", ".....", ".....", ".....", "..#..", "....."),
    '-' to listOf(".....", ".....", ".....", ".###.", ".....", ".....", "....."),
    '/' to listOf("....#", "...#.", "...#.", "..#..", ".#...", ".#...", "#...."),
    'A' to listOf(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
    'B' to listOf("####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."),
    'C' to listOf(".####", "#....", "#....", "#....", "#....", "#....", ".####"),
    'D' to listOf("####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."),
    'E' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#####"),
    'F' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#...."),
    'G' to listOf(".####", "#....", "#....", "#..##", "#...#", "#...#", ".###."),
    'H' to listOf("#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
    'I' to listOf(".###.", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."),
    'J' to listOf("..###", "...#.", "...#.", "...#.", "#..#.", "#..#.", ".##.."),
    'K' to listOf("#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"),
    'L' to listOf("#....", "#....", "#....", "#....", "#....", "#....", "#####"),
    'M' to listOf("#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"),
    'N' to listOf("#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#"),
    'O' to listOf(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
    'P' to listOf("####.", "#...#", "#...#", "####.", "#....", "#....", "#...."),
    'Q' to listOf(".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"),
    'R' to listOf("####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"),
    'S' to listOf(".####", "#....", "#....", ".###.", "....#", "....#", "####."),
    'T' to listOf("#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."),
    'U' to listOf("#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
    'V' to listOf("#...#", "#...#", "#...#", "#...#", ".#.#.", ".#.#.", "..#.."),
    'W' to listOf("#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#"),
    'X' to listOf("#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"),
    'Y' to listOf("#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."),
    'Z' to listOf("#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"),
    '0' to listOf(".###.", "#..##", "#.#.#", "#.#.#", "##..#", "#...#", ".###."),
    '1' to listOf("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
    '2' to listOf(".###.", "#...#", "....#", "..##.", ".#...", "#....", "#####"),
    '3' to listOf("####.", "....#", "....#", ".###.", "....#", "....#", "####."),
    '4' to listOf("#...#", "#...#", "#...#", "#####", "....#", "....#", "....#"),
    '5' to listOf("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
    '6' to listOf(".###.", "#....", "####.", "#...#", "#...#", "#...#", ".###."),
    '7' to listOf("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
    '8' to listOf(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
    '9' to listOf(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."),
  )
}
