package com.papichulo.bankshield.ui

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.papichulo.bankshield.security.ShieldSnapshot
import com.papichulo.bankshield.security.ShieldState

private enum class ListCategory(val label: String) {
    BANKS("Bancos"),
    ACCESSIBILITY("Accesib./Overlay"),
    OTP("SMS / Notif."),
    KEYBOARDS("Teclados")
}

private data class AppEntry(
    val label: String,
    val packageName: String
)

@Composable
fun ProtectedAppsScreen(snapshot: ShieldSnapshot) {
    val context = LocalContext.current
    var category by remember { mutableStateOf(ListCategory.BANKS) }
    var search by remember { mutableStateOf("") }
    var pendingToggle by remember { mutableStateOf<(() -> Unit)?>(null) }

    val installedApps = remember {
        val pm = context.packageManager
        runCatching { pm.getInstalledApplications(PackageManager.GET_META_DATA) }
            .getOrDefault(emptyList())
            .filter {
                it.packageName != context.packageName &&
                    ((it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || it.packageName.contains("inputmethod"))
            }
            .map { AppEntry(pm.getApplicationLabel(it).toString(), it.packageName) }
            .sortedBy { it.label.lowercase() }
    }

    val filtered = remember(installedApps, search) {
        if (search.isBlank()) installedApps
        else installedApps.filter {
            it.label.contains(search, ignoreCase = true) ||
                it.packageName.contains(search, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            "Bancos Protegidos y Listas Blancas",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            ListCategory.entries.forEach { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(cat.label, maxLines = 1) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Buscar app o paquete") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filtered, key = { it.packageName }) { app ->
                val checked = when (category) {
                    ListCategory.BANKS -> app.packageName in snapshot.protectedBankingPackages
                    ListCategory.ACCESSIBILITY -> app.packageName in snapshot.whitelistedAccessibilityPackages
                    ListCategory.OTP -> app.packageName in snapshot.whitelistedOtpPackages
                    ListCategory.KEYBOARDS -> app.packageName in snapshot.whitelistedKeyboards
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(app.label, fontWeight = FontWeight.Medium)
                        Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = checked,
                        onCheckedChange = {
                            pendingToggle = {
                                when (category) {
                                    ListCategory.BANKS -> ShieldState.toggleBankingPackage(app.packageName)
                                    ListCategory.ACCESSIBILITY -> ShieldState.toggleWhitelistAccessibility(app.packageName)
                                    ListCategory.OTP -> ShieldState.toggleWhitelistOtp(app.packageName)
                                    ListCategory.KEYBOARDS -> ShieldState.toggleWhitelistKeyboard(app.packageName)
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    pendingToggle?.let { action ->
        PasswordPromptDialog(
            title = "Proteger configuración",
            subtitle = "Ingresa tu Contraseña Maestra para modificar bancos o listas blancas.",
            onDismiss = { pendingToggle = null },
            onAuthorized = {
                pendingToggle = null
                action()
            }
        )
    }
}
