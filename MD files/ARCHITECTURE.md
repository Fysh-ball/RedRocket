# ARCHITECTURE.md

## Purpose
Defines the complete structure of the Red Rocket system. Every component, its role, and how it connects to others. Read this before touching any file.

---

## ENTRY POINTS

There are three ways the system receives an alert:

### 1. EmergencyBroadcastReceiver (cell broadcast)
- Receives Android WEA/CMAS/ETWS system broadcasts
- Extracts message body from 9 possible intent extra keys (OEM variations)
- Uses goAsync() to keep the process alive during async processing
- Evaluates ALL scenarios independently against the alert
- Logs to PastAlert regardless of trigger outcome
- File: `service/EmergencyBroadcastReceiver.kt`

### 2. EmergencyNotificationListener (notification listener service)
- Monitors all notifications posted to the system
- Extracts: title, text, subText, ticker from notification extras
- Skips own package notifications (loop prevention)
- Skips system audio routing notifications ("hearing another device")
- Respects wideSpreadEnabled setting - if OFF, only processes system emergency packages
- File: `service/EmergencyNotificationListener.kt`

### 3. ManualSendGuard (user-initiated)
- Force Send: user swipes slider, enters 6-char OTP captcha (not asked on the first Force Send)
- 5-second countdown before messages are enqueued
- Sends all valid, unlocked scenarios simultaneously
- File: `service/ManualSendGuard.kt`

---

## DETECTION PIPELINE

### EmergencyPackageDetector
- Detects which OEM emergency alert packages are installed on the device
- Layered detection: direct package lookup + broadcast receiver query
- Fallback: if detection finds nothing, trusts ALL known packages
- `isEmergencyAlertPackage()` ALWAYS checks `ALL_KNOWN_PACKAGES` first - partial runtime detection can never cause a known EAS package to be rejected
- Determines isTrustedSource flag passed to FalseAlarmDetector
- File: `util/EmergencyPackageDetector.kt`

### FalseAlarmDetector (7-step engine, full multilingual)
Every alert passes through all steps in order. First decisive step wins.

- Step 1: HARD_OVERRIDE - trusted source + extreme danger phrase (20 languages) → ALWAYS trigger
- Step 2: OVERRIDE_PHRASES - "this is not a test" equivalents (20 languages) → ALWAYS trigger
- Step 3: HARD_TEST_PHRASES - explicit test/drill phrases (20 languages) → NEVER trigger
- Step 4: RED_PHRASES - life-threatening compound phrases (20 languages, bypasses sensitivity) → ALWAYS trigger
- Step 5: SCORE ACCUMULATION (+5 trusted, +4 strong action, +2 moderate, +2 danger, +3 context boost, +1 CAPS, +1 repetition, +2 keyword match, −2 soft test)
- Step 6: THRESHOLD - score ≥ threshold (HIGH=4, MEDIUM=6, LOW=9) → trigger
- Step 7: STRUCTURAL FAIL-SAFE - trusted source + urgent structure → trigger
  - Urgent structure: ALL CAPS, ≥2 exclamation marks, OR case-free script (CJK/Arabic/Hebrew - scripts with no uppercase concept)
- DEFAULT: no trigger

**normalize()**: NFD → strip U+0300–U+036F (Latin diacritics only) → NFC recompose → strip non-letter/non-combining-mark (`\p{M}`)/non-number chars.
`\p{M}` preservation is required for Devanagari and Bengali vowel marks. Non-Latin scripts (CJK, Cyrillic, Arabic, Korean, Indic, etc.) pass through intact.
User keywords are also normalized via `normalize()` before matching (not just lowercased) - accented keywords match stripped content correctly.
Languages: English, French, Spanish, Portuguese, German, Italian, Dutch, Russian, Japanese, Korean, Chinese (Simplified + Traditional), Arabic, Turkish, Polish, Ukrainian, Swedish, Norwegian, Danish, Indonesian, Hindi, Bengali.

Full scoring rules documented in DETECTION_RULES.md
File: `util/FalseAlarmDetector.kt`

---

## SCENARIO ENGINE

