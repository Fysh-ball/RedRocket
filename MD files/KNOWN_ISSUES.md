# KNOWN_ISSUES.md

## Purpose
Tracks known bugs, edge cases, and unresolved issues.

---

## CURRENT ISSUES

- Resuming unsent messages, limits:
  - A text that was being sent at the moment of the crash or reboot may arrive twice; Red Rocket cannot know whether it went out.
  - On Android 15+, if Red Rocket is not exempt from battery optimization, Android refuses the sending service after a reboot. Red Rocket still tries to send, but Android may cut it off, so a "messages NOT sent yet" notification asks the user to tap.
  - After a crash, an app update or Force Stop during an outage, Android may still hold a text handed to it before; the contact can then get it twice. A reboot clears those.
  - After Force Stop, nothing happens until the app is opened.
  - The alert's severity and "Keep Trying = OFF" are not saved: after a restart the battery reminder uses the 30-minute timing and Keep Trying is ON.
- Stop cannot take back a text Android already accepted. That can still happen without signal when Wi-Fi is connected, when the signal drops just after sending, or after 10 minutes without signal. Such a text goes out when the signal returns, and a restart before that can make it arrive twice.
- If Android accepts a text and never reports on it, Red Rocket sends it again only after 2 minutes with signal, checked at each retry (up to 5 minutes apart). With Wi-Fi calling and no signal, that second try never comes.
- Switching "Keep trying" off while a text waits for signal stops that text. The app then says "Nothing was sent".
- If a send ends without signal (for example with Stop) and another alert comes in the same outage, more than 10 minutes after the first one was held, its text goes to Android at once. A restart before the signal returns can then make it arrive twice.
- **INTERNET permission (v2.0+)**: Red Rocket now declares `android.permission.INTERNET`. This is the first version to require network access. The version check is a read-only request to `api.github.com` on app start and sends nothing about the user. Since v2.2.0 the optional alert-enrichment feature (off by default) can make a second request, sending approximate coordinates only. No SMS data, contacts, or user content is ever sent over the network. Users installing via APK sideload will see this permission listed under App Info.
- BootReceiver fires only after first user unlock (FBE): `ACTION_BOOT_COMPLETED` is not delivered until credential-protected storage is accessible. If the device reboots and the user has not unlocked it (e.g. during an event), Red Rocket is not re-initialized until they do. `LOCKED_BOOT_COMPLETED` would fire earlier but cannot access Room DB — requires directBootAware + device-protected storage migration to fix.
- Gson schema evolution: importing a backup made with an older app version silently fills missing fields with JVM defaults (false/null/0). No migration logic exists; schema additions are backwards-compatible today but are not guaranteed to be.
- sendTestMessage startup race: `isDebugModeEnabled` is loaded async via DataStore. A test send triggered within ~50–200ms of app start may route to real SMS even in debug/dev builds (correct safe-side behavior, but unexpected in testing).
- Region normalization — international roaming: `RegionSettings` detects region from the SIM card's home country. If a user travels abroad and roams on a foreign network, their SIM still reports their home country code, so stored contacts normalize correctly. However, if they insert a local foreign SIM, the detected region will switch to that country and contacts stored in local format (e.g. `0412...` for AU) will fail to normalize correctly. Workaround: store contacts in full international format (`+61412...`), or use the manual region override in Settings.
- Region normalization — dual SIM: `TelephonyManager` returns the primary (default calls/data) SIM's country. On a dual-SIM device where each SIM belongs to a different country, contacts normalized against one SIM's region may not match numbers stored in the other SIM's local format. Workaround: store contacts in full international format, or set the manual region override in Settings to match whichever SIM's contacts are stored in local format.

---

## FIXED ISSUES (pending stable confirmation)

