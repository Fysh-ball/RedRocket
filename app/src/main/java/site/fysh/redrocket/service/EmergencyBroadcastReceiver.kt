package site.fysh.redrocket.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.R
import site.fysh.redrocket.model.PastAlert
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import site.fysh.redrocket.util.AlertSensitivity
import site.fysh.redrocket.util.FalseAlarmDetector
import site.fysh.redrocket.util.TestAlertGate
import site.fysh.redrocket.util.RegionSettings
import site.fysh.redrocket.utils.AppLogger
import site.fysh.redrocket.utils.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives system emergency broadcasts (Cell Broadcasts / WEA / CMAS / ETWS).
 *
 * Multi-scenario: ALL scenarios are evaluated independently against the incoming
 * broadcast. Each scenario that matches (and is valid + unlocked) is enqueued and
 * sent simultaneously. Scenarios that do not match are unaffected.
 *
 * Uses goAsync() so Android keeps the process alive for the full duration of the
 * coroutine - prevents premature process death for manifest-registered receivers.
 */
class EmergencyBroadcastReceiver : BroadcastReceiver() {
    private val TAG = "EmergencyReceiver"

    companion object {
        /** All known intent extra keys OEMs use for the cell broadcast message body. */
        private val MESSAGE_BODY_KEYS = listOf(
            "android.telephony.SmsCbMessage.messageBody",   // AOSP standard
            "messageBody",                                    // Common shorthand
            "message",                                        // Some OEM variants
            "body",                                           // Samsung on older builds
            "cb_message",                                     // MediaTek
            "com.android.cellbroadcastreceiver.CB_MESSAGE",  // AOSP alternate
            "gsm.cb.message",                                 // GSM layer
            "pdu"                                             // Raw PDU fallback (string)
        )
    }

