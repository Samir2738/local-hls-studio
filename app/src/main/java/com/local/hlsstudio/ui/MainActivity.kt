package com.local.hlsstudio.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.hlsstudio.ui.screen.StudioScreen
import com.local.hlsstudio.ui.theme.LocalHlsStudioTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            LocalHlsStudioTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                val pickMp4Launcher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        viewModel.onVideoPicked(uri)
                    }
                }

                val permissionsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) {
                    // Proceed with foreground conversion even if POST_NOTIFICATIONS is denied;
                    // progress remains visible in-app and API 26-28 exporter falls back cleanly if needed.
                    viewModel.startConversion()
                }

                StudioScreen(
                    state = uiState,
                    onPickVideo = {
                        pickMp4Launcher.launch(arrayOf("video/mp4"))
                    },
                    onToggleMp4Quality = viewModel::toggleMp4Quality,
                    onToggleExportHls = viewModel::toggleExportHlsZip,
                    onToggleHlsQuality = viewModel::toggleHlsQuality,
                    onSelectPreset = viewModel::selectEncodePreset,
                    onSelectSegmentDuration = viewModel::selectSegmentDuration,
                    onToggleForceAligned720p = viewModel::toggleForceAlignedKeyframes720p,
                    onToggleLogExpanded = viewModel::toggleLogExpanded,
                    onConvertClick = {
                        val needed = mutableListOf<String>()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) needed.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                            val granted = ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) needed.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }

                        if (needed.isNotEmpty()) {
                            permissionsLauncher.launch(needed.toTypedArray())
                        } else {
                            viewModel.startConversion()
                        }
                    },
                    onCancelClick = viewModel::cancelConversion,
                    onClearCacheClick = viewModel::clearTempCache,
                    onToastShown = viewModel::clearToast,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStorageStats()
    }
}
