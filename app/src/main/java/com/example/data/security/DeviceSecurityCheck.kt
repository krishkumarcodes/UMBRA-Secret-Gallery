package com.example.data.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Debug
import com.example.BuildConfig
import java.io.File

data class DeviceSecurityReport(
    val isRootedOrTestKeys: Boolean,
    val isDebuggerAttached: Boolean,
    val isDebuggableBuild: Boolean
) {
    val shouldShowWarning: Boolean
        get() = isRootedOrTestKeys || isDebuggerAttached || isDebuggableBuild
}

object DeviceSecurityCheck {
    private val SU_PATHS = arrayOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/system/sd/xbin/su",
        "/system/bin/failsafe/su",
        "/data/local/su",
        "/data/local/bin/su",
        "/data/local/xbin/su",
        "/vendor/bin/su"
    )

    fun inspect(context: Context): DeviceSecurityReport {
        val testKeys = Build.TAGS?.contains("test-keys", ignoreCase = true) == true
        val hasSu = SU_PATHS.any { runCatching { File(it).exists() }.getOrDefault(false) } ||
            hasSuOnPath()
        val debuggerAttached = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        val debuggableFlag = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val debuggable = BuildConfig.DEBUG || debuggableFlag
        return DeviceSecurityReport(
            isRootedOrTestKeys = testKeys || hasSu,
            isDebuggerAttached = debuggerAttached,
            isDebuggableBuild = debuggable
        )
    }

    private fun hasSuOnPath(): Boolean {
        val pathEnv = System.getenv("PATH") ?: return false
        return pathEnv.split(':').any { dir ->
            dir.isNotBlank() && runCatching { File(dir, "su").exists() }.getOrDefault(false)
        }
    }
}
