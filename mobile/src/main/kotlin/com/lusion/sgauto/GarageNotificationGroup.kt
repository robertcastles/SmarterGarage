package com.lusion.sgauto

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.lusion.sgauto.PersistentLog as Log

/** Cleanup helper for the legacy phone notification group summary removed in favor of a single notification. */
object GarageNotificationGroup {
    private const val TAG = "GarageNotificationGroup"

    @SuppressLint("MissingPermission")
    fun clearLegacySummary(context: Context) {
        try {
            val appContext = context.applicationContext
            val summaryId = appContext.resources.getInteger(R.integer.garage_status_summary_notification_id)
            NotificationManagerCompat.from(appContext).cancel(summaryId)
        } catch (e: Exception) {
            Log.w(TAG, "Could not clear legacy garage notification summary: ${e.message}")
        }
    }
}
