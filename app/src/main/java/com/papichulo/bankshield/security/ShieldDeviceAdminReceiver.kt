package com.papichulo.bankshield.security

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.papichulo.bankshield.alerts.TelegramNotifier

/**
 * Device Admin receiver that enables instant screen locking and alerts on unauthorized disable attempts.
 */
class ShieldDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        ShieldState.init(context)
        val snap = ShieldState.snapshot.value
        if (snap.mode == ShieldMode.ACTIVE) {
            DeviceLockHelper.lockScreenIfActive(context)
            TelegramNotifier.alertAndRecord(
                context = context,
                severity = "CRITICAL",
                title = "Intento de desactivar Administrador del Escudo",
                details = "Alguien intentó desactivar Bank Shield como Administrador sin ingresar la Contraseña Maestra.",
                includeGpsIfEnabled = true
            )
            return "Bank Shield está protegido por contraseña. Desactívalo desde la app con tu Contraseña Maestra."
        }
        return "Desactivación autorizada desde Bank Shield."
    }
}
