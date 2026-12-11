package com.lusion.sgauto

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.annotation.WorkerThread
import com.lusion.sgauto.PersistentLog as Log
import com.lusion.sgauto.PreferenceUtility.getPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    @WorkerThread
    override fun onReceive(context: Context, intent: Intent) {
        try {
            Log.i(TAG, "BootReceiver received intent: ${intent.action}")

            if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
                intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
                intent.action == Intent.ACTION_MY_PACKAGE_REPLACED ||
                intent.action == Intent.ACTION_POWER_CONNECTED) {

                // Preserve the last confirmed state across an update. AA may start the
                // foreground service before its first network poll; clearing this status
                // would make that mandatory notification show UNKNOWN.
                if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    Log.i(TAG, "App updated, retaining last confirmed garage status until the immediate check completes")
                }

                val garageAccessKey =
                    (getPreference(KEY_GARAGE_DEVICE_ID, String::class.java, context) as? String).orEmpty()
                if (garageAccessKey.isNotEmpty()) {
                    // Android 15 prohibits BOOT_COMPLETED receivers from starting
                    // foreground services. Keep all work caused by boot at background
                    // priority; ordinary post-boot triggers may still elevate normally.
                    Log.i(TAG, "BootReceiver: scheduling garage status monitoring and running background-only immediate check")
                    GarageStatusWorker.scheduleGarageStatusWork(
                        context,
                        TAG,
                        allowForegroundEscalation = false
                    )
                    GarageStatusWorker.runNow(context, TAG, allowForegroundEscalation = false)
                }

                // Geofences do NOT survive a reboot or app update — GMS wipes
                // GeofencingClient's registered state. Keep the receiver alive via
                // goAsync() until the async remove+add IPC finishes so the process
                // isn't frozen before registration completes.
                Log.i(TAG, "BootReceiver: re-registering home geofence without an initial transition")
                val appContext = context.applicationContext
                val pendingResult = goAsync()
                AppContainer.ioScope.launch {
                    try {
                        GeofenceUtility.ensureGeofencesRegisteredSuspend(
                            appContext,
                            triggerInitialState = false,
                            timeoutMs = 8_000L
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "BootReceiver: geofence re-registration failed: ${e.message}")
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
        catch (e: Exception) {
            Log.w(TAG, "Error processing intent", e)
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
        private const val KEY_GARAGE_DEVICE_ID = "garage_device_id"
    }
}