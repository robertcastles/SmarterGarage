package com.lusion.sgauto

/** Accessed under NotificationUtility's lock. */
internal class AutoStatusConfirmation {
    private var sessionStartedAt: Long? = null

    fun beginSession(now: Long) {
        if (sessionStartedAt == null) sessionStartedAt = now
    }

    fun isConfirmed(confirmedAt: Long): Boolean =
        sessionStartedAt?.let { confirmedAt > 0 && confirmedAt >= it } ?: false

    fun endSession() {
        sessionStartedAt = null
    }
}
