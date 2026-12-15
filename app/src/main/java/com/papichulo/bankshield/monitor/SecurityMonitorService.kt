package com.papichulo.bankshield.monitor

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.papichulo.bankshield.BankShieldApp
import com.papichulo.bankshield.MainActivity
import com.papichulo.bankshield.alerts.TelegramNotifier
import com.papichulo.bankshield.forensics.ForensicCollector
import com.papichulo.bankshield.security.DeviceLockHelper
import com.papichulo.bankshield.security.SecurityContext
import com.papichulo.bankshield.security.SensorStatus
import com.papichulo.bankshield.security.ShieldMode
import com.papichulo.bankshield.security.ShieldState
import com.papichulo.bankshield.security.ThreatEvaluator
import com.papichulo.bankshield.security.ThreatSeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service coordinating event-driven detectors (VirtualDisplay, ADB)
 * and periodic audits (Accessibility, Overlay, OTP, Keyboards, Remote tools, Foreground bank apps).
 */
class SecurityMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var virtualDisplayDetector: VirtualDisplayDetector? = null
    private var adbDetector: AdbDetector? = null

    @Volatile
    private var hasVirtualDisplay = false

    @Volatile
    private var isAdbEnabled = false

    private var lastAlertSignature = ""
    private var lastAlertTimeMs = 0L
    private var lastHeavyAuditTimeMs = 0L
    private var cachedAcc: List<String> = emptyList()
    private var cachedOverlay: List<String> = emptyList()
    private var cachedOtp: List<String> = emptyList()
    private var cachedKeyboards: List<String> = emptyList()
    private var cachedRemote: List<String> = emptyList()

    override fun onCreate() {
        super.onCreate()
        ShieldState.init(this)
        ShieldState.setServiceRunning(true)

        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), foregroundType)
        } catch (_: Throwable) {
            ShieldState.setServiceRunning(false)
            stopSelf()
            return
        }

        virtualDisplayDetector = VirtualDisplayDetector(this) { active ->
            hasVirtualDisplay = active
            scope.launch { evaluateNow() }
        }.also { it.start() }

        adbDetector = AdbDetector(this) { enabled ->
            isAdbEnabled = enabled
            scope.launch { evaluateNow() }
        }.also { it.start() }

        monitorJob = scope.launch {
            while (isActive) {
                evaluateNow()
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (ShieldState.snapshot.value.mode == ShieldMode.RELEASED_FOR_UNINSTALL) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        virtualDisplayDetector?.stop()
        adbDetector?.stop()
        ShieldState.setServiceRunning(false)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun evaluateNow() {
        try {
            evaluateNowInternal()
        } catch (_: Throwable) {
            // Keep monitor alive on unexpected OEM/permission edge cases
        }
    }

    private fun evaluateNowInternal() {
        ShieldState.checkAndExpirePause()
        val snap = ShieldState.snapshot.value
        if (snap.mode == ShieldMode.RELEASED_FOR_UNINSTALL) {
            stopSelf()
            return
        }

        val now = System.currentTimeMillis()
        if (now - lastHeavyAuditTimeMs >= HEAVY_AUDIT_INTERVAL_MS || lastHeavyAuditTimeMs == 0L) {
            lastHeavyAuditTimeMs = now
            cachedAcc = AccessibilityAuditor.findSuspiciousAccessibilityApps(
                this, snap.whitelistedAccessibilityPackages
            )
            cachedOverlay = AccessibilityAuditor.findSuspiciousOverlayApps(
                this, snap.whitelistedAccessibilityPackages
            )
            cachedOtp = OtpPermissionAuditor.findSuspiciousOtpApps(
                this, snap.whitelistedOtpPackages
            )
            cachedKeyboards = KeyboardAuditor.findSuspiciousKeyboards(
                this, snap.whitelistedKeyboards
            )
            cachedRemote = RemoteControlDetector.findRecentlyUsedRemoteTools(this)
        }

        val suspiciousAcc = cachedAcc
        val suspiciousOverlay = cachedOverlay
        val suspiciousOtp = cachedOtp
        val suspiciousKeyboards = cachedKeyboards
        val activeRemote = cachedRemote

        ShieldState.updateSensorStatus(
            SensorStatus(
                hasVirtualDisplay = hasVirtualDisplay,
                isAdbEnabled = isAdbEnabled,
                suspiciousAccessibilityApps = suspiciousAcc,
                suspiciousOverlayApps = suspiciousOverlay,
                suspiciousOtpApps = suspiciousOtp,
                suspiciousKeyboards = suspiciousKeyboards,
                activeRemoteControlApps = activeRemote
            )
        )

        val fg = ForegroundAppDetector.updateAndGetSnapshot(this)
        val decision = ThreatEvaluator.evaluate(
            SecurityContext(
                mode = snap.mode,
                foregroundPackage = fg.latestPackage,
                foregroundClassName = fg.latestClassName,
                bankingPackages = snap.protectedBankingPackages,
                hasVirtualDisplay = hasVirtualDisplay,
                isAdbEnabled = isAdbEnabled,
                suspiciousAccessibilityApps = suspiciousAcc,
                suspiciousOverlayApps = suspiciousOverlay,
                suspiciousOtpApps = suspiciousOtp,
                suspiciousKeyboards = suspiciousKeyboards,
                activeRemoteControlApps = activeRemote,
                ownPackageName = packageName,
                enabledFeatures = snap.enabledFeatures,
                visiblePackages = fg.visiblePackages
            )
        )

        if (decision.shouldLockScreen) {
            DeviceLockHelper.lockScreenIfActive(this)
        }

        if (decision.severity != ThreatSeverity.NONE && decision.reasons.isNotEmpty()) {
            val signature = "${decision.severity}:${decision.reasons.joinToString("|")}"
            val now = System.currentTimeMillis()
            if (signature != lastAlertSignature || now - lastAlertTimeMs >= ALERT_COOLDOWN_MS) {
                lastAlertSignature = signature
                lastAlertTimeMs = now

                val suspectPkg = (suspiciousAcc + suspiciousOverlay + suspiciousOtp + suspiciousKeyboards + activeRemote)
                    .firstOrNull()
                val forensicLine = suspectPkg?.let { pkg ->
                    val sha = ForensicCollector.computeApkSha256(this, pkg)
                    val (src, _) = ForensicCollector.getInstallSource(this, pkg)
                    "\n🔎 Forense [$pkg]: Origen=$src | SHA-256=${sha ?: "N/A"}"
                }.orEmpty()

                val title = when {
                    decision.isAntiSabotage -> "Intento de sabotaje / desinstalación bloqueado"
                    decision.shouldLockScreen -> "Bloqueo de emergencia al abrir app bancaria"
                    else -> "Amenaza de seguridad detectada"
                }

                TelegramNotifier.alertAndRecord(
                    context = this,
                    severity = decision.severity.name,
                    title = title,
                    details = decision.reasons.joinToString("\n• ", prefix = "• ") + forensicLine,
                    includeGpsIfEnabled = decision.isAntiSabotage || decision.shouldLockScreen
                )
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, BankShieldApp.CHANNEL_MONITOR)
            .setContentTitle("Bank Shield activo")
            .setContentText("Protegiendo banca móvil contra control remoto y troyanos")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val POLL_INTERVAL_MS = 400L
        private const val HEAVY_AUDIT_INTERVAL_MS = 3_000L
        private const val ALERT_COOLDOWN_MS = 30_000L

        fun start(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, SecurityMonitorService::class.java)
            ContextCompat.startForegroundService(appCtx, intent)
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            appCtx.stopService(Intent(appCtx, SecurityMonitorService::class.java))
        }
    }
}
