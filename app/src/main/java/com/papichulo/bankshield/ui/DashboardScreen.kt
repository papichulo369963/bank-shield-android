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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.papichulo.bankshield.R
import com.papichulo.bankshield.monitor.ForegroundAppDetector
import com.papichulo.bankshield.monitor.HeartbeatWorker
import com.papichulo.bankshield.monitor.SecurityMonitorService
import com.papichulo.bankshield.security.DeviceLockHelper
import com.papichulo.bankshield.security.SensorStatus
import com.papichulo.bankshield.security.ShieldFeature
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
    var promptTitle by remember { mutableStateOf("Autorizar cambio") }
    var promptSubtitle by remember { mutableStateOf("Ingresa tu Contraseña Maestra para continuar.") }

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

    val activeThreats = countEnabledThreats(snapshot)
    val (bannerColor, bannerTitle, bannerSub) = when {
        snapshot.mode == ShieldMode.RELEASED_FOR_UNINSTALL -> Triple(
            Color(0xFF334155),
            "Escudo Liberado para Desinstalar",
            "Vigilancia detenida. Puedes desinstalar o reactivar abajo."
        )
        snapshot.mode == ShieldMode.PAUSED_DEV -> {
            val untilStr = snapshot.pauseUntilEpochMs?.let {
                " hasta " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it))
            } ?: " (manual)"
            Triple(
                Color(0xFFB45309),
                "Modo Desarrollo / Pausa ADB$untilStr",
                "ADB permitido sin bloqueo automático. Otras apps sin cambios."
            )
        }
        activeThreats > 0 -> Triple(
            Color(0xFFB91C1C),
            "¡$activeThreats Amenaza(s) Detectada(s)!",
            "Si abres un banco protegido en este estado, se bloqueará la pantalla."
        )
        else -> Triple(
            Color(0xFF0F172A),
            "Bank Shield Activo (${snapshot.enabledFeatures.size}/${ShieldFeature.entries.size} funciones)",
            "Protegiendo ${snapshot.protectedBankingPackages.size} app(s) bancaria(s) en tiempo real."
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF050507)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_foreground),
                        contentDescription = "Bank Shield Logo",
                        modifier = Modifier.size(54.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bannerTitle,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = bannerSub,
                        color = Color.White.copy(alpha = 0.90f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Text("Control Rápido (con Contraseña)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

        if (snapshot.mode == ShieldMode.ACTIVE) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        promptTitle = "Pausar Escudo (15 min)"
                        promptSubtitle = "Ingresa tu Contraseña Maestra para activar la pausa ADB."
                        pendingAction = {
                            val until = System.currentTimeMillis() + 15 * 60_000L
                            ShieldState.setMode(ShieldMode.PAUSED_DEV, until)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Pausa ADB 15m") }

                OutlinedButton(
                    onClick = {
                        promptTitle = "Pausar Escudo (1 hora)"
                        promptSubtitle = "Ingresa tu Contraseña Maestra para activar la pausa ADB."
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
                    promptTitle = "Modo Desarrollo Manual"
                    promptSubtitle = "Ingresa tu Contraseña Maestra para pausar la vigilancia ADB."
                    pendingAction = { ShieldState.setMode(ShieldMode.PAUSED_DEV, null) }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Pausar Modo Desarrollo (Manual)") }
        } else {
            Button(
                onClick = {
                    promptTitle = "Reactivar Escudo"
                    promptSubtitle = "Ingresa tu Contraseña Maestra para reactivar el escudo."
                    pendingAction = {
                        ShieldState.setMode(ShieldMode.ACTIVE, null)
                        runCatching { SecurityMonitorService.start(context) }
                        runCatching { HeartbeatWorker.schedule(context) }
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

        Text(
            "Panel de Funciones de Seguridad (Desactivar requiere clave)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )

        ShieldFeature.entries.forEach { feature ->
            val enabled = feature in snapshot.enabledFeatures
            val (statusText, flaggedPackages) = featureLiveStatus(feature, enabled, snapshot)
            FeatureToggleCard(
                feature = feature,
                enabled = enabled,
                statusText = statusText,
                hasThreat = flaggedPackages.isNotEmpty(),
                canQuickTrust = feature in setOf(
                    ShieldFeature.ACCESSIBILITY_OVERLAY,
                    ShieldFeature.OTP_PROTECTION,
                    ShieldFeature.KEYBOARD_AUDIT
                ) && flaggedPackages.isNotEmpty(),
                onQuickTrust = {
                    promptTitle = "Confiar en app(s)"
                    promptSubtitle = "Ingresa tu Contraseña Maestra para añadir ${flaggedPackages.joinToString()} a tu Lista Blanca."
                    pendingAction = {
                        ShieldState.whitelistPackagesForFeature(feature, flaggedPackages)
                    }
                },
                onToggleRequested = { wantEnable ->
                    if (wantEnable) {
                        ShieldState.setFeatureEnabled(feature, true)
                    } else {
                        promptTitle = "Desactivar función"
                        promptSubtitle = "Ingresa tu Contraseña Maestra para desactivar \"${feature.title}\"."
                        pendingAction = {
                            ShieldState.setFeatureEnabled(feature, false)
                        }
                    }
                }
            )
        }
    }

    pendingAction?.let { action ->
        PasswordPromptDialog(
            title = promptTitle,
            subtitle = promptSubtitle,
            onDismiss = { pendingAction = null },
            onAuthorized = {
                pendingAction = null
                action()
            }
        )
    }
}

@Composable
private fun FeatureToggleCard(
    feature: ShieldFeature,
    enabled: Boolean,
    statusText: String,
    hasThreat: Boolean,
    canQuickTrust: Boolean,
    onQuickTrust: () -> Unit,
    onToggleRequested: (Boolean) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(feature.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    Text(feature.description, style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    val badgeColor = when {
                        !enabled -> Color(0xFF64748B)
                        hasThreat -> Color(0xFFDC2626)
                        else -> Color(0xFF15803D)
                    }
                    Text(
                        text = statusText,
                        color = badgeColor,
                        fontWeight = FontWeight.Medium,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleRequested
                )
            }
            if (canQuickTrust) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onQuickTrust,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Confiar (Añadir a Lista Blanca)")
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onRequest: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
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

private fun countEnabledThreats(snapshot: ShieldSnapshot): Int {
    val s: SensorStatus = snapshot.sensorStatus
    val f = snapshot.enabledFeatures
    var total = 0
    if (ShieldFeature.VIRTUAL_DISPLAY in f && s.hasVirtualDisplay) total++
    if (ShieldFeature.ADB_DETECTOR in f && snapshot.mode == ShieldMode.ACTIVE && s.isAdbEnabled) total++
    if (ShieldFeature.ACCESSIBILITY_OVERLAY in f) {
        total += s.suspiciousAccessibilityApps.size + s.suspiciousOverlayApps.size
    }
    if (ShieldFeature.OTP_PROTECTION in f) total += s.suspiciousOtpApps.size
    if (ShieldFeature.KEYBOARD_AUDIT in f) total += s.suspiciousKeyboards.size
    if (ShieldFeature.REMOTE_CONTROL_APPS in f) total += s.activeRemoteControlApps.size
    return total
}

private fun featureLiveStatus(
    feature: ShieldFeature,
    enabled: Boolean,
    snapshot: ShieldSnapshot
): Pair<String, List<String>> {
    if (!enabled) return "DESACTIVADA (requiere reactivación)" to emptyList()
    val s = snapshot.sensorStatus
    return when (feature) {
        ShieldFeature.VIRTUAL_DISPLAY ->
            if (s.hasVirtualDisplay) "⚠️ AMENAZA: Pantalla virtual activa" to listOf("VirtualDisplay")
            else "ACTIVA · Sin pantallas virtuales" to emptyList()
        ShieldFeature.ADB_DETECTOR ->
            if (snapshot.mode == ShieldMode.PAUSED_DEV && s.isAdbEnabled) "ACTIVA (ADB en Pausa Dev)" to emptyList()
            else if (s.isAdbEnabled) "⚠️ AMENAZA: ADB encendido" to listOf("ADB")
            else "ACTIVA · ADB apagado" to emptyList()
        ShieldFeature.ACCESSIBILITY_OVERLAY -> {
            val found = (s.suspiciousAccessibilityApps + s.suspiciousOverlayApps).distinct()
            if (found.isNotEmpty()) "⚠️ AMENAZA: ${found.joinToString()}" to found
            else "ACTIVA · Sin accesibilidad/overlays extraños" to emptyList()
        }
        ShieldFeature.OTP_PROTECTION ->
            if (s.suspiciousOtpApps.isNotEmpty()) "⚠️ AMENAZA: ${s.suspiciousOtpApps.joinToString()}" to s.suspiciousOtpApps
            else "ACTIVA · SMS/Notificaciones protegidos" to emptyList()
        ShieldFeature.KEYBOARD_AUDIT ->
            if (s.suspiciousKeyboards.isNotEmpty()) "⚠️ AMENAZA: ${s.suspiciousKeyboards.joinToString()}" to s.suspiciousKeyboards
            else "ACTIVA · Teclados verificados" to emptyList()
        ShieldFeature.REMOTE_CONTROL_APPS ->
            if (s.activeRemoteControlApps.isNotEmpty()) "⚠️ AMENAZA: ${s.activeRemoteControlApps.joinToString()}" to s.activeRemoteControlApps
            else "ACTIVA · Sin control remoto reciente" to emptyList()
        ShieldFeature.SIDELOAD_APK_WATCH ->
            "ACTIVA · Vigilando instalaciones fuera de Play Store" to emptyList()
        ShieldFeature.ANTI_SABOTAGE ->
            "ACTIVA · Bloqueo ante desinstalación sin clave" to emptyList()
        ShieldFeature.AUTO_LOCK_BANK ->
            "ACTIVA · Bloqueo automático listo (${snapshot.protectedBankingPackages.size} bancos)" to emptyList()
    }
}
