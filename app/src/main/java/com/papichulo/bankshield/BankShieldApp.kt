package com.papichulo.bankshield

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.papichulo.bankshield.alerts.IncidentRepository
import com.papichulo.bankshield.monitor.HeartbeatWorker
import com.papichulo.bankshield.monitor.SecurityMonitorService
import com.papichulo.bankshield.security.ShieldMode
import com.papichulo.bankshield.security.ShieldState

class BankShieldApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        ShieldState.init(this)
        IncidentRepository.init(this)

        if (ShieldState.snapshot.value.mode != ShieldMode.RELEASED_FOR_UNINSTALL) {
            HeartbeatWorker.schedule(this)
            runCatching { SecurityMonitorService.start(this) }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR,
                "Monitor de Seguridad",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantiene activo el escudo bancario en segundo plano"
            }
            val alertsChannel = NotificationChannel(
                CHANNEL_ALERTS,
                "Alertas Críticas",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alertas de amenazas y bloqueos de seguridad"
            }
            nm.createNotificationChannel(monitorChannel)
            nm.createNotificationChannel(alertsChannel)
        }
    }

    companion object {
        const val CHANNEL_MONITOR = "shield_monitor"
        const val CHANNEL_ALERTS = "shield_alerts"
    }
}