    /**
     * Extracts the cell broadcast message body by trying all known intent extra keys.
     * Returns the first non-blank value, or empty string if none found.
     */
    private fun extractMessageBody(intent: Intent?): String {
        if (intent == null) return ""
        val extras = intent.extras ?: return ""

        for (key in MESSAGE_BODY_KEYS) {
            val value = extras.getString(key)
            if (!value.isNullOrBlank()) {
                Log.d(TAG, "Extracted CB body from key: $key")
                return value
            }
        }

        // Last resort: try to get the SmsCbMessage object and call getMessageBody()
        try {
            val cbMessage = extras.get("message")
            if (cbMessage != null) {
                val method = cbMessage.javaClass.getMethod("getMessageBody")
                val body = method.invoke(cbMessage) as? String
                if (!body.isNullOrBlank()) {
                    Log.d(TAG, "Extracted CB body via SmsCbMessage.getMessageBody()")
                    return body
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "SmsCbMessage reflection failed: ${e.message}")
        }

        Log.d(TAG, "No message body found in extras keys: ${extras.keySet()}")
        return ""
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        Log.i(TAG, "Received broadcast action: $action")

        val pendingResult = goAsync()
        // Same fail-safe posture as the notification listener: the wakelock is a
        // reliability aid, never a precondition for processing a cell broadcast.
        //
        // Unwrapped this is worse here than in the listener. onReceive has no outer
        // try/catch, so a throw propagates out with the goAsync() pendingResult above
        // already outstanding, which crashes the process and violates rule 2. The
        // radio path is the primary, never-gated path; it must not be able to die
        // because the power manager said no.
        val wakeLock = try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            powerManager?.newWakeLock(
                android.os.PowerManager.PARTIAL_WAKE_LOCK, "RedRocket:BroadcastProcessing"
            )?.also { it.acquire(30_000L) }  // max 30s, auto-releases as safety net
        } catch (e: Exception) {
            Log.e(TAG, "Wakelock unavailable - processing broadcast without it", e)
            null
        }
        val app = context.applicationContext as EmergencyApp

        val messageBody: String = runCatching { extractMessageBody(intent) }.getOrElse { "" }
        if (site.fysh.redrocket.BuildConfig.DEBUG) Log.i(TAG, "Cell broadcast body: ${messageBody.take(100)}")

        app.appScope.launch(Dispatchers.IO) {
            try {
                // Log FIRST - before any DB operations that might time out (BUG-025),
                // and before dedup. This ensures PastAlert is always recorded even if
                // later loads stall.
                val alertRowId = app.database.pastAlertDao().insertAlertAndGetId(
                    PastAlert(
                        messageContent = messageBody.ifBlank { "[Cell broadcast - no text body]" },
                        source = "cell_broadcast",
                        scenariosTriggered = ""
                    )
                )
                if (messageBody.isNotBlank()) {
                    AppLogger.log(app.database, app.appScope, "emergency_detected",
                        "Cell broadcast: ${messageBody.take(120)}")
                }

                // Dedup gates the SEND, not the LOG. Both copies of a duplicated
                // broadcast leave their own trace; only one proceeds to trigger.
                // scenariosTriggered stays empty because no send fired, which keeps
                // the row prunable like any other untriggered row.
                if (!site.fysh.redrocket.util.BroadcastDeduplicator.shouldProcess(messageBody)) {
                    Log.i(TAG, "Duplicate broadcast within 30s window - logged, send suppressed")
                    return@launch
                }

                // goAsync() has a 10s system limit. Timeout budget: 3s + 1s + 1s + 3s = 8s max.
                // If adding more DB ops, reduce individual timeouts so total stays under 9s.
                val allScenarios = withTimeoutOrNull(3_000L) {
                    app.database.scenarioDao().getScenariosForSending()
                } ?: run {
                    Log.w(TAG, "DB timeout loading scenarios - cell broadcast ignored")
                    return@launch
                }
                Log.i(TAG, "Evaluating ${allScenarios.size} scenario(s) against cell broadcast")
                val isTest = FalseAlarmDetector.isTestAlert(messageBody)

                // Check SEND_SMS permission before proceeding
                if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.SEND_SMS)
                    != PackageManager.PERMISSION_GRANTED) {
                    Log.e(TAG, "SEND_SMS permission revoked - cannot send emergency messages")
                    AppLogger.log(app.database, app.appScope, "permission_error",
                        "Cell broadcast received but SEND_SMS permission is revoked")
                    if (isTest) NotificationHelper.showTestAlertHeard(app, allScenarios)
                    return@launch
                }

                // Read sensitivity - fail safely to MEDIUM
                val sensitivityStr = withTimeoutOrNull(1_000L) {
                    app.settings.alertSensitivity.first()
                } ?: "MEDIUM"
                val sensitivity = try { AlertSensitivity.valueOf(sensitivityStr) } catch (_: Exception) { AlertSensitivity.MEDIUM }

                // Off by default. Read only for tests, so a real alert never waits for it.
                val isTestSend = isTest &&
                    withTimeoutOrNull(1_000L) { app.settings.allowTestAlerts.first() } == true

                // Load user-defined block phrases (any language).
                // Timeout guards against a slow DB stalling the goAsync() window.
                val userBlockPhrases = withTimeoutOrNull(3_000L) {
                    app.database.blockPhraseDao().getAllOnce().map { it.phrase }
                } ?: emptyList()

                var triggeredCount = 0
                var testClaimed = false
                val triggeredNames = mutableListOf<String>()
                val enqueuedTexts = mutableSetOf<Pair<String, String>>()
                val bodyLower = FalseAlarmDetector.normalize(messageBody)

                for (scenario in allScenarios) {
                    // Skip invalid scenarios (no message or no recipients)
                    if (!scenario.isValid()) {
                        Log.d(TAG, "Scenario '${scenario.name}' skipped - invalid (missing message or recipients)")
                        continue
                    }

                    // Skip locked scenarios
                    if (scenario.isLocked) {
                        Log.i(TAG, "Scenario '${scenario.name}' is LOCKED - trigger silently ignored.")
                        AppLogger.log(app.database, app.appScope, "scenario_locked_skip",
                            "Scenario '${scenario.name}' trigger skipped - scenario is locked")
                        continue
                    }

                    val keywords = scenario.description
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }

                    // TRIGGER DECISION
                    //
                    // The Hard Block ("this is a test / drill") always applies,
                    // regardless of whether keywords are configured.
                    //
                    // - Has keywords: user's keyword is authoritative - if it matches and the
                    //   content is not blocked by a test phrase, trigger.
                    // - No keywords: scenario fires on any real cell broadcast, but content
                    //   quality is checked with FalseAlarmDetector so sensitivity controls
                    //   how broadly it fires (HIGH catches watches/advisories, LOW only
                    //   life-threatening events). Test blocks still apply here.
                    // - Allowed test: keywords are skipped, because a test never names a real danger.
                    val keywordMatches = keywords.isEmpty() || isTestSend ||
                        keywords.any { kw -> FalseAlarmDetector.keywordMatchesContent(kw, bodyLower) }

                    val shouldTrigger = when {
                        !keywordMatches -> false
                        FalseAlarmDetector.isBlockedDespiteKeywordMatch(messageBody, userBlockPhrases, isTestSend) -> false
                        keywords.isNotEmpty() && !isTestSend -> true  // keyword matched + not blocked = trigger
                        else -> FalseAlarmDetector.shouldTrigger(  // no-keyword or test: use sensitivity
                            messageBody, emptyList(), isTrustedSource = true, sensitivity = sensitivity,
                            allowTestAlerts = isTestSend
                        )
                    }

                    if (!shouldTrigger) {
                        Log.i(TAG, "Scenario '${scenario.name}' suppressed - blocked or below sensitivity threshold")
                        continue
                    }

                    // A test must not lock the scenario: a real alert may follow it.
                    // Otherwise atomically lock the scenario. If another trigger path (e.g. EmergencyNotificationListener)
                    // already locked it in a concurrent call, rowsUpdated == 0 and we skip to prevent
                    // duplicate sends to all recipients.
                    if (isTestSend && !testClaimed) testClaimed = TestAlertGate.tryAcquire()
                    val claimed = if (isTestSend) testClaimed
                        else app.database.scenarioDao().lockIfUnlocked(scenario.id) > 0
                    if (!claimed) {
                        Log.i(TAG, "Scenario '${scenario.name}' already claimed by concurrent trigger - duplicate send prevented")
                        continue
                    }
                    Log.i(TAG, "[LOCKOUT] Scenario '${scenario.name}' ${if (isTestSend) "sending for a test, not locked" else "locked after cell broadcast trigger"}.")

                    // Trigger this scenario
                    Log.i(TAG, "TRIGGERED scenario '${scenario.name}' - enqueuing ${scenario.allRecipients().size} recipient(s)")
                    AppLogger.log(app.database, app.appScope, "scenario_triggered",
                        "Scenario '${scenario.name}' triggered by cell broadcast${if (isTestSend) " (TEST alert)" else ""}")

                    for (group in scenario.groups) {
                        if (group.recipients.isNotEmpty() && group.message.isNotBlank()) {
                            val deduped = group.recipients.filter { r ->
                                val norm = site.fysh.redrocket.util.normalizePhone(r.phoneNumber, RegionSettings.effectiveRegion)
                                enqueuedTexts.add(norm to group.message)  // returns false if already in set
                            }
                            if (deduped.isNotEmpty()) {
                                app.queueManager.enqueueScenario(
                                    deduped,
                                    if (isTestSend) FalseAlarmDetector.markAsTest(group.message) else group.message,
                                    scenario.id
                                )
                                AppLogger.log(app.database, app.appScope, "group_processed",
                                    "Group '${group.name}' - ${deduped.size} contact(s) queued")
                            }
                        }
                    }
                    triggeredNames.add(scenario.name)
                    triggeredCount++
                }

