package com.papichulo.bankshield.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.papichulo.bankshield.alerts.TelegramNotifier
import com.papichulo.bankshield.security.DeviceLockHelper
import com.papichulo.bankshield.security.PasswordManager
import com.papichulo.bankshield.security.VerificationResult

/**
 * Reusable Master Password dialog. Locks screen and alerts Telegram on 3rd failed attempt.
 */
@Composable
fun PasswordPromptDialog(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    onAuthorized: () -> Unit
) {
    val context = LocalContext.current
    val passwordManager = remember { PasswordManager(context) }
    val isSet = remember { passwordManager.isPasswordSet() }

    var input by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSet) title else "Crear Contraseña Maestra") },
        text = {
            Column {
                Text(
                    if (isSet) subtitle
                    else "Aún no tienes una Contraseña Maestra. Crea una (mín. 4 caracteres) para proteger cambios, pausas ADB y desinstalación."
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        errorMsg = null
                    },
                    label = { Text("Contraseña Maestra") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMsg!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (!isSet) {
                    if (input.length < 4) {
                        errorMsg = "Mínimo 4 caracteres."
                    } else {
                        passwordManager.setPassword(input)
                        onAuthorized()
                    }
                } else {
                    when (val res = passwordManager.verifyPassword(input)) {
                        is VerificationResult.Success -> onAuthorized()
                        is VerificationResult.Failed -> {
                            errorMsg = "Contraseña incorrecta. Te quedan ${res.attemptsRemaining} intento(s)."
                        }
                        is VerificationResult.LockedOut -> {
                            DeviceLockHelper.lockScreenIfActive(context)
                            TelegramNotifier.alertAndRecord(
                                context = context,
                                severity = "CRITICAL",
                                title = "3 intentos fallidos de Contraseña Maestra",
                                details = "Alguien falló 3 veces la contraseña de Bank Shield. Pantalla bloqueada.",
                                includeGpsIfEnabled = true
                            )
                            onDismiss()
                        }
                        is VerificationResult.NotConfigured -> {
                            errorMsg = "Configura una contraseña primero."
                        }
                    }
                }
            }) {
                Text(if (isSet) "Confirmar" else "Guardar y continuar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
