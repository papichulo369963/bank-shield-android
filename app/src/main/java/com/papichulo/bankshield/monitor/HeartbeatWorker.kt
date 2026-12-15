package com.papichulo.bankshield.monitor

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.papichulo.bankshield.security.ShieldMode
import com.papichulo.bankshield.security.ShieldState
import java.util.concurrent.TimeUnit

/**
 * Periodic 15-minute heartbeat that restarts SecurityMonitorService if the OEM killed it.
 */
class HeartbeatWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        ShieldState.init(applicationContext)
        val snap = ShieldState.snapshot.value
        if (snap.mode != ShieldMode.RELEASED_FOR_UNINSTALL && !snap.serviceRunning) {
            SecurityMonitorService.start(applicationContext)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "bank_shield_heartbeat"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<HeartbeatWorker>(15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }
    }
}
