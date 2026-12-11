package com.lusion.sgauto

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import com.lusion.sgauto.PersistentLog as Log

class GeofenceReconciliationWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!PreferenceUtility.validGarageTokens(applicationContext)) return Result.success()
        try {
            val corrected = GeofenceUtility.reconcileGeofenceStateWithLocation(
                applicationContext,
                requestStatusAfterCorrection = false,
                maxAgeMs = GeofenceLocationPolicy.BACKGROUND_MAX_AGE_MS
            )
            GeofenceUtility.ensureGeofencesRegisteredIfNeeded(
                applicationContext,
                reconciliationCorrected = corrected,
                reasonPrefix = "$TAG:"
            )
            if (corrected) GarageStatusWorker.runAfterGeofenceCorrection(applicationContext)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Geofence reconciliation failed", e)
            return Result.retry()
        }
        return Result.success()
    }

    companion object {
        private const val TAG = "GeofenceReconciliation"
        private const val PERIODIC_WORK = "GeofenceReconciliationPeriodic"
        private const val IMMEDIATE_WORK = "GeofenceReconciliationNow"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<GeofenceReconciliationWorker>(
                15, TimeUnit.MINUTES
            ).build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<GeofenceReconciliationWorker>().build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(IMMEDIATE_WORK, ExistingWorkPolicy.KEEP, request)
        }
    }
}
