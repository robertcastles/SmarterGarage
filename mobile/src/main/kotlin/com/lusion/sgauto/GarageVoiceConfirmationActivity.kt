package com.lusion.sgauto

import android.app.KeyguardManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Non-exported: only the system-mediated, immutable confirmation PendingIntent opens this. */
class GarageVoiceConfirmationActivity : AppCompatActivity() {
    private var consumed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumed = savedInstanceState?.getBoolean(STATE_CONSUMED) ?: false
        if (consumed) {
            finish()
            return
        }
        val command = intent.getStringExtra(EXTRA_COMMAND)?.let { name ->
            GarageUtility.GarageCommand.entries.firstOrNull { it.name == name }
        }
        if (command == null || !canSubmit()) {
            reject()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("${command.name.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }} garage?")
            .setMessage("This will move your selected garage door. Make sure the doorway is clear before confirming.")
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .setPositiveButton("Confirm ${command.name.lowercase(Locale.ROOT)}") { _, _ ->
                if (consumed || !canSubmit()) {
                    reject()
                    return@setPositiveButton
                }
                consumed = true
                val request = OneTimeWorkRequestBuilder<GarageCommandWorker>()
                    .setInputData(workDataOf(
                        "ACTION" to command.name,
                        EXTRA_ASSISTANT to true,
                        EXTRA_DEVICE to intent.getStringExtra(EXTRA_DEVICE),
                        EXTRA_CREATED_AT to intent.getLongExtra(EXTRA_CREATED_AT, -1L),
                        EXTRA_BOOT_COUNT to intent.getIntExtra(EXTRA_BOOT_COUNT, -1),
                    ))
                    .build()
                lifecycleScope.launch {
                    // Once approved, activity cancellation cannot lose queue admission or replay it.
                    val queued = withContext(NonCancellable + Dispatchers.IO) {
                        try {
                            WorkManager.getInstance(applicationContext).enqueue(request).result.get()
                            true
                        } catch (_: Exception) {
                            false
                        }
                    }
                    Toast.makeText(applicationContext, if (queued)
                        "Garage command queued. Check status to confirm movement."
                    else "Could not confirm command submission. Check status before trying again.",
                        Toast.LENGTH_LONG).show()
                    finish()
                }
            }
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_CONSUMED, consumed)
        super.onSaveInstanceState(outState)
    }

    private fun canSubmit(): Boolean {
        val createdAt = intent.getLongExtra(EXTRA_CREATED_AT, -1L)
        val configured = PreferenceUtility.getAccessKey(this)
        return AssistantRequestPolicy.canDispatch(
            enabled = PreferenceUtility.isAiAssistantEnabled(this),
            unlocked = getSystemService(KeyguardManager::class.java)?.isDeviceLocked == false,
            configured = configured,
            selectedDevice = GarageUtility.garage_access_key,
            requestedDevice = intent.getStringExtra(EXTRA_DEVICE),
            createdAt = createdAt,
            now = SystemClock.elapsedRealtime(),
            requestBoot = intent.getIntExtra(EXTRA_BOOT_COUNT, -1),
            currentBoot = Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1),
        )
    }

    private fun reject() {
        Toast.makeText(this, "Request expired or unavailable. Unlock the phone and check garage/assistant settings.",
            Toast.LENGTH_LONG).show()
        finish()
    }

    companion object {
        const val EXTRA_COMMAND = "assistant_command"
        const val EXTRA_DEVICE = "assistant_device"
        const val EXTRA_ASSISTANT = "assistant_request"
        const val EXTRA_CREATED_AT = "assistant_created_at"
        const val EXTRA_BOOT_COUNT = "assistant_boot_count"
        private const val STATE_CONSUMED = "assistant_consumed"
    }
}
