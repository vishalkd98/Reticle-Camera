package local.reticle.camera.ui.screens

import androidx.camera.core.ImageCapture
import androidx.compose.ui.graphics.Color
import local.reticle.camera.camera.gl.ReticleSurfaceProcessor

enum class CameraMode(val label: String) {
  PHOTO("PHOTO"),
  VIDEO("VIDEO"),
  PRO("PRO"),
}

enum class FlashSetting(val label: String, val cameraXMode: Int, val usesTorch: Boolean = false) {
  OFF("OFF", ImageCapture.FLASH_MODE_OFF),
  AUTO("AUTO", ImageCapture.FLASH_MODE_AUTO),
  ON("ON", ImageCapture.FLASH_MODE_ON),
  TORCH("TORCH", ImageCapture.FLASH_MODE_OFF, usesTorch = true);

  fun next(isVideoMode: Boolean): FlashSetting = if (isVideoMode) {
    when (this) {
      TORCH -> OFF
      else -> TORCH
    }
  } else {
    when (this) {
      OFF -> AUTO
      AUTO -> ON
      ON -> TORCH
      TORCH -> OFF
    }
  }
}

enum class TimerSetting(val seconds: Int, val label: String) {
  OFF(0, "OFF"),
  THREE(3, "3S"),
  TEN(10, "10S");

  fun next(): TimerSetting = when (this) {
    OFF -> THREE
    THREE -> TEN
    TEN -> OFF
  }
}

enum class EffectOption(
  val id: String,
  val label: String,
  val glMode: Int,
  val swatchTop: Color,
  val swatchMid: Color,
  val swatchBottom: Color,
) {
  NONE("none", "OFF", ReticleSurfaceProcessor.MODE_NONE, Color(0xFF44444A), Color(0xFF28282C), Color(0xFF121214)),
  BW("bw", "B&W", ReticleSurfaceProcessor.MODE_BW, Color(0xFFD8D8D8), Color(0xFF6B6B6B), Color(0xFF101010)),
  WARM("warm", "WARM", ReticleSurfaceProcessor.MODE_WARM, Color(0xFFE0A46B), Color(0xFF9E5A35), Color(0xFF2B180E)),
  COOL("cool", "COOL", ReticleSurfaceProcessor.MODE_COOL, Color(0xFF7CA7C9), Color(0xFF3E6385), Color(0xFF112030)),
  VINTAGE("vintage", "VINT", ReticleSurfaceProcessor.MODE_VINTAGE, Color(0xFFCBB894), Color(0xFF7B6950), Color(0xFF2A241C)),
  CINEMATIC("cinematic", "CINE", ReticleSurfaceProcessor.MODE_CINEMATIC, Color(0xFF62929A), Color(0xFF3D5056), Color(0xFF281A14)),
}
