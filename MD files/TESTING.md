# TESTING.md

## Purpose
Defines how to test Red Rocket. Every system must be verified before any release or after any significant change.

---

## TESTING RULES

1. NEVER skip tests after making changes
2. Test on a REAL DEVICE - not emulator only
3. Test with device LOCKED and UNLOCKED
4. Test BOTH triggered and non-triggered paths
5. If ANY crash occurs → fix before continuing

---

## TEST CATEGORIES

1. Crash Safety
2. Detection Pipeline
3. False Alarm Prevention
4. Messaging Pipeline
5. Response Tracking
6. Force Send & Agreement
7. Adaptive Send & Lazarus
8. UI / UX
9. Logging & Alert History
10. Edge Cases
11. Performance

---

## 1. CRASH SAFETY (CRITICAL)

Test every invalid input path:

**Response inputs:**
- "1" → Safe logged
- "2" → Updates logged
- "3" → Emergency logged
- "4" → ignored, no crash
- "999" → ignored, no crash
- "0" → ignored, no crash
- "" (empty) → ignored, no crash
- Random text → ignored, no crash
- Very long string → ignored, no crash

**Notification content:**
- Null title → handled, no crash
- Null text → handled, no crash
- Empty notification → skipped cleanly

**Scenarios:**
- Scenario with no groups → isValid() = false, not triggered
- Scenario with groups but no recipients → isValid() = false, not triggered
- Scenario with no message → isValid() = false, not triggered
- Scenario with all fields → isValid() = true

---

## 2. DETECTION PIPELINE

Test each FalseAlarmDetector step:

**Step 1 - Hard Override (trusted source + extreme danger):**
- Simulated cell broadcast: "Ballistic missile inbound. Seek immediate shelter." → TRIGGER
- Simulated cell broadcast: "Nuclear threat detected. Evacuate immediately." → TRIGGER

**Step 2 - Override Phrase:**
- "This is not a test. Take shelter." → TRIGGER regardless of source

**Step 3 - Hard Block:**
- "This is a test of the emergency alert system" → NOT trigger, log as GREEN
- "This is only a test" → NOT trigger
- "Drill in progress" → NOT trigger

**Step 4–5 - Score:**
- "Take shelter now. Destructive winds approaching. EMERGENCY." → TRIGGER (score ≥ 6)
- "Weather advisory: some gusty winds possible" → NOT trigger (score < 6)
- User keyword present + moderate action phrase → TRIGGER

**Step 6 - Structural Fail-Safe:**
- Trusted source + short message with "emergency" and location → TRIGGER

---

## 3. FALSE ALARM PREVENTION

- EAS test broadcasts → logged as GREEN, never trigger
- AMBER alerts → logged, never trigger, even with "amber alert" as a keyword
- "Send on Test Alerts" on → a test cell broadcast sends messages starting "TEST ONLY" from every unlocked scenario, also those with keywords, once per contact; the scenarios stay unlocked
- "Send on Test Alerts" off → a test cell broadcast sends nothing and shows "Red Rocket heard the test alert" with the readiness result
- "This is not a test" in same message as "this is a test" → TRIGGER (Step 2 wins)
- Weather watch/advisory without action language → NOT trigger
- System audio routing notification ("You're hearing another device") → silently ignored, not logged

---

## 4. MESSAGING PIPELINE

**Queue:**
- Enqueue 1 message → processes correctly
- Enqueue 10 messages → all process without loss
- Enqueue then close app → service continues in foreground

**Adaptive states:**
- Simulate 5 consecutive failures → verify state switches to SEQUENTIAL
- Simulate 5 consecutive successes from SEQUENTIAL → verify returns to MULTI_THREADED
- Force sequential toggle → verify stays in SEQUENTIAL regardless of success/failure count

**Rate limiter:**
- Verify minimum 150ms between sends (check log timestamps)

**Mock sending (debug):**
- Set failure rate 0% → all succeed
- Set failure rate 50% → approximately half fail
- Set failure rate 100% → all fail, Lazarus activates

---

## 5. RESPONSE TRACKING

**Basic codes:**
- Send "1" from recipient → Safe count increases, per-contact shows "Safe"
- Send "2" from recipient → Updates count increases
- Send "3" from recipient → Urgent count increases, card pulses red

**Priority:**
- Contact sends "1" then "3" → stays at Urgent (3 cannot be downgraded)
- Contact sends "3" then "2" → stays at Urgent

**Phrase mapping:**
- "safe" → Safe (1)
- "ok" → Safe (1)
- "help" → Urgent (3)
- "sos" → Urgent (3)
- "urgent" → Urgent (3)
- "I don't need help", "no help needed" → not urgent
- "safe", then "help" within a minute → Urgent (3)

**Non-recipient rejection:**
- Message from unknown number → ignored, no crash, not added to dashboard

**Window behavior:**
- After replyListenHours expires → responses no longer accepted
- Stop Listening button → window closes immediately, responses no longer accepted

**Dashboard:**
- Progress bar updates correctly as responses come in
- Elapsed listen time ticks correctly (HH:MM:SS)

---

## 6. FORCE SEND & AGREEMENT

**Captcha:**
- Correct captcha → proceed to countdown
- Wrong captcha → rejected, new captcha generated
- Cancel from captcha dialog → no send initiated

**Countdown:**
- 5 seconds display correctly
- Cancel during countdown → no messages sent

**No time locks:**
- Send by hand several times in a row, unlocking the plan each time → every send starts; no "Too many sends", no "Ready in N s"
- A phone updated from a version that had locked it for 24 hours → the next send starts

