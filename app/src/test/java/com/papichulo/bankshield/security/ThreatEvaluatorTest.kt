package com.papichulo.bankshield.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreatEvaluatorTest {

    private fun baseContext(
        mode: ShieldMode = ShieldMode.ACTIVE,
        foregroundPackage: String? = "com.example.normalapp",
        foregroundClassName: String? = null,
        hasVirtualDisplay: Boolean = false,
        isAdbEnabled: Boolean = false,
        suspiciousAccessibilityApps: List<String> = emptyList(),
        suspiciousOverlayApps: List<String> = emptyList(),
        suspiciousOtpApps: List<String> = emptyList(),
        suspiciousKeyboards: List<String> = emptyList(),
        activeRemoteControlApps: List<String> = emptyList(),
        enabledFeatures: Set<ShieldFeature> = ShieldFeature.entries.toSet(),
        visiblePackages: Set<String> = emptySet()
    ) = SecurityContext(
        mode = mode,
        foregroundPackage = foregroundPackage,
        foregroundClassName = foregroundClassName,
        bankingPackages = setOf("com.mi.banco"),
        hasVirtualDisplay = hasVirtualDisplay,
        isAdbEnabled = isAdbEnabled,
        suspiciousAccessibilityApps = suspiciousAccessibilityApps,
        suspiciousOverlayApps = suspiciousOverlayApps,
        suspiciousOtpApps = suspiciousOtpApps,
        suspiciousKeyboards = suspiciousKeyboards,
        activeRemoteControlApps = activeRemoteControlApps,
        ownPackageName = "com.papichulo.bankshield",
        enabledFeatures = enabledFeatures,
        visiblePackages = visiblePackages
    )

    @Test
    fun `locks screen when banking app opens during active virtual display`() {
        val decision = ThreatEvaluator.evaluate(
            baseContext(foregroundPackage = "com.mi.banco", hasVirtualDisplay = true)
        )
        assertTrue(decision.shouldLockScreen)
        assertEquals(ThreatSeverity.CRITICAL, decision.severity)
        assertTrue(decision.reasons.any { it.contains("Pantalla virtual") })
    }

    @Test
    fun `locks screen when banking app opens with ADB active in ACTIVE mode`() {
        val decision = ThreatEvaluator.evaluate(
            baseContext(foregroundPackage = "com.mi.banco", isAdbEnabled = true)
        )
        assertTrue(decision.shouldLockScreen)
        assertEquals(ThreatSeverity.CRITICAL, decision.severity)
    }

    @Test
    fun `does not lock screen when ADB is enabled in PAUSED_DEV mode`() {
        val decision = ThreatEvaluator.evaluate(
            baseContext(mode = ShieldMode.PAUSED_DEV, foregroundPackage = "com.mi.banco", isAdbEnabled = true)
        )
        assertFalse(decision.shouldLockScreen)
        assertEquals(ThreatSeverity.NONE, decision.severity)
    }

    @Test
    fun `anti-sabotage locks screen on DeviceAdminAdd or InstalledAppDetails`() {
        val decision = ThreatEvaluator.evaluate(
            baseContext(
                foregroundPackage = "com.android.settings",
                foregroundClassName = "com.android.settings.applications.InstalledAppDetails"
            )
        )
        assertTrue(decision.shouldLockScreen)
        assertTrue(decision.isAntiSabotage)
        assertEquals(ThreatSeverity.CRITICAL, decision.severity)
    }

    @Test
    fun `normal Settings screens like WifiSettings do not trigger anti-sabotage`() {
        val decision = ThreatEvaluator.evaluate(
            baseContext(
                foregroundPackage = "com.android.settings",
                foregroundClassName = "com.android.settings.wifi.WifiSettings"
            )
        )
        assertFalse(decision.shouldLockScreen)
        assertFalse(decision.isAntiSabotage)
    }

    @Test
    fun `released for uninstall mode never locks or alerts`() {
        val decision = ThreatEvaluator.evaluate(
            baseContext(
                mode = ShieldMode.RELEASED_FOR_UNINSTALL,
                foregroundPackage = "com.mi.banco",
                hasVirtualDisplay = true,
                isAdbEnabled = true
            )
        )
        assertFalse(decision.shouldLockScreen)
        assertEquals(ThreatSeverity.NONE, decision.severity)
    }

    @Test
    fun `locks screen on banking app with suspicious OTP, keyboard, overlay, or remote tool`() {
        val decision = ThreatEvaluator.evaluate(
            baseContext(
                foregroundPackage = "com.mi.banco",
                suspiciousOtpApps = listOf("com.fake.otp"),
                suspiciousKeyboards = listOf("com.fake.keyboard"),
                suspiciousOverlayApps = listOf("com.fake.overlay"),
                activeRemoteControlApps = listOf("com.anydesk.anydeskandroid")
            )
        )
        assertTrue(decision.shouldLockScreen)
        assertEquals(ThreatSeverity.CRITICAL, decision.severity)
        assertEquals(4, decision.reasons.size)
    }

    @Test
    fun `disabled ADB_DETECTOR ignores ADB even in ACTIVE mode`() {
        val decision = ThreatEvaluator.evaluate(
            baseContext(
                foregroundPackage = "com.mi.banco",
                isAdbEnabled = true,
                enabledFeatures = ShieldFeature.entries.toSet() - ShieldFeature.ADB_DETECTOR
            )
        )
        assertFalse(decision.shouldLockScreen)
        assertEquals(ThreatSeverity.NONE, decision.severity)
    }

    @Test
    fun `disabled AUTO_LOCK_BANK reports threat without locking screen`() {
        val decision = ThreatEvaluator.evaluate(
            baseContext(
                foregroundPackage = "com.mi.banco",
                hasVirtualDisplay = true,
                enabledFeatures = ShieldFeature.entries.toSet() - ShieldFeature.AUTO_LOCK_BANK
            )
        )
        assertFalse(decision.shouldLockScreen)
        assertEquals(ThreatSeverity.CRITICAL, decision.severity)
        assertTrue(decision.reasons.isNotEmpty())
    }

    @Test
    fun `disabled ANTI_SABOTAGE does not lock on InstalledAppDetails`() {
        val decision = ThreatEvaluator.evaluate(
            baseContext(
                foregroundPackage = "com.android.settings",
                foregroundClassName = "com.android.settings.applications.InstalledAppDetails",
                enabledFeatures = ShieldFeature.entries.toSet() - ShieldFeature.ANTI_SABOTAGE
            )
        )
        assertFalse(decision.shouldLockScreen)
        assertFalse(decision.isAntiSabotage)
    }

    @Test
    fun `locks screen when banking app remains visible behind a floating popup`() {
        val decision = ThreatEvaluator.evaluate(
            baseContext(
                foregroundPackage = "com.evil.popup",
                visiblePackages = setOf("com.mi.banco", "com.evil.popup"),
                hasVirtualDisplay = true
            )
        )
        assertTrue(decision.shouldLockScreen)
        assertEquals(ThreatSeverity.CRITICAL, decision.severity)
    }
}
