package com.lusion.sgauto

internal object GeofenceLocationPolicy {
    const val MAX_AGE_MS = 15_000L
    const val BACKGROUND_MAX_AGE_MS = 5 * 60_000L
    const val MAX_ACCURACY_METERS = 100f

    fun inside(
        ageMs: Long,
        accuracyMeters: Float?,
        distanceMeters: Float,
        radiusMeters: Int,
        fixTimeNanos: Long,
        latestTransitionNanos: Long,
        maxAgeMs: Long = MAX_AGE_MS
    ): Boolean? {
        if (ageMs !in 0..maxAgeMs || accuracyMeters == null ||
            !accuracyMeters.isFinite() || accuracyMeters < 0 ||
            accuracyMeters > MAX_ACCURACY_METERS ||
            !distanceMeters.isFinite() || distanceMeters < 0 || radiusMeters <= 0 ||
            fixTimeNanos <= latestTransitionNanos) return null

        return when {
            distanceMeters + accuracyMeters <= radiusMeters -> true
            distanceMeters - accuracyMeters > radiusMeters -> false
            else -> null
        }
    }
}
