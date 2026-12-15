package com.papichulo.bankshield.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.papichulo.bankshield.monitor.HeartbeatWorker
import com.papichulo.bankshield.monitor.SecurityMonitorService
import com.papichulo.bankshield.security.DeviceLockHelper
import com.papichulo.bankshield.security.PasswordManager
import com.papichulo.bankshield.security.ShieldMode
import com.papichulo.bankshield.security.ShieldState

@Composable
fun SecurityControlScreen() {
    val context = LocalContext.current
    val passwordManager = remember { PasswordManager(context) }
    var isSet by remember { mutableStateOf(passwordManager.isPasswordSet()) }

    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    var pendingPasswordChange by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showUninstallPrompt by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Contraseña Maestra y Desinstalación",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isSet) "Cambiar Contraseña Maestra" else "Crear Contraseña Maestra",
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = { Text("Nueva contraseña (mín. 4 caracteres)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it },
                    label = { Text("Repetir contraseña") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        when {
                            newPass.length < 4 -> feedback = "La contraseña debe tener al menos 4 caracteres."
                            newPass != confirmPass -> feedback = "Las contraseñas no coinciden."
                            isSet -> {
                                pendingPasswordChange = {
                                    passwordManager.setPassword(newPass)
                                    newPass = ""
                                    confirmPass = ""
                                    feedback = "✅ Contraseña Maestra actualizada."
                                }
                            }
                            else -> {
                                passwordManager.setPassword(newPass)
                                isSet = true
                                newPass = ""
                                confirmPass = ""
                                feedback = "✅ Contraseña Maestra creada correctamente."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isSet) "Actualizar Contraseña" else "Guardar Contraseña")
                }

                if (feedback != null) {
                    Text(feedback!!, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Liberar y Desinstalar Bank Shield", fontWeight = FontWeight.SemiBold)
                Text(
                    "Desactiva el permiso de Administrador, apaga el monitor en segundo plano y abre el desinstalador de Android. Requiere tu Contraseña Maestra.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = { showUninstallPrompt = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Liberar y Desinstalar")
                }
            }
        }
    }

    pendingPasswordChange?.let { action ->
        PasswordPromptDialog(
            title = "Verificar contraseña actual",
            subtitle = "Ingresa tu Contraseña Maestra actual para reemplazarla.",
            onDismiss = { pendingPasswordChange = null },
            onAuthorized = {
                pendingPasswordChange = null
                action()
            }
        )
    }

    if (showUninstallPrompt) {
        PasswordPromptDialog(
            title = "Autorizar desinstalación",
            subtitle = "Ingresa tu Contraseña Maestra para liberar el Administrador y desinstalar la app.",
            onDismiss = { showUninstallPrompt = false },
            onAuthorized = {
                showUninstallPrompt = false
                ShieldState.setMode(ShieldMode.RELEASED_FOR_UNINSTALL, null)
                HeartbeatWorker.cancel(context)
                SecurityMonitorService.stop(context)
                DeviceLockHelper.deactivateAdmin(context)

                val uninstallIntent = Intent(Intent.ACTION_DELETE).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(uninstallIntent)
            }
        )
    }
}
