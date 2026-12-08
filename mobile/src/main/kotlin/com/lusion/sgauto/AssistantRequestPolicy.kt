package com.lusion.sgauto

internal object AssistantRequestPolicy {
    const val MAX_REQUEST_AGE_MILLIS = 120_000L

    fun canConfirm(
        enabled: Boolean,
        unlocked: Boolean,
        configured: Boolean,
        selectedDevice: String,
        requestedDevice: String?,
        createdAt: Long,
        now: Long,
    ): Boolean = enabled && unlocked && configured && selectedDevice.isNotBlank() &&
        selectedDevice == requestedDevice && createdAt >= 0L && now >= createdAt &&
        now - createdAt <= MAX_REQUEST_AGE_MILLIS
}
