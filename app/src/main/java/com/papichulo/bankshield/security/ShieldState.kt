package com.papichulo.bankshield.security

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ShieldMode {
    ACTIVE,
    PAUSED_DEV,
    RELEASED_FOR_UNINSTALL
}

enum class ShieldFeature(
    val title: String,
    val description: String
) {
    VIRTUAL_DISPLAY(
        "Pantallas Virtuales / Control Remoto",
        "Detecta transmisión o captura remota de pantalla en tiempo real"
    ),
    ADB_DETECTOR(
        "Depuración USB (ADB)",
        "Alerta y bloquea si ADB está encendido fuera de Modo Pausa"
    ),
    ACCESSIBILITY_OVERLAY(
        "Accesibilidad y Superposición",
        "Audita servicios de accesibilidad y capas falsas sobre apps"
    ),
    OTP_PROTECTION(
        "Protección Códigos OTP (SMS/Notif.)",
        "Detecta apps de terceros leyendo SMS o notificaciones bancarias"
    ),
    KEYBOARD_AUDIT(
        "Teclados Sospechosos (Keyloggers)",
        "Detecta teclados no autorizados que puedan registrar claves"
    ),
    REMOTE_CONTROL_APPS(
        "Apps Remotas (AnyDesk / TeamViewer)",
        "Detecta herramientas de control remoto recientes o activas"
    ),
    SIDELOAD_APK_WATCH(
        "Vigilante de APKs Externos",
        "Alerta con SHA-256 si instalan APKs peligrosos fuera de Play Store"
    ),
    ANTI_SABOTAGE(
        "Anti-Sabotaje en Ajustes / Admin",
        "Bloquea pantalla si intentan desactivar o desinstalar sin clave"
    ),
    AUTO_LOCK_BANK(
        "Bloqueo Automático en Bancos",
        "Bloquea la pantalla al instante si abres un banco bajo riesgo"
    )
}

data class SensorStatus(
    val hasVirtualDisplay: Boolean = false,
    val isAdbEnabled: Boolean = false,
    val suspiciousAccessibilityApps: List<String> = emptyList(),
    val suspiciousOverlayApps: List<String> = emptyList(),
    val suspiciousOtpApps: List<String> = emptyList(),
    val suspiciousKeyboards: List<String> = emptyList(),
    val activeRemoteControlApps: List<String> = emptyList()
) {
    val activeThreatCount: Int
        get() = (if (hasVirtualDisplay) 1 else 0) +
            (if (isAdbEnabled) 1 else 0) +
            suspiciousAccessibilityApps.size +
            suspiciousOverlayApps.size +
            suspiciousOtpApps.size +
            suspiciousKeyboards.size +
            activeRemoteControlApps.size
}

data class ShieldSnapshot(
    val mode: ShieldMode = ShieldMode.ACTIVE,
    val pauseUntilEpochMs: Long? = null,
    val protectedBankingPackages: Set<String> = emptySet(),
    val whitelistedAccessibilityPackages: Set<String> = emptySet(),
    val whitelistedOtpPackages: Set<String> = emptySet(),
    val whitelistedKeyboards: Set<String> = DEFAULT_SAFE_KEYBOARDS,
    val telegramBotToken: String = "",
    val telegramChatId: String = "",
    val gpsOnIntrusionEnabled: Boolean = false,
    val enabledFeatures: Set<ShieldFeature> = ShieldFeature.entries.toSet(),
    val serviceRunning: Boolean = false,
    val sensorStatus: SensorStatus = SensorStatus()
) {
    companion object {
        val DEFAULT_SAFE_KEYBOARDS = setOf(
            "com.google.android.inputmethod.latin",
            "com.samsung.android.honeyboard",
            "com.touchtype.swiftkey",
            "com.android.inputmethod.latin"
        )
    }
}

/**
 * Central persisted + reactive state repository for Bank Shield.
 */
