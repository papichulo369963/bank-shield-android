package com.papichulo.bankshield.security

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context

/**
 * Helper for checking Device Admin activation and invoking instant lockNow().
 */
object DeviceLockHelper {

    fun adminComponent(context: Context): ComponentName =
        ComponentName(context.applicationContext, ShieldDeviceAdminReceiver::class.java)

    fun isAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        return dpm.isAdminActive(adminComponent(context))
    }

    fun lockScreenIfActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        val admin = adminComponent(context)
        if (!dpm.isAdminActive(admin)) return false
        return try {
            dpm.lockNow()
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun deactivateAdmin(context: Context) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return
        val admin = adminComponent(context)
        if (dpm.isAdminActive(admin)) {
            dpm.removeActiveAdmin(admin)
        }
    }
}