                // Back-fill triggered scenario names so Alert History can display them
                if (triggeredCount > 0) {
                    if (!isTestSend) app.queueManager.noteSeverity(FalseAlarmDetector.isLifeThreatening(messageBody))
                    app.database.pastAlertDao().updateScenariosTriggered(
                        alertRowId, triggeredNames.joinToString(",")
                    )
                    Log.i(TAG, "$triggeredCount scenario(s) triggered - starting response listener and sending service")
                    SmsResponseReceiver.startListening()
                    EmergencySendingService.startService(context)
                } else {
                    Log.i(TAG, "No scenarios triggered by this cell broadcast")
                    if (isTest) {
                        if (!TestAlertGate.sentRecently()) NotificationHelper.showTestAlertHeard(app, allScenarios)
                    } else if (allScenarios.isEmpty() || allScenarios.none { it.isValid() }) {
                        val nm = context.getSystemService(android.app.NotificationManager::class.java)
                        val notif = androidx.core.app.NotificationCompat.Builder(context, "emergency_sending_channel")
                            .setSmallIcon(R.drawable.ic_notification)
                            .setContentTitle("Emergency Broadcast Received")
                            .setContentText("No scenarios configured. Open Red Rocket to set up.")
                            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                            .setAutoCancel(true)
                            .build()
                        nm?.notify(9999, notif)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error processing cell broadcast", e)
                AppLogger.log(app.database, app.appScope, "alert_failed",
                    "Cell broadcast could not be processed, texts may not have been sent: $e")
            } finally {
                if (wakeLock?.isHeld == true) wakeLock.release()
                pendingResult.finish()
            }
        }
    }
}
