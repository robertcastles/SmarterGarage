package com.lusion.sgauto

internal object GeofenceRegistrationPolicy {
    const val REFRESH_INTERVAL_MS = 12L * 60 * 60 * 1000L
    const val CORRECTION_COOLDOWN_MS = 15L * 60 * 1000L

    fun reasonToReRegister(
        geofencesActive: Boolean,
        lastRegisteredTimeMs: Long,
        lastRegisteredVersionCode: Long,
        currentVersionCode: Long,
        appLastUpdateTimeMs: Long,
        bootTimeMs: Long,
        nowMs: Long,
        reconciliationCorrected: Boolean = false,
        refreshIntervalMs: Long = REFRESH_INTERVAL_MS,
        correctionCooldownMs: Long = CORRECTION_COOLDOWN_MS
    ): String? {
        if (!geofencesActive) return "inactive"
        if (lastRegisteredTimeMs <= 0L) return "never_registered"
        if (lastRegisteredTimeMs > nowMs) return "clock_skew"
        if (currentVersionCode > 0L && lastRegisteredVersionCode != currentVersionCode) {
            return "app_version_changed"
        }
        if (appLastUpdateTimeMs > 0L && lastRegisteredTimeMs < appLastUpdateTimeMs) {
            return "app_updated"
        }
        if (bootTimeMs > 0L && lastRegisteredTimeMs < bootTimeMs) {
            return "device_rebooted"
        }
        val elapsedSinceRegistration = nowMs - lastRegisteredTimeMs
        if (reconciliationCorrected && elapsedSinceRegistration >= correctionCooldownMs) {
            return "reconciliation_corrected"
        }
        if (elapsedSinceRegistration >= refreshIntervalMs) {
            return "periodic_refresh"
        }
        return null
    }
}
