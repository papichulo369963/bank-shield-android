package com.papichulo.bankshield.monitor

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

/**
 * Shared trust verification for system, updated-system, and cryptographically platform-signed packages.
 */
object TrustedPackageHelper {

    fun isSystemOrUpdatedSystemFlags(flags: Int): Boolean =
        (flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0

    fun isTrustedSystemOrPlatformSigned(context: Context, packageName: String): Boolean {
        return try {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            if (isSystemOrUpdatedSystemFlags(info.flags)) {
                return true
            }
            isPlatformSigned(pm, packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun isTrustedSystemOrPlatformSigned(
        context: Context,
        appInfo: ApplicationInfo
    ): Boolean {
        if (isSystemOrUpdatedSystemFlags(appInfo.flags)) {
            return true
        }
        return isPlatformSigned(context.packageManager, appInfo.packageName)
    }

    @Suppress("DEPRECATION")
    private fun isPlatformSigned(pm: PackageManager, packageName: String): Boolean {
        return try {
            pm.checkSignatures("android", packageName) == PackageManager.SIGNATURE_MATCH ||
                pm.checkSignatures("com.android.systemui", packageName) == PackageManager.SIGNATURE_MATCH
        } catch (_: Exception) {
            false
        }
    }
}
