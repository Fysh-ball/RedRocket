# Red Rocket v2.02 Beta - Change Log

---

## v2.5.0 - Agree once, never locked out (2026-12-29)

The first time you open Red Rocket it shows the Disclaimer, and you tap “I agree” once. Sending by hand is never locked for hours any more, and there is no 60 second wait after a send.

The slide, the 5 second countdown, the code and the 4 hour plan lock are unchanged. Alerts text by themselves whether or not you have agreed yet.

---

## v2.4.0 - New look and logo (2026-12-29)

Red Rocket has a new look and a new logo. Setup now ends with a “Finish setup” button.

---

## v2.3.0 - One text after a restart (2026-12-26)

### Fixed
- SmsSender.kt / OutageHold.kt: a text sent without signal arrived twice when the phone restarted before the signal returned. The phone's messaging app had kept the first copy through the restart, and Red Rocket sent its own. Fix: without signal and Wi-Fi, Red Rocket keeps the text itself, so there is one copy and Stop can still cancel it.
- LazarusRetrySystem.kt: the wait between tries, up to 5 minutes, now ends when the signal returns.

### Added
- `android.permission.ACCESS_NETWORK_STATE`, to see whether Wi-Fi is connected. Android grants it without asking.

---

## v2.3.0 - Fewer boxes (2026-12-26)

Not yet tested on a phone.

### Changed
- ScreenSection.kt (was SectionCard.kt): the setup page's sections have a thin line above them instead of a card. Alert words, people and the message no longer have an outline. The group and region pickers are plain rows; the scenario picker keeps its box. Buttons are unchanged.
- SettingsDialog.kt: "Theme" and "Watch for" are one line each. "Send on test alerts" has a shorter hint; the reminder to turn on test alerts in the phone's settings shows once it is on.

### Fixed
- FalseAlarmDetector.kt: an official test that starts with "This is a scheduled test", as Alberta sent in November 2025, was treated as a real alert. Fix: it counts as a test.

---

## v2.3.0 - Failed alerts and private text (2026-12-24)

Not yet tested on a device.

### Fixed
- EmergencyBroadcastReceiver.kt / EmergencyNotificationListener.kt: an alert that failed while being processed was only in the phone's system log. Fix: the Dashboard's Logs show it as "Alert failed" with the cause.
- FalseAlarmDetector.kt: the first 140 characters of each checked message went to the phone's system log. Fix: only the length is logged.

### Added
- Robolectric, for tests only: the new tests run the real receiver, listener and database.

---

## v2.3.0 - Government tests (2026-12-23)

Not yet tested on a device.

### Added
- NotificationHelper.kt: when an official test alert arrives and no one is texted, a notification says that Red Rocket heard it and whether it is ready.

### Fixed
- EmergencyBroadcastReceiver.kt / EmergencyNotificationListener.kt: with "Send on test alerts" on, scenarios with keywords never sent, because a test names no real danger. Fix: official tests skip keywords.
- TestAlertGate.kt: a contact in two scenarios could get the same test twice when it arrived by radio and as a notification. Fix: only one of them sends.

---

## v2.3.0 - Interface (2026-12-23)

Includes the two sections below. Not yet tested on a device. Colors and theme are unchanged.

### Changed
- MainScreen.kt: the setup page reads as one sentence, with one status line on top and the send slider pinned above the tabs.
- All screens: far less text, in plain words.
- ResponseDashboard.kt: urgent replies come first and every contact has a Call button.
- SettingsDialog.kt: shorter, with new groups; "Listen for replies" uses - and + buttons.
- FirstLaunchScreen.kt / TutorialOverlay.kt: shorter; "Next" stays in view.

### Fixed
- ResponseDashboard.kt: said it was monitoring for alerts while alert access was off. Fix: shows the real state.
- SwipeToConfirm.kt: in right-to-left languages the send thumb moved against the finger. Fix: always slides left to right.
- FirstLaunchScreen.kt: after a permission was refused twice, its button did nothing and setup was stuck. Fix: opens the app's settings.
- TriggerInput.kt: pasting a list of alert words separated by commas kept only the last one. Fix: all are added.
- SendDialogs.kt: the code dialog counted only the open scenario's people, though every unlocked scenario is sent. Fix: counts everyone.
- StatusPopup.kt: offered "Dismiss" while the last texts were still going out. Fix: waits for them.
- EmergencySendingService.kt: the notification counted failed texts as completed. Fix: counts sent texts.
- RecipientsInput.kt: the contacts button did nothing once Android stopped asking for access. Fix: opens the app's settings.
- SettingsDialog.kt: "Add nearby events" didn't say that it sends the location to a server. Fix: says so.
- SettingsDialog.kt: the keyboard's Send button skipped the number check on a test text. Fix: checked too.
- MainScreen.kt / TutorialOverlay.kt: tutorial step 4 highlighted something off screen, and cards could be cut off. Fix: each step scrolls into view.
- ResponseDashboard.kt: Clear buttons deleted at once. Fix: ask first.
- TriggerInput.kt: no way back to the automatic region. Fix: added.
- SettingsDialog.kt / MainScreen.kt: links and file pickers crashed on phones without an app for them. Fix: shows a message.
- MainActivity.kt: status bar icons followed the phone's theme, not the app's. Fix: follow the app.
- FirstLaunchScreen.kt: checked permissions every second. Fix: checks when the user comes back.
- SwipeToConfirm.kt / SendDialogs.kt: large text could cut off the slider label and the send code. Fix: more room.
- MainScreen.kt: replaying the tutorial from the Dashboard highlighted things that were not there. Fix: opens the Alert System tab first.
- ResponseDashboard.kt: two contacts with the same name looked identical. Fix: shows their numbers.
- ReadinessDialog.kt: the AutoStart advice for some phone brands is shown here now.

---

## Unreleased - Behaviour changes after the audit (2026-12-23)

Not yet tested on a device.

### Changed
- LazarusRetrySystem.kt: retrying ended after 5 failed passes (about 75 seconds of waiting), too short for a network outage. Fix: messages are retried for 4 hours, with waits growing from 5 seconds to 5 minutes; new messages interrupt a wait.
- EmergencySendingService.kt: with the screen off, waits between retries could stand still until something else woke the phone. Fix: `SendWakeLock` keeps the phone awake while sending and sets an alarm for long waits.
- SmsSender.kt: a text Android confirmed more than 30 seconds later was sent again by the next retry. Fix: `MessageQueueManager.confirmLate` removes it from the retry queue.
- LazarusRetrySystem.kt: stopping the service during a retry left that message counted as in flight, so the queue never became idle. Fix: it goes back into the retry queue.
- SmsResponseReceiver.kt: "help" sent within a minute after "safe" was ignored. Fix: urgent replies always get through the per-contact window.
- ScenarioDao.kt / MainViewModel.kt: locks only ended while the app was open, and the 4 hours restarted at each launch. Fix: the end time is stored in `unlockAt` (database version 13) and checked before every send; manual locks now stay until the user unlocks.
- SmsResponseReceiver.kt: "I don't need help" and similar replies counted as urgent. Fix: `NEGATED_HELP`; unclear replies still count as urgent.
- FalseAlarmDetector.kt: AMBER alerts could trigger scenarios. Fix: AMBER block restored as Step 0; AMBER keyword presets removed.
- EmergencyApp.kt / BootReceiver.kt / MainActivity.kt: messages still unsent when the phone rebooted, or the app crashed or was updated, stayed unsent until the next send. Fix: `resumeUnsent()` continues them when the phone starts, after an app update and when the app is opened. Messages more than 4 hours old are not sent, and a notification says so.
- SmsResponseReceiver.kt / SmsSender.kt: replies to a text that only went out after hours of retrying were ignored, because the listening window counted from the start of the send. Fix: each delivered text restarts the window (`extendListening`).
- MainViewModel.kt: closing the app right after Stop could leave the stopped messages saved on disk. Fix: the clean-up runs outside the screen's lifetime.
- EmergencyApp.kt / SmsResponseReceiver.kt: on phones with two SIMs and none chosen for texts, Android can refuse texts sent in the background. Fix: `getSmsManager()` uses the SIM chosen for data or calls; the automatic reply uses it too.

### Added
- Setting "Send on Test Alerts" (off by default): official test alerts text the contacts for real, marked TEST ONLY, without locking the scenario.
- Battery reminder while messages are being retried: after 1 minute for life-threatening alerts, after 30 minutes otherwise.
- "Hide" on the sending popup while retrying, since retries can now last hours.
- Lock card shows when an automatic lock ends.
- Readiness check: a button next to the "Alert System" title shows "Ready" or how many things to fix. It opens a screen that checks alert access, SMS permission, SIM, contacts and messages, locks, battery exemption, Android's limits on unused apps, and notifications, with a button to fix each where the app can open the right page.

---

## Unreleased - Second full audit (2026-12-23)

Fixes only, no new features. Not yet tested on a device. Unit tests added for the queue, reply parsing, phone matching, false alarm detection and abuse tracking.

### CRITICAL
- MessageQueueManager.kt: messages already in memory were loaded again from disk when the service started, so contacts were texted twice. Fix: rows already in memory are skipped (`knownRowIds` + `persistMutex`).
- MessageQueueManager.kt: a message in flight when the user pressed Stop went back into the queue and sending resumed. Fix: tasks carry a `generation`; results from before a Stop are dropped.
- AppDatabase.kt: MIGRATION_11_12 failed for anyone with a duplicated block phrase, so the database could not open. Fix: duplicates are deleted before the unique index is created.
- SmsResponseReceiver.kt: reactions to, and quotes of, our own alert ("3 = EMERGENCY") were recorded as an urgent reply. Fix: `parseResponseCode` ignores our own text; it also handles negations ("not in danger" = 1, "not safe" = 3) and stray digits ("need help, 2 people hurt" = 3, was 2).
- PhoneUtils.kt: replies were not matched to contacts saved in domestic format outside US/CA/GB/AU/NZ/IN. Fix: `DIAL_PLANS` table; domestic and +CC spellings now normalize to the same number.
- EmergencySendingService.kt: a send that arrived while the service was shutting down was lost. Fix: `stopSelfResult(latestStartId)`.
- EmergencySendingService.kt: if Android refused the foreground start, nothing was sent and the user was not told. Fix: a "messages NOT sent yet, tap to send" notification is shown and `send_blocked` is logged; `onTimeout` handled.
- FalseAlarmDetector.kt: phrases with й/ё/ї/Turkish ı never matched because only the alert text was normalized. Fix: phrase lists are normalized too; step order unchanged.

### HIGH
- FalseAlarmDetector.kt: "latest" was read as "test" and could suppress a real alert. Fix: short words match on word boundaries.
- MainViewModel.kt: a stale copy in the editor could overwrite the lock set by an alert; edits were lost when switching scenario, closing the app or sending. Fix: content-only saves (`ScenarioDao.saveContent`) and `flushPendingEdit()`.
- MainViewModel.kt: dismissing the "Send Complete" popup wiped the queue of a second alert. Fix: the queue is only reset when idle (`resetIfIdle`).
- MainViewModel.kt: a test message could clear real messages still queued from an alert. Fix: test send is refused while the queue is not empty.
- MainViewModel.kt: replaying the tutorial erased the scenario in use. Fix: it creates a new blank scenario instead.
- EmergencyBroadcastReceiver.kt: `pendingResult.finish()` could run twice and crash the receiver. Fix: one `finish()`, in `finally`.
- ForceSendAbuseTracker.kt: points stopped decaying while the app was open; the override could be used after the first lockout. Fix: the partial interval is kept; `useOverride()` refuses when `lockoutCount > 1`.
- ResponseDashboard.kt: the same person saved as "07…" and "+44 7…" appeared as two rows, and an urgent reply showed on only one. Fix: region-aware matching, as in the receiver.

### MEDIUM
- RecipientsInput.kt: Select All while searching silently unticked contacts chosen earlier. Fix: only the contacts on screen are changed.
- GroupsSection.kt / ScenarioDropdown.kt: leaving multi-select with X kept the old ticks, so the next multi-select delete could remove items the user had not picked. Fix: ticks are cleared on X.
- ManualSendGuard.kt / RecipientsInput.kt / receivers: duplicate checks ignored the region. Fix: region-aware `normalizePhone` everywhere; the countdown is a true 5 seconds.
- EmergencyNotificationListener.kt: waiting for location enrichment could stall an alert; expanded notification text was not read. Fix: 3s limit; `EXTRA_BIG_TEXT` is read.
- SmsSender.kt: a radio error from an earlier message was blamed on the next one. Fix: `lastErrorType` is reset before each send.
- MainViewModel.kt: debug mode could be switched on in production, showing "messages will NOT be sent" while real SMS were sent. Fix: debug mode is refused and ignored in production.
- MainViewModel.kt / Converters.kt: importing a backup with missing fields could crash, and imported scenarios could arrive locked. Fix: null-safe import; locks cleared on import.

### LOW
- DebugSimulator.kt / MockSmsSender.kt / PermissionUtils.kt: the simulator could not run again after a cancel; full phone numbers in logs; the .dev app satisfied the production permission check. Fix: `cancelChildren()`; masked numbers; exact package match.
- app/build.gradle.kts: a fresh clone without signing variables could not build. Fix: `storeFile` is only set when KEYSTORE_PATH exists.

---

## v2.1.0 - Deep Audit: 46 reliability and safety fixes (2026-04-13)

Full codebase audit covering SMS delivery, scenario matching, contact management, cell broadcast handling, response listening, data persistence, permissions, race conditions, and logging privacy. Every finding fixed without skipping any.

### CRITICAL fixes (silent message loss / duplicate sends)

#### LazarusRetrySystem.kt - bounded retry with circuit breaker
- Lazarus retry loop was unbounded: when keepTrying=ON, it retried every 5 seconds forever with no cap. If the device permanently could not send (SIM removed, airplane mode), this drained battery indefinitely.
- Added: max 50 passes, 5-pass zero-progress circuit breaker, exponential backoff (5s/10s/20s/40s/60s cap). On circuit breaker trigger, remaining messages move to the failed queue.
- When keepTrying=OFF, Lazarus now moves remaining retries to failedQueue on exit, preventing the service loop from re-entering Lazarus in an infinite cycle.

#### MessageQueueManager.kt + PendingMessage - durable queue persistence
- Both primaryQueue and retryQueue were in-memory LinkedLists. If the process was killed mid-send (OOM, system reclaim), all unsent messages were permanently lost.
- New Room entity `PendingMessage` persists every queued message to disk. On service restart, `restoreFromDisk()` recovers pending/retry messages. Successful sends delete the record; failures update status.
- DB schema v10 to v11 (MIGRATION_10_11).

