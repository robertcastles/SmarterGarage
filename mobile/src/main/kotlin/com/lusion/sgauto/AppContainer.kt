package com.lusion.sgauto

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Lightweight manual dependency container for application-scoped infrastructure.
 *
 * Initialized in [SGAutoApp.onCreate], with safe defaults so unit tests and
 * pre-init callers work without requiring an Android Application instance.
 */
object AppContainer {
    @Volatile
    var clock: AppClock = SystemAppClock
        internal set

    @Volatile
    var ioDispatcher: CoroutineDispatcher = Dispatchers.IO
        internal set

    @Volatile
    var defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
        internal set

    private val appSupervisor = SupervisorJob()

    val ioScope: CoroutineScope
        get() = CoroutineScope(appSupervisor + ioDispatcher)

    val defaultScope: CoroutineScope
        get() = CoroutineScope(appSupervisor + defaultDispatcher)

    @Volatile
    var rateLimiter: SmartThingsRateLimiter = SmartThingsRateLimiter(clock)
        internal set

    @Volatile
    var stateStore: GarageStateStore = GarageStateStore(clock)
        internal set

    fun initialize(clock: AppClock = SystemAppClock) {
        this.clock = clock
        this.rateLimiter = SmartThingsRateLimiter(clock)
        this.stateStore = GarageStateStore(clock)
    }
}
