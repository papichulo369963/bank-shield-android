package com.papichulo.bankshield.monitor

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.view.accessibility.AccessibilityManager

/**
 * Audits active AccessibilityServices and non-system apps holding SYSTEM_ALERT_WINDOW (overlay).
 */
object AccessibilityAuditor {

    fun findSuspiciousAccessibilityApps(
        context: Context,
        whitelist: Set<String>
    ): List<String> {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return emptyList()
        val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            ?: return emptyList()
        val ownPkg = context.packageName

        return enabled.mapNotNull { info ->
            val pkg = info.resolveInfo?.serviceInfo?.packageName ?: return@mapNotNull null
            if (pkg == ownPkg || pkg in whitelist || isSystemPackage(context, pkg)) {
                null
            } else {
                pkg
            }
        }.distinct()
    }

    @Suppress("DEPRECATION")
    fun findSuspiciousOverlayApps(
        context: Context,
        whitelist: Set<String>
    ): List<String> {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return emptyList()
        val pm = context.packageManager
        val ownPkg = context.packageName
        val packages = runCatching { pm.getInstalledApplications(PackageManager.GET_META_DATA) }
            .getOrDefault(emptyList())

        return packages.mapNotNull { appInfo ->
            val pkg = appInfo.packageName
            if (pkg == ownPkg || pkg in whitelist || (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0) {
                return@mapNotNull null
            }
            val mode = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, appInfo.uid, pkg)
                } else {
                    appOps.checkOpNoThrow(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, appInfo.uid, pkg)
                }
            } catch (_: Exception) {
                AppOpsManager.MODE_DEFAULT
            }
            if (mode == AppOpsManager.MODE_ALLOWED) pkg else null
        }.distinct()
    }

    private fun isSystemPackage(context: Context, packageName: String): Boolean {
        return try {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        } catch (_: Exception) {
            false
        }
    }
}