- **[HIGH] EmergencyBroadcastReceiver.kt / EmergencyNotificationListener.kt - an alert that failed while being processed was only in the phone's system log** → also in the Dashboard's Logs as "Alert failed"
- **[MEDIUM] FalseAlarmDetector.kt - the first 140 characters of each checked message went to the phone's system log** → logs only the length
- **[HIGH] ResponseDashboard.kt - said it was monitoring for alerts while alert access was off** → shows the real state
- **[HIGH] SwipeToConfirm.kt - in right-to-left languages the send thumb moved against the finger** → always slides left to right
- **[HIGH] FirstLaunchScreen.kt - after a permission was refused twice, its button did nothing and setup was stuck** → opens the app's settings
- **[MEDIUM] TriggerInput.kt - pasting a list of alert words separated by commas kept only the last one** → all are added
- **[MEDIUM] SendDialogs.kt - the code dialog counted only the open scenario's people, though every unlocked scenario is sent** → counts everyone
- **[MEDIUM] StatusPopup.kt - offered "Dismiss" while the last texts were still going out** → waits for them
- **[MEDIUM] EmergencySendingService.kt - the notification counted failed texts as completed** → counts sent texts
- **[MEDIUM] RecipientsInput.kt - the contacts button did nothing once Android stopped asking for access** → opens the app's settings
- **[MEDIUM] SettingsDialog.kt - "Add nearby events" didn't say that it sends the location to a server** → says so
- **[MEDIUM] SettingsDialog.kt - the keyboard's Send button skipped the number check on a test text** → checked too
- **[MEDIUM] MainScreen.kt / TutorialOverlay.kt - tutorial step 4 highlighted something off screen, and cards could be cut off** → each step scrolls into view
- **[MEDIUM] SwipeToConfirm.kt / SendDialogs.kt - large text could cut off the slider label and the send code** → taller slider, and the code may wrap
- **[LOW] MainScreen.kt - replaying the tutorial from the Dashboard highlighted things that were not there** → opens the Alert System tab first
- **[LOW] ResponseDashboard.kt - two contacts with the same name looked identical** → shows their numbers
- **[LOW] ResponseDashboard.kt - Clear buttons deleted at once** → ask first
- **[LOW] TriggerInput.kt - no way back to the automatic region** → added
- **[LOW] SettingsDialog.kt / MainScreen.kt - links and file pickers crashed on phones without an app for them** → shows a message
- **[LOW] MainActivity.kt - status bar icons followed the phone's theme, not the app's** → follow the app
- **[LOW] FirstLaunchScreen.kt - checked permissions every second** → checks when the user comes back