**Agree page:**
- New install and updated install, new look and Classic → the app opens on the Disclaimer with "I agree"; Back leaves the app
- After "I agree" → the page never shows again, also after a restart
- Alert arrives before anyone agreed → texts go out

---

## 7. ADAPTIVE SEND & LAZARUS

- Start with clean queue, all succeeds → MULTI_THREADED throughout
- Force 5 failures → transitions to SEQUENTIAL, verify in logs
- 5 successes from SEQUENTIAL → transitions back to MULTI_THREADED
- All primary queue fails → Lazarus activates
- Keep Trying = ON → Lazarus retries for 4 hours, with waits growing from 5 seconds to 5 minutes
- Airplane mode on during a send, screen off for 30 minutes, airplane mode off → messages go out within about 15 minutes
- Retrying for 1 minute after a life-threatening alert → battery reminder in the notification and popup
- Hide on the sending popup → rest of the app usable, bar at the bottom shows it again
- Keep Trying = OFF → Lazarus stops after current pass
- Messages eventually deliver on retry → success count increments
- Status notification updates per message state

**Resuming after a restart** (start a send in airplane mode, then):
- Reboot, unlock, airplane mode off → messages go out without opening the app
- Same on Android 15+ without the battery exemption → "messages NOT sent yet" notification; tapping it sends
- Install an update over the app → messages go out
- Force Stop, then open the app → messages go out
- Press Stop, then reboot → nothing is sent
- Reboot, unlock more than 4 hours after the send → nothing is sent, "Emergency messages were NOT sent" notification
- Each contact gets the text once

---

## 8. UI / UX

**Buttons:**
- Recipients "+", Trigger "+", Upload button → all 56×56dp, identical appearance
- No misalignment in any screen orientation

**Text inputs:**
- Tap message box → ModalBottomSheet slides up, keyboard appears, field focused
- Dismiss by tapping outside → content saved
- Long text entry → no cursor jump, no text reset

**Tabs:**
- Click Alert System → smooth weight animation, highlight on tab
- Click Dashboard → smooth animation, unread dot clears
- No flash, no stutter

**Dashboard:**
- No recipients: "Nobody to hear from yet" with an "Add people" button
- Recipients configured, not listening: "On standby" card with pulsing dot
- Actively listening: timer + Stop button at top
- Logs section: collapsed by default, expand/collapse works
- Alert History section: collapsed by default, expand/collapse works
- Clear buttons ask first, then work
- Call button opens the dialer with the right number

**Undo popup:**
- Appears after recipient removed / keyword removed
- Auto-dismisses in 5 seconds
- Undo restores state
- Close button dismisses immediately

---

## 9. LOGGING & ALERT HISTORY

- Every EAS alert logged to PastAlert (triggered OR not)
- Every notification alert logged when system emergency package
- Logs section shows system events with timestamps
- Alert History shows all past alerts with source + triggered scenarios
- Clearing logs → Logs section shows empty state
- Clearing alerts → Alert History shows empty state
- Neither section disappears from layout

---

## 10. EDGE CASES

**Locked device:**
- Trigger alert with screen locked → detection fires, messages sent if permissions allow

**Scenario locked:**
- Alert arrives matching locked scenario → silently skipped
- 4 hours after an automatic send → unlocked, also if the app was closed
- Unlock via Reset button → scenario fires on next matching alert

**Multiple rapid alerts:**
- Two alerts arrive within 1 second → both evaluated, both logged, no crash

**Multiple scenarios:**
- 3 scenarios configured, 2 match → both trigger independently, all groups enqueued

**Bilingual alert (EN/FR):**
- "Alerte: prendre un abri maintenant" → detected correctly via French phrases
- Mixed EN/FR alert → both sets of phrases evaluated

**Empty scenario list:**
- No scenarios → no crash on alert receipt
- First scenario auto-created with default content

**Database corruption / migration:**
- App starts fresh → migrations run, fallback to destructive if needed, no crash

---

## 11. PERFORMANCE

- App running 30+ minutes in background → no excessive battery drain
- Notification listener active → responds within 2 seconds of alert
- 50-message queue → processes without UI lag
- 500 log entries → Logs section scrolls smoothly, pruning works

---

## FINAL CHECKLIST (pre-release)

- [ ] No crashes on any tested input
- [ ] All alerts logged regardless of trigger outcome
- [ ] Test alerts (GREEN) never trigger while "Send on Test Alerts" is off
- [ ] AMBER alerts never trigger
- [ ] "This is not a test" always triggers
- [ ] Lazarus retries for 4 hours with Keep Trying ON
- [ ] Unsent messages resume after a reboot, and those over 4 hours old do not
- [ ] Readiness check shows "Ready" on a set-up phone, and names each of these when switched: SMS permission, notification access, battery exemption, airplane mode, SIM removed, all scenarios locked
- [ ] Two SIMs with none chosen for texts: texts still go out with the screen off
- [ ] Adaptive state transitions work correctly
- [ ] Captcha required for every force send after the first
- [ ] No manual send is locked for a time or made to wait
- [ ] Agree page shows once; alerts text without it
- [ ] Response priority (3 > 2 > 1) enforced
- [ ] All buttons identical size and style
- [ ] All text inputs use ModalBottomSheet
- [ ] Tabs animate smoothly, no flash
- [ ] Logs/Alert History always in layout
- [ ] Works with device locked

---

## FAILURE RULE

If ANY test fails:
→ DO NOT proceed
→ Fix immediately
→ Re-test ALL related systems

If it fails under stress, it fails the user. Test like it matters - because it does.
