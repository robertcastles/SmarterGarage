package com.lusion.sgauto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest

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

    @Test fun dispatchRejectsExpiredOrRebootedRequests() {
        fun dispatch(now: Long, requestBoot: Int, currentBoot: Int) =
            AssistantRequestPolicy.canDispatch(
                true, true, true, "door-a", "door-a", 1_000L, now, requestBoot, currentBoot
            )
        assertTrue(dispatch(121_000L, 3, 3))
        assertFalse(dispatch(121_001L, 3, 3))
        assertFalse(dispatch(1_001L, 3, 4))
        assertFalse(dispatch(1_001L, -1, -1))
    }

    @Test fun dispatchTimeoutIsBoundedByRemainingRequestLifetime() {
        assertEquals(120_000L, AssistantRequestPolicy.remainingTimeMillis(1_000L, 1_000L))
        assertEquals(1L, AssistantRequestPolicy.remainingTimeMillis(1_000L, 120_999L))
        assertEquals(0L, AssistantRequestPolicy.remainingTimeMillis(1_000L, 121_000L))
        assertEquals(0L, AssistantRequestPolicy.remainingTimeMillis(1_000L, 121_001L))
        assertEquals(0L, AssistantRequestPolicy.remainingTimeMillis(-1L, 1_000L))
    }

    @Test fun delayedDispatchIsCancelledAtDeadline() = runTest {
        var sent = false
        val result = AssistantRequestPolicy.dispatchWithinDeadline(10L) {
            delay(11L)
            sent = true
            true
        }
        assertNull(result)
        assertFalse(sent)
        assertTrue(AssistantRequestPolicy.dispatchWithinDeadline(10L) { true } == true)
    }
}