- **[HIGH] EmergencyApp.kt / SmsResponseReceiver.kt - with two SIMs and none chosen for texts, Android can refuse texts sent in the background** → `getSmsManager()` uses the SIM chosen for data or calls; the automatic reply now uses it too
- **[HIGH] EmergencyApp.kt / BootReceiver.kt / MainActivity.kt - messages still unsent when the phone rebooted, or the app crashed or was updated, stayed unsent until the next send** → `resumeUnsent()` continues them when the phone starts, after an app update and when the app is opened. Messages more than 4 hours old are not sent, and a notification says so
- **[HIGH] SmsResponseReceiver.kt / SmsSender.kt - replies to a text that only went out after hours of retrying were ignored, because the listening window counted from the start of the send** → each delivered text restarts the window (`extendListening`)
- **[MEDIUM] MainViewModel.kt - closing the app right after Stop could leave the stopped messages saved on disk** → the clean-up runs outside the screen's lifetime
- **[HIGH] LazarusRetrySystem.kt - retrying ended after 5 failed passes (about 75 seconds of waiting), too short for a network outage** → messages are retried for 4 hours, with waits growing from 5 seconds to 5 minutes; new messages interrupt a wait
- **[HIGH] EmergencySendingService.kt - with the screen off, waits between retries could stand still until something else woke the phone** → `SendWakeLock` keeps the phone awake while sending and sets an alarm for long waits
- **[HIGH] SmsSender.kt - a text Android confirmed more than 30 seconds later was sent again by the next retry** → `MessageQueueManager.confirmLate` removes it from the retry queue
- **[HIGH] LazarusRetrySystem.kt - stopping the service during a retry left that message counted as in flight, so the queue never became idle** → it goes back into the retry queue
- **[HIGH] SmsResponseReceiver.kt - "help" sent within a minute after "safe" was ignored** → urgent replies always get through the per-contact window
- **[HIGH] ScenarioDao.kt / MainViewModel.kt - locks only ended while the app was open, and the 4 hours restarted at each launch** → the end time is stored in `unlockAt` (database version 13) and checked before every send; manual locks now stay until the user unlocks
- **[MEDIUM] SmsResponseReceiver.kt - "I don't need help" and similar replies counted as urgent** → `NEGATED_HELP`; unclear replies still count as urgent
- **[MEDIUM] FalseAlarmDetector.kt - AMBER alerts could trigger scenarios** → AMBER block restored as Step 0; AMBER keyword presets removed
- **[CRITICAL] MessageQueueManager.kt - messages already in memory were loaded again from disk when the service started, so contacts were texted twice** → rows already in memory are skipped (`knownRowIds` + `persistMutex`)
- **[CRITICAL] MessageQueueManager.kt - a message in flight when the user pressed Stop went back into the queue and sending resumed** → tasks carry a `generation`; results from before a Stop are dropped
- **[CRITICAL] AppDatabase.kt - MIGRATION_11_12 failed for anyone with a duplicated block phrase, so the database could not open** → duplicates are deleted before the unique index is created
- **[CRITICAL] SmsResponseReceiver.kt - reactions to, and quotes of, our own alert ("3 = EMERGENCY") were recorded as an urgent reply** → `parseResponseCode` ignores our own text; it also handles negations ("not in danger" = 1, "not safe" = 3) and stray digits ("need help, 2 people hurt" = 3, was 2)
- **[CRITICAL] PhoneUtils.kt - replies were not matched to contacts saved in domestic format outside US/CA/GB/AU/NZ/IN** → `DIAL_PLANS` table; domestic and +CC spellings now normalize to the same number
- **[CRITICAL] EmergencySendingService.kt - a send that arrived while the service was shutting down was lost** → `stopSelfResult(latestStartId)`
- **[CRITICAL] EmergencySendingService.kt - if Android refused the foreground start, nothing was sent and the user was not told** → a "messages NOT sent yet, tap to send" notification is shown and `send_blocked` is logged; `onTimeout` handled
- **[CRITICAL] FalseAlarmDetector.kt - phrases with й/ё/ї/Turkish ı never matched because only the alert text was normalized** → phrase lists are normalized too; step order unchanged
- **[HIGH] FalseAlarmDetector.kt - "latest" was read as "test" and could suppress a real alert** → short words match on word boundaries
- **[HIGH] MainViewModel.kt - a stale copy in the editor could overwrite the lock set by an alert; edits were lost when switching scenario, closing the app or sending** → content-only saves (`ScenarioDao.saveContent`) and `flushPendingEdit()`
- **[HIGH] MainViewModel.kt - dismissing the "Send Complete" popup wiped the queue of a second alert** → the queue is only reset when idle (`resetIfIdle`)
- **[HIGH] MainViewModel.kt - a test message could clear real messages still queued from an alert** → test send is refused while the queue is not empty
- **[HIGH] MainViewModel.kt - replaying the tutorial erased the scenario in use** → it creates a new blank scenario instead
- **[HIGH] EmergencyBroadcastReceiver.kt - `pendingResult.finish()` could run twice and crash the receiver** → one `finish()`, in `finally`
- **[HIGH] ForceSendAbuseTracker.kt - points stopped decaying while the app was open; the override could be used after the first lockout** → the partial interval is kept; `useOverride()` refuses when `lockoutCount > 1`
- **[HIGH] ResponseDashboard.kt - the same person saved as "07…" and "+44 7…" appeared as two rows, and an urgent reply showed on only one** → region-aware matching, as in the receiver
- **[MEDIUM] RecipientsInput.kt - Select All while searching silently unticked contacts chosen earlier** → only the contacts on screen are changed
- **[MEDIUM] GroupsSection.kt / ScenarioDropdown.kt - leaving multi-select with X kept the old ticks, so the next multi-select delete could remove items the user had not picked** → ticks are cleared on X
- **[MEDIUM] ManualSendGuard.kt / RecipientsInput.kt / receivers - duplicate checks ignored the region** → region-aware `normalizePhone` everywhere; the countdown is a true 5 seconds
- **[MEDIUM] EmergencyNotificationListener.kt - waiting for location enrichment could stall an alert; expanded notification text was not read** → 3s limit; `EXTRA_BIG_TEXT` is read
- **[MEDIUM] SmsSender.kt - a radio error from an earlier message was blamed on the next one** → `lastErrorType` is reset before each send
- **[MEDIUM] MainViewModel.kt - debug mode could be switched on in production, showing "messages will NOT be sent" while real SMS were sent** → debug mode is refused and ignored in production
- **[MEDIUM] MainViewModel.kt / Converters.kt - importing a backup with missing fields could crash, and imported scenarios could arrive locked** → null-safe import; locks cleared on import
- **[LOW] DebugSimulator.kt / MockSmsSender.kt / PermissionUtils.kt - the simulator could not run again after a cancel; full phone numbers in logs; the .dev app satisfied the production permission check** → `cancelChildren()`; masked numbers; exact package match
- **[LOW] app/build.gradle.kts - a fresh clone without signing variables could not build** → `storeFile` is only set when KEYSTORE_PATH exists