object ShieldState {
    private const val PREFS_NAME = "bank_shield_state"
    private const val KEY_MODE = "mode"
    private const val KEY_PAUSE_UNTIL = "pause_until"
    private const val KEY_BANK_PACKAGES = "bank_packages"
    private const val KEY_WL_ACCESSIBILITY = "wl_accessibility"
    private const val KEY_WL_OTP = "wl_otp"
    private const val KEY_WL_KEYBOARDS = "wl_keyboards"
    private const val KEY_TG_TOKEN = "tg_token"
    private const val KEY_TG_CHAT = "tg_chat"
    private const val KEY_GPS_ENABLED = "gps_enabled"
    private const val KEY_ENABLED_FEATURES = "enabled_features"

    @Volatile
    private var initialized = false
    private lateinit var appContext: Context

    private val _snapshot = MutableStateFlow(ShieldSnapshot())
    val snapshot: StateFlow<ShieldSnapshot> = _snapshot.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            appContext = context.applicationContext
            val prefs = EncryptedPrefsProvider.getPrefs(appContext, PREFS_NAME)
            val modeName = prefs.getString(KEY_MODE, ShieldMode.ACTIVE.name) ?: ShieldMode.ACTIVE.name
            val mode = runCatching { ShieldMode.valueOf(modeName) }.getOrDefault(ShieldMode.ACTIVE)
            val pauseUntil = prefs.getLong(KEY_PAUSE_UNTIL, -1L).takeIf { it > 0 }
            val banks = prefs.getStringSet(KEY_BANK_PACKAGES, emptySet())?.toSet() ?: emptySet()
            val wlAcc = prefs.getStringSet(KEY_WL_ACCESSIBILITY, emptySet())?.toSet() ?: emptySet()
            val wlOtp = prefs.getStringSet(KEY_WL_OTP, emptySet())?.toSet() ?: emptySet()
            val wlKbd = prefs.getStringSet(KEY_WL_KEYBOARDS, null)?.toSet()
                ?: ShieldSnapshot.DEFAULT_SAFE_KEYBOARDS
            val token = prefs.getString(KEY_TG_TOKEN, "") ?: ""
            val chatId = prefs.getString(KEY_TG_CHAT, "") ?: ""
            val gps = prefs.getBoolean(KEY_GPS_ENABLED, false)
            val savedFeatureNames = prefs.getStringSet(KEY_ENABLED_FEATURES, null)
            val features = if (savedFeatureNames == null) {
                ShieldFeature.entries.toSet()
            } else {
                savedFeatureNames.mapNotNull { name ->
                    runCatching { ShieldFeature.valueOf(name) }.getOrNull()
                }.toSet()
            }

