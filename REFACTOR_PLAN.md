# Smarter Garage Refactor Plan

This plan breaks down the architectural improvements into incremental, low-risk phases. Each phase preserves existing behavior, keeps the app shippable, and is validated with `:mobile:compileDebugKotlin` and `:mobile:testDebugUnitTest`.

---

## Guiding Principles

- **Strictly zero-backend**: No hosted servers, proxies, or paid online services—all traffic goes directly from the device to `api.smartthings.com`.
- **Incremental, not big-bang**: Each phase can be merged and tested on-device independently.
- **Preserve hardened field fixes**: Retain existing pure policy modules (`GeofenceLocationPolicy`, `GeofenceRegistrationPolicy`, `AutoMonitorPolicy`, `AutoArrivalLease`, `CarBluetoothWakePolicy`, `NotificationHandoffGate`, `AssistantRequestPolicy`, `CommandExecutor`, `NetworkPolicy`) and their unit tests.
- **No release/version churn**: Validate locally with debug builds only (`:mobile:compileDebugKotlin`, `:mobile:assembleDebug`, `:mobile:testDebugUnitTest`).

---

## Phase 1: Explicit App Graph & Structured Concurrency

**Goal:** Eliminate ad-hoc `CoroutineScope(Dispatchers.IO).launch` calls and implicit static coupling so core components become injectable and testable with `TestDispatcher`.

### Tasks
1. **Create an `AppContainer` (manual DI, or Hilt if preferred)** initialized in `SGAutoApp.onCreate()`:
   - Owns a single application-level `CoroutineScope(SupervisorJob() + Dispatchers.Default)` and an injectable `Clock` interface (`nowMs()`, `elapsedRealtimeNanos()`).
   - Provides `SmartThingsApi`, `GeofencingClient`, `FusedLocationProviderClient`, and core coordinators/repositories.
2. **Replace fire-and-forget scopes** across `GarageUtility`, `GeofenceUtility`, `NotificationUtility`, and `SettingsActivity` with injected/container-owned scopes.
3. **Keep `object` wrappers as thin facades temporarily** so existing `BroadcastReceiver`s, `WorkManager` workers, and `CarAppService` (`SGService`) don't all have to change at once.

### Exit Criteria
- Zero ad-hoc `CoroutineScope(Dispatchers.IO).launch` calls outside `AppContainer` / lifecycle-bound components.
- Existing unit tests pass and new tests can inject fake `Clock` + `TestDispatcher`.

---

## Phase 2: Single Source of Truth (`GarageRepository` + DataStore)

**Goal:** Replace string-keyed `SharedPreferences` reads/writes, scattered `@Volatile` flags, and internal app broadcasts with one typed, reactive state holder.

### Tasks
1. **Define immutable state models**:
   - `GarageState(status, lastConfirmedAtMs, lastAttemptAtMs, consecutiveErrors, rateLimitedUntilMs)`
   - `GeofenceState(status: Inside/Outside/Unknown, lastTransitionNanos, lastRegisteredAtMs, radiusMeters, homeLocation)`
   - `CarSessionState(isInCarSession, connectionType)`
2. **Migrate settings/state out of `PreferenceUtility` string keys**:
   - Move non-secret preferences (`geofenceMessage`, `radius`, `homeLocation`, `last_garage_status`, etc.) to **Jetpack DataStore** with a one-time `SharedPreferencesMigration`.
   - Keep the SmartThings PAT / credentials in encrypted storage (Keystore-backed) and keep backup/restore in `SettingsActivity` compatible with existing backup JSON.
3. **Expose `StateFlow<GarageAppState>` from `GarageRepository`**:
   - Migrate `MainActivity`, `SGScreen` (Android Auto), and `NotificationUtility` to collect `StateFlow` instead of relying on `AutoUpdateRequestReceiver` / `DataRequestReceiver` internal status broadcasts.
   - Retain `BroadcastReceiver` entry points only for true OS/external triggers (`BootReceiver`, `GeofenceBroadcastReceiver`, `CarConnectionReceiver`, notification action `PendingIntent`s).

### Exit Criteria
- Single write path for garage status and geofence state.
- `MainActivity`, `SGScreen`, and phone/Auto notifications render from the same `StateFlow`.
- Existing backup/restore and geofence self-heal flows verified on device.

---

## Phase 3: Unified Polling Coordinator (`GarageMonitorCoordinator`)

**Goal:** Consolidate the overlapping polling loops and shared-state flags into one testable state machine.

### Current Pain Points
- Polling logic is split across `GarageAutoForegroundService`, `GarageUtility.ongoingGarageStatusThread`, `GarageStatusWorker`, and `GaragePulseWorker`.
- Coordination relies on mutable flags (`foregroundServicePolling`, `gStartFastLoop`, `garageUpdateRunning`, `lastMonitoringTriggerTime`).