#### ManualSendGuard.kt - lock before enqueue
- Manual send enqueued messages first, then locked scenarios in the ViewModel callback. A concurrent auto-trigger during this window could enqueue the same messages again, causing every recipient to receive duplicate SMS.
- ManualSendGuard now accepts ScenarioDao and calls lockIfUnlocked() BEFORE enqueuing. Only successfully locked scenarios get their messages queued.

### HIGH fixes (delivery reliability, validation, privacy)

#### SmsSender.kt - multipart SMS per-part tracking
- Only part 1 of multipart messages had a sent callback. Parts 2+ failures were invisible. Now every part has its own PendingIntent; success requires ALL parts to report RESULT_OK.
- DeliveryIntents now registered alongside SentIntents for delivery confirmation logging.
- SMS_SENT timeout increased from 10s to 30s to handle congested networks during mass-alert events.

#### EmergencyApp.kt - fresh SmsManager per send
- SmsManager was cached once at startup and never refreshed. SIM hot-swap or default SIM changes left a stale reference. Now obtained fresh per send via a lambda provider.

#### SmsDeliveryReceiver.kt + AdaptiveSendController.kt - radio error fast-fail
- RESULT_ERROR_RADIO_OFF and RESULT_ERROR_NO_SERVICE were treated the same as other errors, causing each queued message to time out individually. Now these errors immediately force SEQUENTIAL mode for fast Lazarus transition.

#### EmergencyBroadcastReceiver.kt + EmergencyNotificationListener.kt - accent normalization
- Keyword matching used .lowercase() on content but FalseAlarmDetector.normalize() on keywords, stripping accents from one side but not the other. Non-ASCII keywords (French, German, Spanish) could fail to match. Both paths now use normalize().

#### PhoneUtils.kt - international number preservation
- The default normalizePhone() takeLast(10) silently corrupted UK (+44), German (+49), French (+33) and other non-NANP numbers. Added GB handling, explicit US/CA NANP rules, and international prefix preservation for numbers starting with +.

#### MessageQueueManager.kt + RecipientsInput.kt - contact validation
- Contacts imported from the phone address book were never validated with isValid(). Short codes, extensions, or malformed numbers could enter scenarios and waste retry capacity during real emergencies. Now validated at import and filtered at enqueue time.

#### EmergencyBroadcastReceiver.kt - PastAlert logged first, tighter timeouts
- PastAlert was inserted after scenario and block phrase loading. If those timed out, the broadcast was silently dropped with no record. PastAlert is now the first operation. DB timeouts reduced from 5s+3s+5s=13s to 3s+1s+3s=7s, safely within goAsync() 10s window.

#### Converters.kt - serialization failure no longer erases contacts
- TypeConverter returned null on Gson serialization failure. Room stored NULL, which deserialized as emptyList(), silently erasing all contacts from a scenario. Now lets exceptions propagate so the write fails visibly.

#### All trigger paths - SEND_SMS checked before enqueuing
- If SEND_SMS permission was revoked after setup, the entire pipeline ran (scenarios locked, services started) but every message failed silently. Now all three entry points (broadcast receiver, notification listener, manual send) check permission before locking or enqueuing.

#### MessageQueueManager.kt + SmsSender.kt + LazarusRetrySystem.kt - phone masking
- Phone numbers were logged in plaintext in release builds across multiple files. Added maskPhone() utility; all release logs now show masked numbers (e.g., "+1****67").

### MEDIUM fixes

#### SmsSender.kt - empty message reports failure to adaptive controller
#### EmergencyNotificationListener.kt - block phrases checked for no-keyword scenarios
#### FalseAlarmDetector.kt - word-boundary keyword matching
- "fire" no longer matches "fireplace" or "firefox". Keywords now use word-boundary regex instead of substring contains().

#### EmergencyBroadcastReceiver.kt + EmergencyNotificationListener.kt - cross-scenario phone dedup
- Same contact in multiple matching scenarios received duplicate SMS. Now deduplicates by normalized phone number across all scenarios in a single trigger event.

#### MainViewModel.kt - scenario auto-unlock after 4 hours
- Locked scenarios never auto-reset, requiring manual unlock. A second emergency while the user forgot to unlock was silently ignored. Now auto-unlocks after 4 hours.

#### FalseAlarmDetector.kt - minimum content length check
- Empty or near-empty broadcast bodies on HIGH sensitivity scored enough to trigger. Now requires at least 10 characters.

#### RecipientsInput.kt - contact picker normalization
- Deduplication used raw string comparison. Now uses normalizePhone(). Also strips all non-digit/non-plus characters (was only spaces/hyphens).

#### EmergencyBroadcastReceiver.kt + EmergencyNotificationListener.kt - WakeLocks
- Neither trigger path acquired a WakeLock. CPU could sleep during DB operations in Doze mode. Both now acquire PARTIAL_WAKE_LOCK with 30s auto-release.

#### SmsResponseReceiver.kt - negation-aware response parsing
- "I'm unhurt", "No danger", "Not urgent" were falsely classified as EMERGENCY (code 3), sending inappropriate "Call 911" auto-replies. Added negation detection for "hurt", "danger", "urgent".
- "I'm safe, will update you later" was classified as "Wants Updates" instead of "Safe". Safe indicators now checked before Update indicators.
- Multiple-scenario contacts no longer get duplicate response notifications.

#### SmsResponseReceiver.kt - auto-reply retry
- The URGENT auto-reply ("Call 911...") was fire-and-forget with no retry. Now retries once on failure.

#### AppDatabase.kt - WAL journal mode
- Enabled WRITE_AHEAD_LOGGING for better corruption resilience on power loss.

#### MainViewModel.kt - atomic backup write
- Auto-backup used direct writeText(). Process kill mid-write left a corrupt file. Now writes to .backup.tmp then atomically renames.

#### EmergencyNotificationListener.kt - onListenerDisconnected()
- Notification listener disconnection was silently ignored. Now cancels scope and logs the event.

#### BroadcastDeduplicator.kt (new) - 30-second dedup window
- Rapid duplicate broadcasts (carrier retransmissions) and cross-path duplicates (same alert via cell broadcast + notification) both processed independently. New shared deduplicator with 30s window prevents double-processing.

#### EmergencyBroadcastReceiver.kt - no-scenario notification
- If a broadcast arrived before any scenarios were configured, it was silently logged to PastAlert with no user notification. Now posts a notification: "Emergency broadcast received - no scenarios configured."

### LOW fixes

#### MainViewModel.kt - bounded import read
- Import read entire file into memory before checking 5MB limit. A very large file caused OOM. Now reads with a streaming bounded buffer.

#### AppDatabase.kt - MIGRATION_8_9 only catches duplicate column errors
- Was catching all exceptions; now only catches SQLException with "duplicate column" message.

#### ForceSendAbuseTracker.kt - commit() for lockout persistence
- Used apply() (async); lockout state could be lost on process kill. Changed to commit().

#### AndroidManifest.xml - removed unused permission declarations
- READ_SMS and READ_PHONE_STATE were declared but never requested at runtime. Removed.

#### SmsResponseReceiver.kt - POST_NOTIFICATIONS check
- Response notifications posted without checking POST_NOTIFICATIONS permission on Android 13+. Now checks before posting.

#### proguard-rules.pro - strip debug/verbose logs in release
- Added -assumenosideeffects to strip Log.d() and Log.v() from release builds.

#### EmergencyBroadcastReceiver.kt, SmsResponseReceiver.kt, EmergencyNotificationListener.kt - PII gating
- Cell broadcast body, SMS response body, and notification content were logged in release builds. Now gated behind BuildConfig.DEBUG.

### MessageInput.kt - 31-part SMS limit
- File picker and message editor limit increased from 1600 chars to 4683 chars (31-part SMS). Read buffer increased from 8KB to 16KB.

---

## v2.0.10 - Hotfix: Global Keyword Detection toggle not respected

### service/EmergencyNotificationListener.kt - gate content matching on wideSpreadEnabled
- `looksLikeEASContent()` ran on every notification regardless of the Global Keyword Detection toggle state. When the toggle was OFF, any app notification containing FCC-mandated phrases like "EMERGENCY ALERT" or "CIVIL EMERGENCY" would still be processed through the full trigger pipeline, potentially sending SMS alerts from non-WEA sources the user did not opt into.
- Content-based matching now only activates when `wideSpreadEnabled` is true. Known WEA system packages (the static emergency alert package list) are always processed regardless of the toggle.

---

## Session: 2026-04-08 (v2.0.9 — Exhaustive audit: crashes, reliability, accessibility, branding)

### AndroidManifest.xml — `<queries>` block added for OEM cell broadcast detection
- Android 11+ package visibility rules silently returned empty results from `PackageManager.queryBroadcastReceivers()` without either `QUERY_ALL_PACKAGES` or a `<queries>` declaration. This defeated Layer 2 of `EmergencyPackageDetector` on every Android 11+ device — runtime OEM detection found nothing. Added a `<queries>` block declaring the five cell broadcast intent actions (`SMS_CB_RECEIVED`, `SMS_EMERGENCY_CB_RECEIVED`, `CMAS_RECEIVED`, `ETWS_RECEIVED`, `android.cellbroadcast.action.SMS_CB_RECEIVED`) so receiver queries now return real results without requiring the broad `QUERY_ALL_PACKAGES` permission.

