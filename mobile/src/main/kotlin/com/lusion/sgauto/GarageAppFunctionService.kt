package com.lusion.sgauto

import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionNotSupportedException
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import androidx.core.net.toUri
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

/** A confirmation is not a dispatched command; launch [confirmationIntent] for user approval. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class GarageConfirmation(
    val message: String,
    val confirmationIntent: PendingIntent,
)

/** Fresh API state only; [isFresh] false means the current physical state is unconfirmed. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantGarageStatus(
    val state: String,
    val isFresh: Boolean,
    val receivedAtEpochMillis: Long,
    val message: String,
)

@RequiresApi(36)
@AppFunctionServiceEntryPoint(
    serviceName = "GarageAppFunctionService",
    appFunctionXmlFileName = "garage_app_functions",
)
abstract class BaseGarageAppFunctionService : AppFunctionService() {
    /**
     * Requests opening the single garage door selected in Smarter Garage settings.
     * Only use for an explicit user request to open that garage, never automation or a toggle.
     * No movement occurs yet. Launch the returned confirmationIntent so the user can confirm
     * opening on their unlocked phone. Do not report that the garage has opened.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    fun openGarage(): GarageConfirmation = confirmation(GarageUtility.GarageCommand.OPEN)

    /**
     * Requests closing the single garage door selected in Smarter Garage settings.
     * Only use for an explicit user request to close that garage, never automation or a toggle.
     * No movement occurs yet. Launch the returned confirmationIntent so the user can confirm
     * closing on their unlocked phone. Do not report that the garage has closed.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    fun closeGarage(): GarageConfirmation = confirmation(GarageUtility.GarageCommand.CLOSE)

    /**
     * Checks the current status of the single garage selected in Smarter Garage settings.
     * Returns a fresh SmartThings reading, or isFresh=false if it cannot be confirmed now.
     * Never describe an unconfirmed reading as current. Does not move the garage door.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getGarageStatus(): AssistantGarageStatus {
        requireAvailable()
        val result = withTimeoutOrNull(15_000L.milliseconds) {
            GarageUtility.makeStatusRequest(applicationContext, true, "AppFunctions-status")
        }
        return when (result) {
            is StatusFetchResult.Fresh -> AssistantGarageStatus(
                result.status.name.lowercase(Locale.ROOT), true, result.receivedAt,
                "The garage is ${result.status.name.lowercase(Locale.ROOT)}.",
            )
            else -> AssistantGarageStatus(
                "unconfirmed", false, 0L,
                "The current garage status cannot be confirmed right now. Try again later.",
            )
        }
    }

    private fun confirmation(command: GarageUtility.GarageCommand): GarageConfirmation {
        requireAvailable()
        val intent = Intent(this, GarageVoiceConfirmationActivity::class.java).apply {
            data = "smartergarage-confirmation:${UUID.randomUUID()}".toUri()
            putExtra(GarageVoiceConfirmationActivity.EXTRA_COMMAND, command.name)
            putExtra(GarageVoiceConfirmationActivity.EXTRA_DEVICE, GarageUtility.garage_access_key)
            putExtra(GarageVoiceConfirmationActivity.EXTRA_CREATED_AT, SystemClock.elapsedRealtime())
            putExtra(GarageVoiceConfirmationActivity.EXTRA_BOOT_COUNT,
                Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1))
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT,
        )
        return GarageConfirmation(
            "Confirm ${command.name.lowercase(Locale.ROOT)} on the unlocked phone. No command has been sent.",
            pendingIntent,
        )
    }

    private fun requireAvailable() {
        if (!PreferenceUtility.isAiAssistantEnabled(this)) {
            throw AppFunctionNotSupportedException("AI assistant support is disabled in Smarter Garage settings.")
        }
        if (getSystemService(KeyguardManager::class.java)?.isDeviceLocked != false) {
            throw AppFunctionNotSupportedException("Unlock the phone before using garage assistant functions.")
        }
        if (!PreferenceUtility.getAccessKey(this)) {
            throw AppFunctionNotSupportedException("Configure a garage and SmartThings credentials in Smarter Garage first.")
        }
    }
}