### Scenario
- Top-level unit: name, trigger keywords (comma-separated), groups, isLocked, unlockAt, isFavorite, orderIndex
- isLocked: set to true after triggering; locks set by a send end by themselves after 4 hours (`unlockAt`), even with the app closed; a lock the user sets stays until they unlock it
- isValid(): must have at least one group with recipients AND a message
- File: `model/Scenario.kt`

### Group
- Sub-unit of a Scenario: name, recipients list, message text, isFavorite
- Each group sends its own message to its own recipients
- Triggers are shared across all groups in a scenario
- All valid groups fire simultaneously when scenario triggers
- File: `model/Group.kt`

### Recipient
- name, phoneNumber, optional contactId
- isValid(): phone number has ≥7 digits
- File: `model/Recipient.kt`

### ScenarioDao
- Room DAO: getAllScenarios() (Flow), getAllScenariosOnce(), getScenarioById(), insertScenario(), deleteScenario()
- File: `model/ScenarioDao.kt`

---

## MESSAGING PIPELINE

### MessageQueueManager
- Thread-safe queue with mutex protection
- Two queues: primary (first attempt) and retry (Lazarus mode)
- Failed queue: permanently failed messages
- Tracks: successCount, retrySuccessCount, totalEnqueued, inFlightCount
- Per-message status via StateFlow
- Up to 5 retries before permanent failure (Lazarus has no count limit, only a 4-hour window)
- `confirmLate()`: a confirmation that arrives after the 30s timeout takes the message out of the retry queue
- `isLifeThreatening`: severity of the current batch; only affects the battery reminder
- File: `queue/MessageQueueManager.kt`

### AdaptiveSendController (state machine)
Three states:
- MULTI_THREADED: parallel sends, 0ms delay (minimum 150ms via RateLimiter)
- SEQUENTIAL: serial sends, 200ms delay
- LAZARUS: retry sends, 200ms delay

Transitions:
- MULTI_THREADED → SEQUENTIAL: 3 consecutive failures
- SEQUENTIAL → MULTI_THREADED: 5 consecutive successes
- SEQUENTIAL → LAZARUS: primary queue exhausted
- LAZARUS → SEQUENTIAL: retry phase complete
- File: `queue/AdaptiveSendController.kt`

### RateLimiter
- Enforces minimum 150ms between all SMS sends (carrier compliance)
- Adaptive delay from AdaptiveSendController layered on top
- File: `utils/RateLimiter.kt`

### SmsSender (real sends)
- Sends SMS via Android SmsManager
- Runtime SEND_SMS permission check before each send
- Splits long messages into multipart SMS automatically
- Appends: "Reply: 1=Safe, 2=Safe+updates, 3=EMERGENCY"
- 30-second PendingIntent timeout - timeout = treated as failure (Lazarus will retry)
- `OutageHold` keeps a text in the app's queue while the phone has no signal and no Wi-Fi. A text handed over then is kept by the phone's messaging app, even through a restart, and arrives as a second copy. Airplane mode holds it for as long as it is on; otherwise the hold ends after 10 minutes, in case the phone reports its signal wrongly
- `UnconfirmedTexts` holds back a second copy of a text Android accepted but has not reported on
- Reports results to AdaptiveSendController
- File: `service/SmsSender.kt`

### PhoneSignal
- Tells the sender whether the phone has signal, Wi-Fi (texts can go out over Wi-Fi calling) or neither, and tells the retry system when the signal returns
- Wi-Fi check needs `ACCESS_NETWORK_STATE`, which Android grants without asking
- File: `service/PhoneSignal.kt`

### MockSmsSender (debug mode only)
- Simulates SMS sending with configurable failure rate
- Uses DebugSimulator to inject failures
- Not active in production builds
- File: `utils/MockSmsSender.kt`

### EmergencySendingService (foreground service)
- Foreground service with live status notification
- Processes primary queue, then retry queue (Lazarus)
- Updates notification per message: "Sending…", "Sent ✓", "Failed ✗", "Retrying…"
- Stops automatically when all queues are empty
- If Android refuses foreground priority, it keeps sending and shows a notification to tap
- File: `service/EmergencySendingService.kt`

