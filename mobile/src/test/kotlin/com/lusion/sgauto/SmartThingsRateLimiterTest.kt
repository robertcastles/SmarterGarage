package com.lusion.sgauto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartThingsRateLimiterTest {
    private class FakeClock(var nowMs: Long = 1_000_000L) : AppClock {
        override fun currentTimeMillis(): Long = nowMs
        override fun elapsedRealtimeNanos(): Long = nowMs * 1_000_000L
    }

    @Test
    fun burstAndSustainedPollingNeverExceedsTenRequestsPerMinute() {
        val clock = FakeClock()
        val limiter = SmartThingsRateLimiter(clock)

        var granted = 0
        // Simulate an aggressive poller trying every 500ms for a full 60-second window.
        for (step in 0 until 120) {
            if (limiter.tryReserveSlot()) {
                granted++
            }
            clock.nowMs += 500L
        }
        assertTrue("Expected <= 10 requests in 60s, got $granted", granted <= 10)
        assertTrue("Expected at least 9 requests in 60s, got $granted", granted >= 9)
    }

    @Test
    fun recordRequestSentAllowsNegativeBalanceAndDelaysNextPoll() {
        val clock = FakeClock()
        val limiter = SmartThingsRateLimiter(clock)

        // Drain initial 2 burst tokens.
        assertTrue(limiter.tryReserveSlot())
        assertTrue(limiter.tryReserveSlot())
        assertFalse(limiter.tryReserveSlot())

        // User sends a command while bucket is empty -> balance becomes -1.0.
        limiter.recordRequestSent()
        assertEquals(14_000L, limiter.msUntilNextSlot())

        // After 7s, still at 0.0 -> not yet allowed.
        clock.nowMs += 7_000L
        assertFalse(limiter.tryReserveSlot())
        assertEquals(7_000L, limiter.msUntilNextSlot())

        // After another 7s, back to 1.0 -> allowed.
        clock.nowMs += 7_000L
        assertEquals(0L, limiter.msUntilNextSlot())
        assertTrue(limiter.tryReserveSlot())
    }

    @Test
    fun rateLimitBackoffParsesRetryHintClampsAndExpires() {
        val clock = FakeClock()
        val limiter = SmartThingsRateLimiter(clock)

        val applied = limiter.recordRateLimited("attempt 11 limit 10 - retry in 8424 millis")
        assertEquals(8_424L, applied)
        assertTrue(limiter.isRateLimited())
        assertEquals(8_424L, limiter.rateLimitRemainingMs())

        clock.nowMs += 8_424L
        assertFalse(limiter.isRateLimited())
        assertEquals(0L, limiter.rateLimitRemainingMs())
    }

    @Test
    fun rateLimitBackoffUsesDefaultAndMaxClamp() {
        val clock = FakeClock()
        val limiter = SmartThingsRateLimiter(clock)

        assertEquals(
            SmartThingsRateLimiter.DEFAULT_RATE_LIMIT_BACKOFF_MS,
            limiter.recordRateLimited(null)
        )
        assertEquals(
            SmartThingsRateLimiter.MAX_RATE_LIMIT_BACKOFF_MS,
            limiter.recordRateLimited("retry in 500000 millis")
        )
    }
}