- **[CRITICAL] ResponseRecordDao.kt - `getLatestResponsePerRecipient` returned ALL records, not one per recipient** → query rewritten using `SELECT MAX(id) ... GROUP BY phoneNumber` subquery; response dashboard no longer shows duplicate rows for contacts who replied multiple times within the listen window
- **[CRITICAL] Converters.kt - `toRecipientList()` / `toGroupList()` returned null on null DB column** → return type changed from `List<T>?` to `List<T>`; null input now returns `emptyList()` instead of null, preventing NPE when Room maps the result to a non-null field
- **[CRITICAL] ContactSendHistoryDao.kt - read-then-write race in `recordSend()`** → replaced read-modify-write `@Transaction` with insert-then-increment pattern: `insertIfAbsent()` (`IGNORE` on conflict) followed by `incrementCount()` SQL update; concurrent calls can no longer both insert `sendCount = 1`
- **[CRITICAL] NotificationHelper.kt - `showDebugModeNotification(enabled=false)` posted a persistent "Debug Mode OFF" notification** → added `return` after `nm.cancel()` when `!enabled`; disabling debug mode now silently dismisses the notification and posts nothing new
- **[HIGH] SmsResponseReceiver.kt - `startListening()` TOCTOU race on per-contact state reset** → `!isListening()` check and state mutation are now wrapped in `synchronized(SmsResponseReceiver::class.java)`; concurrent callers can no longer both clear contact state simultaneously
- **[HIGH] SmsResponseReceiver.kt - "hurry" in EMERGENCY keyword list caused false-positive 911 replies** → removed "hurry"; common in casual text ("hurry, I'm safe!") and was triggering "Call 911" auto-replies incorrectly
- **[HIGH] UpdateChecker.kt - HTTP InputStream not closed after read** → wrapped `getInputStream()` in `.use { }` block; socket is now released immediately after the response is read
- **[HIGH] DebugSimulator.kt - `simulatorScope` never cancelled; load test coroutines outlived ViewModel** → added `cancel()` method; `MainViewModel.onCleared()` now calls `debugSimulator.cancel()`
- **[MEDIUM] EmergencySendingService.kt - null `nextTask()` caused tight CPU spin in `processQueue()`** → added `delay(50)` on the null-task path; queue-drain race no longer burns CPU between the `getDetailedStatus()` and `nextTask()` calls
- **[MEDIUM] EmergencySendingService.kt - `getSystemService()` called after `super.onDestroy()`** → notification cancel now happens before `stopForeground()` and `super.onDestroy()`
- **[LOW] ForceSendAbuseTracker.kt - `lastDecayTime` not updated in sub-second early-return path** → `lastDecayTime = now` added inside the early-return guard; clock-forward jumps after a sub-second call can no longer cause a massive one-shot decay spike
- **[LOW] ManualSendGuard.kt - `java.util.Random` used instead of Kotlin `Random`** → replaced with `kotlin.random.Random`; instance field removed (Kotlin `Random` is a singleton)

