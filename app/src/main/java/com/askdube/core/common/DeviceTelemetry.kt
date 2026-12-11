package com.askdube.core.common

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.StatFs

data class DeviceTelemetrySnapshot(
    val deviceModel: String,
    val androidVersion: String,
    val apiLevel: Int,
    val supportedAbis: List<String>,
    val isArm64Supported: Boolean,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val isLowMemory: Boolean,
    val availableStorageBytes: Long,
    val totalStorageBytes: Long,
    val isNetworkAvailable: Boolean
)

object DeviceTelemetry {
    fun inspect(context: Context): DeviceTelemetrySnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val statFs = StatFs(context.filesDir.absolutePath ?: Environment.getDataDirectory().absolutePath)
        val abis = Build.SUPPORTED_ABIS.toList()

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        return DeviceTelemetrySnapshot(
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = Build.VERSION.SDK_INT,
            supportedAbis = abis,
            isArm64Supported = abis.any { it.contains("arm64", ignoreCase = true) },
            totalRamBytes = memInfo.totalMem,
            availableRamBytes = memInfo.availMem,
            isLowMemory = memInfo.lowMemory,
            availableStorageBytes = statFs.availableBytes,
            totalStorageBytes = statFs.totalBytes,
            isNetworkAvailable = online
        )
    }
}
