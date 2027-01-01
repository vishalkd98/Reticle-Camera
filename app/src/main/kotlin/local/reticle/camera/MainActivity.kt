package local.reticle.camera

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import local.reticle.camera.ui.screens.CameraScreen
import local.reticle.camera.ui.screens.ProbeScreen
import local.reticle.camera.ui.screens.Step1ViewModel
import local.reticle.camera.ui.theme.ReticleTheme

class MainActivity : ComponentActivity() {

  private val viewModel: Step1ViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    setContent {
      ReticleTheme {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()

        val cameraPermissionLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
          val audioGranted = ContextCompat.checkSelfPermission(
            this@MainActivity,
            Manifest.permission.RECORD_AUDIO,
          ) == PackageManager.PERMISSION_GRANTED
          viewModel.onPermissionChanged(applicationContext, granted, audioGranted)
        }

        val audioPermissionLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
          viewModel.onAudioPermissionResult(granted, applicationContext, startVideoAfter = true)
        }

        val cubeLutPicker = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
          if (uri != null) viewModel.importCubeLut(applicationContext, uri)
        }

        val exportPresetsLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
          if (uri != null) viewModel.exportPresets(applicationContext, uri)
        }

        val importPresetsLauncher = rememberLauncherForActivityResult(
          contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
          if (uri != null) viewModel.importPresets(applicationContext, uri)
        }

        LaunchedEffect(Unit) {
          val camGranted = ContextCompat.checkSelfPermission(
            this@MainActivity,
            Manifest.permission.CAMERA,
          ) == PackageManager.PERMISSION_GRANTED
          val audioGranted = ContextCompat.checkSelfPermission(
            this@MainActivity,
            Manifest.permission.RECORD_AUDIO,
          ) == PackageManager.PERMISSION_GRANTED
          viewModel.onPermissionChanged(applicationContext, camGranted, audioGranted)
        }

        if (uiState.showProbeScreen && uiState.hasCameraPermission) {
          BackHandler { viewModel.closeProbe() }
          ProbeScreen(viewModel = viewModel)
        } else {
          when {
            uiState.showPresetsSheet -> BackHandler { viewModel.closePresets() }
            uiState.showPhotoQualitySheet -> BackHandler { viewModel.closePhotoQuality() }
            uiState.showVideoConfigSheet -> BackHandler { viewModel.closeVideoConfig() }
            uiState.showSettingsSheet -> BackHandler { viewModel.closeSettings() }
          }
          CameraScreen(
            viewModel = viewModel,
            onRequestCameraPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
            onRequestAudioPermission = { audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            onImportCubeLut = { cubeLutPicker.launch(arrayOf("*/*")) },
            onExportPresets = { exportPresetsLauncher.launch("reticle-presets.json") },
            onImportPresets = { importPresetsLauncher.launch(arrayOf("application/json", "*/*")) },
          )
        }
      }
    }
  }
}
