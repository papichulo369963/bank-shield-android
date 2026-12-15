package com.papichulo.bankshield.ui

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.papichulo.bankshield.alerts.IncidentRepository
import com.papichulo.bankshield.alerts.TelegramNotifier
import com.papichulo.bankshield.security.ShieldSnapshot
import com.papichulo.bankshield.security.ShieldState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AlertsConfigScreen(snapshot: ShieldSnapshot) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val incidents by IncidentRepository.incidents.collectAsState()

    var token by remember(snapshot.telegramBotToken) { mutableStateOf(snapshot.telegramBotToken) }
    var chatId by remember(snapshot.telegramChatId) { mutableStateOf(snapshot.telegramChatId) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var pendingSave by remember { mutableStateOf<(() -> Unit)?>(null) }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ShieldState.setGpsOnIntrusion(true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Alertas en Tiempo Real (Telegram)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            label = { Text("Bot Token (ej. 123456:ABC...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = chatId,
            onValueChange = { chatId = it },
            label = { Text("Chat ID destino") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    pendingSave = {
                        ShieldState.updateTelegramConfig(token, chatId)
                        statusMsg = "Configuración guardada de forma cifrada."
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("Guardar") }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        val ok = TelegramNotifier.sendTestMessage(token, chatId)
                        statusMsg = if (ok) "✅ Alerta de prueba enviada a Telegram." else "❌ Error al enviar. Verifica Token, Chat ID e Internet."
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("Probar Alerta") }
        }

        if (statusMsg != null) {
            Text(statusMsg!!, style = MaterialTheme.typography.bodySmall)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text("Incluir GPS en intrusión física / 3 fallos", fontWeight = FontWeight.Medium)
                Text(
                    "Adjunta enlace de Google Maps si alguien intenta sabotear o robar el teléfono.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(
                checked = snapshot.gpsOnIntrusionEnabled,
                onCheckedChange = { enable ->
                    if (!enable) {
                        ShieldState.setGpsOnIntrusion(false)
                    } else {
                        val granted = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_FINE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            ShieldState.setGpsOnIntrusion(true)
                        } else {
                            locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Historial de Incidentes (${incidents.size})", fontWeight = FontWeight.Bold)
            if (incidents.isNotEmpty()) {
                OutlinedButton(onClick = { pendingSave = { IncidentRepository.clear() } }) {
                    Text("Limpiar")
                }
            }
        }

        if (incidents.isEmpty()) {
            Text("Sin incidentes registrados.", style = MaterialTheme.typography.bodySmall)
        } else {
            incidents.forEach { item ->
                val timeStr = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault())
                    .format(Date(item.timestampMs))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("[${item.severity}] ${item.title}", fontWeight = FontWeight.SemiBold)
                        Text(timeStr, style = MaterialTheme.typography.labelSmall)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(item.details, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    pendingSave?.let { action ->
        PasswordPromptDialog(
            title = "Autorizar cambio",
            subtitle = "Ingresa tu Contraseña Maestra para continuar.",
            onDismiss = { pendingSave = null },
            onAuthorized = {
                pendingSave = null
                action()
            }
        )
    }
}
