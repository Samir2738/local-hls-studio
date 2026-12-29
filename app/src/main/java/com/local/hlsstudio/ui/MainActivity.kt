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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.hlsstudio.ui.screen.StudioScreen
import com.local.hlsstudio.ui.theme.LocalHlsStudioTheme

private enum class PendingJobAction {
    CONVERT,
    MERGE_SAVE_ONLY,
    MERGE_AND_STUDIO,
}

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
            var pendingAction by remember { mutableStateOf(PendingJobAction.CONVERT) }

            fun executeAction(action: PendingJobAction) {
                when (action) {
                    PendingJobAction.CONVERT -> viewModel.startConversion()
                    PendingJobAction.MERGE_SAVE_ONLY -> viewModel.startMerge(sendToStudioAfterMerge = false)
                    PendingJobAction.MERGE_AND_STUDIO -> viewModel.startMerge(sendToStudioAfterMerge = true)
                }
            }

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

                val pickMultipleMp4Launcher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments(),
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        viewModel.onAddMergeClips(uris)
                    }
                }

                val permissionsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) {
                    executeAction(pendingAction)
                }

                fun launchWithPermissions(action: PendingJobAction) {
                    pendingAction = action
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
                            executeAction(action)
                        }
                    }
                }

                StudioScreen(
                    state = uiState,
                    isLiveAdSdkConnected = viewModel.rewardedAdManager.isLiveAdSdkConnected,
                    rewardedAdStatusLabel = viewModel.rewardedAdManager.statusLabel,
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
                    onOpenRewardedUnlock = { viewModel.openRewardedUnlockDialog() },
                    onRewardEarned = viewModel::completeRewardedAdUnlock,
                    onDismissRewardedUnlock = viewModel::dismissRewardedUnlockDialog,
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
                            executeAction(pendingAction)
                        }
                    },
                    onDismissNotificationRationale = {
                        viewModel.markNotificationRationaleShown()
                        executeAction(pendingAction)
                    },
                    onSelectPreset = viewModel::selectEncodePreset,
                    onSelectEncoderEngine = viewModel::selectEncoderEngine,
                    onSelectSegmentDuration = viewModel::selectSegmentDuration,
                    onSelectAudioMode = viewModel::selectAudioMode,
                    onToggleZeroPad = viewModel::toggleZeroPadSegments,
                    onToggleForceAlignedOnSource = viewModel::toggleForceAlignedKeyframesOnSource,
                    onToggleLogExpanded = viewModel::toggleLogExpanded,
                    onConvertClick = { launchWithPermissions(PendingJobAction.CONVERT) },
                    onSetCancelDialogOpen = viewModel::setCancelDialogOpen,
                    onConfirmCancel = viewModel::confirmCancelConversion,
                    onPreviewFile = viewModel::requestPreview,
                    onDismissPreview = viewModel::dismissPreview,
                    onDoneNewVideo = { viewModel.resetToNewVideo(openExportsTab = false) },
                    onAddMergeClips = {
                        pickMultipleMp4Launcher.launch(arrayOf("video/mp4"))
                    },
                    onMoveMergeClip = viewModel::moveMergeClip,
                    onRemoveMergeClip = viewModel::removeMergeClip,
                    onClearMergeClips = viewModel::clearMergeClips,
                    onMergeOutputIdChanged = viewModel::onMergeOutputIdChanged,
                    onMergeSaveOnly = { launchWithPermissions(PendingJobAction.MERGE_SAVE_ONLY) },
                    onMergeAndConvert = { launchWithPermissions(PendingJobAction.MERGE_AND_STUDIO) },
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
