package com.papichulo.bankshield.security

enum class ThreatSeverity {
    NONE,
    WARNING,
    CRITICAL
}

data class SecurityContext(
    val mode: ShieldMode,
    val foregroundPackage: String?,
    val foregroundClassName: String?,
    val bankingPackages: Set<String>,
    val hasVirtualDisplay: Boolean,
    val isAdbEnabled: Boolean,
    val suspiciousAccessibilityApps: List<String>,
    val suspiciousOverlayApps: List<String>,
    val suspiciousOtpApps: List<String>,
    val suspiciousKeyboards: List<String>,
    val activeRemoteControlApps: List<String>,
    val ownPackageName: String
)

data class ThreatDecision(
    val shouldLockScreen: Boolean,
    val severity: ThreatSeverity,
    val reasons: List<String>,
    val isAntiSabotage: Boolean = false
)

/**
 * Pure Kotlin decision engine that evaluates whether the device screen must lock
 * and what threat alerts should be emitted, without interfering with normal apps.
 */
object ThreatEvaluator {

    private val protectedSettingsClasses = listOf(
        "DeviceAdminAdd",
        "ManageDeviceAdmin",
        "InstalledAppDetails",
        "AppInfoDashboardActivity"
    )

    fun evaluate(ctx: SecurityContext): ThreatDecision {
        if (ctx.mode == ShieldMode.RELEASED_FOR_UNINSTALL) {
            return ThreatDecision(
                shouldLockScreen = false,
                severity = ThreatSeverity.NONE,
                reasons = emptyList()
            )
        }

        val reasons = mutableListOf<String>()

        if (ctx.mode == ShieldMode.ACTIVE && ctx.foregroundPackage == SETTINGS_PACKAGE) {
            val cls = ctx.foregroundClassName.orEmpty()
            val isProtectedSettingsScreen = protectedSettingsClasses.any { cls.contains(it, ignoreCase = true) }
            if (isProtectedSettingsScreen) {
                return ThreatDecision(
                    shouldLockScreen = true,
                    severity = ThreatSeverity.CRITICAL,
                    reasons = listOf("Intento de acceder a Administrador o Desinstalación sin contraseña ($cls)"),
                    isAntiSabotage = true
                )
            }
        }

        if (ctx.hasVirtualDisplay) {
            reasons += "Pantalla virtual / transmisión remota activa"
        }
        if (ctx.mode == ShieldMode.ACTIVE && ctx.isAdbEnabled) {
            reasons += "Depuración USB (ADB) activa sin Modo Pausa"
        }
        if (ctx.suspiciousAccessibilityApps.isNotEmpty()) {
            reasons += "Accesibilidad no autorizada: ${ctx.suspiciousAccessibilityApps.joinToString()}"
        }
        if (ctx.suspiciousOverlayApps.isNotEmpty()) {
            reasons += "Superposición de pantalla sospechosa: ${ctx.suspiciousOverlayApps.joinToString()}"
        }
        if (ctx.suspiciousOtpApps.isNotEmpty()) {
            reasons += "Acceso a SMS/Notificaciones OTP sospechoso: ${ctx.suspiciousOtpApps.joinToString()}"
        }
        if (ctx.suspiciousKeyboards.isNotEmpty()) {
            reasons += "Teclado de terceros no autorizado: ${ctx.suspiciousKeyboards.joinToString()}"
        }
        if (ctx.activeRemoteControlApps.isNotEmpty()) {
            reasons += "App de control remoto detectada: ${ctx.activeRemoteControlApps.joinToString()}"
        }

        if (reasons.isEmpty()) {
            return ThreatDecision(
                shouldLockScreen = false,
                severity = ThreatSeverity.NONE,
                reasons = emptyList()
            )
        }

        val isOpeningBank = ctx.foregroundPackage != null && ctx.foregroundPackage in ctx.bankingPackages
        val shouldLock = ctx.mode == ShieldMode.ACTIVE && isOpeningBank

        return ThreatDecision(
            shouldLockScreen = shouldLock,
            severity = if (shouldLock || ctx.hasVirtualDisplay || ctx.activeRemoteControlApps.isNotEmpty()) {
                ThreatSeverity.CRITICAL
            } else {
                ThreatSeverity.WARNING
            },
            reasons = reasons,
            isAntiSabotage = false
        )
    }

    private const val SETTINGS_PACKAGE = "com.android.settings"
}
