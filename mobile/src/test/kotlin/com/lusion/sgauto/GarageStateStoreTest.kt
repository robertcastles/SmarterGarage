package com.lusion.sgauto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GarageStateStoreTest {
    private class FakeClock(var nowMs: Long = 50_000L) : AppClock {
        override fun currentTimeMillis(): Long = nowMs
        override fun elapsedRealtimeNanos(): Long = nowMs * 1_000_000L
    }

    @Test
    fun hydrateAndUpdatesMaintainConsistentReactiveState() {
        val clock = FakeClock(100_000L)
        val store = GarageStateStore(clock)

        store.hydrate(
            status = GarageUtility.GarageStatus.CLOSED,
            geofenceMessage = "DWELLING",
            isInCarSession = false
        )
        assertEquals(GarageUtility.GarageStatus.CLOSED, store.state.value.status)
        assertTrue(store.state.value.isInsideGeofence)
        assertTrue(store.state.value.shouldNotificationBeVisible())

        store.updateGeofence("EXITED")
        assertFalse(store.state.value.isInsideGeofence)
        assertFalse(store.state.value.shouldNotificationBeVisible())

        clock.nowMs = 120_000L
        store.updateStatus(GarageUtility.GarageStatus.OPEN, confirmed = true)
        assertEquals(120_000L, store.state.value.lastConfirmedAtMs)
        assertTrue(store.state.value.shouldNotificationBeVisible())

        store.updateCarSession(true)
        assertTrue(store.state.value.isInCarSession)
    }

    @Test
    fun insideGeofenceMessageMatchesEnteredAndDwellingCaseInsensitively() {
        assertTrue(GarageStateStore.isInsideGeofenceMessage("DWELLING"))
        assertTrue(GarageStateStore.isInsideGeofenceMessage("entered home"))
        assertFalse(GarageStateStore.isInsideGeofenceMessage("EXITED"))
        assertFalse(GarageStateStore.isInsideGeofenceMessage(null))
        assertFalse(GarageStateStore.isInsideGeofenceMessage(""))
    }

    @Test
    fun diagnosticSummaryIncludesCoreStateAndLimiter() {
        val clock = FakeClock(10_000L)
        val store = GarageStateStore(clock)
        val limiter = SmartThingsRateLimiter(clock)
        store.hydrate(GarageUtility.GarageStatus.OPEN, "ENTERED", true)

        val summary = store.diagnosticSummary(limiter)
        assertTrue(summary.contains("status=OPEN"))
        assertTrue(summary.contains("geo=ENTERED(inside=true)"))
        assertTrue(summary.contains("car=true"))
        assertTrue(summary.contains("tokens=2.00/2"))
    }
}
