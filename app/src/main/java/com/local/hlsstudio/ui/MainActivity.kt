package com.local.hlsstudio.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.hlsstudio.ui.screen.StudioScreen
import com.local.hlsstudio.ui.theme.LocalHlsStudioTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.isDarkTheme) {
                if (uiState.isDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    )
                }
            }

            LocalHlsStudioTheme(darkTheme = uiState.isDarkTheme) {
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
                    viewModel.startConversion()
                }

                StudioScreen(
                    state = uiState,
                    onSelectTab = viewModel::selectTab,
                    onToggleDarkTheme = viewModel::toggleDarkTheme,
                    onPickVideo = {
                        pickMp4Launcher.launch(arrayOf("video/mp4"))
                    },
                    onOutputIdChanged = viewModel::onOutputIdChanged,
                    onClearOutputId = viewModel::clearOutputId,
                    onToggleMp4Quality = viewModel::toggleMp4Quality,
                    onToggleExportHls = viewModel::toggleExportHlsZip,
                    onToggleHlsQuality = viewModel::toggleHlsQuality,
                    onSelectAllHls = viewModel::selectAllHlsQualities,
                    onSelectMobileLadderHls = viewModel::selectMobileLadderHls,
                    onTogglePreviewZipExpanded = viewModel::togglePreviewZipExpanded,
                    onSetSettingsSheetOpen = viewModel::setSettingsSheetOpen,
                    onSetAboutSheetOpen = viewModel::setAboutSheetOpen,
                    onAllowNotificationsFromRationale = {
                        viewModel.markNotificationRationaleShown()
                        val needed = mutableListOf<String>()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) needed.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        if (needed.isNotEmpty()) {
                            permissionsLauncher.launch(needed.toTypedArray())
                        } else {
                            viewModel.startConversion()
                        }
                    },
                    onDismissNotificationRationale = {
                        viewModel.markNotificationRationaleShown()
                        viewModel.startConversion()
                    },
                    onSelectPreset = viewModel::selectEncodePreset,
                    onSelectEncoderEngine = viewModel::selectEncoderEngine,
                    onSelectSegmentDuration = viewModel::selectSegmentDuration,
                    onSelectAudioMode = viewModel::selectAudioMode,
                    onToggleZeroPad = viewModel::toggleZeroPadSegments,
                    onToggleForceAlignedOnSource = viewModel::toggleForceAlignedKeyframesOnSource,
                    onToggleLogExpanded = viewModel::toggleLogExpanded,
                    onConvertClick = {
                        val needsNotifications = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) != PackageManager.PERMISSION_GRANTED

                        val needsLegacyStorage = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                            ) != PackageManager.PERMISSION_GRANTED

                        when {
                            needsNotifications && !uiState.notificationRationaleShown -> {
                                viewModel.setNotificationRationaleDialogOpen(true)
                            }
                            needsLegacyStorage -> {
                                permissionsLauncher.launch(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE))
                            }
                            else -> {
                                viewModel.startConversion()
                            }
                        }
                    },
                    onSetCancelDialogOpen = viewModel::setCancelDialogOpen,
                    onConfirmCancel = viewModel::confirmCancelConversion,
                    onDoneNewVideo = { viewModel.resetToNewVideo(openExportsTab = false) },
                    onClearCacheClick = viewModel::clearTempCache,
                    onRemoveHistoryOnly = viewModel::removeHistoryEntryOnly,
                    onDeleteHistoryFilesAndEntry = viewModel::deleteHistoryFilesAndEntry,
                    onToastShown = viewModel::clearToast,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStorageStats()
        viewModel.refreshHistoryVerification()
    }
}