### Resuming unsent messages
- `EmergencyApp.resumeUnsent()` loads messages a dead process left in Room and starts the service; it does nothing when nothing is unsent
- Called from `EmergencyApp.onCreate`, `BootReceiver` (reboot, app update) and `MainActivity.onResume`
- Messages queued more than 4 hours ago are marked failed and the user is notified; test messages are deleted
- Stop deletes the saved messages, so they never come back

### LazarusRetrySystem
- Activated when primary queue exhausted but retry queue has failures
- No retry-count limit - failed messages go to the end of the retry queue and are given up 4 hours after they were queued
- Wait between passes (Keep Trying = ON): 5s, doubling to 5 minutes, back to 5s after any success
- When the signal returns, the wait ends at once and starts over at 5s
- The wait ends early when new messages arrive, the retry queue empties or Keep Trying is turned off; new messages are sent first
- Exits when the retry queue is empty, new messages are waiting, or Keep Trying = OFF (after one pass; the rest is marked failed)
- `SendWakeLock` keeps the CPU awake while sending and lets the phone sleep during waits of 1 minute or more, woken by an alarm. In deep sleep Android may deliver that alarm several minutes late
- `BatteryAdvice` adds a "save your battery" line to the notification and the sending popup: after 1 minute of retrying for a life-threatening alert, after 30 minutes otherwise
- File: `service/LazarusRetrySystem.kt`

### SmsDeliveryReceiver
- BroadcastReceiver for SMS_SENT and SMS_DELIVERED
- Maps callback IDs to responses via ConcurrentHashMap
- Reports: OK, GENERIC_FAILURE, NO_SERVICE, NULL_PDU, RADIO_OFF
- File: `service/SmsDeliveryReceiver.kt`

---

## RESPONSE TRACKING

### SmsResponseReceiver
- Listens for incoming SMS during active listen window
- Global window: starts at first send, duration = replyListenHours setting (1–24h)
- Per-contact window: 1 minute after first response from that contact; an urgent reply always gets through
- Parses codes: "1"=Safe, "2"=Updates, "3"=Emergency
- Maps phrases: "safe"/"ok"→1, "urgent"/"help"/"sos"→3 unless negated, "keep me updated"→2
- Priority: 3 > 2 > 1 (Emergency always wins, cannot be downgraded)
- Ignores messages from numbers not in recipients list
- Stores ResponseRecord in database
- File: `service/SmsResponseReceiver.kt`

### ResponseRecord
- scenarioId, phoneNumber, recipientName, responseCode (1/2/3), receivedAt
- Unique constraint on (scenarioId, phoneNumber) - one record per contact per scenario
- File: `model/ResponseRecord.kt`

---

## FORCE SEND ABUSE SYSTEM

### ForceSendAbuseTracker
Hidden point system that detects manual send abuse:

Point accrual per force send (based on time since last send):
- ≤ 20 seconds: +25 points
- ~1 minute: ~18 points
- ~3 minutes: ~4 points
- ≥ 5 minutes: +1 point (min)
- First ever send: +1 point

Passive decay:
- Normal: −1 point / 30 seconds
- At 75+ points: −1 point / 60 seconds
- At 3rd+ lockout: −1 point / 30 minutes

Tiers:
- 0 points: NONE
- 1–24: CAPTCHA_ONLY
- 25–74: MEDIUM_WARNING (banner: "for emergency use")
- 75–99: HIGH_WARNING (banner: "not for group messaging")
- 100+: HARD_LOCKOUT (timed block)

Lockout escalation:
- 1st: 1 hour, reset to 50 pts
- 2nd: 3 hours, reset to 75 pts
- 3rd+: 24 hours, extended slow decay, no reset

One-time override available on 1st lockout only (genuine emergency escape).
File: `utils/ForceSendAbuseTracker.kt`

---

## LOGGING SYSTEM

### AppLogger
- Async fire-and-forget logging to Room database
- Never blocks the caller
- Prunes to 500 entries (oldest deleted first)
- File: `utils/AppLogger.kt`

### LogEntry
- id, timestamp, eventType, description
- Displayed in Logs section of Dashboard
- File: `model/LogEntry.kt`

