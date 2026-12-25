package com.local.hlsstudio

import android.app.Application
import com.local.hlsstudio.media.StorageUtils

class LocalHlsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Opportunistically clean orphaned temp workspaces left behind if the OS killed the process.
        // ConversionForegroundService sets its active job id before creating a live workspace;
        // at cold Application.onCreate() no foreground conversion is executing yet.
        StorageUtils.clearWorkCache(cacheDir)
    }
}
