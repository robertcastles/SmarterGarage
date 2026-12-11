package com.lusion.sgauto

import android.os.SystemClock

/**
 * Injectable time source so rate limiters, backoff windows, and state stores
 * can be unit-tested deterministically without Thread.sleep or wall-clock flakiness.
 */
interface AppClock {
    fun currentTimeMillis(): Long
    fun elapsedRealtimeNanos(): Long
}

object SystemAppClock : AppClock {
    override fun currentTimeMillis(): Long = System.currentTimeMillis()
    override fun elapsedRealtimeNanos(): Long = SystemClock.elapsedRealtimeNanos()
}