### PastAlert
- messageContent (500 char max), triggeredAt, source ("cell_broadcast"/"alert"/"notification"/"manual"), scenariosTriggered
- Source values: `"cell_broadcast"` = WEA/CMAS/ETWS broadcast; `"alert"` = EAS companion notification from known package; `"notification"` = keyword-triggered non-EAS notification; `"manual"` = force send
- Logged for ALL system emergency alerts, regardless of whether they triggered; non-EAS notifications only logged when they actually caused a trigger
- File: `model/PastAlert.kt`

### ContactSendHistory
- Tracks which contacts have been sent to (for dedup and history)
- File: `model/ContactSendHistory.kt`

### BlockPhrase
- User-defined phrase that suppresses a keyword trigger even when keywords match
- Evaluated in `FalseAlarmDetector.isBlockedDespiteKeywordMatch(content, userBlockPhrases)` for keyword-gated scenarios
- Any language supported
- File: `model/BlockPhrase.kt`

### BlockPhrasePresets
- 35 region presets (ISO 3166-1 alpha-2), each with a list of normalized test/drill phrases in the local language(s)
- Used by BlockPhrasePresetPicker to offer one-tap "add all" or per-phrase add
- Phrases stored pre-normalized: Latin lowercase with diacritics stripped; non-Latin in NFC Unicode form
- File: `ui/BlockPhrasePresets.kt`

### RegionalTriggerPresets
- 22 language groups, each with 14 WEA/EAS scenario categories in alphabetical order
- Categories: AMBER Alert, Chemical/Hazmat, Earthquake, Flood, General Emergency, Hurricane/Cyclone, Nuclear/Radiological, Nuclear Missile Strike, Severe Thunderstorm, Tornado, Tsunami, Volcano, Wildfire, Winter Storm
- "Hurricane" becomes "Typhoon" for JP/KR/CN/TW/ID and "Cyclone" for IN (Hindi)
- Used by the trigger preset picker in TriggerInput; region resolved via localizedTriggerPresets(regionCode)
- File: `ui/RegionalTriggerPresets.kt`

---

## PERSISTENCE LAYER

### AppDatabase (Room)
- Entities: Scenario, ResponseRecord, PastAlert, ContactSendHistory, LogEntry, BlockPhrase, PendingMessage
- Version: 13
- Migrations: v6→v7 (groups column), v7→v8 (app_logs table), v8→v9 (block_phrases table), v9→v10 (seed block phrases), v10→v11 (pending_messages table), v11→v12 (unique block phrases; duplicates are deleted first), v12→v13 (unlockAt column)
- `fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5)` - pre-beta versions only; v6+ users always migrate safely
- Schema exported to `app/schemas/`; build fails if schema changes without a migration
- File: `model/AppDatabase.kt`

### AppSettings (DataStore)
- IS_FIRST_LAUNCH: Boolean (default true)
- DEBUG_ENABLED: Boolean (default false)
- FAILURE_RATE: Double (default 0.0)
- FORCE_SEQUENTIAL: Boolean (default false)
- WIDE_SPREAD_ENABLED: Boolean (default false)
- LAST_SCENARIO_ID: String (default "")
- THEME: String ("SYSTEM"/"LIGHT"/"GRAY"/"NIGHT")
- REPLY_LISTEN_HOURS: Int (default 1, range 1–24)
- PRESETS_OFFERED: Boolean (default false)
- ALERT_SENSITIVITY: String ("HIGH"/"MEDIUM"/"LOW", default "MEDIUM") - controls FalseAlarmDetector threshold for wildcard scenarios
- File: `utils/AppSettings.kt`

---

## UI LAYER

### MainActivity
- Reads isFirstLaunch from uiState
- If true: shows FirstLaunchScreen (3-page onboarding)
- If false: PermissionHandler + MainScreen
- Theme applied from settings (SYSTEM/LIGHT/GRAY/NIGHT)
- File: `ui/MainActivity.kt`

### MainViewModel
- Central state manager for all UI state
- Holds: MainUiState (current scenario, theme, send state, abuse level, etc.)
- Exposes: allResponses, pastAlerts, logs as StateFlows
- Handles: scenario CRUD, group CRUD, send initiation, abuse tracking, settings sync
- File: `ui/MainViewModel.kt`

