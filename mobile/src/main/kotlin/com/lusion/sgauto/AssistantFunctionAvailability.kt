package com.lusion.sgauto

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.appfunctions.AppFunctionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds

/** Runtime guards remain authoritative even when the system index has not caught up. */
object AssistantFunctionAvailability {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    fun initialize(context: Context) {
        if (Build.VERSION.SDK_INT < 36) return
        val app = context.applicationContext
        listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == PreferenceUtility.AI_ASSISTANT_ENABLED) synchronize(app)
        }
        PreferenceUtility.getSharedPreferences(app).registerOnSharedPreferenceChangeListener(listener)
        synchronize(app)
    }

    private fun synchronize(context: Context) {
        if (Build.VERSION.SDK_INT < 36) return
        scope.launch {
            mutex.withLock {
                repeat(3) { attempt ->
                    try {
                        val manager = AppFunctionManager.getInstance(context) ?: return@launch
                        val state = if (PreferenceUtility.isAiAssistantEnabled(context))
                            AppFunctionManager.APP_FUNCTION_STATE_ENABLED
                        else AppFunctionManager.APP_FUNCTION_STATE_DISABLED
                        for (id in listOf(
                            GarageAppFunctionService.FUNCTION_ID_OPEN_GARAGE,
                            GarageAppFunctionService.FUNCTION_ID_CLOSE_GARAGE,
                            GarageAppFunctionService.FUNCTION_ID_GET_GARAGE_STATUS,
                        )) manager.setAppFunctionEnabled(id, state)
                        return@launch
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        PersistentLog.w("AppFunctions", "Availability index not ready (attempt ${attempt + 1}): ${e.javaClass.simpleName}")
                    }
                    delay(1_000L.milliseconds)
                }
            }
        }
    }
}
