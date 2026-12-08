package com.lusion.sgauto

import android.content.Context
import android.app.KeyguardManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lusion.sgauto.GarageUtility.GarageCommand
import com.lusion.sgauto.GarageUtility.ongoingGarageStatusThread
import com.lusion.sgauto.GarageUtility.sendGarageCommandSuspend
import kotlinx.coroutines.CancellationException

class GarageCommandWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val action = inputData.getString(EXTRA_ACTION)
            // Process interruption can leave delivery unknown. Do not replay door actions.
            if (action != ACTION_MONITOR && runAttemptCount > 0) return Result.failure()
            val isAssistant = inputData.getBoolean(GarageVoiceConfirmationActivity.EXTRA_ASSISTANT, false)
            fun assistantAuthorized(): Boolean {
                val configured = PreferenceUtility.getAccessKey(applicationContext)
                return AssistantRequestPolicy.canDispatch(
                    enabled = PreferenceUtility.isAiAssistantEnabled(applicationContext),
                    unlocked = applicationContext.getSystemService(KeyguardManager::class.java)?.isDeviceLocked == false,
                    configured = configured,
                    selectedDevice = GarageUtility.garage_access_key,
                    requestedDevice = inputData.getString(GarageVoiceConfirmationActivity.EXTRA_DEVICE),
                    createdAt = inputData.getLong(GarageVoiceConfirmationActivity.EXTRA_CREATED_AT, -1L),
                    now = SystemClock.elapsedRealtime(),
                    requestBoot = inputData.getInt(GarageVoiceConfirmationActivity.EXTRA_BOOT_COUNT, -1),
                    currentBoot = Settings.Global.getInt(applicationContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
                )
            }
            if (isAssistant && !assistantAuthorized()) return Result.failure()
            if (action != null) {
                // If the foreground service is already handling the command + polling,
                // skip to avoid duplicate network calls
                if (action == ACTION_MONITOR && GarageUtility.foregroundServicePolling.get()) {
                    Log.i(TAG, "doWork: $action — foreground service is active, skipping")
                    return Result.success()
                }
                Log.i(TAG, "doWork: $action")
                when (action) {
                    ACTION_OPEN, ACTION_CLOSE -> {
                        val command = if (action == ACTION_OPEN) GarageCommand.OPEN else GarageCommand.CLOSE
                        val accepted = if (isAssistant) {
                            val expectedDevice = inputData.getString(GarageVoiceConfirmationActivity.EXTRA_DEVICE)
                                ?: return Result.failure()
                            GarageUtility.sendAssistantGarageCommandSuspend(
                                applicationContext, command, expectedDevice, ::assistantAuthorized
                            ) {
                                AssistantRequestPolicy.remainingTimeMillis(
                                    inputData.getLong(GarageVoiceConfirmationActivity.EXTRA_CREATED_AT, -1L),
                                    SystemClock.elapsedRealtime()
                                )
                            }
                        } else {
                            sendGarageCommandSuspend(applicationContext, command)
                        }
                        return if (accepted) Result.success() else Result.failure()
                    }
                    ACTION_MONITOR -> ongoingGarageStatusThread(applicationContext, TAG, 0)
                    else -> return Result.failure()
                }
            } else {
                Log.w(TAG, "Action was null")
                return Result.failure()
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error executing work", e)
            Result.failure()
        }
    }

    companion object {
        private const val TAG = "GarageCommandWorker"
        private const val EXTRA_ACTION = "ACTION"
        private const val ACTION_OPEN = "OPEN"
        private const val ACTION_CLOSE = "CLOSE"
        private const val ACTION_MONITOR = "MONITOR"
    }
}