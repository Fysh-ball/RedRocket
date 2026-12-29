# UX_RULES.md

## Purpose
Defines strict UX rules to maintain clarity and consistency across every screen.

---

## CORE UX RULE

If a user hesitates, the UI is wrong.

### Few words
People read this app in an emergency.
- One short sentence per idea. If a label says it, don't explain it again.
- Buttons say what happens: "Turn on access", not "OK".
- Sentence case. No ALL CAPS, arrows or emoji in labels.
- Never promise what the app can't know ("You're protected", "All set").

---

## BUTTONS

ALL action buttons must match exactly:
- Size: 56dp × 56dp
- Shape: RoundedCornerShape(12dp)
- Content padding: PaddingValues(0dp)
- Icon size: 28dp
- Container color: MaterialTheme.colorScheme.primary

This applies to ALL of:
- Recipients "+" (add contact)
- Trigger "+" (add keyword)
- Message upload button

No exceptions. Any new action button added must match this spec.

---

## TEXT INPUTS

### Rule: ALL text inputs that accept freeform or multi-word content must use ModalBottomSheet.

Required sheet behavior:
- `skipPartiallyExpanded = true`
- `imePadding()` applied to sheet content column
- `padding(bottom = 16dp)` inside the sheet
- `FocusRequester` with `LaunchedEffect { delay(200); focusRequester.requestFocus() }`
- Dismiss on tap outside → save content (not discard)
- Cancel button discards, Save/Add button confirms

Exception: single-line number-only fields (phone number input in RecipientsInput) may remain inline as TextField.

---

## TABS

Tab bar (BrowserTabBar):
- Two tabs: "Alert System" and "Dashboard", then the settings button
- Tab weights and colors are animated; the selected tab has a `primary` tint
- At large text sizes a label wraps to two lines instead of being cut off
- NO flash
- Unread dot (red, 8dp circle) appears on the Dashboard tab when new responses exist

---

## DASHBOARD LAYOUT

### When inactive (no responses, not listening)
Say whether alerts are being watched, using the real detection state. Never claim to be monitoring while alert access is off.

### When listening
Show the time left and a way to stop.

### When responses received
- Counts: Urgent, Want updates, Safe. Urgent comes first.
- Progress bar: responded / total
- One row per contact: name, status, time and a Call button. Urgent rows are highlighted and on top.
- Clearing replies, logs or history asks first

---

## COLLAPSIBLE SECTIONS

| Section | Default | Controlled by |
|---|---|---|
| Logs | Collapsed | User toggle (Collapse / Show(n)) |
| Alert History | Collapsed | User toggle |

Rules:
- Must NEVER disappear - always present in layout tree
- `AnimatedVisibility` with `fadeIn()/fadeOut()` only inside LazyColumn items
- No `expandVertically` inside LazyColumn (causes scroll jump)
- Clear button for Logs only visible when expanded AND logs non-empty; it asks first
- The header shows the count

---

## SCENARIO DROPDOWN

- Tapping opens the scenario picker (NamedListPicker, shared with groups)
- The pencil renames in a bottom sheet
- "Delete" in the picker starts multi-select
- Drag handle visible - reorder by drag
- Favorite scenarios show star icon, cannot be deleted
- New scenario auto-selected when added

---

## GROUPS SECTION

- Same picker as scenarios: tap to choose, pencil to rename
- Below it: the people in the group, then their message

---

## ALERT SYSTEM LAYOUT ORDER

The page reads as one sentence: "When an alert mentions", "Unless it also says", "Text these people", "With this message".

1. Status line: ready, or what to fix with one button that fixes it. Opens the readiness check.
2. Scenario picker
3. Notices (debug mode, lock, abuse warning)
4. Alert words, phrases to ignore, region
5. Group: people and message
6. Send slider, pinned above the tabs. On short screens or at large text it sits at the end of the page instead.

---

## UNDO POPUP

- Slides up from bottom center
- Surface: inverseSurface background, RoundedCornerShape(24dp)
- Row padding: start=4dp, end=4dp, top=2dp, bottom=2dp
- Contains: Undo TextButton (inversePrimary) + Close IconButton (28dp)
- Auto-dismisses after 5 seconds

---

## SETTINGS DIALOG

Sections in order: Appearance, Alerts, After sending, Test, Backup, Debug (non-production only, after 7 taps on the version), Help, version, Done.

A setting that sends data off the phone or texts real people says so in its own line.

---

## STATUS POPUP

Shown during active send or countdown:
- Says in plain words what is happening: "Sending in 4", "Trying again", "3 sent, 1 failed"
- Progress and elapsed time
- "Keep trying" toggle and "Hide" while retrying
- "Cancel" during the countdown, "Stop" once texts are going out
- Closes only when no text is still in flight

---

## SWIPE TO FORCE SEND

- Fully rounded track with a rocket thumb that leaves a trail
- Always slides left to right, also in right-to-left languages
- Works with TalkBack as a normal action
- Trigger: drag ≥ 85% of track width
- Haptic feedback on confirm
- Spring animation returns thumb to start position
- Disabled appearance when scenario locked or in cooldown

---

## ONBOARDING AND TUTORIAL

- Three pages: welcome, access, next step. Buttons stay in view while the page scrolls.
- If Android no longer asks for a permission, "Allow" opens the app's settings
- Each tutorial step scrolls to what it highlights; the card never hides its own buttons

---

## WHAT TO AVOID

- Hidden actions
- Inconsistent button sizes
- Text fields without clear visual boundaries. On the setup page, chips and the message are shown without a box; tapping them opens a sheet whose text field has one
- AlertDialog for keyboard input
- UI elements that conditionally vanish (hiding is OK, removing is not)
- Scroll positions that jump unexpectedly
- Any animation that feels like a flash or glitch

---

## FINAL PRINCIPLE

Clarity beats style.
Consistency builds trust.
