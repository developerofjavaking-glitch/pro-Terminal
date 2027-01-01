package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.example.model.DeviceDiagnostics
import com.example.model.TermuxArch
import java.io.File

object DeviceSpecs {
    fun detectTermuxArch(abis: List<String> = Build.SUPPORTED_ABIS.toList()): TermuxArch {
        for (abi in abis) {
            when (abi.lowercase()) {
                "arm64-v8a" -> return TermuxArch.AARCH64
                "armeabi-v7a", "armeabi" -> return TermuxArch.ARM
                "x86_64" -> return TermuxArch.X86_64
                "x86" -> return TermuxArch.I686
            }
        }
        return TermuxArch.AARCH64
    }

    fun collect(context: Context): DeviceDiagnostics {
        val abis = Build.SUPPORTED_ABIS.toList()
        val detectedArch = detectTermuxArch(abis)
        val kernel = System.getProperty("os.version") ?: "unknown"
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)

        val statFs = try {
            StatFs(context.filesDir.absolutePath)
        } catch (_: Exception) {
            StatFs(Environment.getDataDirectory().absolutePath)
        }
        val freeStorageMb = statFs.availableBytes / (1024L * 1024L)
        val totalStorageMb = statFs.totalBytes / (1024L * 1024L)

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val batteryPercent = batteryIntent?.let {
            val level = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) (level * 100) / scale else null
        }

        val prefixDir = File(context.filesDir, "usr")
        val homeDir = File(context.filesDir, "home")
        val targetSdk = context.applicationInfo.targetSdkVersion
        val execNote = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && targetSdk >= Build.VERSION_CODES.Q) {
            "API ${Build.VERSION.SDK_INT} / targetSdk $targetSdk: Android W^X SELinux policy restricts execve() from app data dir. Bootstrap extracts cleanly into PREFIX; system /system/bin/sh remains active as universal fallback."
        } else {
            "Direct binary execution permitted from app PREFIX directory."
        }

        return DeviceDiagnostics(
            model = Build.MODEL ?: "Android Device",
            manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.uppercase() } ?: "Generic",
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = Build.VERSION.SDK_INT,
            kernelVersion = kernel,
            supportedAbis = abis,
            detectedArch = detectedArch,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            totalRamMb = totalRamMb,
            availRamMb = availRamMb,
            freeStorageMb = freeStorageMb,
            totalStorageMb = totalStorageMb,
            batteryPercent = batteryPercent,
            packageName = context.packageName,
            prefixPath = prefixDir.absolutePath,
            homePath = homeDir.absolutePath,
            selinuxExecNote = execNote,
        )
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        var value = bytes.toDouble()
        var idx = 0
        while (value >= 1024.0 && idx < units.lastIndex) {
            value /= 1024.0
            idx++
        }
        return if (idx == 0) "${value.toLong()} B" else String.format(java.util.Locale.US, "%.1f %s", value, units[idx])
    }
}
