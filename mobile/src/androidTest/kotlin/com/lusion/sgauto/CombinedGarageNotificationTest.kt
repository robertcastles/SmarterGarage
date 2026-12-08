package com.lusion.sgauto

import android.app.Notification
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.car.app.notification.CarAppExtender
import com.lusion.sgauto.GarageUtility.GarageStatus
import com.lusion.sgauto.LusionUtility.UpdateType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Builds notifications only: never posts notifications or sends garage commands. */
@RunWith(AndroidJUnit4::class)
class CombinedGarageNotificationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun stableStatesKeepPhoneControlsAndAutoExtension() {
        for (status in listOf(GarageStatus.OPEN, GarageStatus.CLOSED)) {
            val notification = NotificationUtility.buildGarageNotificationBuilder(
                context, UpdateType.GARAGESTATUS, status, autoCarrier = true
            ).build()
            assertEquals(status.name, notification.extras.getString(Notification.EXTRA_TITLE))
            assertEquals(setOf("OPEN", "CLOSE"), notification.actions.map { it.title.toString() }.toSet())
            assertNotNull(notification.contentView)
            assertNotNull(notification.extras.getBundle("androidx.car.app.EXTENSIONS"))
            assertEquals(null, notification.group)
            assertFalse(notification.flags and Notification.FLAG_LOCAL_ONLY != 0)
        }
    }

    @Test fun phoneOnlyCardDoesNotExportAnotherAutoSurface() {
        val notification = NotificationUtility.buildGarageNotification(
            context, UpdateType.GARAGESTATUS, GarageStatus.CLOSED
        )
        assertEquals(2, notification.actions.size)
        assertTrue(notification.flags and Notification.FLAG_LOCAL_ONLY != 0)
        assertNull(notification.group)
        assertEquals(null, notification.extras.getBundle("androidx.car.app.EXTENSIONS"))
    }

    @Test fun arrivalHeadsUpStaysQuietOnPhoneAndHighImportanceOnAuto() {
        val notification = NotificationUtility.buildGarageNotificationBuilder(
            context, UpdateType.GARAGESTATUS, GarageStatus.CLOSED,
            carNotificationTitle = "Smarter Garage", headsUp = true
        ).build()
        val channelId = context.getString(R.string.garage_arrival_channel_id)
        val channel = context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(channelId)
        assertNotNull(channel)
        assertEquals(channelId, notification.channelId)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
        @Suppress("DEPRECATION")
        assertEquals(NotificationCompat.PRIORITY_LOW, notification.priority)
        val extender = CarAppExtender(notification)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, extender.importance)
        assertEquals(2, extender.actions.size)
    }

    @Test fun cachedStartupStatusIsLabeledInBothPhoneAndAutoContent() {
        for (status in listOf(GarageStatus.CLOSED, GarageStatus.OPEN)) {
            val cached = NotificationUtility.buildGarageNotificationBuilder(
                context, UpdateType.GARAGESTATUS, status,
                autoCarrier = true, statusIsLastKnown = true
            ).build()
            val expected = context.getString(R.string.garage_status_last_known, status.name)
            assertEquals(expected, cached.extras.getString(Notification.EXTRA_TITLE))
            assertTrue(CarAppExtender(cached).contentText.toString().startsWith(expected))

            val confirmed = NotificationUtility.buildGarageNotificationBuilder(
                context, UpdateType.GARAGESTATUS, status, autoCarrier = true
            ).build()
            assertEquals(status.name, confirmed.extras.getString(Notification.EXTRA_TITLE))
            assertFalse(CarAppExtender(confirmed).contentText.toString().contains("(last known)"))
            assertEquals(2, cached.actions.size)
            assertEquals(2, confirmed.actions.size)
        }
    }

    @Test fun statusIdentitiesNeverOwnForegroundNotifications() {
        val ids = listOf(
            R.integer.garage_notification_id, R.integer.garage_auto_notification_id,
            R.integer.garage_arrival_notification_id, R.integer.garage_fg_service_notification_id,
            R.integer.garage_pulse_notification_id, R.integer.garage_status_summary_notification_id
        ).map { context.resources.getInteger(it) }
        assertEquals(ids.size, ids.toSet().size)
    }
}
