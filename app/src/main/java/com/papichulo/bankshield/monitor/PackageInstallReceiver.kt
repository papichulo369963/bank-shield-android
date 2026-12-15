package com.papichulo.bankshield.monitor

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.papichulo.bankshield.alerts.TelegramNotifier
import com.papichulo.bankshield.forensics.ForensicCollector
import com.papichulo.bankshield.security.ShieldFeature
import com.papichulo.bankshield.security.ShieldMode
import com.papichulo.bankshield.security.ShieldState

/**
 * Monitors newly installed APKs in real time. Flags sideloaded apps declaring dangerous
 * permissions (Accessibility, Overlay, SMS, Device Admin, Notification Listener) or remote tools.
 */
class PackageInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_PACKAGE_ADDED) return
        val packageName = intent.data?.schemeSpecificPart ?: return
        if (packageName == context.packageName) return

        ShieldState.init(context)
        val snap = ShieldState.snapshot.value
        if (snap.mode == ShieldMode.RELEASED_FOR_UNINSTALL) return
        if (ShieldFeature.SIDELOAD_APK_WATCH !in snap.enabledFeatures) return

        val (installSource, isPlayStore) = ForensicCollector.getInstallSource(context, packageName)
        val isKnownRemote = RemoteControlDetector.isKnownRemotePackage(packageName)
        val requestedRisky = inspectRequestedPermissions(context, packageName)

        if (!isPlayStore && (requestedRisky.isNotEmpty() || isKnownRemote)) {
            val sha256 = ForensicCollector.computeApkSha256(context, packageName) ?: "No disponible"
            val appLabel = runCatching {
                val ai = context.packageManager.getApplicationInfo(packageName, 0)
                context.packageManager.getApplicationLabel(ai).toString()
            }.getOrDefault(packageName)

            val details = buildString {
                append("App: ").append(appLabel).append(" (").append(packageName).append(")\n")
                append("Origen: ").append(installSource).append('\n')
                append("SHA-256: ").append(sha256).append('\n')
                if (isKnownRemote) {
                    append("⚠️ Clasificada como herramienta de control remoto.\n")
                }
                if (requestedRisky.isNotEmpty()) {
                    append("Permisos críticos declarados: ").append(requestedRisky.joinToString())
                }
            }

            TelegramNotifier.alertAndRecord(
                context = context,
                severity = "CRITICAL",
                title = "APK sospechoso instalado fuera de Play Store",
                details = details
            )
        } else if (isKnownRemote) {
            TelegramNotifier.alertAndRecord(
                context = context,
                severity = "WARNING",
                title = "Herramienta de control remoto instalada",
                details = "Paquete: $packageName\nOrigen: $installSource"
            )
        }
    }

    private fun inspectRequestedPermissions(context: Context, packageName: String): List<String> {
        val critical = setOf(
            Manifest.permission.BIND_ACCESSIBILITY_SERVICE,
            Manifest.permission.SYSTEM_ALERT_WINDOW,
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.BIND_DEVICE_ADMIN,
            Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE
        )
        return try {
            val pkgInfo = context.packageManager.getPackageInfo(
                packageName,
                PackageManager.GET_PERMISSIONS
            )
            pkgInfo.requestedPermissions?.filter { it in critical }?.distinct() ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
