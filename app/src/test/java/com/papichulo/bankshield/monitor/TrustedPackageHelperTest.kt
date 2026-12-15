package com.papichulo.bankshield.monitor

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrustedPackageHelperTest {

    @Test
    fun `recognizes FLAG_SYSTEM and FLAG_UPDATED_SYSTEM_APP as system flags`() {
        assertTrue(TrustedPackageHelper.isSystemOrUpdatedSystemFlags(ApplicationInfo.FLAG_SYSTEM))
        assertTrue(TrustedPackageHelper.isSystemOrUpdatedSystemFlags(ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))
        assertFalse(TrustedPackageHelper.isSystemOrUpdatedSystemFlags(0))
    }
}
