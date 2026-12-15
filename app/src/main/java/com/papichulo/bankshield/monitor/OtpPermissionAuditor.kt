package com.papichulo.bankshield.monitor

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Audits non-system apps holding Notification Listener access or granted READ_SMS / RECEIVE_SMS
 * to prevent OTP interception.
 */
object OtpPermissionAuditor {

    private val defaultSafeSmsPackages = setOf(
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms"
    )

    fun findSuspiciousOtpApps(
        context: Context,
        whitelist: Set<String>
    ): List<String> {
        val results = mutableSetOf<String>()
        val ownPkg = context.packageName

        // 1. Active NotificationListenerServices
        val flatListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        flatListeners.split(':').forEach { entry ->
            val pkg = ComponentName.unflattenFromString(entry)?.packageName ?: return@forEach
            if (pkg != ownPkg && pkg !in whitelist && !isSystemOrDefaultSafe(context, pkg)) {
                results += pkg
            }
        }

        // 2. Non-system apps with READ_SMS or RECEIVE_SMS granted
        val pm = context.packageManager
        val apps = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
        for (appInfo in apps) {
            val pkg = appInfo.packageName
            if (pkg == ownPkg || pkg in whitelist || isSystemOrDefaultSafe(context, pkg)) continue
            val hasReadSms = pm.checkPermission(Manifest.permission.READ_SMS, pkg) == PackageManager.PERMISSION_GRANTED
            val hasReceiveSms = pm.checkPermission(Manifest.permission.RECEIVE_SMS, pkg) == PackageManager.PERMISSION_GRANTED
            if (hasReadSms || hasReceiveSms) {
                results += pkg
            }
        }

        return results.toList().sorted()
    }

    private fun isSystemOrDefaultSafe(context: Context, packageName: String): Boolean {
        if (packageName in defaultSafeSmsPackages) return true
        return try {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        } catch (_: Exception) {
            false
        }
    }
}
