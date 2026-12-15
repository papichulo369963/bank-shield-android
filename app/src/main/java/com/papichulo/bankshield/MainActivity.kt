package com.papichulo.bankshield

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.papichulo.bankshield.monitor.SecurityMonitorService
import com.papichulo.bankshield.security.ShieldMode
import com.papichulo.bankshield.security.ShieldState
import com.papichulo.bankshield.ui.AlertsConfigScreen
import com.papichulo.bankshield.ui.DashboardScreen
import com.papichulo.bankshield.ui.ProtectedAppsScreen
import com.papichulo.bankshield.ui.SecurityControlScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Anti-tapjacking: block obscured touches and hide third-party overlays on API 31+
        runCatching {
            window.decorView.filterTouchesWhenObscured = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.setHideOverlayWindows(true)
            }
        }

        ShieldState.init(this)

        setContent {
            MaterialTheme {
                val snapshot by ShieldState.snapshot.collectAsState()
                var selectedTab by remember { mutableIntStateOf(0) }
                var refreshTick by remember { mutableIntStateOf(0) }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            refreshTick++
                            if (ShieldState.snapshot.value.mode != ShieldMode.RELEASED_FOR_UNINSTALL) {
                                runCatching { SecurityMonitorService.start(this@MainActivity) }
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Default.Shield, contentDescription = "Escudo") },
                                label = { Text("Escudo") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Default.Apps, contentDescription = "Bancos") },
                                label = { Text("Bancos") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                icon = { Icon(Icons.Default.Notifications, contentDescription = "Alertas") },
                                label = { Text("Alertas") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 3,
                                onClick = { selectedTab = 3 },
                                icon = { Icon(Icons.Default.Lock, contentDescription = "Seguridad") },
                                label = { Text("Clave") }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        when (selectedTab) {
                            0 -> DashboardScreen(snapshot = snapshot, refreshTick = refreshTick)
                            1 -> ProtectedAppsScreen(snapshot = snapshot)
                            2 -> AlertsConfigScreen(snapshot = snapshot)
                            3 -> SecurityControlScreen()
                        }
                    }
                }
            }
        }
    }
}
