package site.fysh.redrocket.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import site.fysh.redrocket.BuildConfig
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.model.ResponseRecord
import site.fysh.redrocket.util.RegionSettings
import site.fysh.redrocket.util.maskPhone
import site.fysh.redrocket.util.normalizePhone
import site.fysh.redrocket.utils.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class SmsResponseReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "SmsResponseReceiver"
        private const val CHANNEL_ID = "responses"
        private const val PREFS_NAME = "sms_response_receiver_state"
        private const val KEY_LISTEN_START = "listen_start_time"
        private const val KEY_LISTEN_HOURS = "listen_hours"
        private val notifIdCounter = AtomicInteger(1000)

        /** Default global listening window: 1 hour. Configurable via setListenWindowHours(). */
        @Volatile
        private var globalListenWindowMs: Long = 3_600_000L

        /** Per-contact window: 1 minute after their first response. */
        private const val PER_CONTACT_WINDOW_MS = 60_000L

        /** Timestamp when listening started (0 = not listening). */
        @Volatile
        private var listenStartTime: Long = 0L

        /** Reactive view of listenStartTime - updates on start/stop. */
        private val _listenStartTimeFlow = MutableStateFlow(0L)
        val listenStartTimeFlow: StateFlow<Long> = _listenStartTimeFlow.asStateFlow()

        /** SharedPreferences for persisting listenStartTime across process death. */
        @Volatile
        private var prefs: android.content.SharedPreferences? = null

        /**
         * Must be called once from EmergencyApp.onCreate() to restore persisted state.
         * Safe to call multiple times - subsequent calls are no-ops.
         */
        fun init(context: Context) {
            if (prefs != null) return  // fast path — no lock needed for initial null check
            synchronized(SmsResponseReceiver::class.java) {
                if (prefs != null) return  // re-check under lock: another thread may have initialized first
                val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                // Restore the configured listen duration BEFORE validating the saved timestamp.
                // Without this, a user who set 3 hours would have their active window incorrectly
                // expired on process restart because the hardcoded 1-hour default would be used.
                val configuredHours = p.getInt(KEY_LISTEN_HOURS, 1)
                globalListenWindowMs = configuredHours.coerceIn(1, 24).toLong() * 3_600_000L
                val saved = p.getLong(KEY_LISTEN_START, 0L)
                // Restore only if the saved window is still within the configured listen duration
                if (saved > 0L && System.currentTimeMillis() - saved < globalListenWindowMs) {
                    listenStartTime = saved
                    _listenStartTimeFlow.value = saved
                    Log.i(TAG, "Restored listen window from SharedPreferences (started ${(System.currentTimeMillis() - saved) / 1000}s ago)")
                }
                prefs = p  // assign last so the fast-path null check above remains safe

                // Create the notification channel once here to avoid a Binder IPC call
                // on every incoming SMS response inside showNotification().
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val nm = context.applicationContext
                        .getSystemService(android.app.NotificationManager::class.java)
                    val ch = android.app.NotificationChannel(
                        CHANNEL_ID,
                        "Response Notifications",
                        android.app.NotificationManager.IMPORTANCE_HIGH
                    ).apply { description = "Notifications for SMS responses received" }
                    nm?.createNotificationChannel(ch)
                }
            }
        }

        /**
         * Per-contact tracking: normalizedPhone -> timestamp of first response.
         * Once set, the contact has PER_CONTACT_WINDOW_MS to update their answer.
         * After that, only an urgent reply (3) from that contact still counts.
         * Thread-safe: BroadcastReceiver may be called from multiple Binder threads.
         */
        private val contactFirstResponseTime = ConcurrentHashMap<String, Long>()

        /**
         * Tracks whether a contact's listening window has permanently expired.
         * Once expired, only urgent replies are processed for that contact.
         */
        private val contactExpired = ConcurrentHashMap.newKeySet<String>()

        /**
         * Highest response code seen per contact in this listening session (3 > 2 > 1).
         * An Urgent reply must never be hidden by a later "1" or "2".
         */
        private val contactHighestCode = ConcurrentHashMap<String, Int>()

        /** Contacts already sent the "Call 911" text in this listening session. */
        private val autoReplied = ConcurrentHashMap.newKeySet<String>()

        /**
         * Call this when messages start sending to begin the 1-hour global listening window.
         * If already listening, refreshes the global window without resetting per-contact state
         * (prevents wiping a contact's 1-minute window during a resend).
         */
        /**
         * Configure the global listening window duration.
         * Called from ViewModel when the user changes the "reply listen hours" setting.
         */
        fun setListenWindowHours(hours: Int) {
            val clamped = hours.coerceIn(1, 24)
            globalListenWindowMs = clamped.toLong() * 3_600_000L
            // Persist so init() can restore the correct window on next process start
            // without waiting for the ViewModel to push the DataStore value.
            prefs?.edit()?.putInt(KEY_LISTEN_HOURS, clamped)?.apply()
            Log.i(TAG, "Global listen window set to ${clamped}h (${globalListenWindowMs}ms)")
        }

        fun startListening() {
            val now = System.currentTimeMillis()
            synchronized(SmsResponseReceiver::class.java) {
                if (!isListening()) {
                    contactFirstResponseTime.clear()
                    contactExpired.clear()
                    contactHighestCode.clear()
                    autoReplied.clear()
                    Log.i(TAG, "Response listening STARTED (fresh). Global window: ${globalListenWindowMs / 60_000}min")
                } else {
                    Log.i(TAG, "Response listening window REFRESHED (per-contact state preserved)")
                }
                listenStartTime = now
                _listenStartTimeFlow.value = now
                prefs?.edit()?.putLong(KEY_LISTEN_START, now)?.apply()
            }
        }

        /**
         * Call when a text was sent. Retries can go on for hours, longer than the listening window, and
         * a contact reached late must still be heard. Keeps per-contact state, and does nothing if the
         * user stopped listening.
         */
        fun extendListening() {
            val now = System.currentTimeMillis()
            synchronized(SmsResponseReceiver::class.java) {
                if (listenStartTime == 0L || now - listenStartTime < EXTEND_MIN_INTERVAL_MS) return
                listenStartTime = now
                _listenStartTimeFlow.value = now
                prefs?.edit()?.putLong(KEY_LISTEN_START, now)?.apply()
            }
        }

        /** Keeps a large send from saving the window once per text. */
        private const val EXTEND_MIN_INTERVAL_MS = 60_000L

        fun isListening(): Boolean {
            if (listenStartTime == 0L) return false
            return System.currentTimeMillis() - listenStartTime < globalListenWindowMs
        }

        /** Returns the timestamp when listening started, or 0 if not listening. */
        fun getListenStartTime(): Long = if (isListening()) listenStartTime else 0L

        /** Immediately stops listening for responses. Does not clear existing response records. */
        fun stopListening() {
            listenStartTime = 0L
            _listenStartTimeFlow.value = 0L
            contactFirstResponseTime.clear()
            contactExpired.clear()
            contactHighestCode.clear()
            autoReplied.clear()
            // commit() is intentional here: if the process dies immediately after stopListening(),
            // apply() might not flush before death, causing listening to incorrectly restore on restart.
            prefs?.edit()?.putLong(KEY_LISTEN_START, 0L)?.commit()
            Log.i(TAG, "Response listening STOPPED manually.")
        }

        private const val NOT_WORDS =
            "(?:not|never|isnt|wasnt|arent|dont|didnt|do not|did not)(?: (?:a|an|any|in|need|needing|get|got|getting|really|that|the|immediate|even))* "

        /** Emergency words that are negated ("not hurt", "no emergency"). For "help" see [NEGATED_HELP]. */
        private val NEGATED_EMERGENCY = Regex(
            "\\b(?:" + NOT_WORDS + "(?:emergency|danger|urgent|hurt|injured|sos)" +
                "|no (?:more |immediate |real )?(?:emergency|danger|urgent)" +
                "|nothing (?:is |was )?(?:too |that |very |really )?urgent|out of danger" +
                "|(?:nobody|no one|noone|none of us)(?: (?:is|was|are|were|got|here))* (?:hurt|injured|in danger)" +
                "|unhurt|uninjured)"
        )

        /**
         * "I don't need help" and its variants. Each one says help is not NEEDED or WANTED. A missing
         * or refused rescue ("no help coming", "can't get help", "they didn't send help") is a call
         * for help, and so is anything unclear ("no need help", "not sure if I need help").
         */
        private val NEGATED_HELP: Regex = run {
            val help = "(?: (?:any|your|the|more|further|other|medical|emergency|urgent|immediate|that))* (?:help|assistance)"
            val dont = "(?:dont|do not|doesnt|does not|didnt|did not|wont|will not|wouldnt|would not|no longer)" +
                "(?: (?:really|actually|currently|even))*(?: (?:think|believe)(?: that)?(?: (?:i|we|he|she|they|anyone))?)?"
            val needed = "(?:needed|required|necessary|wanted)"
            Regex(
                "\\b(?:" + dont + " (?:need|require|want)" + help +
                    "|not (?:in need of|needing|requiring|asking for)" + help +
                    "|(?:nobody|no one|noone|none of us)(?: (?:here|currently|is))* (?:needs?|needed|needing|requires?|wants?)" + help +
                    "|no need (?:for|of)" + help +
                    "|no(?: (?:more|further|medical|immediate))* (?:help|assistance) (?:is |was )?" + needed +
                    "|(?:help|assistance) (?:is not|isnt|was not|wasnt|not|is no longer|no longer) " + needed +
                    "|(?:dont|do not) send" + help +
                    "|(?:no need|(?:dont|do not) need) to (?:call 911|(?:call|send|get)(?: for)?" + help + ")" +
                    "|no help(?: \\|)? (?:thanks|thank you|thx))\\b"
            )
        }

        /** "unsafe", "isn't safe", "don't feel safe", "not okay" - the opposite of a Safe reply. */
        private val NOT_SAFE = Regex(
            "\\bunsafe\\b|" +
                "\\b(?:not|never|isnt|arent|dont|doesnt|wasnt|no longer|nowhere)" +
                "(?: (?:feel|feeling|very|really|entirely|completely|at all|think|believe|know|sure|if|that|its|it is|is|i|im|we|were|are|am|be|all|yet))* " +
                "(?:safe|ok|okay|all good)\\b"
        )

        /** Safe only when nothing else was said - too broad to look for inside a longer message. */
        private val SAFE_EXACT = setOf(
            "ok", "fine", "good", "im ok", "im fine", "i am ok", "i am fine",
            "were ok", "were fine", "we are ok", "we are fine"
        )

        /** Our own outgoing text coming back: quoted replies and "Liked ..." reactions sent as SMS. */
        private val REACTION = Regex(
            "^(?:liked|loved|disliked|laughed at|emphasi[sz]ed|questioned|reacted .{1,12} to|removed an? .{1,20} from) [\"\u201c\u201e\u00ab]"
        )

        /**
         * Parses a response code from the SMS body using normalized keyword matching.
         *
         * Normalization: lowercase → drop apostrophes → other punctuation to spaces → collapse spaces.
         * Priority (highest wins): EMERGENCY (3) > SAFE (1) > UPDATES (2)
         * Returns null if no match - caller should ignore the message safely.
         */
        fun parseResponseCode(body: String): Int? {
            // Exact single-digit codes checked on the raw trimmed body first
            val rawTrimmed = body.trim()
            when (rawTrimmed) {
                "1" -> return 1
                "2" -> return 2
                "3" -> return 3
            }

            val lower = rawTrimmed.lowercase()

            // The alert text itself says "EMERGENCY" and lists all three codes, so a copy of it says
            // nothing about the contact. Only a code typed above the quoted text counts.
            if (REACTION.containsMatchIn(lower)) return null
            if (lower.contains("auto message sent at") || lower.contains("1 = safe")) {
                return lower.lines().first().trim().toIntOrNull()?.takeIf { it in 1..3 }
            }

            // Clause breaks are kept as "|" until negations are removed, so that
            // "No, need help" is not read as "no need [of] help".
            val spoken = lower
                .replace(Regex("['\u2019\u2018`]"), "")
                .replace(Regex("[.,;:!?\\n\\r]+"), " | ")
                .replace(Regex("[^a-z0-9|]+"), " ")
                .trim()
            // Removed before anything else, so "emergency help" goes as a whole
            val clauses = spoken.replace(NEGATED_HELP, " ")
            fun flatten(s: String) = s.replace("|", " ").replace(Regex(" +"), " ").trim()
            val text = flatten(clauses)
            fun isEmergency(input: String): Boolean {
                val urgentText = flatten(input.replace(NEGATED_EMERGENCY, " "))
                val words = urgentText.split(" ")
                // NOTE: bare "help" is word-boundary matched (not substring) to avoid false positives
                // from "helpful", "helped", "unhelpful", etc. triggering an automatic 911 reply.
                return NOT_SAFE.containsMatchIn(input) ||
                    urgentText.contains("emergency") ||
                    urgentText.contains("danger") ||
                    urgentText.contains("urgent") ||
                    "help" in words ||
                    "sos" in words ||
                    urgentText.contains("s o s") ||
                    urgentText.contains("injured") ||
                    urgentText.contains("hurt") ||
                    urgentText.contains("come now") ||
                    urgentText.contains("call 911") ||
                    urgentText.contains("need assistance")
            }

            // A single valid digit is the contact's chosen code ("help 1" = 1), unless the rest of
            // the message is a fuller call for help: in "I need help, 2 people hurt" the 2 is a head count.
            val digits = rawTrimmed.filter { it.isDigit() }
            val code = digits.singleOrNull()?.takeIf { it in '1'..'3' }?.digitToInt()
            if (code != null) {
                val isHelpPlusCode = text == "help $code" || text == "$code help"
                return if (!isHelpPlusCode && isEmergency(clauses)) 3 else code
            }

            // Priority 1 - EMERGENCY (3): also checked when other digits are present, because an
            // address or "call 911" is not a reply code and must not hide a call for help.
            if (isEmergency(clauses)) return 3
            if (text.isEmpty()) return null

            val saysSafe =
                text.contains("i am safe") ||
                text.contains("im safe") ||
                text.contains("i m safe") ||
                text.contains("we are safe")

            // Other numbers make ordinary chat likely ("okay see you at 5"), so only an
            // explicit statement counts - a wrong "Safe" is worse than no reply.
            if (digits.isNotEmpty()) return if (saysSafe) 1 else null

            // Priority 2 - SAFE (1): checked before UPDATES so "I'm safe, will update you later" = Safe
            // "ok", "fine", "good" require exact message match - too broad as substrings
            val isSafe =
                saysSafe ||
                text.contains("all good") ||
                text.contains("im good") ||
                text.contains("i m good") ||
                text.contains("okay") ||
                text.contains("safe") ||
                text in SAFE_EXACT

            if (isSafe) return 1

            // Priority 3 - UPDATES (2)
            val isUpdates =
                text.contains("update") ||
                text.contains("more info") ||
                text.contains("what s happening") ||
                text.contains("whats happening") ||
                text.contains("what happened") ||
                text.contains("inform me")

            if (isUpdates) return 2

            return null
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "onReceive: action=${intent.action}")

        // Check global listening window FIRST - fast reject if not listening
        if (!isListening()) {
            Log.d(TAG, "Global listening window inactive - ignoring SMS")
            return
        }

        val pending = goAsync()
        val app = context.applicationContext as EmergencyApp

        app.appScope.launch(Dispatchers.IO) {
            try {
                // Re-check inside the coroutine: stopListening() may have been called on a
                // concurrent Binder thread between the outer isListening() check above and now.
                if (!isListening()) {
                    Log.d(TAG, "Global listening window closed before processing began - ignoring SMS")
                    return@launch
                }

                val bundle = intent.extras ?: run {
                    Log.w(TAG, "No extras in intent, ignoring")
                    return@launch
                }

                @Suppress("DEPRECATION")
                val pdus = bundle.get("pdus") as? Array<*> ?: run {
                    Log.w(TAG, "No PDUs found in bundle, ignoring")
                    return@launch
                }

                val format = bundle.getString("format") ?: "3gpp"
                val messages = pdus.mapNotNull { pdu ->
                    try {
                        SmsMessage.createFromPdu(pdu as ByteArray, format)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to parse PDU", e)
                        null
                    }
                }

                val sender = messages.firstOrNull()?.originatingAddress ?: run {
                    Log.w(TAG, "Could not determine sender address, ignoring")
                    return@launch
                }

                val region = RegionSettings.effectiveRegion
                val normalizedSender = normalizePhone(sender, region)
                val db = app.database

                // Fast reject: only process SMS from known scenario recipients
                val allScenarios = withTimeoutOrNull(5_000L) {
                    db.scenarioDao().getAllScenariosOnce()
                } ?: run {
                    Log.w(TAG, "DB timeout loading scenarios - ignoring SMS from ${maskPhone(normalizedSender)}")
                    return@launch
                }
                val knownPhones = allScenarios
                    .flatMap { it.allRecipients() }
                    .map { normalizePhone(it.phoneNumber, region) }
                    .toSet()

                if (normalizedSender !in knownPhones) {
                    Log.d(TAG, "Sender ${maskPhone(normalizedSender)} not in any scenario - ignoring")
                    return@launch
                }

                val body = messages.joinToString("") { it.messageBody ?: "" }.trim()
                if (BuildConfig.DEBUG) Log.d(TAG, "SMS from sender='$sender', body='$body'")

                val responseCode = parseResponseCode(body) ?: run {
                    Log.d(TAG, "Body (${body.length} chars) is not a recognizable response, ignoring")
                    return@launch
                }

                val now = System.currentTimeMillis()

                // Per-contact window check
                // Someone who said "safe" can be in trouble later, so an urgent reply passes at any time.
                val isUrgent = responseCode == 3
                if (!isUrgent && contactExpired.contains(normalizedSender)) {
                    Log.d(TAG, "Contact ${maskPhone(normalizedSender)} window permanently expired - ignoring")
                    return@launch
                }

                // Atomically record the first response time. putIfAbsent returns null if we
                // just created the entry (first response), or the existing timestamp if already present.
                val existingFirstTime = contactFirstResponseTime.putIfAbsent(normalizedSender, now)
                if (existingFirstTime == null) {
                    Log.i(TAG, "First response from ${maskPhone(normalizedSender)} - 1-minute window started")
                } else {
                    val elapsed = now - existingFirstTime
                    if (elapsed >= PER_CONTACT_WINDOW_MS) contactExpired.add(normalizedSender)
                    if (elapsed >= PER_CONTACT_WINDOW_MS && !isUrgent) {
                        // 1-minute window expired - only urgent replies count from here on
                        Log.d(TAG, "Contact ${maskPhone(normalizedSender)} 1-minute window expired (${elapsed}ms). Stopped listening.")
                        return@launch
                    }
                    Log.d(TAG, "Contact ${maskPhone(normalizedSender)} updating response after ${elapsed}ms (urgent=$isUrgent)")
                }

                val highestCode = contactHighestCode.merge(normalizedSender, responseCode) { a, b -> maxOf(a, b) } ?: responseCode
                if (highestCode > responseCode) {
                    AppLogger.log(db, app.appScope, "response_received",
                        "Later reply $responseCode kept as $highestCode - a more urgent reply is not downgraded")
                    return@launch
                }

                val responseText = when (responseCode) {
                    1 -> "Safe"
                    2 -> "Wants Updates"
                    3 -> "URGENT"
                    else -> "Unknown"
                }

                // Match against ALL scenarios (multi-scenario support)
                Log.d(TAG, "Checking against ${allScenarios.size} scenarios")

                var matched = false
                var notificationShown = false
                for (scenario in allScenarios) {
                    for (recipient in scenario.allRecipients()) {
                        val normalizedRecipient = normalizePhone(recipient.phoneNumber, region)
                        if (normalizedRecipient == normalizedSender) {
                            if (BuildConfig.DEBUG) {
                                Log.i(TAG, "MATCH: recipient=${maskPhone(recipient.phoneNumber)}, scenario='${scenario.name}', code=$responseCode")
                            } else {
                                Log.i(TAG, "MATCH: scenario='${scenario.name}', code=$responseCode")
                            }

                            val record = ResponseRecord(
                                scenarioId = scenario.id,
                                phoneNumber = recipient.phoneNumber,
                                recipientName = recipient.name,
                                responseCode = responseCode,
                                responseText = responseText,
                                receivedAt = now
                            )
                            db.responseRecordDao().insertResponse(record)

                            val displayName = if (recipient.name.isNotBlank()) recipient.name else "Added Number"
                            AppLogger.log(app.database, app.appScope, "response_received",
                                "Contact '$displayName' replied: $responseText")
                            if (!notificationShown) {
                                showNotification(context, displayName, responseText, responseCode)
                                notificationShown = true
                            }
                            matched = true
                        }
                    }
                }

                // Once per contact and session: urgent replies are always accepted, and a contact
                // sending ten of them should not get ten identical texts back.
                if (matched && isUrgent && autoReplied.add(normalizedSender)) {
                    sendAutoReply(context, sender)
                }

                if (!matched) {
                    Log.d(TAG, "No matching recipient found for sender='${maskPhone(normalizedSender)}'")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error processing SMS response", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun sendAutoReply(context: Context, destination: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "SEND_SMS permission not granted - auto-reply skipped")
            return
        }
        try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION") SmsManager.getDefault()
            }
            val message = "Call 911 if it's a life threatening emergency"
            // Try up to 2 times
            var sent = false
            repeat(2) { attempt ->
                if (sent) return@repeat
                try {
                    smsManager?.sendTextMessage(destination, null, message, null, null)
                    sent = true
                    if (BuildConfig.DEBUG) Log.i(TAG, "Auto-replied to $destination (attempt ${attempt + 1})")
                    else Log.i(TAG, "Auto-reply sent successfully")
                } catch (e: Exception) {
                    Log.e(TAG, "Auto-reply attempt ${attempt + 1} failed", e)
                    if (attempt == 0) delay(1000) // brief wait before retry
                }
            }
            if (!sent) {
                Log.e(TAG, "Auto-reply failed after 2 attempts")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send auto-reply", e)
        }
    }

    private fun showNotification(context: Context, recipientName: String, responseText: String, responseCode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "POST_NOTIFICATIONS permission not granted - response notification suppressed")
            return
        }
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        // Channel is created once in init() — no Binder IPC here on every response.
        val priority = if (responseCode == 3) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH
        val notifId = notifIdCounter.getAndIncrement()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Response Received")
            .setContentText("$recipientName: $responseText")
            .setPriority(priority)
            .setAutoCancel(true)
            .build()

        nm.notify(notifId, notification)
        Log.d(TAG, "Showed notification for $recipientName: $responseText")
    }
}
