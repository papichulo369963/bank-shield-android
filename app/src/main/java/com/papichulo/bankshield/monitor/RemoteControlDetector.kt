package com.papichulo.bankshield.monitor

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager

/**
 * Detects known remote-control / remote-support tools installed or recently active on the device.
 */
object RemoteControlDetector {

    val KNOWN_REMOTE_PACKAGES: Set<String> = setOf(
        "com.anydesk.anydeskandroid",
        "com.anydesk.adcontrol.ad1",
        "com.teamviewer.quicksupport.market",
        "com.teamviewer.host.market",
        "com.teamviewer.teamviewer.market.mobile",
        "com.carriez.flutter_hbb", // RustDesk
        "com.sand.airdroid",
        "com.sand.airmirror",
        "com.koushikdutta.vysor",
        "com.splashtop.remote.pad.v2",
        "com.splashtop.sos",
        "com.awesun.control",
        "com.todesk.todesk",
        "com.realvnc.viewer.android",
        "com.chrome.remote.desktop",
        "com.google.chromeremotedesktop"
    )

    fun isKnownRemotePackage(packageName: String): Boolean =
        packageName in KNOWN_REMOTE_PACKAGES

    fun findInstalledRemoteTools(context: Context): List<String> {
        val pm = context.packageManager
        return KNOWN_REMOTE_PACKAGES.filter { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            } catch (_: Exception) {
                false
            }
        }
    }

    fun findRecentlyUsedRemoteTools(
        context: Context,
        windowMs: Long = 10 * 60 * 1000L
    ): List<String> {
        val installed = findInstalledRemoteTools(context)
        if (installed.isEmpty()) return emptyList()
        if (!ForegroundAppDetector.hasUsageStatsPermission(context)) {
            return installed
        }
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return installed
        val now = System.currentTimeMillis()
        val stats = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, now - windowMs, now)
        }.getOrDefault(emptyList())

        val recentPackages = stats
            .filter { it.lastTimeUsed >= now - windowMs }
            .map { it.packageName }
            .toSet()

        return installed.filter { it in recentPackages }
    }
}