### Tasks
1. **Extract `SmartThingsRateLimiter`** (token bucket + 429 backoff + `msUntilNextRequestSlot()`) as a standalone, unit-tested class using injected `Clock`.
2. **Create `GarageMonitorCoordinator`**:
   - Owns the single polling loop, fast/medium/slow tier transitions, 429 backoff, and consecutive-error → `UNKNOWN` threshold.
   - Accepts lifecycle leases from callers (e.g., `CarSession`, `CommandConfirmation`, `WatchUntilClosed`) so starting/stopping monitoring is reference-counted rather than flag-driven.
3. **Make Android components thin hosts**:
   - `GarageAutoForegroundService` holds foreground priority and delegates polling to `GarageMonitorCoordinator`.
   - `GarageStatusWorker` and `GaragePulseWorker` execute a single bounded refresh through `GarageRepository` / `GarageMonitorCoordinator`.
   - Remove the legacy `monitorGarageStatus(..., callOnce = false)` recursive sleep path once all callers use the coordinator.

### Exit Criteria
- Only one polling loop can ever be active at a time.
- Unit tests cover token-bucket ceiling (<= 10 req / 60s), 429 backoff recovery, and car-disconnect `watchUntilClosed` handoff.

---

## Phase 4: Package Organization (Optional / Deferred)

**Goal:** Keep manifest-registered components (`BootReceiver`, `GeofenceBroadcastReceiver`, `CarConnectionReceiver`, `GarageAutoForegroundService`, `SGService`, `GarageAppFunctionService`, `MainActivity`, `SettingsActivity`) and `WorkManager` workers (`GarageStatusWorker`, `GeofenceReconciliationWorker`, `GaragePulseWorker`, `GarageCommandWorker`, `CarConnectionCheckWorker`) in `com.lusion.sgauto` permanently so existing scheduled jobs, `AndroidManifest.xml`, R8 rules, and `PendingIntent`s never break across upgrades.

Only move pure internal helper/policy classes if navigation ever becomes an issue—skipping package moves altogether is completely safe.

---

## Phase 5: Observability & Reliability Polish

**Goal:** Keep field diagnostics fast to read while minimizing background wakeups and flash writes.

### Tasks
1. **Structured diagnostic snapshot**: Add a single "Dump App State" action in `SettingsActivity` (and on crash/error) that logs current `GarageState`, `GeofenceState`, `CarSessionState`, WorkManager job state, and token-bucket status in one compact line.
2. **Notification audit**: Ensure every notification post/dismiss goes through `NotificationUtility` reacting to `GarageRepository` state changes, eliminating duplicate `triggerNotification` calls and global rate-limit skips.
3. **End-to-end instrumentation / Robolectric tests**: Add tests for `GeofenceReconciliationWorker`, `GarageStatusWorker`, and `CarConnectionReceiver` wiring.

---

## Phase 6: Zero-Backend SmartThings Onboarding & User Trust

**Goal:** Eliminate the tedious desktop-browser PAT flow and give users clear confidence that Smarter Garage never sees their Samsung credentials or collects their data—with zero external servers.

### Tasks
1. **Guided Chrome Custom Tabs flow** (never an in-app `WebView`):
   - Show a concise 3-step checklist on the setup screen (sign in to Samsung, check only Devices Read/Execute, copy token) and launch `https://account.smartthings.com/tokens` in a **Chrome Custom Tab** so users see the real Samsung URL bar + padlock and can use saved passkeys/passwords.
   - On return to the app, provide a 1-tap **"Paste & Test Connection"** button (respecting Android 12+ clipboard privacy—only reading on explicit tap), validate the token directly against `api.smartthings.com`, and auto-populate the garage door picker.
2. **On-device Keystore encryption & masking**:
   - Store the token in Android Keystore-backed encrypted storage instead of plaintext `SharedPreferences`, mask it in Settings, and provide a 1-tap **Disconnect / Clear Token** button plus a link to revoke tokens on SmartThings.
3. **Plain-English privacy card**:
   - Display a short trust summary right on the setup screen: *"No Smarter Garage servers. Your token is encrypted on this device and sent directly to `api.smartthings.com`."*

### Exit Criteria
- First-time setup completes entirely on the phone without needing a desktop browser.
- Tokens are stored encrypted via Android Keystore and never written to logs or unencrypted backups without explicit user opt-in.

---

## Suggested Order of Execution

1. **Phase 1** (AppContainer + Clock + structured scopes) — unlocks everything else.
2. **Phase 3** (`SmartThingsRateLimiter` + `GarageMonitorCoordinator`) — highest immediate reliability & battery payoff.
3. **Phase 2** (`GarageRepository` + DataStore + `StateFlow`) — eliminates stale-cache/sync bugs.
4. **Phase 6** (Zero-Backend SmartThings Onboarding & User Trust) — biggest user-facing UX & trust win (can also be tackled early if prioritizing onboarding).
5. **Phase 4** (Package reorganization) — best done once boundaries settle.
6. **Phase 5** (Diagnostic polish & integration tests).
