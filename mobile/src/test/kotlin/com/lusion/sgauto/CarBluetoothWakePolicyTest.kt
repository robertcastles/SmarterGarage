package com.lusion.sgauto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarBluetoothWakePolicyTest {
    @Test fun watchesForCarCapableAndUnknownClassesWhenNotInCarSession() {
        assertTrue(CarBluetoothWakePolicy.shouldWatchForCarConnection(CarBluetoothWakePolicy.MAJOR_AUDIO_VIDEO, false))
        assertTrue(CarBluetoothWakePolicy.shouldWatchForCarConnection(CarBluetoothWakePolicy.MAJOR_PHONE, false))
        assertTrue(CarBluetoothWakePolicy.shouldWatchForCarConnection(CarBluetoothWakePolicy.MAJOR_MISC, false))
        assertTrue(CarBluetoothWakePolicy.shouldWatchForCarConnection(CarBluetoothWakePolicy.MAJOR_UNCATEGORIZED, false))
        assertTrue(CarBluetoothWakePolicy.shouldWatchForCarConnection(null, false))
    }

    @Test fun skipsClearlyNonCarDeviceClasses() {
        assertFalse(CarBluetoothWakePolicy.shouldWatchForCarConnection(CarBluetoothWakePolicy.MAJOR_WEARABLE, false))
        assertFalse(CarBluetoothWakePolicy.shouldWatchForCarConnection(CarBluetoothWakePolicy.MAJOR_PERIPHERAL, false))
        assertFalse(CarBluetoothWakePolicy.shouldWatchForCarConnection(CarBluetoothWakePolicy.MAJOR_COMPUTER, false))
        assertFalse(CarBluetoothWakePolicy.shouldWatchForCarConnection(CarBluetoothWakePolicy.MAJOR_IMAGING, false))
        assertFalse(CarBluetoothWakePolicy.shouldWatchForCarConnection(CarBluetoothWakePolicy.MAJOR_HEALTH, false))
        assertFalse(CarBluetoothWakePolicy.shouldWatchForCarConnection(CarBluetoothWakePolicy.MAJOR_TOY, false))
    }

    @Test fun skipsWhenAlreadyInCarSession() {
        assertFalse(CarBluetoothWakePolicy.shouldWatchForCarConnection(CarBluetoothWakePolicy.MAJOR_AUDIO_VIDEO, true))
        assertFalse(CarBluetoothWakePolicy.shouldWatchForCarConnection(null, true))
    }
}