### MainScreen
- Tab 0 (Alert System), top to bottom: `WatchStatus`, notices, scenario picker, "When an alert mentions" (TriggerInput), "Text these people" and "With this message" (GroupsSection)
- `LaunchArea` is pinned above the tab bar: send slider, lock, wait between sends, or what is missing; says how many people will be texted
- Tab 1 (Dashboard): ResponseDashboard inline
- Bottom: BrowserTabBar with tab weights animated via animateFloatAsState
- Undo popup (bottom-center, slides up)
- Tutorial steps scroll into view with BringIntoViewRequester
- Files: `ui/MainScreen.kt`, `ui/AlertSystemParts.kt`, `ui/GroupsSection.kt`

### Shared input parts
- `FieldWithButton`: field that opens its editor on tap, with a 56dp button beside it; `RemovableChip`; `InputSheet` (bottom sheet behind every text field, keeps typed text when swiped away); `RenameSheet`
- `PickerField` and `PickerDialog`: choose, add, star, reorder and delete scenarios and groups
- Files: `ui/InputParts.kt`, `ui/NamedListPicker.kt`

### TriggerInput ("When an alert mentions")
- Keyword chips, "Unless it also says" block phrase chips, and the country picker, which chooses the preset lists
- File: `ui/TriggerInput.kt`

### BlockPhrasePresetPicker
- ModalBottomSheet showing block phrase presets for a given region code
- Each phrase row has an Add button; already-added phrases show a check icon and are non-interactive
- "Add All" adds every phrase not yet in the user's block list
- File: `ui/BlockPhrasePresetPicker.kt`

### ResponseDashboard
- Shows: Urgent / Want updates / Safe counts, reply progress bar, per-recipient rows (urgent first) with a Call button that opens the dialer
- Listening timer with Stop button
- Collapsible Logs and Alert history (default collapsed)
- On standby state: card with pulsing dot; empty state with a button to add people
- Status colors: `ui/theme/StatusColors.kt`
- File: `ui/ResponseDashboard.kt`

### ReadinessDialog
- Readiness check: one row per item, each OK, worth checking, or needs fixing, with a button to the right settings page
- `WatchStatus` at the top of the Alert System tab shows the result and opens it
- `ReadinessReader` reads the phone's state; `ReadinessCheck` (no Android calls, unit tested) decides the items
- Read again when the window gains or loses focus and on "Check again"; no polling
- Files: `ui/ReadinessDialog.kt`, `util/ReadinessCheck.kt`, `utils/ReadinessReader.kt`

### SettingsDialog
- Sections: Appearance, Alerts, After sending, Test, Backup, Debug (dev builds only), Help (manual and tutorial)
- File: `ui/SettingsDialog.kt`

### FirstLaunchScreen
- 3-page HorizontalPager (non-swipeable, manual navigation): welcome with disclaimer, permissions, ready
- Next on the permissions page needs the two required permissions
- Permissions are read again when the window gains focus; no polling
- File: `ui/FirstLaunchScreen.kt`

---

## DATA FLOW

```
Cell Broadcast / Notification / Manual
         ↓
EmergencyPackageDetector (trust level)
         ↓
FalseAlarmDetector (8-step)
         ↓
Scenario matching (ALL scenarios evaluated independently)
         ↓
MessageQueueManager (enqueue per group)
         ↓
AdaptiveSendController (MULTI_THREADED → SEQUENTIAL → LAZARUS)
         ↓
RateLimiter (150ms minimum)
         ↓
SmsSender / MockSmsSender
         ↓
SmsDeliveryReceiver (delivery confirmation)
         ↓
SmsResponseReceiver (1/2/3 replies, configurable window)
         ↓
ResponseRecord (database) → ResponseDashboard (UI)
         ↓
AppLogger + PastAlert (always logged, always visible)
```

---

## ARCHITECTURE RULES

- NEVER duplicate logic - reuse existing systems
- Logging BEFORE filtering - always
- Detection must evaluate ALL scenarios independently (not just current)
- Automatic scenario locks end after 4 hours; manual locks stay until reset
- UI must reflect actual system state - no fake states
- Soft failures everywhere - no crash under any input
- Both entry points (broadcast + notification) share the same detection + queue path

---

## FINAL PRINCIPLE

Simple systems are reliable systems.
