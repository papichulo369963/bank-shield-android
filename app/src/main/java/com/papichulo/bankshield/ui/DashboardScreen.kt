package com.papichulo.bankshield.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.papichulo.bankshield.monitor.ForegroundAppDetector
import com.papichulo.bankshield.monitor.HeartbeatWorker
import com.papichulo.bankshield.monitor.SecurityMonitorService
import com.papichulo.bankshield.security.DeviceLockHelper
import com.papichulo.bankshield.security.ShieldMode
import com.papichulo.bankshield.security.ShieldSnapshot
import com.papichulo.bankshield.security.ShieldState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    snapshot: ShieldSnapshot,
    refreshTick: Int
) {
    val context = LocalContext.current
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val isAdmin = remember(refreshTick) { DeviceLockHelper.isAdminActive(context) }
    val hasUsage = remember(refreshTick) { ForegroundAppDetector.hasUsageStatsPermission(context) }
    val isBatteryExempt = remember(refreshTick) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }
    val hasNotifPerm = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    val threats = snapshot.sensorStatus.activeThreatCount
    val (bannerColor, bannerTitle, bannerSub) = when {
        snapshot.mode == ShieldMode.RELEASED_FOR_UNINSTALL -> Triple(
            Color(0xFF475569),
            "Escudo Liberado para Desinstalar",
            "Vigilancia detenida. Puedes desinstalar o reactivar abajo."
        )
        snapshot.mode == ShieldMode.PAUSED_DEV -> {
            val untilStr = snapshot.pauseUntilEpochMs?.let {
                " hasta " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it))
            } ?: " (manual)"
            Triple(
                Color(0xFFD97706),
                "Modo Desarrollo / Pausa ADB$untilStr",
                "ADB permitido sin bloqueo automático. Otras apps sin cambios."
            )
        }
        threats > 0 -> Triple(
            Color(0xFFDC2626),
            "¡$threats Amenaza(s) Detectada(s)!",
            "Si abres un banco protegido en este estado, se bloqueará la pantalla."
        )
        else -> Triple(
            Color(0xFF15803D),
            "Escudo Bancario Protegido",
            "Sensores activos en tiempo real (${snapshot.protectedBankingPackages.size} bancos)."
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = bannerColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = bannerTitle,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = bannerSub, color = Color.White.copy(alpha = 0.92f))
            }
        }

        Text("Control Rápido (con Contraseña)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

        if (snapshot.mode == ShieldMode.ACTIVE) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        pendingAction = {
                            val until = System.currentTimeMillis() + 15 * 60_000L
                            ShieldState.setMode(ShieldMode.PAUSED_DEV, until)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Pausa ADB 15m") }

                OutlinedButton(
                    onClick = {
                        pendingAction = {
                            val until = System.currentTimeMillis() + 60 * 60_000L
                            ShieldState.setMode(ShieldMode.PAUSED_DEV, until)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Pausa ADB 1h") }
            }
            OutlinedButton(
                onClick = {
                    pendingAction = { ShieldState.setMode(ShieldMode.PAUSED_DEV, null) }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Pausar Modo Desarrollo (Manual)") }
        } else {
            Button(
                onClick = {
                    pendingAction = {
                        ShieldState.setMode(ShieldMode.ACTIVE, null)
                        SecurityMonitorService.start(context)
                        HeartbeatWorker.schedule(context)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Reactivar Escudo Ahora") }
        }

        Text("Estado de Permisos Críticos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

        PermissionRow(
            label = "Administrador del dispositivo (Bloqueo instantáneo)",
            granted = isAdmin,
            onRequest = {
                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, DeviceLockHelper.adminComponent(context))
                    putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Necesario para bloquear la pantalla al detectar robo remoto o sabotaje."
                    )
                }
                context.startActivity(intent)
            }
        )
        PermissionRow(
            label = "Acceso de uso (Detectar apertura de bancos)",
            granted = hasUsage,
            onRequest = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        )
        PermissionRow(
            label = "Sin restricción de batería (Anti-cierre OEM)",
            granted = isBatteryExempt,
            onRequest = {
                @SuppressLint("BatteryLife")
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                runCatching { context.startActivity(intent) }
                    .onFailure { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }
        )
        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PermissionRow(
                label = "Permitir notificaciones del servicio",
                granted = false,
                onRequest = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            )
        }

        Text("Sensores en Tiempo Real", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        val s = snapshot.sensorStatus
        SensorItem("Pantalla virtual / Control remoto", if (s.hasVirtualDisplay) "ACTIVA" else "Limpio", s.hasVirtualDisplay)
        SensorItem("Depuración USB (ADB)", if (s.isAdbEnabled) "ENCENDIDA" else "Apagada", s.isAdbEnabled && snapshot.mode == ShieldMode.ACTIVE)
        SensorItem("Accesibilidad no autorizada", formatList(s.suspiciousAccessibilityApps), s.suspiciousAccessibilityApps.isNotEmpty())
        SensorItem("Superposición (Overlays)", formatList(s.suspiciousOverlayApps), s.suspiciousOverlayApps.isNotEmpty())
        SensorItem("Acceso SMS / Notificaciones OTP", formatList(s.suspiciousOtpApps), s.suspiciousOtpApps.isNotEmpty())
        SensorItem("Teclados no autorizados", formatList(s.suspiciousKeyboards), s.suspiciousKeyboards.isNotEmpty())
        SensorItem("Apps remotas (AnyDesk/TeamViewer)", formatList(s.activeRemoteControlApps), s.activeRemoteControlApps.isNotEmpty())
    }

    pendingAction?.let { action ->
        PasswordPromptDialog(
            title = "Autorizar cambio de estado",
            subtitle = "Ingresa tu Contraseña Maestra para cambiar el modo del escudo.",
            onDismiss = { pendingAction = null },
            onAuthorized = {
                pendingAction = null
                action()
            }
        )
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onRequest: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (granted) "✅ Concedido" else "⚠️ Pendiente",
                    color = if (granted) Color(0xFF15803D) else Color(0xFFD97706),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (!granted) {
                Button(onClick = onRequest) { Text("Activar") }
            }
        }
    }
}

@Composable
private fun SensorItem(name: String, status: String, alert: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(name, fontWeight = FontWeight.SemiBold)
            Text(
                text = status,
                color = if (alert) Color(0xFFDC2626) else Color(0xFF15803D),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

private fun formatList(items: List<String>): String =
    if (items.isEmpty()) "Ninguna sospechosa" else items.joinToString(", ")
