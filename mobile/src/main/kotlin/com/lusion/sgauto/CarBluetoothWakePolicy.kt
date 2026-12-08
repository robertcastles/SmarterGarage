package com.lusion.sgauto

/**
 * Pure-Kotlin decision policy for whether a Bluetooth connection broadcast should
 * start a short Android Auto handshake watch window.
 */
object CarBluetoothWakePolicy {
    // Standard BluetoothClass.Device.Major constants (duplicated as ints so unit tests
    // run on the plain JVM without Robolectric).
    const val MAJOR_MISC = 0x0000
    const val MAJOR_COMPUTER = 0x0100
    const val MAJOR_PHONE = 0x0200
    const val MAJOR_NETWORKING = 0x0300
    const val MAJOR_AUDIO_VIDEO = 0x0400
    const val MAJOR_PERIPHERAL = 0x0500
    const val MAJOR_IMAGING = 0x0600
    const val MAJOR_WEARABLE = 0x0700
    const val MAJOR_TOY = 0x0800
    const val MAJOR_HEALTH = 0x0900
    const val MAJOR_UNCATEGORIZED = 0x1F00

    /**
     * Returns true if a Bluetooth device with [majorDeviceClass] could plausibly be a
     * car head unit (or if its class is unknown/unavailable). Returns false for clearly
     * non-car classes like watches, keyboards/mice, printers, medical devices, and PCs.
     */
    fun shouldWatchForCarConnection(
        majorDeviceClass: Int?,
        alreadyInCarSession: Boolean
    ): Boolean {
        if (alreadyInCarSession) return false
        return when (majorDeviceClass) {
            null,
            MAJOR_AUDIO_VIDEO,
            MAJOR_PHONE,
            MAJOR_MISC,
            MAJOR_UNCATEGORIZED -> true
            else -> false
        }
    }
}