            _snapshot.value = ShieldSnapshot(
                mode = mode,
                pauseUntilEpochMs = pauseUntil,
                protectedBankingPackages = banks,
                whitelistedAccessibilityPackages = wlAcc,
                whitelistedOtpPackages = wlOtp,
                whitelistedKeyboards = wlKbd,
                telegramBotToken = token,
                telegramChatId = chatId,
                gpsOnIntrusionEnabled = gps,
                enabledFeatures = features
            )
            initialized = true
        }
    }

    private fun persist(update: ShieldSnapshot) {
        if (!initialized) return
        val prefs = EncryptedPrefsProvider.getPrefs(appContext, PREFS_NAME)
        prefs.edit().apply {
            putString(KEY_MODE, update.mode.name)
            if (update.pauseUntilEpochMs != null) {
                putLong(KEY_PAUSE_UNTIL, update.pauseUntilEpochMs)
            } else {
                remove(KEY_PAUSE_UNTIL)
            }
            putStringSet(KEY_BANK_PACKAGES, update.protectedBankingPackages)
            putStringSet(KEY_WL_ACCESSIBILITY, update.whitelistedAccessibilityPackages)
            putStringSet(KEY_WL_OTP, update.whitelistedOtpPackages)
            putStringSet(KEY_WL_KEYBOARDS, update.whitelistedKeyboards)
            putString(KEY_TG_TOKEN, update.telegramBotToken)
            putString(KEY_TG_CHAT, update.telegramChatId)
            putBoolean(KEY_GPS_ENABLED, update.gpsOnIntrusionEnabled)
            putStringSet(KEY_ENABLED_FEATURES, update.enabledFeatures.map { it.name }.toSet())
            apply()
        }
    }

    fun setMode(mode: ShieldMode, pauseUntilEpochMs: Long? = null) {
        _snapshot.update { current ->
            val next = current.copy(mode = mode, pauseUntilEpochMs = pauseUntilEpochMs)
            persist(next)
            next
        }
    }

    fun checkAndExpirePause(nowMs: Long = System.currentTimeMillis()): Boolean {
        val current = _snapshot.value
        val until = current.pauseUntilEpochMs
        if (current.mode == ShieldMode.PAUSED_DEV && until != null && nowMs >= until) {
            setMode(ShieldMode.ACTIVE, null)
            return true
        }
        return false
    }

    fun toggleBankingPackage(packageName: String) {
        _snapshot.update { current ->
            val updated = if (packageName in current.protectedBankingPackages) {
                current.protectedBankingPackages - packageName
            } else {
                current.protectedBankingPackages + packageName
            }
            val next = current.copy(protectedBankingPackages = updated)
            persist(next)
            next
        }
    }

    fun toggleWhitelistAccessibility(packageName: String) {
        _snapshot.update { current ->
            val updated = if (packageName in current.whitelistedAccessibilityPackages) {
                current.whitelistedAccessibilityPackages - packageName
            } else {
                current.whitelistedAccessibilityPackages + packageName
            }
            val next = current.copy(whitelistedAccessibilityPackages = updated)
            persist(next)
            next
        }
    }

    fun toggleWhitelistOtp(packageName: String) {
        _snapshot.update { current ->
            val updated = if (packageName in current.whitelistedOtpPackages) {
                current.whitelistedOtpPackages - packageName
            } else {
                current.whitelistedOtpPackages + packageName
            }
            val next = current.copy(whitelistedOtpPackages = updated)
            persist(next)
            next
        }
    }

    fun toggleWhitelistKeyboard(packageName: String) {
        _snapshot.update { current ->
            val updated = if (packageName in current.whitelistedKeyboards) {
                current.whitelistedKeyboards - packageName
            } else {
                current.whitelistedKeyboards + packageName
            }
            val next = current.copy(whitelistedKeyboards = updated)
            persist(next)
            next
        }
    }

    fun updateTelegramConfig(botToken: String, chatId: String) {
        _snapshot.update { current ->
            val next = current.copy(
                telegramBotToken = botToken.trim(),
                telegramChatId = chatId.trim()
            )
            persist(next)
            next
        }
    }

    fun setGpsOnIntrusion(enabled: Boolean) {
        _snapshot.update { current ->
            val next = current.copy(gpsOnIntrusionEnabled = enabled)
            persist(next)
            next
        }
    }

    fun setFeatureEnabled(feature: ShieldFeature, enabled: Boolean) {
        _snapshot.update { current ->
            val updated = if (enabled) {
                current.enabledFeatures + feature
            } else {
                current.enabledFeatures - feature
            }
            val next = current.copy(enabledFeatures = updated)
            persist(next)
            next
        }
    }

    fun whitelistPackagesForFeature(feature: ShieldFeature, packages: List<String>) {
        if (packages.isEmpty()) return
        _snapshot.update { current ->
            val next = when (feature) {
                ShieldFeature.ACCESSIBILITY_OVERLAY -> current.copy(
                    whitelistedAccessibilityPackages = current.whitelistedAccessibilityPackages + packages
                )
                ShieldFeature.OTP_PROTECTION -> current.copy(
                    whitelistedOtpPackages = current.whitelistedOtpPackages + packages
                )
                ShieldFeature.KEYBOARD_AUDIT -> current.copy(
                    whitelistedKeyboards = current.whitelistedKeyboards + packages
                )
                else -> current
            }
            persist(next)
            next
        }
    }

    fun setServiceRunning(running: Boolean) {
        _snapshot.update { it.copy(serviceRunning = running) }
    }

    fun updateSensorStatus(status: SensorStatus) {
        _snapshot.update { it.copy(sensorStatus = status) }
    }
}
