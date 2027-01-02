package local.reticle.camera.camera

import android.media.MediaCodecList
import android.media.MediaFormat
import android.util.Range
import androidx.camera.video.Quality
import kotlin.math.roundToInt

enum class VideoResolution(val label: String, val shortLabel: String, val quality: Quality) {
  UHD_4K("4K", "4K", Quality.UHD),
  FHD_1080P("1080p", "1080", Quality.FHD),
  HD_720P("720p", "720", Quality.HD);

  companion object {
    fun fromQuality(q: Quality): VideoResolution? = entries.firstOrNull { it.quality == q }
  }
}

enum class VideoFps(val value: Int, val label: String) {
  FPS_30(30, "30"),
  FPS_60(60, "60"),
  FPS_120(120, "120");
}

enum class VideoQualityPreset(val label: String, val bitrateScale: Float) {
  HIGH("HIGH", 1.0f),
  MEDIUM("MED", 0.62f),
  LOW("LOW", 0.35f);
}

enum class VideoCodecOption(val label: String) {
  H264("H.264"),
  H265("H.265"),
}

enum class RecordingPhase {
  IDLE,
  RECORDING,
  PAUSED,
}

data class VideoCombo(
  val resolution: VideoResolution,
  val fps: VideoFps,
  val isHighSpeed: Boolean,
  val fpsRange: Range<Int>,
  val isSlowMotion: Boolean = false,
) {
  val key: String get() = "${resolution.name}_${fps.value}"
  val badge: String get() = "${resolution.shortLabel}·${fps.label}"
}

object VideoBitrateEstimator {
  private const val AUDIO_BPS = 128_000

  fun videoBitrateBps(
    resolution: VideoResolution,
    fps: VideoFps,
    preset: VideoQualityPreset,
  ): Int {
    val base4k30 = when (resolution) {
      VideoResolution.UHD_4K -> 42_000_000f
      VideoResolution.FHD_1080P -> 16_000_000f
      VideoResolution.HD_720P -> 8_000_000f
    }
    val fpsFactor = when (fps) {
      VideoFps.FPS_30 -> 1.0f
      VideoFps.FPS_60 -> 1.45f
      VideoFps.FPS_120 -> 2.1f
    }
    return (base4k30 * fpsFactor * preset.bitrateScale).roundToInt()
  }

  fun estimatedMbPerMin(
    resolution: VideoResolution,
    fps: VideoFps,
    preset: VideoQualityPreset,
    audioEnabled: Boolean,
  ): Int {
    val totalBps = videoBitrateBps(resolution, fps, preset) + if (audioEnabled) AUDIO_BPS else 0
    return ((totalBps.toDouble() * 60.0) / 8.0 / 1_000_000.0).roundToInt().coerceAtLeast(1)
  }

  fun hasHardwareHevcEncoder(): Boolean = runCatching {
    MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
      info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true) }
    }
  }.getOrDefault(false)
}
