package com.lusion.sgauto

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.lusion.sgauto.PersistentLog as Log
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * Lightweight, zero-network worker enqueued when a car-capable Bluetooth device connects
 * while the app is not yet in a car session.
 *
 * Wireless (and some wired) Android Auto connections negotiate Bluetooth HFP/A2DP 5–25s
 * before projection transitions [androidx.car.app.connection.CarConnection] to
 * CONNECTION_TYPE_PROJECTION. Holding a short-lived WorkManager worker keeps the process
 * out of empty/cached state during that handshake window so [SGAutoApp]'s in-process
 * CarConnection LiveData observer receives the transition and posts the Auto notification.
 *
 * Makes no SmartThings API calls and posts no notifications on its own.
 */
class CarConnectionCheckWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val reason = inputData.getString(KEY_REASON) ?: "unknown"
        if (LusionUtility.isInCarSession) {
            Log.i(TAG, "Car session already active on start (reason=$reason)")
            return Result.success()
        }

        Log.i(TAG, "Watching for Android Auto connection up to ${WATCH_WINDOW_MS}ms (reason=$reason)")
        val deadline = System.currentTimeMillis() + WATCH_WINDOW_MS
        while (System.currentTimeMillis() < deadline) {
            delay(POLL_INTERVAL_MS.milliseconds)
            if (LusionUtility.isInCarSession) {
                Log.i(TAG, "Car session established during watch window (reason=$reason)")
                return Result.success()
            }
        }

        Log.i(TAG, "Watch window ended without Android Auto connection (reason=$reason)")
        return Result.success()
    }

    companion object {
        private const val TAG = "CarConnCheckWorker"
        private const val UNIQUE_WORK_NAME = "car_connection_wake_check"
        private const val KEY_REASON = "reason"
        private const val WATCH_WINDOW_MS = 25_000L
        private const val POLL_INTERVAL_MS = 1_000L

        fun enqueue(context: Context, reason: String) {
            val request = OneTimeWorkRequestBuilder<CarConnectionCheckWorker>()
                .setInputData(workDataOf(KEY_REASON to reason))
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
