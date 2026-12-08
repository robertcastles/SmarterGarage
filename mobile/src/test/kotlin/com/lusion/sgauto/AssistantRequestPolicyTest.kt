package com.lusion.sgauto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantRequestPolicyTest {
    private fun allowed(
        enabled: Boolean = true,
        unlocked: Boolean = true,
        configured: Boolean = true,
        selected: String = "door-a",
        requested: String? = "door-a",
        created: Long = 1_000L,
        now: Long = 1_001L,
    ) = AssistantRequestPolicy.canConfirm(enabled, unlocked, configured, selected, requested, created, now)

    @Test fun validExplicitRequestCanBeConfirmed() {
        assertTrue(allowed())
    }

    @Test fun disabledLockedOrUnconfiguredRequestsAreRejected() {
        assertFalse(allowed(enabled = false))
        assertFalse(allowed(unlocked = false))
        assertFalse(allowed(configured = false))
    }

    @Test fun changedOrMissingDeviceIsRejected() {
        assertFalse(allowed(selected = "door-b"))
        assertFalse(allowed(requested = null))
        assertFalse(allowed(selected = "", requested = ""))
    }

    @Test fun missingOrFutureTimestampIsRejected() {
        assertFalse(allowed(created = -1L))
        assertFalse(allowed(created = 2_000L))
    }

    @Test fun twoMinuteExpiryIsEnforced() {
        assertTrue(allowed(now = 121_000L))
        assertFalse(allowed(now = 121_001L))
    }
}