### AndroidManifest.xml + service/BootReceiver.kt — BootReceiver now exported + OEM quickboot actions
- `BootReceiver` was declared `exported="false"`. On stock Android this is fine, but MIUI/HyperOS has been observed to silently drop `BOOT_COMPLETED` delivery to non-exported receivers. Changed to `exported="true"` (the intent is still protected by the system's signature-level broadcast permission) and added the Huawei and HTC quickboot actions (`com.huawei.intent.action.QUICKBOOT_POWERON`, `com.htc.intent.action.QUICKBOOT_POWERON`) so fast-boot devices also trigger early app init.

### ui/ScenarioDropdown.kt — rename dialog NPE crash
- The confirm-button lambda used `onRenameScenario(renamingScenarioId!!, newName)`. The outer `if (renamingScenarioId != null)` was a snapshot-time check — the value could be cleared by a concurrent recomposition before the user tapped Rename, causing a NullPointerException. Captured the id into a `val capturedRenamingId` outside the lambda so the confirm path can never see a null.

### ui/RecipientsInput.kt — contact picker crash on OEM ROMs
- `cursor.getColumnIndex()` returns -1 when the column is missing (observed on some Samsung/Xiaomi contact providers). `cursor.getString(-1)` throws `IllegalArgumentException`, crashing the entire contact picker. Added index guards (`if (nameIndex >= 0 && numberIndex >= 0)`) and null-safety on the results so the picker skips malformed rows and still loads everything else.

### ui/RecipientsInput.kt — duplicate recipient in different phone formats
- Duplicate-check was `recipients.none { it.phoneNumber == number }` using raw string equality. A user entering the same number as `5551234567` and then `+15551234567` would add both as separate recipients — causing the same person to receive duplicate emergency SMS during a real event. Now both sides of the comparison run through `normalizePhone(number, effectiveRegion)` so canonicalized forms match.

### ui/RecipientsInput.kt — `+` admitted anywhere after a leading one
- The comma-commit filter used `raw.filter { it.isDigit() || (it == '+' && raw.indexOf(it) == 0) }`. `indexOf` always returns the first occurrence, so a string like `+123+456` passed all three `+` character checks as "at index 0". Replaced with `forEachIndexed` so only position 0 can contain `+`.

### ui/PermissionHandler.kt — dead stub composable deleted
- `PermissionHandler()` was a composable with private `showRationale` state that nothing ever set to `true`. It emitted nothing and responded to nothing. `MainActivity` called it once on the post-setup path, doing nothing. Either retired code or a silent regression. Deleted the file; removed the call from `MainActivity`.

### utils/RateLimiter.kt — CAS spin loop starved IO dispatcher
- The rate-limit wait loop busy-spun on CAS failure with no `yield()`. In MULTI_THREADED mode with many concurrent coroutines, losers would burn Dispatchers.IO threads at full speed, starving other critical I/O work (DB writes, logs). Added `kotlinx.coroutines.yield()` on CAS failure so losing coroutines cooperate with the dispatcher.

### service/EmergencyNotificationListener.kt — orphaned PastAlert row on scenario load timeout
- `insertAlertAndGetId()` ran unconditionally at line 141, then `getAllScenariosOnce()` ran with a 5-second timeout. On timeout, the function returned without ever calling `updateScenariosTriggered()`, leaving a ghost `PastAlert` row in Alert History with `scenariosTriggered = ""`. Now back-filled with `[scenario load timed out]` on the timeout path so the row is at minimum labelled.

### util/UpdateChecker.kt — IOException on non-2xx HTTP responses
- `HttpURLConnection.inputStream` throws `IOException` on any non-2xx response (403 rate limit, 404 missing tag, 5xx server error). Both `checkForUpdate()` and `fetchReleaseNotes()` read `inputStream` without first checking `responseCode`, so every error was swallowed as a generic IOException with no actionable diagnostic. Added an explicit `responseCode !in 200..299` check before reading, logging the real status code so GitHub rate limits become diagnosable.

### utils/DebugSimulator.kt — load test starts in contaminated state
- `runLoadTest()` called `queueManager.clearQueue()` and `clearStats()` but did not reset `adaptiveController` or `rateLimiter`. A prior emergency send could leave the controller in SEQUENTIAL/LAZARUS mode or the rate limiter with a recent timestamp, producing meaningless throughput numbers for the developer. Now resets both before enqueueing the test recipients.

### utils/MockSmsSender.kt — documented caller failure contract
- Retry exhaustion returns `false` without calling any queue manager method. This is correct (caller `EmergencySendingService.processQueue` handles the failure via `handleFailure()`) but was undocumented, leaving the contract implicit. Added a block comment making the parity with production `SmsSender` explicit.

### ui/ResponseDashboard.kt — `isCurrentlyListening` stale local mirror
- A separate `var isCurrentlyListening` was updated inside a 1-second ticker coroutine. Between ticks, any recomposition that read this var could see a value contradicting the live `listenStartTimeFlow` StateFlow. Derived `isCurrentlyListening` directly from the StateFlow so it can never contradict the source of truth.

### ui/ResponseDashboard.kt — unbounded `forEach` inside single LazyColumn item
- The "Waiting for reply" section rendered `noResponseRecipients.forEach { Row(...) }` inside a single `LazyColumn item { }`. This defeated virtualization — a 100-recipient scenario measured 100 Rows on every recomposition. Capped visible rows at 20 with a "+ N more" indicator, eliminating the synchronous measure pass.

### ui/MessageInput.kt — unbounded file read OOM risk
- The upload button used `inputStream.bufferedReader().use { it.readText() }` which reads the entire file into memory before `take(1600)` discards the rest. A user selecting a 50 MB log file would OOM the app. Bounded the read at the stream level to 8 KB using `Reader.read(CharArray, 0, 8192)` so huge files are safely truncated at source.

### ui/SwipeToConfirm.kt — thumb could escape track on first frame
- The drag clamp used `coerceIn(0f, if (maxOffset > 0f) maxOffset else 10000f)`. On the very first frame before `onGloballyPositioned` had fired, `maxOffset` was 0 and the upper bound became 10000 pixels, allowing the thumb to fly off-screen. Changed the fallback to `0f` so the thumb stays put until the layout is measured.

### util/RegionSettings.kt — non-atomic setUserRegion
- `setUserRegion()` wrote the `@Volatile userRegion` field and `_userRegionFlow.value` in two separate non-atomic operations. Concurrent callers could briefly leave the field and the StateFlow inconsistent, making `effectiveRegion` and `userRegionFlow` diverge. Wrapped both writes in `synchronized(RegionSettings::class.java)` to match the `init()` pattern.

### utils/AppLogger.kt — caller scope drop risk
- `log()` accepted a `CoroutineScope` parameter and launched inside it. Current call sites all pass `app.appScope` (application-lifetime), but a future caller using a short-lived scope would silently drop log writes mid-insert. Added an internal `loggerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)` that owns all launches. The scope parameter is retained for backwards compatibility but no longer determines the launch lifetime.

### util/EmergencyPackageDetector.kt — MATCH_ALL flag SecurityException + duplicate package
- `PackageManager.MATCH_ALL` is documented as requiring special privileges and has been observed to throw `SecurityException` on hardened ROMs. Switched to flags=0 (the `<queries>` block already grants visibility on API 30+). Also split the generic `catch (Exception)` into a distinct `catch (SecurityException)` so ROM restrictions are diagnosable in logcat. Removed `com.oplus.cellbroadcastreceiver` duplicate entry (present in both `ONEPLUS_PACKAGES` and `REALME_PACKAGES`).

### ui/SendDialogs.kt — AbuseLockoutDialog countdown double-driven
- `var secsLeft by remember(secondsRemaining) { ... }` AND `LaunchedEffect(secondsRemaining)` both used `secondsRemaining` as the key. A parent that passed a live-ticking value would hard-reset `secsLeft` on every tick while the effect also restarted the loop, causing the countdown to stutter or jump backward. Removed the `remember(secondsRemaining)` key dependency so the LaunchedEffect is the single source of truth.

### ui/LogsDialog.kt — Main-thread join on unbounded log list
- "Copy logs" ran `logs.joinToString` synchronously on the Main thread. For hundreds of entries this caused a visible frame drop on the click. Moved the join to `withContext(Dispatchers.Default)` via a `rememberCoroutineScope()`.

### ui/PastAlertsDialog.kt — LazyColumn items missing stable key
- `items(alerts)` had no `key` lambda. When alerts were cleared, Compose remapped items by position, losing the `expanded` state on each `PastAlertCard`. Added `key = { it.id }` so expanded state is stable across list changes.

### ui/SettingsDialog.kt — nested `it` lambda shadow + test-send validation
- `simCount.onValueChange = { simCount = it.copy(text = it.text.filter { it.isDigit() }) }` had three nested `it` parameters shadowing each other (outer `it` is TextFieldValue, innermost `it` is Char). Compiled correctly but was a maintenance trap. Renamed the outer parameter to `newValue` and the Char to `c`. Also added digit-count validation to the test-send dialog: Send button is now only enabled when the phone number has 7–15 digits, matching `RecipientsInput`'s minimum.

### ui/FirstLaunchScreen.kt — Main-thread polling + back-button trap
- The 1-second polling loop called `PermissionUtils.isNotificationServiceEnabled()` and `powerManager.isIgnoringBatteryOptimizations()` on the Main dispatcher. Both are synchronous system-settings reads and can block briefly under memory pressure. Wrapped in `withContext(Dispatchers.IO)`. Also replaced `BackHandler {}` (which silently trapped the user on the first-launch screen) with `BackHandler(enabled = currentPage > 0) { scrollToPage(currentPage - 1) }` so back navigates to the previous page and exits to launcher on page 0.

### util/PhoneUtils.kt + util/SmsUtils.kt — known-limitation documentation
- Added inline documentation for the AU landline subscriber-length limitation (hardcoded to 9, correct for mobiles but wrong for the 8-digit landline format) and the ZWJ emoji code-unit vs grapheme-cluster mismatch in SMS character counting.

### queue/AdaptiveSendController.kt — documented non-atomic reportResult
- `reportResult()` reads `_currentState.value`, checks, and writes in a non-atomic sequence. Two concurrent failure reports could both observe MULTI_THREADED and both transition to SEQUENTIAL, double-resetting counters. Added a doc block noting this is accepted because transitions are idempotent — the second call is a no-op semantically.

### ui/MessageInput.kt — Cancel button behaviour inconsistency
- The "Cancel" TextButton called `onDismiss` directly, discarding edits, while the sheet's own `onDismissRequest` called `saveAndDismiss()`. Users swiping down saved; users tapping Cancel lost their edits. Renamed to "Close" and routed to `saveAndDismiss()` so both paths are consistent.

### ui/MainScreen.kt + ui/ResponseDashboard.kt — seizure-risk pulse animations slowed
- Three infinite pulse animations were running at 400–600ms tweens (1.25 Hz to 0.83 Hz) with wide alpha ranges. While below the 3 Hz photosensitive epilepsy threshold, a user with photosensitivity flagged the flashing as uncomfortable. Slowed all three: debug mode banner (600ms → 2200ms, alpha 0.82–1.0 → 0.90–1.0), urgent pulse (600ms → 1800ms, alpha 0.5 → 0.75), and status pulse (400/800ms → 1400/1800ms, alpha 0.4 → 0.60). All now well below 0.5 Hz with narrower contrast ranges.

### res + ui/MainActivity.kt — splash screen (Android 12+) added
- No splash screen was configured. On cold start, the system fell back to a default window background while the Compose layout inflated. Added `androidx.core:core-splashscreen:1.0.1`, `Theme.SplashScreen` parent theme, `installSplashScreen()` in `MainActivity.onCreate`, and `splash_logo.xml` (an inset drawable wrapping `red_rocket_logo.png` at 52dp inset for Android 12's 288dp splash canvas). Cold start now shows the Red Rocket logo on the red brand background.

### res/mipmap/ + res/drawable/ — adaptive launcher icon rework to match in-app logo
- The launcher icon used `ic_launcher_foreground.png` (a red splash circle with rocket) on a solid `#E53935` background — producing a washed-out red-on-red composition when masked. The in-app welcome logo used a completely different image (`red_rocket_logo.png`, a solid red square with rocket and "Red Rocket" text), so what the user saw on the launcher didn't match what they saw inside the app. Reworked the adaptive icon: new `drawable/ic_launcher_foreground_new.xml` (inset drawable wrapping `red_rocket_logo.png` at 16dp inset for the 108dp adaptive canvas) referenced from both `mipmap-anydpi-v26/` and `mipmap-anydpi/` adaptive icon XMLs. Background restored to `#E53935` so the mask bleeds seamlessly into the logo's own red square. Launcher icon, splash screen, and in-app welcome logo are now the same image.

### ui/MainViewModel.kt — sendTestMessage / clearQueue race with service teardown
- `sendTestMessage()` only checked `isSending` before calling `queueManager.clearQueue()`. But `dismissSuccessPopup()` sets `isSending = false` before `EmergencySendingService.stopService()` completes, leaving a window where `isSending == false` while the service's `processQueue()` coroutine is still active. A test send fired in that window would atomically destroy the in-flight task list mid-send. Added an explicit `EmergencySendingService.stopService(app)` call before `clearQueue()` so the service is torn down regardless of `isSending` state.

### ui/MainViewModel.kt — onAddScenario currentScenario divergence
- After inserting a new scenario, the `getAllScenarios()` Flow collector in `init` emits on a different coroutine and updates `currentScenario` using `cachedLastScenarioId`, which still points to the OLD scenario. The newly-created scenario was selected inside `onAddScenario()`, but the Flow collector could race and overwrite it with the first scenario. Set `cachedLastScenarioId = newScenario.id` BEFORE the insert so the collector picks up the correct scenario when it emits.

### service/SmsResponseReceiver.kt — isListening() check not atomic with processing
- `onReceive()` called `isListening()` once at the top, then launched a coroutine via `goAsync()`. `stopListening()` could fire on a concurrent Binder thread in between, allowing one spurious response record to be written after the user manually stopped listening. Added a second `isListening()` check at the top of the coroutine body so stop-between-check-and-launch is caught.

### queue/MessageQueueManager.kt — nextTask TOCTOU drained retry queue
- `nextTask()` polled `primaryQueue.poll() ?: retryQueue.poll()` as a fallback. The `EmergencySendingService` only called it when `primarySize > 0`, but between the status snapshot and the poll, primary could drain to zero and `nextTask()` would fall through to the retry queue — processing a retry task outside `LazarusRetrySystem`, bypassing the 5-second inter-pass delay and "Keep Trying" check. Removed the retry queue fallback; `nextTask()` now only polls primary.

### ui/MainScreen.kt — collectAsState called in argument position
- Three `collectAsState()` calls were nested inside another composable's argument list instead of being hoisted to the top of `MainScreen`. This created new StateFlow subscriptions on every recomposition instead of once. Hoisted `blockPhrases`, `userRegion`, and `detectedRegion` to the top of the function alongside the other collections.

### ui/MainScreen.kt — BroadcastReceiver Activity-context leak risk
- The power-save mode receiver was registered against `LocalContext.current` (the Activity). Compose's `DisposableEffect` guarantees `onDispose` runs before re-launch, but an Activity-context registration is fragile around configuration changes. Switched to `context.applicationContext` to decouple the receiver lifetime from the Activity.

### ui/MainViewModel.kt — undoStack thread-contract comment
- `undoStack: ArrayDeque<Scenario>` is accessed from multiple public methods that currently all run on the Main dispatcher, but this was not enforced or documented. Added a Main-thread-only contract comment making the constraint explicit so a future refactor does not silently corrupt the stack.

---

## Session: 2026-04-08 (v2.0.8 — Production hardening + UX polish)

### service/EmergencyBroadcastReceiver.kt + service/EmergencyNotificationListener.kt — alertSensitivity DataStore read timeout
- `alertSensitivity.first()` in both trigger paths had no timeout. A frozen or slow DataStore could stall the goAsync() window indefinitely, causing a silent miss on a real emergency broadcast. Now wrapped in `withTimeoutOrNull(3_000L) { ... } ?: "MEDIUM"` — fails safely to MEDIUM sensitivity if DataStore is unresponsive.

### service/EmergencyNotificationListener.kt — dead redundant condition removed
- `if (isSystemEmergencyAlert && triggeredCount > 0 && easAlertRowId >= 0)` — the `isSystemEmergencyAlert &&` guard was always true at that point because of the early return at line 119. Removed to eliminate dead code.

### service/SmsResponseReceiver.kt — per-contact window boundary off-by-one
- Per-contact 1-minute reply window used `elapsed > PER_CONTACT_WINDOW_MS` (strict greater-than). A response received at exactly the boundary would incorrectly pass. Changed to `>=` for correct closed-interval semantics.

### ui/MainViewModel.kt — sendTestMessage() starts in dirty state
- `sendTestMessage()` did not call `adaptiveController.reset()` or `queueManager.clearQueue()` before enqueuing. A test send could inherit SEQUENTIAL mode or stale retry items from a previous send session. Both are now cleared before the test message is enqueued.

### ui/MainViewModel.kt — lastScenarioId DataStore read per database emission
- The `getAllScenarios().collect` lambda called `settings.lastScenarioId.first()` on every emission, issuing a DataStore suspension on every keystroke during editing. Added `cachedLastScenarioId: String?` field kept current by a dedicated collector in `init`. The scenarios collector now reads the cached value with zero I/O cost.

### ui/SettingsDialog.kt — simulation count allows zero
- "Run Mock Sending Test" accepted `simCount = "0"`, running a zero-item simulation loop with no feedback. Added `.coerceAtLeast(1)` so the simulation always runs at least one message.

### ui/SettingsDialog.kt — mock test button runs without confirmation
- Clicking "Run Mock Sending Test" immediately started the simulation. Added a confirmation dialog showing the message count before running.

### ui/SettingsDialog.kt — mock test button color misleading
- Button used `MaterialTheme.colorScheme.error` (red), which implies destructive or emergency action. Changed to `secondary` since this is a non-destructive debug tool.

### ui/SettingsDialog.kt — test phone field missing keyboard send action
- The phone number field in the "Send Test Message" dialog had no `ImeAction`. Added `ImeAction.Send` + `KeyboardActions(onSend = { ... })` so users can submit directly from the keyboard without tapping the button.

### ui/SettingsDialog.kt — expansion arrow icons missing accessibility labels
- Both `KeyboardArrowUp`/`KeyboardArrowDown` expansion icons in the settings dialog had `contentDescription = null`. Added `"Expand"` / `"Collapse"` labels for screen reader users.

---

## Session: 2026-04-08 (v2.0.7 — Bug fixes + version label + What's New dialog)

### service/EmergencyNotificationListener.kt — dead branches removed
- The `else { -1L }` branch in `easAlertRowId` and the `if (!isSystemEmergencyAlert && triggeredCount > 0)` block at the end of `processNotification()` were unreachable — the function hard-returns at line 119 for non-emergency packages, so both branches could never execute. Removed to eliminate misleading code.

### ui/MainViewModel.kt — onRemoveRecipient rerouted to correct data model
- `onRemoveRecipient()` was modifying the legacy flat `recipients` field (which is always empty for multi-group scenarios) instead of the recipient's owning group. Removals would silently write a stale record to the DB and corrupt the undo stack without any visible effect in the UI. Now routes to `onRemoveRecipientFromGroup()` on the correct group.

### ui/MainScreen.kt — registerReceiver crash on Android 14+
- Dynamic `BroadcastReceiver` for power-save mode changes was registered without the required `RECEIVER_EXPORTED` flag on API 34+. Android 14 throws a `SecurityException` on `registerReceiver()` without an explicit exported/not-exported flag. Added `RECEIVER_EXPORTED` flag on API 34+ (system broadcasts require it).

### ui/MainScreen.kt — version number displayed next to "Alert System" title
- App version (e.g. "v2.0.7") now appears to the right of the "Alert System" heading so users can always see which version they are running.

### ui/MainScreen.kt + ui/MainViewModel.kt + util/UpdateChecker.kt + utils/AppSettings.kt — What's New dialog on update
- On first launch after an update, a dialog shows the release notes for the installed version fetched live from the GitHub releases API. No changelog text is hardcoded — the dialog content comes from the GitHub release body, so it is always accurate and requires no code changes to update. Shows a spinner while loading and locks the "Got it" button until content arrives. Dismissed state is persisted in DataStore so the dialog appears exactly once per version upgrade.

---

## Session: 2026-04-07 (v2.0.6 — Deep audit fixes: concurrency, correctness, reliability)

### service/EmergencyBroadcastReceiver.kt — CancellationException no longer swallowed
- Added `catch (e: CancellationException) { throw e }` before the broad exception handler, matching the pattern already in SmsResponseReceiver. Coroutine cancellation signals were previously silently discarded.

### service/EmergencyBroadcastReceiver.kt + service/EmergencyNotificationListener.kt — atomic scenario locking
- Both trigger paths now use `scenarioDao.lockIfUnlocked()` instead of `insertScenario(copy(isLocked=true))`. If a cell broadcast and a notification listener event fire within milliseconds of each other (same WEA alert triggering both), only one path wins the atomic SQL UPDATE and enqueues messages. The other path sees 0 rows updated and skips — preventing duplicate sends to all recipients.

### model/ScenarioDao.kt — lockIfUnlocked() added
- New `@Query("UPDATE scenarios SET isLocked = 1 WHERE id = :id AND isLocked = 0")` DAO method returns rows affected, enabling atomic conditional locking across concurrent trigger paths.

### ui/MainViewModel.kt — manual-send countdown locking race closed
- `executeSend()` now uses `scenarioDao.lockIfUnlocked()` instead of `insertScenario(copy(isLocked=true))` when locking scenarios at tick 0. If an auto-trigger fires during the 4-second countdown, the countdown no longer also enqueues the same scenario — preventing duplicate sends during a real emergency.

### ui/MainViewModel.kt — resendToRecipients resets adaptive controller
- `resendToRecipients()` now calls `adaptiveController.reset()` before starting the service. Previously, if a prior send ended in SEQUENTIAL mode, the resend would start at degraded throughput.

### service/ManualSendGuard.kt — enqueue protected against ViewModel cancellation
- The message enqueue loop is now wrapped in `withContext(NonCancellable)`. If the ViewModel is destroyed during the 4-second countdown (app backgrounded under memory pressure), the enqueue and service start now complete regardless.

### service/SmsResponseReceiver.kt — listen window restored correctly after process death
- `init()` now reads the user-configured listen hours from SharedPreferences before validating the saved timestamp. Previously, a user who configured a 2 or 3-hour window would have their active window incorrectly expired on process restart because the hardcoded 1-hour default was used for comparison.
- `setListenWindowHours()` now persists the configured hours to SharedPreferences so `init()` can restore them synchronously on next launch.
- `init()` uses double-checked locking (`synchronized`) to prevent a race between the main thread and a Binder-thread BootReceiver calling init() concurrently.
- Notification channel now created once in `init()` instead of on every incoming SMS response (removing a Binder IPC call per response).

### service/EmergencySendingService.kt — survives START_STICKY restart
- `serviceScope` changed from `val` to `var`. If Android kills and restarts the service under memory pressure, the scope is now recreated at the top of `onStartCommand()` before any coroutines are launched. Previously, launching on the cancelled scope silently failed.
- Completion notification PendingIntent uses `requestCode = 2` and `FLAG_UPDATE_CURRENT`, distinct from the foreground open-app (requestCode 0) and stop-action (requestCode 1) intents.

### utils/ForceSendAbuseTracker.kt — thread safety
- All public and private methods annotated `@Synchronized`. Concurrent calls from a rapid double-tap racing through the `isSending` guard could previously corrupt the abuse point total or fire duplicate lockout triggers.

### util/RegionSettings.kt — double-checked locking in init()
- Same pattern applied as SmsResponseReceiver: `synchronized(RegionSettings::class.java)` with `prefs` assigned last. Prevents double-initialization from concurrent main-thread and Binder-thread callers.

### service/SmsSender.kt — DateTimeFormatter replaces SimpleDateFormat
- `SimpleDateFormat` is not thread-safe and was constructed fresh per message. Replaced with a class-level `DateTimeFormatter` instance (thread-safe, available from API 26 which matches minSdk).

### util/UpdateChecker.kt — HTTP connection always released
- `HttpURLConnection.disconnect()` now called in a `finally` block. Previously, any exception before the input stream was opened leaked the underlying socket.

### model/Recipient.kt — isValid() digit count excludes '+' prefix
- The 7-character minimum was checked against `cleanNumber.length`, which includes the `+` sign. A number like `+12345` (6 digits + prefix) would pass with only 6 actual digits. Fixed to count digits only via `count { it.isDigit() }`.

---

## Session: 2026-04-07 (v2.0.5 — UX and accessibility improvements)

### ui/BrowserTabBar.kt — inactive tab contrast improved
- Inactive tab text opacity raised from 0.7 to 0.85. The previous dimming was too subtle to distinguish selected vs unselected tabs in bright ambient light.
- Font sizes increased: selected tab 14sp → 16sp, inactive tab 15sp → 16sp (previously 14sp selected was smaller than 15sp inactive — now both are 16sp with bold weight differentiating selected state).

### ui/RecipientsInput.kt — recipient chip close button touch target enlarged
- Close button on recipient chips resized from 32dp to 40dp with padding increased from 8dp to 12dp, meeting the Material Design 48dp minimum touch target guideline.

### ui/TriggerInput.kt — keyword and block-phrase chip close button touch target enlarged
- Same fix as RecipientsInput applied to KeywordChip and BlockPhraseChip close buttons (32dp → 40dp, padding 8dp → 12dp).

### ui/SettingsDialog.kt — info box text sizes increased
- Four informational text blocks (battery optimization warning, import info, backup folder label, "Change" button label) changed from `bodySmall` (12sp) to `bodyMedium` (14sp) for readability.

### ui/StatusPopup.kt — jargon removed from send mode labels
- "Sequential – Degraded Service" → "Sequential – Reduced Speed"
- "Lazarus – Retrying Failed Sends" → "Retrying – Resending Failed Messages"
- "Keep Trying (Lazarus Mode)" → "Keep Retrying Failed Messages"

### ui/TutorialOverlay.kt — tutorial text readability and plain language
- Tutorial body text style changed from `bodySmall` to `bodyMedium`; line height increased from 18sp to 22sp.
- Skip button text style changed from `labelSmall` to `labelMedium`; vertical padding increased from 2dp to 4dp.
- "Long-press this bar" → "Press and hold this bar" (Step 1)
- "Long-press the group pill" → "Press and hold the group button" (Step 3)
- "recipients" → "contacts" (Step 3) — consistent with the rest of the UI

---

## Session: 2026-04-07 (v2.0.4 — Stress-test bug fixes)

### service/SmsResponseReceiver.kt — parseResponseCode: digit takes priority over keywords
- A single valid digit (1, 2, or 3) in a message now returns that code immediately without falling through to keyword matching. Previously, a reply like "help 1" would match the "help" keyword and return code 3 (URGENT) instead of code 1 (Safe) — incorrectly overriding the contact's explicit numeric reply.

### service/SmsResponseReceiver.kt — notification ID collision
- Response notification IDs now use `AtomicInteger.getAndIncrement()` instead of `(System.currentTimeMillis() % Int.MAX_VALUE).toInt()`. Two responses arriving in the same millisecond could generate the same ID, causing one notification to silently replace the other.

### ui/MainViewModel.kt — import file size guard
- `importScenarios()` now rejects files larger than 5 MB before reading into memory. A malformed or oversized backup file could previously cause an OOM crash during `readBytes()`.

### ui/MainViewModel.kt — auto-backup failure now visible to user
- When `autoExportBackup()` fails (e.g., storage permission revoked, folder deleted), the error is now surfaced to the user as a status message instead of being silently swallowed after logging.

---

## Session: 2026-04-07 (v2.0.3 — Detection Offline banner shows instantly)

### ui/MainViewModel.kt — isNotificationPermissionGranted default changed to false
- Default was `true`, so on a fresh install (or any launch before the first poll ran) the "Detection Offline" banner was invisible until the polling loop's first iteration fired. Changed to `false` so the banner shows immediately on launch and disappears only once the permission is confirmed.

### ui/MainViewModel.kt — refreshNotificationPermission() added
- New public function that synchronously re-checks notification listener permission and updates `uiState` immediately. Called from the Screen on `ON_RESUME`.

### ui/MainViewModel.kt — notification permission poll interval reduced
- "Already granted" poll interval reduced from 60s to 30s. If permission is silently revoked (e.g. by Android or a device admin), the banner now appears within 30s instead of up to 60s.

### ui/MainScreen.kt — ON_RESUME re-check for notification permission
- Added `DisposableEffect` lifecycle observer that calls `viewModel.refreshNotificationPermission()` on every `ON_RESUME`. When the user taps the "Detection Offline" banner, goes to Android's Notification Access settings, and returns, the banner now disappears (or stays) instantly — no polling delay.

---

## Session: 2026-04-06 (v2.0.2 — Full QA audit fixes)

### service/SmsResponseReceiver.kt — prefs write inside synchronized block
- Moved `prefs?.edit()?.putLong(KEY_LISTEN_START, now)?.apply()` from outside the `synchronized` block into it. Previously, two concurrent `startListening()` calls could interleave their `prefs.apply()` writes with the in-memory state update, leaving SharedPreferences out of sync with `listenStartTime`.

### service/SmsResponseReceiver.kt — stopListening uses commit() not apply()
- `stopListening()` now calls `.commit()` instead of `.apply()` for the SharedPreferences write. If the process dies immediately after `stopListening()`, `apply()` may not flush before death and listening would incorrectly restore on next launch.

### service/SmsResponseReceiver.kt — atomic per-contact window tracking
- Replaced `contactFirstResponseTime[normalizedSender]` get + conditional put (check-then-act race) with `contactFirstResponseTime.putIfAbsent(normalizedSender, now)`. Two Binder threads processing simultaneous SMS from the same contact can no longer both see null and both start independent 1-minute windows.

### service/SmsResponseReceiver.kt — DB timeout on scenario load
- `getAllScenariosOnce()` in `onReceive` is now wrapped in `withTimeoutOrNull(5_000L)`. A locked or slow database can no longer stall the SMS receiver indefinitely.

### service/SmsResponseReceiver.kt — CancellationException not swallowed
- Added `catch (e: CancellationException) { throw e }` before the broad `catch (e: Exception)` block. Coroutine cancellation from `app.appScope` is no longer swallowed and silently logged.
- Added `import kotlinx.coroutines.CancellationException` and `import kotlinx.coroutines.withTimeoutOrNull`.

### service/EmergencyNotificationListener.kt — DB timeout on scenario load
- `getAllScenariosOnce()` now wrapped in `withTimeoutOrNull(5_000L)`. Matches the existing timeout already applied to the block phrases query. Prevents a slow DB from stalling the notification listener.

### service/EmergencyNotificationListener.kt — locked scenario logged to AppLogger
- When a locked scenario silently skips a trigger, an `AppLogger` entry is written so the user can see why their scenario didn't fire (visible in the in-app log screen).

### service/SmsSender.kt — null SmsManager surfaced to AppLogger
- When `smsManager` is null (device cannot send SMS), an `AppLogger` entry is written. Previously this was only a logcat error, leaving the user with no in-app explanation for why all sends failed.

### model/Recipient.kt — isValid() phone number validation fixed
- Removed the tautological `.all { it.isDigit() || it == '+' }` check — always true since the string is already filtered to only digits and `+`.
- Added proper `+` position validation: `+` is only valid as an international prefix (position 0). A number like `+1234+5678` is now correctly rejected.

---

## Session: 2026-04-06 (v2.0.1 — Armed/disarmed system + trigger source fix + code review fixes)

### CRITICAL: service/EmergencyNotificationListener.kt — non-emergency apps can no longer trigger scenarios
- Added hard source filter at the top of `processNotification()`. If `isSystemEmergencyAlert` is false (notification is not from a known OEM emergency package and does not contain FCC-mandated WEA phrases), the function returns immediately before touching the database or evaluating any scenario. YouTube, social media, games, and every other non-emergency app are now unconditionally blocked regardless of keyword matches or armed state.
- Previously: keyword-based scenarios had no source check, so any app notification containing a matching word (e.g. "nuclear" in a YouTube title) would trigger a send.
- Removed the now-redundant per-scenario `continue` that was inside the loop — replaced with a single early `return` before the loop.

### service/EmergencyNotificationListener.kt — armed/disarmed gate
- Added `isArmed` check at the top of `processNotification()`. When disarmed, the function returns immediately. Cell broadcasts (`EmergencyBroadcastReceiver`) are unaffected.

### utils/AppSettings.kt — isArmed setting
- Added `IS_ARMED` DataStore key (`booleanPreferencesKey`), `isArmed: Flow<Boolean>` (default `true`), and `setArmed(Boolean)` suspend function.

### model/ScenarioBackup.kt — isArmed included in device clone
- Added `isArmed: Boolean?` to `AppSettingsBackup`. Export includes armed state; import restores it.

### ui/MainViewModel.kt — armed state wired through
- Added `isArmed: Boolean = true` to `MainUiState`.
- Added collector for `settings.isArmed` in `init`.
- Added `setArmed(Boolean)` function.
- `currentSettingsBackup()` and `importScenarios()` include `isArmed`.

### ui/MainScreen.kt — Armed/Disarmed toggle card
- Added armed/disarmed card above the scenario section. Green (`primaryContainer`) when armed, red (`errorContainer`) when disarmed.
- Disarmed subtitle: "Auto-trigger is off. Emergency broadcasts still active."

### ui/MainViewModel.kt — import bug fix
- After `importScenarios()` completes, `settings.setLastScenarioId(scenarios.first().id)` AND `_uiState.update { it.copy(currentScenario = scenarios.first()) }` are both called. This prevents the race where the DataStore write hasn't committed before the Room flow collector reads `lastScenarioId`, leaving the UI stuck on the empty default scenario.

### ui/MainViewModel.kt — Gson null-safety on import
- Imported scenarios are sanitized after Gson deserialization: `name ?: "Imported Scenario"`, `description ?: ""`, `message ?: ""`, `groups.orEmpty()`, `g.name ?: "Group"`, `g.message ?: ""`, `g.recipients.orEmpty()`. Malformed or hand-edited backup files can no longer NPE at runtime.

### ui/MainViewModel.kt — CancellationException no longer swallowed
- `autoExportBackup()`, `exportScenarios()`, and `importScenarios()` all now rethrow `CancellationException` before catching general `Exception`. Structured concurrency is preserved.
- Added `import kotlinx.coroutines.CancellationException`.

### ui/MainScreen.kt — cooldown timer no longer runs forever
- `LaunchedEffect` cooldown loop now `break`s when `(nowMs - lastSendCompletedAt) >= cooldownDuration`. Previously the loop ran indefinitely after the cooldown expired, re-triggering recomposition every second.

### ui/RecipientsInput.kt — SMS intent crash fix
- `context.startActivity(intent)` in `RecipientChip` is now wrapped in a `try/catch ActivityNotFoundException`. Tablets and restricted enterprise devices without an SMS app no longer crash.

### ui/RecipientsInput.kt — contact picker performance
- `items(filteredContacts)` now uses `key = { it.phoneNumber }`. Compose can now diff the list correctly when the search query changes instead of rebinding every visible item.

### ui/SettingsDialog.kt — DocumentFile off main thread
- `DocumentFile.fromTreeUri()` (a Binder IPC call) moved from `remember { }` on the composition thread to `LaunchedEffect + withContext(Dispatchers.IO)`. Eliminates potential jank or ANR on cold content providers.
- Added `import kotlinx.coroutines.Dispatchers` and `import kotlinx.coroutines.withContext`.

---

## Session: 2026-04-06 (Full setup clone on export/import + chip size)

### model/ScenarioBackup.kt — settings included in backup
- Added `AppSettingsBackup` data class with nullable fields: `theme`, `alertSensitivity`, `replyListenHours`, `forceSequential`, `wideSpreadEnabled`, `userRegion`.
- Added `settings: AppSettingsBackup? = null` to `ScenarioBackup`. Nullable so v1 backups (no settings block) still import cleanly.
- Bumped default `version` from 1 to 2.

### MainViewModel.kt — export includes all settings, import applies them
- Added `currentSettingsBackup()` suspend helper that reads all relevant settings from DataStore and RegionSettings.
- `exportScenarios()` and `autoExportBackup()` now include `currentSettingsBackup()` in the backup JSON.
- `importScenarios()` applies each settings field if present: theme, alertSensitivity, replyListenHours, forceSequential, wideSpreadEnabled, userRegion. Missing fields (older backups) are silently skipped.
- `BACKUP_CURRENT_VERSION` bumped to 2.

### ui/RecipientsInput.kt + ui/TriggerInput.kt — slimmer chips
- All chips (RecipientChip, KeywordChip, BlockPhraseChip): vertical padding `8dp → 4dp`, close icon `40dp → 32dp`, removed redundant `Spacer` between text and icon. Chips are visibly shorter and narrower, allowing two to fit per line in most cases.

---

## Session: 2026-04-06 (Auto-export + APK naming)

### MainViewModel.kt — auto-export backup
- Added `autoBackupFile: File` property pointing to `getExternalFilesDir(null)/redrocket_backup.json`.
- Added `autoExportBackup()` private function that serializes all scenarios and block phrases to JSON and writes to the auto-backup file silently.
- Added a debounced (`3_000L`) `combine(scenarioDao.getAllScenarios(), blockPhraseDao.getAll())` collector in `init` that calls `autoExportBackup()` whenever either flow emits. Skips write when scenarios list is empty (initial state before first insert). Runs on `Dispatchers.IO`.

### SettingsDialog.kt — auto-backup path display
- Added `autoBackupPath: String` parameter.
- Auto-backup file path shown below the import note in the Data section when non-empty.

### MainScreen.kt — passes autoBackupPath to SettingsDialog
- `viewModel.autoBackupFile.absolutePath` passed as `autoBackupPath`.

### app/build.gradle.kts — APK output filename
- Added `applicationVariants.all` block. Production release APK is now named `Red Rocket v{versionName}.apk` instead of `app-production-release.apk`. Updates automatically when `versionName` changes.

### README.md + MD files/RELEASES.md
- README rewritten to reflect v2.0 feature set while preserving the original author voice.
- RELEASES.md created to track public-facing release notes separately from internal session logs.

---

## Session: 2026-04-06 (v2.0 release — Input fixes + UI text audit + Ko-fi icon)

### ui/RecipientsInput.kt — hold-to-repeat backspace fix
- Changed `keyboardType = KeyboardType.Number` → `KeyboardType.Phone`. The numeric keypad on most Android keyboards does not fire hold-to-repeat backspace events; the phone dialer keyboard does. Backspace now works correctly on hold in the recipient number field.

### ui/RecipientsInput.kt + ui/MessageInput.kt — text selection + delete fix
- `TextRange(newValue.selection.end.coerceAtMost(filtered.length))` was creating a zero-width (collapsed) cursor, discarding any drag-to-select selection the user had made. Fixed to `TextRange(start = newValue.selection.start.coerceAtMost(filtered.length), end = newValue.selection.end.coerceAtMost(filtered.length))`. Both `start` and `end` are independently clamped so selecting text and pressing delete now works correctly in both the recipient number field and the message edit sheet.

### res/drawable/ic_kofi.xml — Ko-fi icon viewport redesign
- Mug body previously occupied x=4–17, y=8–20 of the 24×24 viewport (lower-right quadrant only), making the icon render visually smaller than the GitHub icon at the same dp size. Redesigned to fill the full viewport: body x=1–19 y=3–21 with handle path extending to x=23.5. Icon now matches the visual density of the GitHub Octocat icon.

### ui/SettingsDialog.kt — Ko-fi button text
- Button text changed to `"Wanna Buy Me a Cup of Rice? 🍚"`.

### Comprehensive UI text size audit — all major UI files
All files audited for text and icons that were too small on real devices (including S24 Ultra). Changes applied:

- **SettingsDialog.kt**: All `bodySmall` → `bodyMedium` for description texts; `labelSmall` → `bodySmall` for battery warning and import merge note; `labelMedium` → `labelLarge` for section card headers; warning icon `14dp` → `18dp`; Archive/FileOpen/Send icons `16dp` → `20dp`.
- **BrowserTabBar.kt**: Tab font `14sp/13sp` (selected/unselected) → `15sp/14sp`.
- **ScenarioDropdown.kt**: Recipient count badge `11sp` → `14sp`.
- **GroupsSection.kt**: "Recipients" and "Message" labels `labelMedium` → `bodyMedium`; SMS counter `labelSmall` → `bodySmall`; group recipient count badge `11sp` → `14sp`.
- **MainScreen.kt**: Abuse/error warning banners `labelMedium` → `bodyMedium`; warning card descriptions `12sp` → `14sp`; update banner text `13sp/11sp` → `15sp/14sp`; locked scenario description `bodySmall` → `bodyMedium`; undo/dismiss icons `16dp` → `20dp`; undo text `13sp` → `15sp`.
- **SendDialogs.kt**: Override description and carrier charge text `bodySmall` → `bodyMedium`.
- **StatusPopup.kt**: All `bodySmall` → `bodyMedium`; `labelSmall` → `bodySmall` for chip and stat card labels.
- **TriggerInput.kt**: "auto" label `10sp` → `13sp`; dial code in header `11sp` → `13sp`; `SubSectionLabel` `labelSmall` → `labelMedium`; preset name `14sp` → `15sp`; preset keywords `11sp` → `13sp`; region display name `13sp` → `15sp`; "Auto-detected" `10sp` → `13sp`; region dial code `12sp` → `14sp`.
- **ResponseDashboard.kt**: "Stop" button `13sp` → `15sp`; "Add contacts" hint `13sp` → `15sp`; contacts ready count `14sp` → `15sp`; monitoring label `12sp` → `14sp`; responded/percentage labels `13sp` → `15sp`; "Recipients (N)" header `14sp` → `15sp`; "Waiting for reply" header `labelMedium` → `bodyMedium`; no-response list `bodySmall` → `bodyMedium`; "Clear Responses" `13sp` → `15sp`; logs/history buttons `12sp` → `14sp`; stat card label `12sp` → `14sp`; recipient name `14sp` → `15sp`; phone `12sp` → `14sp`; status badge `11sp` → `13sp`; time-ago `10sp` → `12sp`; log label `12sp` → `14sp`; log timestamp `11sp` → `13sp`; log description `bodySmall` → `bodyMedium`; alert badge and date `11sp` → `13sp`; alert message `bodySmall` → `bodyMedium`; triggered label `11sp` → `13sp`.
- **LogsDialog.kt**: Header count `bodySmall` → `bodyMedium`; log entry label `13sp` → `15sp`; timestamp `11sp` → `13sp`.
- **PastAlertsDialog.kt**: Header count `bodySmall` → `bodyMedium`; all `11sp` badges/timestamps/triggered text → `13sp`.

---

## Session: 2026-04-06 (v2.0 patch — Bug fixes + scheduling feature removed)

### Scheduling feature removed
- `model/Scenario.kt`, `AppDatabase.kt`, `EmergencyBroadcastReceiver.kt`, `EmergencyNotificationListener.kt`, `ui/MainScreen.kt`, `ui/MainViewModel.kt` — scenario scheduling (time-window gate) removed entirely. WEA alerts have already alerted the device at full volume; a time-based suppression gate could silently block real emergency sends. DB version reverted from 11 back to 10; `MIGRATION_10_11` removed (v2.0 was never publicly released).

### ui/MainViewModel.kt — test send rate limit
- `sendTestMessage()` now enforces a 60-second cooldown between sends. Rapid repeated sends are blocked with a "Please wait Xs" message. Prevents the test button being used to spam a number.

### model/ResponseRecordDao.kt — fix duplicate rows in response dashboard
- `getLatestResponsePerRecipient()` was returning every record for the scenario. Rewritten with `SELECT MAX(id) ... GROUP BY phoneNumber` subquery so only the latest response per contact is returned.

### model/Converters.kt — fix latent NPE on corrupted DB column
- `toRecipientList()` and `toGroupList()` returned `null` when column was NULL, which Room would assign to a non-null field and crash. Both now return `emptyList()` and have non-null return types.

### model/ContactSendHistoryDao.kt — fix send-count race condition
- `recordSend()` used a read-then-write pattern that allowed concurrent calls to both insert `sendCount = 1`. Replaced with `insertIfAbsent()` (INSERT IGNORE) + `incrementCount()` (SQL UPDATE); atomic at the SQLite level.

### utils/NotificationHelper.kt — fix spurious "Debug Mode OFF" notification
- `showDebugModeNotification(false)` was cancelling the ON notification then posting an OFF one. Added `return` after the cancel; disabling debug mode now just dismisses the notification.

### service/SmsResponseReceiver.kt — fix startListening() race + remove false-positive keyword
- `startListening()`: wrapped the `!isListening()` check and per-contact state reset in `synchronized` to prevent two concurrent callers from both clearing contact state.
- Removed `"hurry"` from the EMERGENCY keyword list — too common in casual replies (e.g. "hurry, I'm safe!") and was triggering automatic "Call 911" replies incorrectly.

### util/UpdateChecker.kt — close HTTP InputStream
- Wrapped `getInputStream()` in `.use { }` to release the socket immediately after reading.

### utils/DebugSimulator.kt + ui/MainViewModel.kt — cancel simulator on ViewModel clear
- Added `DebugSimulator.cancel()` method. `MainViewModel.onCleared()` now calls it, preventing load-test coroutines from running after the ViewModel is destroyed.

### service/EmergencySendingService.kt — two fixes
- `processQueue()`: added `delay(50)` when `nextTask()` returns null (queue drained between `getDetailedStatus()` and `nextTask()` calls) to prevent a tight CPU spin.
- `onDestroy()`: moved notification cancel to before `stopForeground()` and `super.onDestroy()`.

### utils/ForceSendAbuseTracker.kt — clock-jump decay spike fix
- `applyDecay()` early-return path now updates `lastDecayTime = now`; a clock-forward jump after a sub-second call can no longer cause a massive one-shot point decay.

### service/ManualSendGuard.kt — Kotlin Random
- Replaced `java.util.Random` instance with `kotlin.random.Random` singleton.

---

## Session: 2026-04-06 (v2.0 — Update Check + No-Response Flag + Scheduling + Widget)

### ⚠ New permission: INTERNET
- **File:** `AndroidManifest.xml`
- `android.permission.INTERNET` added. Required for the in-app update check (one HTTP request to the GitHub releases API on app start).
- **This is the first version of Red Rocket that requires network access.** The permission is declared as a normal permission — Android grants it automatically, no runtime prompt is shown to the user. No user data leaves the device; only an outbound read-only request to `api.github.com/repos/Fysh-ball/RedRocket/releases/latest` is made.
- Users who sideload the APK will see INTERNET listed under App Info → Permissions.

### util/UpdateChecker.kt — in-app update notification (new file)
- **File:** `util/UpdateChecker.kt`
- Suspend function hits the GitHub releases API on app start. Compares `tag_name` against `BuildConfig.VERSION_NAME` using semver-style part comparison.
- On network failure, timeout, or any exception: silently returns null (no error shown to user).
- If a newer tag is found: `MainUiState.updateAvailable` is set to the tag string.
- `MainViewModel.dismissUpdate()` clears it for the session.

### MainScreen.kt — dismissible update banner
- **File:** `ui/MainScreen.kt`
- Shown when `uiState.updateAvailable != null`. Tap opens GitHub releases page in browser. Dismiss button (×) clears for the session.
- Uses `tertiaryContainer` color so it's visually distinct from the error-colored warning cards.

### model/Scenario.kt — scenario scheduling (3 new fields)
- **File:** `model/Scenario.kt`
- Added `scheduleEnabled: Boolean = false`, `scheduleStartMinutes: Int = 480` (8 AM), `scheduleEndMinutes: Int = 1320` (10 PM).
- Added `isWithinSchedule()`: returns true when schedule is disabled (default) or current time falls within the window. Handles overnight windows (e.g. 22:00–06:00) where start > end.

### model/AppDatabase.kt — migration v10 → v11
- **File:** `model/AppDatabase.kt`
- `MIGRATION_10_11`: three `ALTER TABLE scenarios ADD COLUMN` statements with safe defaults (`scheduleEnabled = 0`, `scheduleStartMinutes = 480`, `scheduleEndMinutes = 1320`). All existing scenarios behave identically — scheduling is opt-in.

### EmergencyBroadcastReceiver.kt + EmergencyNotificationListener.kt — schedule gate
- **Files:** `service/EmergencyBroadcastReceiver.kt`, `service/EmergencyNotificationListener.kt`
- Both receivers now call `scenario.isWithinSchedule()` after the locked-scenario check. Scenarios outside their active window are skipped with a log entry. No change to detection logic.

### MainScreen.kt — Schedule section
- **File:** `ui/MainScreen.kt`
- New `SectionCard("Schedule")` between Alert Filters and Groups.
- Toggle to enable/disable the window. When enabled: two `OutlinedButton`s (From / Until) each open a Material3 `TimeInput` dialog. Window label shown in the toggle row subtitle.

### ResponseDashboard.kt — "Waiting for reply" no-response card
- **File:** `ui/ResponseDashboard.kt`
- Added `noResponseRecipients`: recipients who were messaged but have no response record. Shown as a card listing each contact by name (or number if nameless) during an active listening window only.

### service/EmergencyWidget.kt — home screen widget (new file)
- **File:** `service/EmergencyWidget.kt`
- `AppWidgetProvider` subclass. Shows app name, current status text (sending / listening / monitoring), and an "Open App" button (PendingIntent to MainActivity).
- `pushUpdate(context)` is a static companion method called from `EmergencyApp.onCreate()` for the initial status push. Widget system also calls `onUpdate()` on its own schedule (every 30 min per `widget_emergency_info.xml`).
- Widget layout: `res/layout/widget_emergency.xml`. Provider metadata: `res/xml/widget_emergency_info.xml`.

### AndroidManifest.xml — widget registration
- `EmergencyWidget` receiver registered with `android.appwidget.action.APPWIDGET_UPDATE` intent filter and `android.appwidget.provider` metadata pointing to `@xml/widget_emergency_info`.

---

## Session: 2026-04-06 (Boot Receiver + Battery Warning + Export/Import + Test Send + Bug Fixes)

### MainScreen.kt - tutorial step 5 auto-scroll
- **File:** `ui/MainScreen.kt`
- `rememberScrollState()` hoisted from inside the `else` branch to `MainScreen` top level, enabling access from `LaunchedEffect`.
- Added `LaunchedEffect(uiState.tutorialStep)` that calls `scrollState.animateScrollTo(scrollState.maxValue)` with a 150ms delay when `tutorialStep == 4 && showTutorial`. Programmatic scroll works even with `verticalScroll(enabled = false)`.

### MainScreen.kt - battery optimization warning cards
- **File:** `ui/MainScreen.kt`
- Added battery optimization warning card shown when `PowerManager.isIgnoringBatteryOptimizations()` returns false. Tapping opens ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS. Polled via `LaunchedEffect(Unit)` every 5s (cancels automatically with composable lifecycle).
- Added OEM-specific secondary warning card for Xiaomi/Huawei/Honor/OPPO/Vivo/Realme devices (manufacturer check via `Build.MANUFACTURER.lowercase()`), shown only when battery opt is not yet exempted.
- Removes "Device restrictions" entry from open issues in KNOWN_ISSUES.md.

### service/BootReceiver.kt - new boot receiver
- **File:** `service/BootReceiver.kt` (new)
- Logs `ACTION_BOOT_COMPLETED`. Registered in `AndroidManifest.xml` with `RECEIVE_BOOT_COMPLETED` permission.
- Note: `ACTION_BOOT_COMPLETED` fires after first user unlock (FBE). Does not use `LOCKED_BOOT_COMPLETED` — Room DB is in credential-protected storage and is inaccessible before unlock.

### app/build.gradle.kts - product flavors (dev/production)
- Added `flavorDimensions += "environment"` with `dev` and `production` flavors.
- `dev`: `applicationIdSuffix = ".dev"`, `versionNameSuffix = "-dev"`, `IS_PRODUCTION = false`.
- `production`: `IS_PRODUCTION = true`.
- Safe fallback `buildConfigField("Boolean", "IS_PRODUCTION", "false")` added to `defaultConfig` so any future build type without an explicit flavor override compiles safely.

### EmergencyApp.kt - IS_PRODUCTION guards MockSmsSender
- `getActiveSmsProvider()` now returns mock sender only when `!BuildConfig.IS_PRODUCTION && isDebugModeEnabled`. Production builds are always forced to real SMS regardless of debug toggle.

### model/ScenarioBackup.kt - new backup model
- **File:** `model/ScenarioBackup.kt` (new)
- `data class ScenarioBackup(version, exportedAt, scenarios, blockPhrases)` used for export/import JSON serialization via Gson.

### MainViewModel.kt + SettingsDialog.kt - scenario export/import
- **Files:** `ui/MainViewModel.kt`, `ui/SettingsDialog.kt`
- `exportScenarios(uri)`: serializes all scenarios + block phrases to JSON via Gson and writes to SAF URI. Explicit null check on `openOutputStream` — reports failure toast instead of silently writing nothing.
- `importScenarios(uri)`: deserializes with null-safe `.orEmpty()` guards (Gson bypasses Kotlin constructors; defaults not applied). Warns if backup `version > 1` (newer app version). Block phrases deduplicated by phrase text before insert.
- SettingsDialog: Data section added (Export / Import buttons + merge note). Uses `CreateDocument` and `OpenDocument` activity result launchers.

### MainViewModel.kt + SettingsDialog.kt - test send
- **Files:** `ui/MainViewModel.kt`, `ui/SettingsDialog.kt`
- `sendTestMessage(phoneNumber)`: validates number (min 7 chars, must contain a digit), blocks if `isSending` is active to prevent injecting a test message into a live emergency queue.
- SettingsDialog: Test Send section added with phone number input dialog.

### SettingsDialog.kt - section reorder + height fix
- `heightIn(max = 650.dp)` → `fillMaxHeight(0.87f)` to accommodate all sections on all screen sizes.
- Section order: Appearance → Detection → Timeline → **Data** → **Test Send** → Debug → Help.

### Architecture review fixes (from android-tech-lead agent)

#### MainViewModel.kt + MainScreen.kt - Toast MVVM violation
- `exportScenarios`, `importScenarios`, and `sendTestMessage` all called `Toast.makeText` via `withContext(Dispatchers.Main)` directly from the ViewModel — MVVM violation that can't be tested and may not surface if the process is backgrounded.
- Added `userMessage: String?` to `MainUiState` and `clearUserMessage()` to the ViewModel. All feedback now sets `userMessage`. `withContext(Dispatchers.Main)` and `Toast` import removed from ViewModel entirely.
- `MainScreen`: added `LaunchedEffect(uiState.userMessage)` that shows a `Toast` and calls `clearUserMessage()`.

#### MainScreen.kt - battery optimization polling loop replaced with BroadcastReceiver + lifecycle observer
- `LaunchedEffect(Unit) { while(true) { delay(5000) } }` was polling `isIgnoringBatteryOptimizations` every 5 seconds. This caused up to a 5-second lag after the user grants exemption, and ran unnecessary wake-ups while the screen was visible.
- Replaced with a `DisposableEffect` that registers a `BroadcastReceiver` for `ACTION_POWER_SAVE_MODE_CHANGED` and a `LifecycleEventObserver` for `ON_RESUME`. State updates immediately when power mode changes or the user returns from battery settings. Both are cleaned up in `onDispose`.

#### MainViewModel.kt - Gson singleton
- `Gson()` was instantiated inline on every `exportScenarios`/`importScenarios` call. `Gson` is thread-safe and designed to be reused. Added `private val gson = Gson()` instance field.

#### MainViewModel.kt - sendTestMessage phone validation uses normalizePhone
- Manual digit check (`normalized.none { it.isDigit() }`) replaced with `normalizePhone(phoneNumber.trim(), RegionSettings.effectiveRegion)` — consistent with the rest of the send pipeline.

#### MainViewModel.kt - BACKUP_CURRENT_VERSION constant
- Replaced the magic `> 1` literal in the version check with `private val BACKUP_CURRENT_VERSION = 1` with a comment instructing when to increment it.

### Code audit - 4 critical bug fixes (from android-code-reviewer agent)

#### MainViewModel.kt - importScenarios NPE on Gson null fields
- Gson bypasses Kotlin constructors; `backup.scenarios` and `backup.blockPhrases` can be `null` even though the data class declares `emptyList()` defaults.
- All downstream reads now use `backup?.scenarios.orEmpty()` and `backup?.blockPhrases.orEmpty()`. Prevents NPE on partial/truncated/corrupted backup files.

#### MainViewModel.kt - sendTestMessage could inject into live emergency queue
- Added `isSending` guard before enqueue: aborts with a toast if an emergency send is already in flight. A test message injected mid-emergency would corrupt recipient counts and send "[TEST]" to real emergency contacts.

#### MainViewModel.kt - exportScenarios silent success on null stream
- `openOutputStream(uri)` can return null (SAF provider failure). Previously the write was skipped silently but the success toast still fired.
- Now checks for null stream explicitly, shows "Export failed: could not open file" toast, and returns early.

#### build.gradle.kts - IS_PRODUCTION not in defaultConfig (compile failure on unknown variant)
- `IS_PRODUCTION` was only declared inside product flavors. Any build variant not combining with `dev` or `production` would fail with "Unresolved reference: IS_PRODUCTION".
- Added `buildConfigField("Boolean", "IS_PRODUCTION", "false")` to `defaultConfig` as a safe fallback.

---

## Session: 2026-04-05 (Preset Toggle Removal + UX/Touch + Code Audit)

### BlockPhrasePresetPicker.kt + TriggerInput.kt - preset rows now toggle (remove on second tap)
- **Files:** `ui/BlockPhrasePresetPicker.kt`, `ui/TriggerInput.kt`
- **Before:** Tapping an already-added preset row did nothing. Once added, a preset could only be removed by closing the sheet and deleting chips individually.
- **After:**
  - `BlockPhrasePresetPicker`: row `onClick` calls `onRemovePhrase(phrase)` when the phrase is already present, `onAddPhrase(phrase)` otherwise. Icon changes from `Add` (primary tint) to `Close` (error tint) to indicate state. "Add All" button replaced by "Remove All" (`OutlinedButton`, error style) when all phrases in the region are already active.
  - `PresetPickerDialog` (TriggerInput): `onRemovePreset` parameter added. Row `onClick` calls `onRemovePreset(preset)` when added (all keywords in preset are present), `onAddPreset(preset)` otherwise. Same icon swap pattern.
  - Call site in `TriggerInput`: `onRemovePreset = { preset -> keywords.filter { it !in preset.keywords }.joinToString(",") }` passed to `onKeywordsChange`.
  - Call site for block phrases: `onRemovePhrase = { phrase -> blockPhrases.find { it.phrase == phrase }?.let { onDeleteBlockPhrase(it) } }`.

### RecipientsInput.kt + TriggerInput.kt - chip close icon touch targets increased to 40dp
- **Files:** `ui/RecipientsInput.kt`, `ui/TriggerInput.kt`
- `RecipientChip`, `KeywordChip`, and `BlockPhraseChip` close icon areas all changed to `Modifier.size(40.dp).clip(CircleShape).clickable { ... }.padding(8.dp)`. Touch area is 40dp; visual icon remains 24dp (the inner 24dp after 8dp padding on each side).
- Content descriptions made specific: `"Remove ${recipient.name.ifEmpty { recipient.phoneNumber }}"`, `"Remove $keyword"`, `"Remove $phrase"`.

### TriggerInput.kt - RegionPickerDialog search field added
- **File:** `ui/TriggerInput.kt`
- `RegionPickerDialog` now has an `OutlinedTextField` search bar above the region list.
- `filteredRegions` computed via `remember(query)` - filters by display name or country code, case-insensitive.
- `LazyColumn` max height reduced from 420dp to 360dp to keep the search field visible without scrolling.
- `items(filteredRegions, key = { it.countryCode })` - stable keys prevent full-list recomposition on query change.

### TriggerInput.kt - KeywordAddSheet paste handling
- **File:** `ui/TriggerInput.kt`
- `onValueChange` in `KeywordAddSheet` detects comma in pasted text, splits on `","`, trims and filters blanks, adds all-but-last as keywords, leaves the last part in the text field (unless the paste ended with a comma, in which case all parts are added and the field is cleared).
- Guard for empty `parts` (e.g. input `", "`) prevents `NoSuchElementException` on `parts.last()`.

### TriggerInput.kt + BlockPhrasePresetPicker.kt - lazy list stable keys
- `PresetPickerDialog`: `items(presets, key = { it.name })`
- `RegionPickerDialog`: `items(filteredRegions, key = { it.countryCode })`
- `BlockPhrasePresetPicker`: region rows now keyed by phrase text.

### Code audit - 3 real fixes

#### EmergencySendingService.kt - NotificationManager null safety
- `getSystemService(NotificationManager::class.java)` returns a Kotlin platform type (`T!`) treated as non-null. Added `?.` to all three call sites: `updateNotification()`, `createNotificationChannel()`, and the post-completion notification.

#### MainViewModel.kt - region-aware phone normalization for duplicate detection
- `onAddRecipientsToGroup()`, `historyDao.recordSend` block, and `resendToRecipients()` all called `normalizePhone(phone)` without a region. Region-unaware normalization uses `takeLast(10)` which maps "0412345678" to "0412345678" but "+61412345678" to "1412345678" - mismatch, causing duplicate recipients for AU/NZ users.
- All three sites now compute `val region = RegionSettings.effectiveRegion` once and pass it to `normalizePhone(phone, region)`. The region-aware path strips the trunk prefix ("0" for AU/NZ) producing "412345678" for both forms.

#### EmergencyBroadcastReceiver.kt + EmergencyNotificationListener.kt - goAsync timeout for block phrase DB read
- `blockPhraseDao().getAllOnce()` had no timeout. A slow DB (first-boot WAL checkpoint, I/O pressure) could hold the coroutine indefinitely - past the 10s `goAsync()` deadline in `EmergencyBroadcastReceiver`, causing the process to be killed mid-evaluation.
- Both files now wrap the DB read in `withTimeoutOrNull(5_000L) { } ?: emptyList()`. On timeout: no block phrases are treated as active, which is safer than dropping the alert.

---

## Session: 2026-04-05 (AMBER Alert Behavior Change)

### FalseAlarmDetector - AMBER alert hard block removed
- **File:** `util/FalseAlarmDetector.kt`
- **Change:** Removed Step 0 (AMBER_BLOCK) from the detection pipeline. Removed `AMBER_BLOCK_PHRASES` list entirely. Removed the AMBER check from `isBlockedDespiteKeywordMatch()`.
- **Before:** AMBER alerts were hard-blocked from ever triggering any scenario, regardless of keywords.
- **After:** AMBER alerts pass through the 7-step pipeline like any other alert. A scenario with "amber alert" as an Activation Keyword will trigger on them. A scenario without matching keywords will not.
- **Migration:** Users who do not want AMBER alerts to trigger their scenarios can add "amber alert" or "child abduction" as Block Phrases on that scenario.
- **Why:** AMBER alerts are a legitimate trigger scenario for some users (e.g. someone who wants to notify family when a child abduction alert is issued in their area). The hard block was too aggressive.
- Updated: `DETECTION_RULES.md` (7-step pipeline, AMBER note), `ARCHITECTURE.md` (step count), `TESTING.md`, `KNOWN_ISSUES.md`.

---

## Session: 2026-04-05 (UI Polish + Regional Presets + Code Cleanup)

### RegionalTriggerPresets.kt - full rewrite with 14 categories across 22 languages
- **File:** `ui/RegionalTriggerPresets.kt`
- Added 3 missing common WEA/EAS categories: AMBER Alert, Severe Thunderstorm, Winter Storm.
- Split "Nuclear / Missile" into two separate categories: Nuclear / Radiological (power plant incidents, radiation leaks) and Nuclear Missile Strike (inbound nuclear-armed ballistic missile). These have different protective actions and should not be the same trigger.
- Removed generic action phrases ("take shelter immediately", "seek higher ground", etc.) from all disaster-specific categories. Phrases like those appear across too many event types and cause false positives.
- "move to higher ground" kept only in Tsunami, where it is a specific NWS instruction unique to that hazard.
- Hurricane renamed to Typhoon in East/South-East Asian presets (JP/KR/CN/TW/ID) and to Cyclone in Hindi (IN).
- All 14 categories sorted alphabetically across all 22 language presets.
- Philippines (PH) added to localizedTriggerPresets() lookup via PRESETS_ID.

### BlockPhrasePresets.kt - Philippines added, all regions sorted alphabetically
- **File:** `ui/BlockPhrasePresets.kt`
- Added Philippines (PH, +63) with English and Tagalog test phrases.
- All 35 regions reordered alphabetically by display name.

### BlockPhrasePresetPicker.kt - region selector removed from sheet
- **File:** `ui/BlockPhrasePresetPicker.kt`
- Removed the region selector chip and associated state from the sheet. Region selection is now the caller's responsibility. Sheet signature simplified to (regionCode, currentPhrases, onAddPhrase, onDismiss).

### TriggerInput.kt - RegionPickerDialog added, region selector restyled
- **File:** `ui/TriggerInput.kt`
- Added private RegionPickerDialog composable (AlertDialog with scrollable region list showing flag, name, dial code, and auto-detected badge).
- Region selector Surface restyled to match ScenarioDropdown: 48dp height, surfaceVariant background, bodyLarge Bold text, ArrowDropDown 24dp icon.

### Chip sizing - RecipientChip, KeywordChip, BlockPhraseChip all updated
- **Files:** `ui/RecipientsInput.kt`, `ui/TriggerInput.kt`
- Removed fixed height(32.dp) from RecipientChip. All chips now size from padding (8dp vertical) so long phrases never clip the X button.
- Text style upgraded from bodySmall to bodyMedium. Close icon increased from 16dp to 24dp.
- Added weight(1f, fill = false) on text in all chip types so the icon is always visible regardless of phrase length.
- Corner radius unified to 20dp across all chip types.

### Code cleanup - em dashes and box-drawing dividers removed from all .kt files
- Replaced all em dash (U+2014) characters in comments and strings with plain hyphens.
- Replaced all decorative box-drawing divider comments (// -- Label -----) with plain // Label comments or removed them where they added no information.
- 40 files affected.

---

## Session: 2026-04-05 (Indic Script Fix + 8 New Languages + Code Audit)

### FalseAlarmDetector - Indic script normalization fix
- **File:** `util/FalseAlarmDetector.kt`
- **Bug:** `RE_NON_WORD = Regex("[^\\p{L}\\p{N}\\s]")` stripped Devanagari and Bengali vowel marks (matras). These are Unicode category `\p{M}` (spacing combining marks), not `\p{L}`. "आपातकाल" (Hindi: emergency) had all vowel marks destroyed, making Hindi phrase matching impossible.
- **Fix:** `RE_NON_WORD = Regex("[^\\p{L}\\p{M}\\p{N}\\s]")` - `\p{M}` added to the preserved set.
- Arabic harakat (short vowel marks U+0610+) are also `\p{M}` and now preserved; formal Arabic EAS text rarely uses harakat so this has no practical downside.

### FalseAlarmDetector - keywordMatchesContent() normalization fix
- **Bug:** `keywordMatchesContent()` only called `.lowercase()` on the user keyword. If a user saved a keyword with an accent (e.g. "évacuation"), it would NOT match normalized alert content ("evacuation") because the accent was never stripped.
- **Fix:** Changed `val kwLower = keyword.lowercase()` → `val kwNorm = normalize(keyword)`. Renamed parameter `contentLower` → `contentNorm` throughout for consistency.

### FalseAlarmDetector - 8 new languages (total: 20)
All 9 phrase lists extended with translations for 8 new language groups:
- **Turkish** - pre-normalized (ğ→g, ş→s, ü→u, ö→o, ç→c, ı→i for uppercase-safe matching)
- **Polish** - pre-normalized (ą→a, ę→e, ó→o, ć→c, ś→s, ź/ż→z, ń→n; ł preserved)
- **Ukrainian** - NFC Cyrillic
- **Swedish** - pre-normalized (ä→a, ö→o, å→a)
- **Norwegian / Danish** - ø and æ preserved (no canonical NFD decomposition)
- **Indonesian / Malay** - Latin, no diacritics
- **Hindi** - NFC Devanagari; relies on `\p{M}` fix above
- **Bengali** - NFC Bengali; relies on `\p{M}` fix above

Full language list: English, French, Spanish, Portuguese, German, Italian, Dutch, Russian, Japanese, Korean, Chinese (Simplified + Traditional), Arabic, Turkish, Polish, Ukrainian, Swedish, Norwegian, Danish, Indonesian, Hindi, Bengali.

### SmsResponseReceiver - prefs!! null assertion removed
- **File:** `service/SmsResponseReceiver.kt`
- **Bug:** `prefs!!.getLong(...)` immediately after assignment - a race between the assignment and the `!!` dereference if the assignment somehow interleaved.
- **Fix:** Assigned to local val `p` first, then assigned `prefs = p`, then used `p.getLong(...)`. Eliminates the nullable dereference entirely.

### AppDatabase - SQL injection style fix + migration contract comment
- **File:** `model/AppDatabase.kt`
- **Fix:** String interpolation in `MIGRATION_9_10` `execSQL` calls changed to parameterized form: `execSQL("INSERT INTO block_phrases (phrase) VALUES (?)", arrayOf(phrase))`. Values are hardcoded strings (not user input), but parameterized form is good practice.
- **Added:** Prominent migration contract banner comment above `getDatabase()` documenting the 4-step process required for every schema bump, and warning that missing migrations will erase all user data for v6+ users.

### SmsSender - stale timeout comment corrected
- **File:** `service/SmsSender.kt`
- **Bug:** Comment on `sendWithConfirmation()` said "Timeout with no error is treated as success". Code correctly returns `false` on timeout. Comment was wrong.
- **Fix:** Updated to "Timeout after 10 s is treated as failure - triggers Lazarus retry."

### AndroidManifest - allowBackup disabled
- **File:** `app/src/main/AndroidManifest.xml`
- `android:allowBackup="true"` → `android:allowBackup="false"`.
- Prevents emergency contacts, scenarios, and response history from being backed up to Google Cloud unencrypted.

### PhoneUtils - limitation documented
- **File:** `util/PhoneUtils.kt`
- Expanded docstring to explicitly document `takeLast(10)` behavior: correct for US/UK/Germany, broken for Australia (11-digit local numbers whose international form "1412345678" collides with a different US number). Notes that a full solution requires `libphonenumber`.

### MD files updated
- `DETECTION_RULES.md` - language count updated to 20, new languages added to all step tables, `\p{M}` noted in normalization section.
- `ARCHITECTURE.md` - language count updated to 20, schema version updated to current.
- `CHANGES.md` - this entry.

---

## Session: 2026-04-05 (Full Multilingual EAS Detection)

### FalseAlarmDetector - full multilingual rewrite
- **File:** `util/FalseAlarmDetector.kt`

#### normalize() - Unicode-aware, non-Latin scripts now preserved
- **Old:** `[^a-z0-9\s]` regex after lowercase - destroyed ALL non-ASCII text (CJK, Arabic, Cyrillic, Korean, Hebrew).
- **New:** NFD decompose → strip U+0300–U+036F (Latin combining diacritics only) → NFC recompose → `[^\p{L}\p{N}\s]` cleanup.
- Latin accents stripped transparently ("é"→"e", "ü"→"u"). Non-Latin scripts (CJK, Arabic, Cyrillic, etc.) pass through intact.
- NFC recompose step prevents Korean Hangul from staying as decomposed jamo after NFD.
- Arabic harakat (short vowel marks, U+0610+) are `\p{M}` not `\p{L}`, stripped by the final filter - Arabic base letters preserved.
- Added `import java.text.Normalizer`.
- Pre-compiled regexes (`RE_COMBINING`, `RE_NON_WORD`, `RE_SPACES`) at object level - no recompilation per call.

#### isUrgentStructure() - case-free script detection (Step 7 fail-safe)
- Added third check: if ≥10 letters are present and NONE have case (neither `.isUpperCase()` nor `.isLowerCase()`), the message is in a case-free script (CJK, Arabic, Hebrew). Returns `true`, enabling the trusted-source fail-safe for these scripts even when no phrase matched.
- This ensures a Japanese/Korean/Arabic cell broadcast from a trusted source always passes Step 7 if it didn't already trigger at Steps 1–4.

#### Phrase lists - 12-language coverage
All 9 phrase lists updated with translations for: English, French, Spanish, Portuguese, German, Italian, Dutch, Russian, Japanese, Korean, Chinese Simplified, Chinese Traditional, Arabic.

Lists updated:
- `AMBER_BLOCK_PHRASES` - child safety equivalents in 7 languages
- `STRONG_ACTION_PHRASES` - immediate evacuation/shelter commands in all 12 languages
- `EXTREME_DANGER_PHRASES` - catastrophic event terms in all 12 languages
- `OVERRIDE_PHRASES` - "this is not a test" equivalents in 11 languages
- `HARD_TEST_PHRASES` - explicit test/drill phrases in all 12 languages
- `RED_TRIGGER_PHRASES` - life-threatening compound phrases in all 12 languages
- `MODERATE_ACTION_PHRASES` - shelter/evacuate/stay-indoors phrases in all 12 languages
- `DANGER_WORDS` - emergency/warning/threat words in all 12 languages
- `SOFT_TEST_PHRASES` - exercise/drill words in all 12 languages

Storage convention documented in class KDoc:
- Latin phrases: pre-normalized (lowercase, accents stripped)
- Non-Latin phrases: NFC Unicode form (pass through `normalize()` unchanged)

### MD files updated
- `DETECTION_RULES.md` - fully rewritten to reflect 8-step pipeline, 12-language phrase lists, new normalize() algorithm, case-free script fail-safe, and phrase storage conventions.
- `CHANGES.md` - this entry.

---

## Session: 2026-04-04 (Block Phrases UI + Alert History Fixes + Dependency Modernisation)

### Block Phrases - moved into Alert Filters section, same card as Activation Keywords
- **Files:** `ui/TriggerInput.kt`, `ui/MainScreen.kt`, `ui/SettingsDialog.kt`, `ui/TutorialOverlay.kt`
- Block Phrases UI promoted from Settings into the same `SectionCard` as Activation Keywords, as a clearly labelled sub-section.
- Section card renamed: `"Trigger"` → `"Alert Filters"`.
- Keyword sub-section renamed: `"Alert Keywords"` → `"Activation Keywords"`.
- Block Phrase chips use `errorContainer`/`onErrorContainer` colors to distinguish visually from green keyword chips.
- Info button (`Icons.Default.Info`, secondary color) opens an `AlertDialog` explaining what block phrases do. Box size unchanged.
- `KeywordAddSheet` parameterised with `title` and `placeholder` - reused for both keyword and block phrase input.
- Tutorial step 2 updated: title `"3 / 6: Alert Filters"`, body covers both Activation Keywords and Block Phrases.
- SettingsDialog: Block Phrases section removed; User Manual updated to describe "Alert Filters" (Activation Keywords + Block Phrases).

### Alert History - fixed two bugs introduced in prior sessions
- **File:** `service/EmergencyNotificationListener.kt`
- **Bug 1 (phantom entries):** `hadKeywordMatch` variable caused non-EAS notifications to be logged whenever keywords matched, even if the scenario was locked/invalid and never fired. Removed `hadKeywordMatch` entirely; non-EAS entries now only written when `triggeredCount > 0`.
- **Bug 2 (WEA not logged):** `isEmergencyAlertPackage()` gated on `detectionSucceeded` - partial detection (e.g. Personal Safety app found, WEA package missed) set `detectionSucceeded = true` but left the WEA package absent from `detectedPackages`, silently excluding it. Fixed: `isEmergencyAlertPackage()` now always returns `packageName in ALL_KNOWN_PACKAGES || packageName in detectedPackages`.
- Added `"EMERGENCY ALERT"` to `looksLikeEASContent()` content-based fallback.

### Dependency modernisation
- **kapt → KSP** (`gradle/libs.versions.toml`, `app/build.gradle.kts`): replaced `id("kotlin-kapt")` with `alias(libs.plugins.ksp)`, `kapt(room.compiler)` with `ksp(room.compiler)`, and `javaCompileOptions { annotationProcessorOptions { ... } }` with top-level `ksp { arg(...) }`. KSP version `2.0.21-1.0.25` added to version catalog.
- **`reorderable:0.9.6` → `sh.calvin.reorderable:2.4.0`** (`GroupsSection.kt`, `ScenarioDropdown.kt`): migrated to maintained fork. API changes: `Modifier.reorderable()` removed (not needed in 2.x); `detectReorder()` replaced with `.draggableHandle(onDragStopped = {...})`; explicit `lazyListState` passed to `rememberReorderableLazyListState`.

### Dead code removal
- **File:** `ui/MainViewModel.kt`
- Removed `onAddRecipients()` - was modifying the deprecated flat `Scenario.recipients` field and was never called from any UI composable.

---

## Session: 2026-03-30 (Alert History - keyword-gated logging + input box polish)

### Alert History - correct logging rules per source
- **Files:** `service/EmergencyNotificationListener.kt` (two passes this session)
- **Rules implemented:**
  1. **Cell broadcasts (WEA/EAS/CMAS/ETWS)** - `EmergencyBroadcastReceiver` already logs ALL unconditionally before evaluation, regardless of type (test, AMBER, presidential, etc.). No change needed here. Source = `"cell_broadcast"`.
  2. **EAS companion notifications** - notifications from known emergency alert packages (`EmergencyPackageDetector`): always logged. Source = `"alert"`.
  3. **Wide-spread ("listen to all") app notifications** - logged ONLY when `triggeredCount > 0`, i.e., the notification actually caused the system to send. Keyword hits that were blocked by lock/invalidity, and non-matching notifications, are silently discarded. Source = `"notification_wide"`.
- **Problem fixed:** Previous version gated on `keywordMatched` (any keyword hit, even blocked ones) which still let non-triggering notifications through. Changed gate to `triggeredCount > 0`.
- Removed now-unused `var keywordMatched` flag.

### Hint text style - Trigger and Message boxes match Recipients
- **Files:** `ui/TriggerInput.kt`, `ui/MessageInput.kt`
- Changed hint/placeholder style from `bodyMedium` + `onSurfaceVariant.copy(alpha = 0.38f)` to `bodyLarge` + `onSurfaceVariant` (no alpha) - matching the Material3 TextField default used by the Recipients box.
- Message body text (non-empty state) also updated to `bodyLarge` for consistency.

---

## Session: 2026-03-30 (Input Box Polish - Scrollbar + Scroll Isolation + Uniform Sizing)

### RecipientsInput - scrollbar, scroll isolation, uniform min height
- **File:** `ui/RecipientsInput.kt`
- **Problem:** Recipients box was missing the scrollbar indicator, scroll events inside the box also scrolled the outer page, and the box had no minimum height (could collapse smaller than the other two).
- **Fix:**
  - Added `val chipScrollState = rememberScrollState()` (named, so the `drawWithContent` scrollbar lambda can read it).
  - Added `blockParent` `NestedScrollConnection` (`onPostScroll` returns `available`) so the outer page Column never receives scroll events while the user's finger is inside the box.
  - Column modifier chain: `padding(8.dp)` → `heightIn(min = 56.dp, max = 120.dp)` → `nestedScroll(blockParent)` → `drawWithContent { scrollbar }` → `verticalScroll(chipScrollState)`.
  - Scrollbar drawn identically to `InputBoxContainer`: 3dp wide rounded rect, `Color.Gray.copy(alpha = 0.45f)`, right-edge offset, only visible when content overflows.
  - New imports: `drawWithContent`, `CornerRadius`, `Offset`, `Size`, `NestedScrollConnection`, `NestedScrollSource`, `nestedScroll`.
- All three input boxes (Trigger, Message, Recipients) now have identical scroll behavior, scrollbar style, and size envelope (`min 56dp`, `max 120dp`).

---

## Session: 2026-03-29 (Alert History Fixes + Input Box Sizing + UX Polish)

### Alert History Fixes

#### Only triggerable notifications logged to history
- **File:** `service/EmergencyNotificationListener.kt`
- **Problem:** ALL notifications (including battery/charging/audio system notifications) were unconditionally logged to PastAlert before any filtering. This caused irrelevant device status notifications to appear in Alert History even with wide-spread mode off.
- **Fix:** PastAlert insert moved after the mode check. Only logged if `isSystemEmergencyAlert || wideSpreadEnabled`.

#### Source labels corrected
- **Files:** `service/EmergencyNotificationListener.kt`, `ui/PastAlertsDialog.kt`, `ui/ResponseDashboard.kt`
- **Problem:** System emergency alert notifications were stored with source `"notification"` and displayed as "Notification" - but they are alerts. Wide-spread app notifications fell through to `else -> "Alert"` in `DashboardAlertCard`, showing non-alert notifications as "Alert".
- **Fix:**
  - Source for system emergency alerts changed from `"notification"` to `"alert"` in the listener.
  - Label mappings updated in both dialog and dashboard: `"alert"/"notification"` → "Alert", `"notification_wide"` → "App Notification", `"cell_broadcast"` → "Cell Broadcast".
  - Backward compat: existing records with source `"notification"` still display as "Alert".
  - `computeAlertSeverity` updated: `"alert"` and `"notification"` sources default to RED (same as cell broadcasts).

### Input Box UX - No auto-preset on empty trigger tap
- **File:** `ui/TriggerInput.kt`
- **Problem:** Tapping an empty trigger box automatically opened the preset picker dialog. Users who wanted to type a custom keyword had to dismiss the preset dialog first.
- **Fix:** Empty trigger box tap now always opens the keyword add sheet. The preset picker is only reachable via the `+` button.

### Input Box Sizing - All three boxes now match

#### Uniform sizing: Trigger, Message, Recipients surfaces identical
- **Files:** `ui/TriggerInput.kt`, `ui/MessageInput.kt`, `ui/RecipientsInput.kt`
- All three surfaces now share the same structure:
  - Modifier: `weight(1f)` + `padding(vertical = 4.dp)`
  - Shape: `RoundedCornerShape(12.dp)`
  - Border: `BorderStroke(1.dp, MaterialTheme.colorScheme.outline)` (no alpha)
  - Inner: `Column(padding(8.dp))` with `heightIn(min = 48.dp, max = 120.dp)` + `verticalScroll`
- Min height (48dp content + 16dp padding = ~64dp surface) matches the recipients TextField intrinsic height.
- `MessageInput` border corrected from `outline.copy(alpha = 0.5f)` → `outline` to match recipients.
- `MessageInput` removed `maxLines = 6` limit - container scroll handles long messages.

#### Scrollable containers - expand up to 120dp then scroll internally
- **Files:** `ui/TriggerInput.kt`, `ui/MessageInput.kt`, `ui/RecipientsInput.kt`
- Each input box expands naturally as content grows; once content would push the outer page scroll, the box caps at 120dp and its interior scrolls instead.
- Prevents the main screen from requiring excessive scrolling to reach recipients or the send button.

#### Upload button icon size matches "+" button
- **File:** `ui/MessageInput.kt`
- `UploadFile` icon: `size(24.dp)` → `size(28.dp)` to match the `Add` icon in `RecipientsInput`.

---

## Session: 2026-03-29 (Tutorial UX + Build Fix + Refactor)

### Bug Fixes

#### Build Fix - `CompositingStrategy` wrong import
- **File:** `ui/TutorialOverlay.kt`
- **Problem:** `androidx.compose.ui.graphics.layer.CompositingStrategy` and `androidx.compose.ui.graphics.CompositingStrategy` are two distinct types. The `graphicsLayer { compositingStrategy = ... }` property expects the latter. Using the `.layer.` subpackage caused a type mismatch compile error.
- **Fix:** Import changed to `androidx.compose.ui.graphics.CompositingStrategy`.

---

### Tutorial UX Fixes

#### 1. Spotlight corners now match element shapes
- **File:** `ui/TutorialOverlay.kt`
- **Problem:** The spotlight overlay was cutting a rectangular hole, leaving visible corners on rounded UI elements.
- **Fix:** Replaced the 5-region rectangular dim layout with a single `Canvas` using `BlendMode.Clear` + `CompositingStrategy.Offscreen` to punch a true transparent rounded hole. Per-step corner radii match the actual element shape:
  - Steps 0, 1 (ScenarioDropdown): `8dp`
  - Step 2 (TriggerInput): `12dp`
  - Step 3 (GroupsSection header): `8dp`
  - Step 4 (MessageInput): `12dp`
  - Step 5 (Dashboard tab): `10dp`
- Touch passthrough preserved via invisible 5-region touch-blocking composables behind the spotlight gap.

#### 2. Tutorial step 0 advances on dropdown CLOSE, not open
- **Files:** `ui/ScenarioDropdown.kt`, `ui/MainScreen.kt`
- **Problem:** Tutorial was advancing step 0 the moment the dropdown opened, before the user could interact with it.
- **Fix:** `ScenarioDropdown` gained an `onDropdownClosed` callback fired when the dialog dismisses. `MainScreen` uses a `tutorialDropdownClosed` state flag + `LaunchedEffect` to advance only after the dropdown closes.

#### 3. Tutorial step 2 advances only after keyword sheet is dismissed
- **Files:** `ui/TriggerInput.kt`, `ui/MainScreen.kt`
- **Problem:** `isComplete` check for step 2 fired while the keyword sheet was still open.
- **Fix:** `TriggerInput` gained an `onSheetDismissed` callback fired when the `KeywordAddSheet` or `PresetPickerDialog` closes. `isComplete` for step 2 removed from `TutorialSpotlightOverlay`; advancement is callback-driven only.

#### 4. Preset keywords disappearing during tutorial (race condition)
- **File:** `ui/MainViewModel.kt`
- **Problem:** `startTutorial()` cleared the scenario inside a coroutine, so the DB write could race with the user selecting a preset - the preset would be overwritten by the delayed clear.
- **Fix:** `_uiState.update { currentScenario = cleared }` moved to run synchronously before the coroutine. Only the `scenarioDao.insertScenario()` DB persist remains inside `viewModelScope.launch`.

#### 5. Confetti renders above the congratulations card
- **File:** `ui/TutorialOverlay.kt`
- **Problem:** The confetti `Canvas` was not the last child in `BoxWithConstraints`, so the card rendered on top of it.
- **Fix:** Confetti `Canvas` moved to be the last child (highest z-order). `Canvas` has no pointer input so the card's button remains fully clickable beneath it.

---

### Refactor - MainScreen.kt split into separate files

`MainScreen.kt` was ~1380 lines containing multiple unrelated composables. All self-contained UI components extracted to their own files. `MainScreen.kt` now contains only the `MainScreen` composable (~340 lines).

| New File | Composables Extracted |
|---|---|
| `ui/BrowserTabBar.kt` | `BrowserTabBar` |
| `ui/SectionCard.kt` | `SectionCard` |
| `ui/SwipeToConfirm.kt` | `SwipeToConfirm` |
| `ui/SendDialogs.kt` | `AbuseLockoutDialog`, `ManualSendDialog` |
| `ui/TutorialOverlay.kt` | `TutorialSpotlightOverlay`, `TutorialCard`, `TutorialCompleteOverlay`, `ConfettiParticle` |

---

## Session: 2026-03-28/29 (Code Review - Critical / High / Medium fixes)

### Critical Fixes
- **RateLimiter.kt** - `AtomicLong` + CAS loop for `lastSendTimestamp` (was non-atomic)
- **AdaptiveSendController.kt** - `AtomicInteger` for failure/success/lazarus counters
- **AppDatabase.kt** - Removed `fallbackToDestructiveMigration()`, enabled `exportSchema = true`, added schema path in `build.gradle.kts`
- **ForceSendAbuseTracker.kt** - Takes `Context`, persists 6 state fields to `SharedPreferences`; `lastDecayTime` also persisted (`KEY_LAST_DECAY`)
- **EmergencySendingService.kt** - `startForeground()` called before `ACTION_STOP` branch; `try/finally` with `withContext(NonCancellable)` in `processQueue`; `SmsDeliveryReceiver.pendingSent.clear()` added to `onDestroy()`
- **MessageQueueManager.kt** - `MessageTask` fully immutable; `handleFailure`/`requeueForLazarus` use `.copy()`

### High Fixes
- **EmergencyBroadcastReceiver.kt** - Uses `app.appScope` instead of orphaned scope
- **SmsSender.kt** - Timeout returns `false` (triggers Lazarus retry)
- **SmsResponseReceiver.kt** - `SEND_SMS` permission check before auto-reply; `listenStartTime` persisted to `SharedPreferences`; `listenStartTimeFlow: StateFlow<Long>` added; `init(context)` called from `EmergencyApp.onCreate()`
- **MainViewModel.kt** - `recordForceSend()` moved to after captcha passes; polling loop replaced with `queueStatusFlow.collect { }`; `resendToRecipients()` iterates `scenario.groups`, matches by normalized phone, uses `group.message` per group

### Medium Fixes
- **SmsResponseReceiver.kt** - `"ok"/"fine"/"good"` exact-match only; PII log guarded with `BuildConfig.DEBUG`; companion `normalizePhone` alias removed
- **PhoneUtils.kt** (new) - `normalizePhone()` consolidated from 4 duplicates
- **EmergencyNotificationListener.kt** - All notifications logged to `PastAlert` before filtering; `CoroutineExceptionHandler` added to scope (both initial and rebind)
- **RecipientsInput.kt** - Contacts query uses explicit projection `arrayOf(DISPLAY_NAME, NUMBER)`

### Optimization Pass (2026-03-29)
- **EmergencySendingService.notificationJob** - Replaced 1s polling with `queueStatusFlow.collect`
- **MainViewModel** notification permission poll - Backs off to 60s once granted
- **EmergencyNotificationListener** scope rebind safety - `var scope`, recreated on rebind
- **ManualSendGuard** - Class-level `Random` instance (was `new Random()` per call)
- **DebugSimulator** - Added `SupervisorJob()` to scope
- **Group.guide** dead field - Removed
- **ContactSendHistoryDao** dead read methods - Removed
- **grayTheme** dead code - Removed from `Theme.kt` and `MainActivity`
- **ResponseDashboard** - Polling loop replaced with `listenStartTimeFlow.collectAsState()` + `LaunchedEffect` ticker
- **MainScreen** cooldown timer - `LaunchedEffect(uiState.lastSendCompletedAt)` + `delay(1000L)`, no longer runs when not in cooldown
- **MainUiState** - `@Stable` annotation added
- **ARCHITECTURE.md** - 3 doc fixes (failure threshold, timeout behavior, FalseAlarmDetector step count)

---

## Known Open Items

- Device restrictions (background limitations) - no warning shown yet if SMS restricted while locked
- Phone number normalization: the AU/NZ trunk prefix issue ("0412..." vs "+61412...") is fixed in MainViewModel via `normalizePhone(phone, RegionSettings.effectiveRegion)`. A fully general fix for all regions (e.g. countries where the local form is not simply "0" + subscriber number) still requires `libphonenumber`.

## Fixed / Resolved

- Regional wording differences (Canada alerts) - fixed: full French phrase set in FalseAlarmDetector
- Bilingual alerts (EN/FR parsing) - fixed: pre-normalized French phrases cover Canadian bilingual EAS alerts
- English-only detection - fixed: 20-language phrase lists now cover all major alert-sending regions
