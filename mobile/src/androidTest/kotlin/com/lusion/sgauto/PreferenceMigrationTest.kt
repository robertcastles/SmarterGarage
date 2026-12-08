package com.lusion.sgauto

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PreferenceMigrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val sourceName = "test_migration_source"
    private val destinationName = "test_migration_destination"
    private val markerName = "test_migration_marker"
    private val source = context.getSharedPreferences(sourceName, Context.MODE_PRIVATE)
    private val destination = context.createDeviceProtectedStorageContext()
        .getSharedPreferences(destinationName, Context.MODE_PRIVATE)
    private val marker = context.createDeviceProtectedStorageContext()
        .getSharedPreferences(markerName, Context.MODE_PRIVATE)

    @After
    fun cleanup() {
        context.deleteSharedPreferences(sourceName)
        context.createDeviceProtectedStorageContext().deleteSharedPreferences(destinationName)
        context.createDeviceProtectedStorageContext().deleteSharedPreferences(markerName)
    }

    @Test
    fun migrationPreservesDirectBootWritesAndCopiesLegacyValues() {
        assertTrue(source.edit()
            .putString("token", "legacy-token")
            .putString("state", "old-state")
            .putBoolean("enabled", true)
            .putInt("radius", 500)
            .putLong("time", 123L)
            .putFloat("scale", 1.5f)
            .putStringSet("values", setOf("a", "b"))
            .commit())
        assertTrue(destination.edit().putString("state", "direct-boot-state").commit())

        assertTrue(PreferenceUtility.ensureLegacyPreferencesMerged(source, destination, marker))
        assertEquals("legacy-token", destination.getString("token", null))
        assertEquals("direct-boot-state", destination.getString("state", null))
        assertTrue(destination.getBoolean("enabled", false))
        assertEquals(500, destination.getInt("radius", 0))
        assertEquals(123L, destination.getLong("time", 0))
        assertEquals(1.5f, destination.getFloat("scale", 0f))
        assertEquals(setOf("a", "b"), destination.getStringSet("values", null))

        assertTrue(destination.edit().remove("token").commit())
        assertTrue(PreferenceUtility.ensureLegacyPreferencesMerged(source, destination, marker))
        assertEquals(null, destination.getString("token", null))
        assertEquals("direct-boot-state", destination.getString("state", null))
    }
}
