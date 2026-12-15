package com.papichulo.bankshield.monitor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteControlDetectorTest {

    @Test
    fun `detects known remote control packages`() {
        assertTrue(RemoteControlDetector.isKnownRemotePackage("com.anydesk.anydeskandroid"))
        assertTrue(RemoteControlDetector.isKnownRemotePackage("com.teamviewer.quicksupport.market"))
        assertTrue(RemoteControlDetector.isKnownRemotePackage("com.carriez.flutter_hbb"))
    }

    @Test
    fun `does not flag normal banking or messaging packages`() {
        assertFalse(RemoteControlDetector.isKnownRemotePackage("com.whatsapp"))
        assertFalse(RemoteControlDetector.isKnownRemotePackage("com.google.android.apps.messaging"))
    }
}
