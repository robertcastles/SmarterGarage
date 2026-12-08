package com.lusion.sgauto

internal class NotificationHandoffGate {
    private var generation = 0L

    fun advance(): Long = ++generation

    fun isCurrent(token: Long): Boolean = token == generation
}
