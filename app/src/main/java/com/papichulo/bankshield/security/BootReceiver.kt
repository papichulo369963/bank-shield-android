package com.papichulo.bankshield.security

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.papichulo.bankshield.monitor.HeartbeatWorker
import com.papichulo.bankshield.monitor.SecurityMonitorService

/**
 * Restarts the shield service and periodic heartbeat automatically after device reboot.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            return
        }
        ShieldState.init(context)
        if (ShieldState.snapshot.value.mode != ShieldMode.RELEASED_FOR_UNINSTALL) {
            SecurityMonitorService.start(context)
            HeartbeatWorker.schedule(context)
        }
    }
}
