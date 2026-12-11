package com.lusion.sgauto

import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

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

    fun canDispatch(
        enabled: Boolean,
        unlocked: Boolean,
        configured: Boolean,
        selectedDevice: String,
        requestedDevice: String?,
        createdAt: Long,
        now: Long,
        requestBoot: Int,
        currentBoot: Int,
    ): Boolean = requestBoot >= 0 && requestBoot == currentBoot &&
        canConfirm(enabled, unlocked, configured, selectedDevice, requestedDevice, createdAt, now)

    fun remainingTimeMillis(createdAt: Long, now: Long): Long =
        if (createdAt !in 0..now) 0L
        else (MAX_REQUEST_AGE_MILLIS - (now - createdAt)).coerceAtLeast(0L)

    suspend fun dispatchWithinDeadline(remainingMillis: Long, dispatch: suspend () -> Boolean): Boolean? =
        withTimeoutOrNull(remainingMillis.milliseconds) { dispatch() }
}
