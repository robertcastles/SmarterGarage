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

    @Volatile
    var ioScope: CoroutineScope = CoroutineScope(appSupervisor + ioDispatcher)
        internal set

    @Volatile
    var defaultScope: CoroutineScope = CoroutineScope(appSupervisor + defaultDispatcher)
        internal set

    @Volatile
    var rateLimiter: SmartThingsRateLimiter = SmartThingsRateLimiter(clock)
        internal set

    @Volatile
    var stateStore: GarageStateStore = GarageStateStore(clock)
        internal set

    fun initialize(
        clock: AppClock = SystemAppClock,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
    ) {
        this.clock = clock
        this.ioDispatcher = ioDispatcher
        this.defaultDispatcher = defaultDispatcher
        this.ioScope = CoroutineScope(appSupervisor + ioDispatcher)
        this.defaultScope = CoroutineScope(appSupervisor + defaultDispatcher)
        this.rateLimiter = SmartThingsRateLimiter(clock)
        this.stateStore = GarageStateStore(clock)
    }
}
