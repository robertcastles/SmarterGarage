package com.lusion.sgauto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationHandoffGateTest {
    @Test
    fun newerPhonePostInvalidatesQueuedHandoff() {
        val gate = NotificationHandoffGate()
        val handoff = gate.advance()
        assertTrue(gate.isCurrent(handoff))

        gate.advance()
        assertFalse(gate.isCurrent(handoff))
    }

    @Test
    fun newerDismissalReplacesOlderHandoff() {
        val gate = NotificationHandoffGate()
        val oldHandoff = gate.advance()
        val newHandoff = gate.advance()

        assertFalse(gate.isCurrent(oldHandoff))
        assertTrue(gate.isCurrent(newHandoff))
    }
}
