package com.lusion.sgauto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoStatusConfirmationTest {
    @Test fun cachedReadingDoesNotConfirmNewCarSession() {
        val confirmation = AutoStatusConfirmation()
        confirmation.beginSession(100)
        assertFalse(confirmation.isConfirmed(0))
        assertFalse(confirmation.isConfirmed(99))
        assertTrue(confirmation.isConfirmed(100))
        assertTrue(confirmation.isConfirmed(101))
    }

    @Test fun duplicateStartupDoesNotInvalidateFreshConfirmation() {
        val confirmation = AutoStatusConfirmation()
        confirmation.beginSession(100)
        confirmation.beginSession(200)
        assertTrue(confirmation.isConfirmed(150))
    }

    @Test fun reconnectRequiresAnotherFreshReading() {
        val confirmation = AutoStatusConfirmation()
        confirmation.beginSession(100)
        assertTrue(confirmation.isConfirmed(150))
        confirmation.endSession()
        assertFalse(confirmation.isConfirmed(150))
        confirmation.beginSession(200)
        assertFalse(confirmation.isConfirmed(150))
        assertTrue(confirmation.isConfirmed(200))
    }
}
