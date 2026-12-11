package com.lusion.sgauto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeofenceRegistrationPolicyTest {
    private fun reason(
        geofencesActive: Boolean = true,
        lastRegisteredTimeMs: Long = 10_000_000L,
        lastRegisteredVersionCode: Long = 590L,
        currentVersionCode: Long = 590L,
        appLastUpdateTimeMs: Long = 5_000_000L,
        bootTimeMs: Long = 4_000_000L,
        nowMs: Long = 10_600_000L,
        reconciliationCorrected: Boolean = false
    ) = GeofenceRegistrationPolicy.reasonToReRegister(
        geofencesActive = geofencesActive,
        lastRegisteredTimeMs = lastRegisteredTimeMs,
        lastRegisteredVersionCode = lastRegisteredVersionCode,
        currentVersionCode = currentVersionCode,
        appLastUpdateTimeMs = appLastUpdateTimeMs,
        bootTimeMs = bootTimeMs,
        nowMs = nowMs,
        reconciliationCorrected = reconciliationCorrected
    )

    @Test fun healthyRecentRegistrationDoesNotReRegister() {
        assertNull(reason())
    }

    @Test fun inactiveGeofenceReRegisters() {
        assertEquals("inactive", reason(geofencesActive = false))
    }

    @Test fun neverRegisteredReRegisters() {
        assertEquals("never_registered", reason(lastRegisteredTimeMs = 0L))
    }

    @Test fun clockSkewReRegisters() {
        assertEquals("clock_skew", reason(lastRegisteredTimeMs = 10_600_001L, nowMs = 10_600_000L))
    }

    @Test fun appVersionChangeReRegisters() {
        assertEquals(
            "app_version_changed",
            reason(lastRegisteredVersionCode = 589L, currentVersionCode = 590L)
        )
    }

    @Test fun sameVersionReinstallAfterRegistrationReRegisters() {
        assertEquals(
            "app_updated",
            reason(lastRegisteredTimeMs = 10_000_000L, appLastUpdateTimeMs = 10_100_000L)
        )
    }

    @Test fun deviceRebootAfterRegistrationReRegisters() {
        assertEquals(
            "device_rebooted",
            reason(lastRegisteredTimeMs = 10_000_000L, bootTimeMs = 10_200_000L)
        )
    }

    @Test fun periodicRefreshTriggersAtThreshold() {
        val base = 10_000_000L
        assertNull(
            reason(
                lastRegisteredTimeMs = base,
                nowMs = base + GeofenceRegistrationPolicy.REFRESH_INTERVAL_MS - 1L
            )
        )
        assertEquals(
            "periodic_refresh",
            reason(
                lastRegisteredTimeMs = base,
                nowMs = base + GeofenceRegistrationPolicy.REFRESH_INTERVAL_MS
            )
        )
    }

    @Test fun reconciliationCorrectionRespectsCooldown() {
        val base = 10_000_000L
        assertNull(
            reason(
                lastRegisteredTimeMs = base,
                nowMs = base + GeofenceRegistrationPolicy.CORRECTION_COOLDOWN_MS - 1L,
                reconciliationCorrected = true
            )
        )
        assertEquals(
            "reconciliation_corrected",
            reason(
                lastRegisteredTimeMs = base,
                nowMs = base + GeofenceRegistrationPolicy.CORRECTION_COOLDOWN_MS,
                reconciliationCorrected = true
            )
        )
    }
}
