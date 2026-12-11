package com.lusion.sgauto

/**
 * Shared client-side request budget and reactive HTTP 429 backoff gate for
 * SmartThings API calls.
 *
 * Uses a continuously-refilling token bucket (~8.6 req/min, burst=2) so a
 * single client can burst a user command + immediate confirmation poll while
 * staying strictly at or below SmartThings' 10 req/60s sliding-window quota.
 */
class SmartThingsRateLimiter(
    private val clock: AppClock = SystemAppClock,
    private val refillIntervalMs: Double = DEFAULT_TOKEN_REFILL_MS,
    private val maxBurstTokens: Double = DEFAULT_MAX_BURST_TOKENS,
    private val defaultBackoffMs: Long = DEFAULT_RATE_LIMIT_BACKOFF_MS,
    private val maxBackoffMs: Long = MAX_RATE_LIMIT_BACKOFF_MS
) {
    @Volatile
    private var rateLimitedUntilMs: Long = 0L

    @Volatile
    private var requestTokens: Double = maxBurstTokens

    @Volatile
    private var lastTokenRefillAtMs: Long = clock.currentTimeMillis()

    /** True if currently inside a SmartThings-imposed 429 backoff window. */
    fun isRateLimited(): Boolean = clock.currentTimeMillis() < rateLimitedUntilMs

    /** Milliseconds remaining in the current 429 backoff window (0 if not rate-limited). */
    fun rateLimitRemainingMs(): Long =
        (rateLimitedUntilMs - clock.currentTimeMillis()).coerceAtLeast(0L)

    /** Records a 429 response, extends the backoff window, and returns the applied backoff in ms. */
    @Synchronized
    fun recordRateLimited(responseBody: String?): Long {
        val retryMs = (parseRetryAfterMillis(responseBody) ?: defaultBackoffMs)
            .coerceIn(MIN_RATE_LIMIT_BACKOFF_MS, maxBackoffMs)
        val until = clock.currentTimeMillis() + retryMs
        if (until > rateLimitedUntilMs) {
            rateLimitedUntilMs = until
        }
        return retryMs
    }

    /** Reserves a request slot from the token bucket. Returns false if no token is available. */
    @Synchronized
    fun tryReserveSlot(): Boolean {
        refillTokens()
        if (requestTokens < 1.0) return false
        requestTokens -= 1.0
        return true
    }

    /**
     * Deducts a token for a request that bypasses the gate (e.g. a user-initiated command) so
     * subsequent polls still respect the shared budget. Allowed to go negative.
     */
    @Synchronized
    fun recordRequestSent() {
        refillTokens()
        requestTokens -= 1.0
    }

    /** Milliseconds until the next request token is available (0 if available right now). */
    @Synchronized
    fun msUntilNextSlot(): Long {
        refillTokens()
        if (requestTokens >= 1.0) return 0L
        return ((1.0 - requestTokens) * refillIntervalMs).toLong().coerceAtLeast(0L)
    }

    /** Compact one-line summary for diagnostics. */
    @Synchronized
    fun diagnosticSummary(): String {
        refillTokens()
        return "tokens=%.2f/%.0f backoffMs=%d".format(
            java.util.Locale.US,
            requestTokens,
            maxBurstTokens,
            rateLimitRemainingMs()
        )
    }

    private fun refillTokens() {
        val now = clock.currentTimeMillis()
        val elapsed = now - lastTokenRefillAtMs
        if (elapsed <= 0) return
        requestTokens = (requestTokens + elapsed / refillIntervalMs).coerceAtMost(maxBurstTokens)
        lastTokenRefillAtMs = now
    }

    companion object {
        const val DEFAULT_TOKEN_REFILL_MS = 7_000.0
        const val DEFAULT_MAX_BURST_TOKENS = 2.0
        const val MIN_RATE_LIMIT_BACKOFF_MS = 1_000L
        const val DEFAULT_RATE_LIMIT_BACKOFF_MS = 15_000L
        const val MAX_RATE_LIMIT_BACKOFF_MS = 90_000L

        private val RETRY_AFTER_REGEX = Regex("retry in (\\d+) millis")

        /** Parses SmartThings' "...retry in 44239 millis" hint out of a 429 error body, if present. */
        fun parseRetryAfterMillis(errorBody: String?): Long? =
            errorBody?.let { RETRY_AFTER_REGEX.find(it)?.groupValues?.get(1)?.toLongOrNull() }
    }
}