- **[HIGH] FalseAlarmDetector.kt - non-Latin scripts (CJK, Arabic, Cyrillic, Korean) destroyed by `normalize()`** → `[^a-z0-9\s]` regex replaced with NFD + strip U+0300–U+036F + NFC recompose + `[^\p{L}\p{N}\s]`; non-Latin scripts now pass through intact. All 9 phrase lists extended to 12 languages (EN/FR/ES/PT/DE/IT/NL/RU/JA/KO/ZH/AR). `isUrgentStructure()` now fires for case-free scripts (CJK/Arabic/Hebrew) in Step 7 fail-safe.
- **[HIGH] FalseAlarmDetector.kt - English-only detection for bilingual/non-English EAS alerts** → same fix as above; multilingual phrase lists now cover test/override/RED phrases in all 12 languages.

- **[CRITICAL] EmergencyPackageDetector.kt - partial runtime detection bypassed static package list** → `isEmergencyAlertPackage()` now always checks `ALL_KNOWN_PACKAGES || detectedPackages`; partial detection (e.g. one safety app found but WEA package missed) can no longer exclude a known EAS package
- **[HIGH] EmergencyNotificationListener.kt - `hadKeywordMatch` caused non-triggering notifications to appear in Alert History** → removed `hadKeywordMatch` flag entirely; non-EAS entries only logged when `triggeredCount > 0` (i.e. a scenario actually fired)
- **[HIGH] EmergencyNotificationListener.kt - `looksLikeEASContent()` missing "EMERGENCY ALERT" phrase** → added `EMERGENCY_ALERT` to content-based EAS fallback check
- **[CODE QUALITY] `reorderable:0.9.6` abandoned library** → replaced with `sh.calvin.reorderable:reorderable:2.4.0`; both `GroupsSection.kt` and `ScenarioDropdown.kt` updated to new API (`draggableHandle` + `rememberReorderableLazyListState(lazyListState)`)
- **[CODE QUALITY] `kapt` annotation processor in maintenance mode** → migrated to KSP (`2.0.21-1.0.25`); `app/build.gradle.kts` and `gradle/libs.versions.toml` updated; schema location arg moved to top-level `ksp {}` block
- **[CODE QUALITY] `onAddRecipients()` in MainViewModel - dead code** → removed; function modified deprecated flat `Scenario.recipients` field and was never called from UI (only `onAddRecipientsToGroup` is used)

