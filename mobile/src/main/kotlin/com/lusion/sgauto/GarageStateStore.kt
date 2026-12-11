package com.lusion.sgauto

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class GarageAppState(
    val status: GarageUtility.GarageStatus = GarageUtility.GarageStatus.UNKNOWN,
    val lastConfirmedAtMs: Long = 0L,
    val geofenceMessage: String = "",
    val isInsideGeofence: Boolean = false,
    val isInCarSession: Boolean = false
) {
    /** True when the garage notification should be visible according to geofence + door rules. */
    fun shouldNotificationBeVisible(): Boolean =
        isInsideGeofence || GarageUtility.shouldKeepNotificationOnGeofenceExit(status)
}

/**
 * Single reactive state holder for core garage, geofence, and car-session state.
 *
 * Mirrors mutations from [GarageUtility], [GeofenceUtility], and [LusionUtility]
 * into an immutable [StateFlow] without breaking existing SharedPreferences callers.
 */
class GarageStateStore(
    private val clock: AppClock = SystemAppClock
) {
    private val _state = MutableStateFlow(GarageAppState())
    val state: StateFlow<GarageAppState> = _state.asStateFlow()

    fun hydrate(
        status: GarageUtility.GarageStatus,
        geofenceMessage: String?,
        isInCarSession: Boolean
    ) {
        val normalizedGeo = geofenceMessage.orEmpty()
        _state.update { current ->
            current.copy(
                status = status,
                geofenceMessage = normalizedGeo,
                isInsideGeofence = isInsideGeofenceMessage(normalizedGeo),
                isInCarSession = isInCarSession
            )
        }
    }

    fun updateStatus(status: GarageUtility.GarageStatus, confirmed: Boolean = false) {
        val now = if (confirmed) clock.currentTimeMillis() else null
        _state.update { current ->
            current.copy(
                status = status,
                lastConfirmedAtMs = now ?: current.lastConfirmedAtMs
            )
        }
    }

    fun updateGeofence(geofenceMessage: String?) {
        val normalizedGeo = geofenceMessage.orEmpty()
        _state.update { current ->
            current.copy(
                geofenceMessage = normalizedGeo,
                isInsideGeofence = isInsideGeofenceMessage(normalizedGeo)
            )
        }
    }

    fun updateCarSession(inCarSession: Boolean) {
        _state.update { current ->
            if (current.isInCarSession == inCarSession) current
            else current.copy(isInCarSession = inCarSession)
        }
    }

    fun diagnosticSummary(rateLimiter: SmartThingsRateLimiter? = null): String {
        val s = _state.value
        val geo = s.geofenceMessage.ifBlank { "UNSET" }
        val limiterPart = rateLimiter?.let { " | ${it.diagnosticSummary()}" }.orEmpty()
        return "status=${s.status} geo=$geo(inside=${s.isInsideGeofence}) car=${s.isInCarSession} notify=${s.shouldNotificationBeVisible()}$limiterPart"
    }

    companion object {
        fun isInsideGeofenceMessage(geofenceMessage: String?): Boolean {
            if (geofenceMessage.isNullOrEmpty()) return false
            val lower = geofenceMessage.lowercase()
            return lower.startsWith("dwelling") || lower.startsWith("entered")
        }
    }
}
