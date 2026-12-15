package com.papichulo.bankshield.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundTrackerTest {

    @Test
    fun `keeps banking app visible across floating overlay without stopping`() {
        val tracker = ForegroundTracker()
        tracker.onActivityResumed("com.mi.banco", "com.mi.banco.MainActivity")
        // Floating popup resumes on top; bank is paused, NOT stopped
        tracker.onActivityResumed("com.evil.popup", "com.evil.popup.OverlayActivity")

        val snap = tracker.snapshot()
        assertEquals("com.evil.popup", snap.latestPackage)
        assertTrue("com.mi.banco" in snap.visiblePackages)
        assertTrue("com.evil.popup" in snap.visiblePackages)
    }

    @Test
    fun `removes banking app once ACTIVITY_STOPPED arrives`() {
        val tracker = ForegroundTracker()
        tracker.onActivityResumed("com.mi.banco", "com.mi.banco.MainActivity")
        tracker.onActivityStopped("com.mi.banco", "com.mi.banco.MainActivity")

        val snap = tracker.snapshot()
        assertFalse("com.mi.banco" in snap.visiblePackages)
        assertNull(snap.latestPackage)
    }

    @Test
    fun `screen lock clears all visible packages`() {
        val tracker = ForegroundTracker()
        tracker.onActivityResumed("com.mi.banco", "com.mi.banco.MainActivity")
        tracker.onScreenLockedOrOff()

        val snap = tracker.snapshot()
        assertTrue(snap.visiblePackages.isEmpty())
        assertNull(snap.latestPackage)
    }
}