- **[CRITICAL] RateLimiter.kt - race condition on `lastSendTimestamp`** → replaced plain `Long` with `AtomicLong` + CAS loop; two concurrent coroutines can no longer both pass the rate check simultaneously
- **[CRITICAL] AdaptiveSendController.kt - `@Volatile` counters not atomic** → replaced `consecutiveFailures`, `consecutiveSuccesses`, `lazarusPassCount` with `AtomicInteger`; read-modify-write ops are now atomic
- **[CRITICAL] AppDatabase.kt - `fallbackToDestructiveMigration()` data-loss bomb** → removed; `exportSchema = true`; added Room schema export location to `build.gradle.kts`
- **[CRITICAL] ForceSendAbuseTracker.kt - all state in-memory, lost on process death** → added `Context` param; `points`, `lockoutEndTime`, `lockoutCount`, `overrideUsed`, `isInExtendedSlowDecay`, `lastForceSendTime` persisted to SharedPreferences; EmergencyApp initializes with `ForceSendAbuseTracker(this)`
- **[CRITICAL] EmergencySendingService.kt - `startForeground()` not called on ACTION_STOP path** → `startForeground()` now called unconditionally before any intent-action branching (Android 12+ RemoteServiceException fix)
- **[CRITICAL] EmergencySendingService.kt - `processQueue` infinite loop on coroutine cancellation** → wrapped send block in `try/finally`; `handleFailure` called via `withContext(NonCancellable)` on cancellation path so `inFlightCount` always decrements
- **[CRITICAL] MessageQueueManager.kt - mutable `MessageTask` data race** → `MessageTask` is now fully immutable (all `var` → `val`); `handleFailure` and `requeueForLazarus` create new copies via `.copy()` inside mutex
- **[HIGH] EmergencyBroadcastReceiver.kt - orphaned `CoroutineScope` per `onReceive`** → replaced `CoroutineScope(SupervisorJob() + Dispatchers.IO).launch` with `app.appScope.launch(Dispatchers.IO)`
- **[HIGH] SmsSender.kt - SMS timeout treated as success** → `TimeoutCancellationException` now returns `false`; congested-carrier timeouts correctly enter Lazarus retry
- **[HIGH] SmsResponseReceiver.kt - no SEND_SMS permission check in `sendAutoReply()`** → `ContextCompat.checkSelfPermission` check added; skips silently if permission revoked
- **[HIGH] MainViewModel.kt - `recordForceSend()` called before captcha verification** → moved to `onManualSendConfirmed()` after `verifyCaptcha()` passes; `initiateManualSend()` now calls read-only `currentAbuseLevel()` instead; first-ever (captcha-free) send still records correctly
- **[HIGH] MainViewModel.kt - `startMonitoring()` polling loop violated AGENTS.md** → replaced `while (true) + delay(500)` with `queueManager.queueStatusFlow.collect { }`; `MessageQueueManager` now emits `QueueStatus` via `queueStatusFlow: StateFlow<QueueStatus>` on every state change
- **[MEDIUM] SmsResponseReceiver.kt - over-broad SAFE matching** → `"ok"`, `"fine"`, `"good"` now use exact message equality (`text == "ok"`) instead of substring `contains()` to prevent "sounds fine" or "ok got it" false matches
- **[MEDIUM] `normalizePhone()` duplicated in 4 places** → extracted to `util/PhoneUtils.kt`; `SmsResponseReceiver`, `MainViewModel`, and `ResponseDashboard` all delegate to the shared function; inline normalization in send flow replaced
- **[BATTERY] `EmergencySendingService.notificationJob` polled `getDetailedStatus()` every 1s** → replaced with `queueManager.queueStatusFlow.collect { }` - notification updates on state change, no polling
- **[BATTERY] `MainViewModel` notification permission check polled every 2s forever** → backs off to 60s once permission is granted
- **[SAFETY] `EmergencyNotificationListener` scope could be cancelled after Android rebind** → `serviceScope` is now a `var`; recreated in `onListenerConnected()` if the prior scope was cancelled
- **[CODE QUALITY] `SmsResponseReceiver` companion `normalizePhone` alias** → removed; call sites use `util.normalizePhone` directly
- **[CODE QUALITY] `ManualSendGuard` created `new Random()` per captcha generation** → replaced with class-level `random` instance
- **[CODE QUALITY] `DebugSimulator` scope lacked `SupervisorJob()`** → added
- **[CODE QUALITY] `Group.guide` field never read or set anywhere** → removed
- **[CODE QUALITY] `ContactSendHistoryDao.getAll()` and `getRecentSend()` never called** → removed
- **[CODE QUALITY] `grayTheme` dead code** → removed `grayTheme` parameter from `EmergencyAppTheme`, removed unreachable `GrayColorScheme` branch, cleaned `MainActivity`
- **[DOCS] ARCHITECTURE.md failure threshold said 5, code is 3** → fixed to 3
- **[DOCS] ARCHITECTURE.md SmsSender timeout said "assumed success"** → fixed to "treated as failure (Lazarus will retry)"
- **[DOCS] ARCHITECTURE.md FalseAlarmDetector missing Step 4 (RED_PHRASES)** → corrected to 8-step engine with accurate step list
- **[CRITICAL] ForceSendAbuseTracker.kt - `lastDecayTime` not persisted** → added `KEY_LAST_DECAY` constant; `lastDecayTime` now initialised from and saved to SharedPreferences so decay is accurate after process death
- **[CRITICAL] SmsResponseReceiver.kt - `listenStartTime` lost on process death** → added SharedPreferences persistence, `listenStartTimeFlow: StateFlow<Long>` companion property, and `init(context)` called from `EmergencyApp.onCreate()`; window is restored on restart if still valid
- **[CRITICAL] MainViewModel.kt - `resendToRecipients()` used `scenario.message` (blank for multi-group)** → now iterates `scenario.groups`, matches recipients to their group, uses `group.message` per group
- **[HIGH] ResponseDashboard.kt - `LaunchedEffect(Unit)` polling loop for listening state** → replaced with `SmsResponseReceiver.listenStartTimeFlow.collectAsState()` + `LaunchedEffect(listenStartTime)` ticker that only runs while a window is active
- **[HIGH] MainScreen.kt - cooldown timer ran at 4Hz with `LaunchedEffect(Unit)`** → changed to `LaunchedEffect(uiState.lastSendCompletedAt)` with `delay(1000L)`; ticker now only runs during an active cooldown
- **[HIGH] MainScreen.kt - BrowserTabBar used solid `primary` background (AGENTS.md violation)** → changed to `primary.copy(alpha = 0.15f)`; text changed from `onPrimary` to `onSurface`
- **[HIGH] SmsResponseReceiver.kt - PII (recipient name + phone) logged in production** → wrapped with `BuildConfig.DEBUG`; production log omits name and number
- **[HIGH] EmergencySendingService.kt - `SmsDeliveryReceiver.pendingSent` not cleared on destroy** → `pendingSent.clear()` added to `onDestroy()` to release stale callbacks
- **[MEDIUM] MainUiState - unstable type causing unnecessary recompositions** → added `@Stable` annotation
- **[MEDIUM] EmergencyNotificationListener.kt - no `CoroutineExceptionHandler` on scope** → added handler that logs uncaught exceptions; applied to both initial scope and scope recreated on rebind
- **[MEDIUM] RecipientsInput.kt - `contentResolver.query()` used null projection (loads all columns)** → changed to explicit `arrayOf(DISPLAY_NAME, NUMBER)` to prevent OOM on large contact lists
- **[MEDIUM] EmergencySendingService.kt - `NotificationManager` obtained via platform type, called without null check** → `updateNotification()`, `createNotificationChannel()`, and the completion notification block all changed from `manager.notify/createNotificationChannel` to `getSystemService(NotificationManager::class.java)?.notify/createNotificationChannel`; crash-safe on devices where the service is unexpectedly null
- **[MEDIUM] MainViewModel.kt - `onAddRecipientsToGroup()`, `historyDao.recordSend`, and `resendToRecipients()` used region-unaware `normalizePhone(phone)` for duplicate detection** → all three locations now call `normalizePhone(phone, RegionSettings.effectiveRegion)`; AU/NZ users whose contacts are stored as "0412345678" (local) no longer get duplicates against "+61412345678" (international)
- **[MEDIUM] EmergencyBroadcastReceiver.kt + EmergencyNotificationListener.kt - `blockPhraseDao().getAllOnce()` had no timeout, could stall indefinitely inside `goAsync()`/coroutine** → wrapped with `withTimeoutOrNull(5_000L) { } ?: emptyList()`; leaves 5s of the 10s goAsync budget for detection; on timeout, no block phrases are active (safer to potentially trigger than to silently drop the alert)
- **[CRITICAL] MainViewModel.kt - `importScenarios()` NPE: Gson bypasses Kotlin constructors, `backup.scenarios`/`backup.blockPhrases` could be null despite `emptyList()` defaults** → all downstream reads now use `backup?.scenarios.orEmpty()` and `backup?.blockPhrases.orEmpty()`; added version mismatch warning toast when backup `version > 1`
- **[CRITICAL] MainViewModel.kt - `sendTestMessage()` could inject into a live emergency queue** → added `isSending` guard; aborts with toast if an emergency send is in flight; added phone number format validation (min 7 chars, must contain a digit)
- **[CRITICAL] MainViewModel.kt - `exportScenarios()` showed success toast when `openOutputStream()` returned null (write silently failed)** → null stream now shows "Export failed: could not open file" toast and returns early
- **[CRITICAL] build.gradle.kts - `IS_PRODUCTION` only declared in product flavors; any build variant without a flavor would fail to compile** → added `buildConfigField("Boolean", "IS_PRODUCTION", "false")` to `defaultConfig` as a safe fallback
- **[HIGH] MainViewModel.kt - Toast.makeText called via `withContext(Dispatchers.Main)` from ViewModel (MVVM violation; untestable; may not surface when backgrounded)** → added `userMessage: String?` to `MainUiState` and `clearUserMessage()` to ViewModel; MainScreen shows Toast via `LaunchedEffect(uiState.userMessage)`
- **[MEDIUM] MainScreen.kt - battery optimization polling loop (5s interval, stale for up to 5s after exemption granted)** → replaced with `DisposableEffect` registering `BroadcastReceiver` for `ACTION_POWER_SAVE_MODE_CHANGED` + `LifecycleEventObserver` for `ON_RESUME`; updates immediately
- **[MEDIUM] MainViewModel.kt - `Gson()` instantiated per call in export/import (thread-safe, should be a singleton)** → added `private val gson = Gson()` instance field
- **[MEDIUM] MainViewModel.kt - `sendTestMessage()` phone validation inconsistent with send pipeline** → now uses `normalizePhone(phoneNumber.trim(), RegionSettings.effectiveRegion)` consistent with other send paths

