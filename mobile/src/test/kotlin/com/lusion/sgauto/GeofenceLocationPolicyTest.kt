package com.lusion.sgauto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeofenceLocationPolicyTest {
    private fun inside(
        ageMs: Long = 0,
        accuracy: Float? = 10f,
        distance: Float = 100f,
        radius: Int = 500,
        fixTime: Long = 20,
        transitionTime: Long = 10
    ) = GeofenceLocationPolicy.inside(ageMs, accuracy, distance, radius, fixTime, transitionTime)

    @Test fun freshHomeFixCanRecoverMissingNotification() {
        assertEquals(true, inside())
        assertEquals(true, inside(ageMs = 15_000, accuracy = 100f, distance = 400f))
    }

    @Test fun freshOutsideFixCanDismissClosedNotification() {
        assertEquals(false, inside(distance = 600f))
    }

    @Test fun staleOrFutureFixCannotChangeGeofenceState() {
        assertNull(inside(ageMs = 15_001))
        assertNull(inside(ageMs = -1))
    }

    @Test fun backgroundReconciliationAllowsOlderCachedFixUpToLimit() {
        val bgMax = GeofenceLocationPolicy.BACKGROUND_MAX_AGE_MS
        assertEquals(
            true,
            GeofenceLocationPolicy.inside(
                ageMs = 180_000,
                accuracyMeters = 10f,
                distanceMeters = 10f,
                radiusMeters = 500,
                fixTimeNanos = 20,
                latestTransitionNanos = 10,
                maxAgeMs = bgMax
            )
        )
        assertNull(
            GeofenceLocationPolicy.inside(
                ageMs = bgMax + 1,
                accuracyMeters = 10f,
                distanceMeters = 10f,
                radiusMeters = 500,
                fixTimeNanos = 20,
                latestTransitionNanos = 10,
                maxAgeMs = bgMax
            )
        )
        assertNull(
            GeofenceLocationPolicy.inside(
                ageMs = 60_000,
                accuracyMeters = 10f,
                distanceMeters = 10f,
                radiusMeters = 500,
                fixTimeNanos = 10,
                latestTransitionNanos = 10,
                maxAgeMs = bgMax
            )
        )
    }

    @Test fun uncertainAccuracyCannotChangeGeofenceState() {
        assertNull(inside(accuracy = null))
        assertNull(inside(accuracy = 100.01f))
        assertNull(inside(accuracy = Float.NaN))
        assertNull(inside(accuracy = Float.POSITIVE_INFINITY))
        assertNull(inside(accuracy = -1f))
    }

    @Test fun boundaryUncertaintyRetainsPreviousState() {
        assertNull(inside(distance = 495f))
        assertNull(inside(distance = 505f))
        assertNull(inside(distance = 510f))
        assertEquals(false, inside(distance = 510.01f))
    }

    @Test fun fixCannotOverwriteNewerOrSimultaneousTransition() {
        assertNull(inside(fixTime = 9))
        assertNull(inside(fixTime = 10))
        assertEquals(true, inside(fixTime = 11))
    }

    @Test fun invalidGeometryCannotChangeGeofenceState() {
        assertNull(inside(distance = Float.NaN))
        assertNull(inside(distance = Float.POSITIVE_INFINITY))
        assertNull(inside(distance = -1f))
        assertNull(inside(radius = 0))
    }
}