- Detection inconsistency (some alerts not triggering) → FalseAlarmDetector fully rewritten; Hard Override fires on trusted source + EXTREME_DANGER_PHRASES regardless of keyword match
- AMBER alerts hard-blocked (2026-04-05) → hard block removed; AMBER alerts now flow through the pipeline like any other alert and can trigger scenarios with matching keywords. Users who want to suppress them can add block phrases like "amber alert" to their scenario. (Reversed 2026-12-23: blocked again.)
- Dashboard hiding bug (Logs/Alert History disappearing during listening) → removed isCurrentlyListening gate; sections always in layout
- Input system instability → message input replaced with ModalBottomSheet (keyboard-anchored); trigger keyword input replaced with ModalBottomSheet
- UI alignment drift (buttons) → trigger preset button fixed to 56dp matching recipients/upload buttons; emoji icons replaced with vector icons (Icons.Filled.Bolt); button row verticalAlignment fixed to CenterVertically
- Logs not collapsible → user-controlled collapse added to Logs section (default collapsed)
- "You're hearing another device" in Alert History → content filter added in EmergencyNotificationListener.onNotificationPosted before processNotification; skips known system audio routing notifications
- Tab highlight missing → blue rectangular highlight restored on selected tab (primary.copy(alpha=0.15f) background)
- Dashboard standby layout → wrapped in Surface card with improved spacing and contextual subtext
- Theme dropdown too small → Button height increased to 52dp
- User Manual missing → USER MANUAL section added to SettingsDialog with expandable accordion cards (Quick Start, Scenarios, Trigger Keywords, Dashboard, FAQ) and Replay Tutorial button
- First-time tutorial not skippable → Skip setup button added to WelcomePage and PermissionsPage in FirstLaunchScreen

---

## EDGE CASES

- Alerts without "test" indicator
- Multiple alerts in short time
- Messages from non-recipient contacts
- Device restrictions (background limitations)

---

## RULE

When fixing:
- Document the fix here
- Remove issue only when confirmed stable

---

## FINAL PRINCIPLE

What gets tracked gets fixed.
