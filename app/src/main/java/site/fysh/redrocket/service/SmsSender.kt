package site.fysh.redrocket.service

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import site.fysh.redrocket.BuildConfig
import site.fysh.redrocket.queue.AdaptiveSendController
import site.fysh.redrocket.util.maskPhone
import site.fysh.redrocket.queue.MessageQueueManager
import site.fysh.redrocket.queue.MessageTask
import site.fysh.redrocket.utils.RateLimiter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Sends real SMS messages via Android SmsManager.
 * Only called when debug mode is OFF - routing is handled by EmergencyApp.getActiveSmsProvider().
 */
class SmsSender(
    private val context: Context,
    private val smsManagerProvider: () -> SmsManager?,
    private val rateLimiter: RateLimiter,
    private val adaptiveController: AdaptiveSendController,
    private val queueManager: MessageQueueManager,
    signal: PhoneSignal,
    /** Outlives a single send: waits for confirmations that arrive after the 30s timeout. */
    private val lateScope: CoroutineScope
) : SmsProvider {

    private val TAG = "SmsSender"
    private val unconfirmed = UnconfirmedTexts(SystemClock::elapsedRealtime, signal::hasSignal)
    private val outageHold = OutageHold(SystemClock::elapsedRealtime, adaptiveController::isKeepTrying, signal::radio)
    private val requestCounter = AtomicInteger(1000)
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    private fun nextRequestCode(): Int = requestCounter.getAndUpdate { (it + 1 - 1000) % 100_000 + 1000 }

    override suspend fun send(task: MessageTask): Boolean = withContext(Dispatchers.IO) {
        // Runtime permission check - SEND_SMS must be granted before each attempt.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.e(TAG, "[PERMISSION DENIED] SEND_SMS not granted - skipping ${maskPhone(task.recipient.phoneNumber)}")
            adaptiveController.reportResult(false)
            return@withContext false
        }

        val sm = smsManagerProvider() ?: run {
            Log.e(TAG, "[ERROR] SmsManager is null - cannot send to ${maskPhone(task.recipient.phoneNumber)}")
            val app = context.applicationContext as? site.fysh.redrocket.EmergencyApp
            if (app != null) {
                site.fysh.redrocket.utils.AppLogger.log(
                    app.database, app.appScope, "sms_manager_null",
                    "SmsManager unavailable - SMS delivery is not possible on this device"
                )
            }
            adaptiveController.reportResult(false)
            return@withContext false
        }

        if (task.message.isEmpty()) {
            Log.w(TAG, "[ABORT] Empty message for ${maskPhone(task.recipient.phoneNumber)}")
            adaptiveController.reportResult(false)
            return@withContext false
        }

        if (!unconfirmed.maySend(task.uid)) {
            Log.i(TAG, "Android still holds the text to ${maskPhone(task.recipient.phoneNumber)} - not sending a second copy")
            return@withContext false
        }

        if (outageHold.mustWait()) {
            Log.i(TAG, "No signal - keeping the text to ${maskPhone(task.recipient.phoneNumber)} in the queue")
            return@withContext false
        }

        val timestamp = LocalTime.now().format(timeFormatter)
        val responseInstructions = "\n\nReply:\n1 = Safe\n2 = Safe, want updates\n3 = EMERGENCY\n\nAUTO MESSAGE SENT AT $timestamp"
        val fullMessage = task.message + responseInstructions

        return@withContext try {
            rateLimiter.waitForNextSlot(adaptiveController.getRequiredDelayMs())

            val parts = sm.divideMessage(fullMessage)
            if (BuildConfig.DEBUG) {
                Log.i(TAG, "Sending SMS to ${maskPhone(task.recipient.phoneNumber)} (${parts.size} part(s), ${fullMessage.length} chars)")
            }

            SmsDeliveryReceiver.lastErrorType = 0  // a timeout must not reuse an old "radio off" result
            val success = sendWithConfirmation(sm, task, fullMessage, parts)

            if (success) {
                adaptiveController.reportResult(true)
                queueManager.markSuccess(task)
                listenForReply(task)
            } else {
                adaptiveController.reportResult(false)
                val lastErr = SmsDeliveryReceiver.lastErrorType
                if (lastErr == SmsManager.RESULT_ERROR_RADIO_OFF
                    || lastErr == SmsManager.RESULT_ERROR_NO_SERVICE
                ) {
                    adaptiveController.reportRadioError()
                }
            }
            success
        } catch (e: CancellationException) {
            throw e  // sending was stopped, not a failed message
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected exception for ${maskPhone(task.recipient.phoneNumber)}", e)
            adaptiveController.reportResult(false)
            false
        }
    }

    /**
     * Calls sendTextMessage/sendMultipartTextMessage and suspends until the SMS_SENT
     * PendingIntent fires for ALL parts (max 30 seconds). Returns true only if every
     * part reports RESULT_OK; any part failure resumes immediately as false.
     * Timeout after 30s is treated as failure so Lazarus can retry. Android may still send the text
     * then, so [unconfirmed] holds back a second copy, and a confirmation that arrives later takes
     * the message out of the retry queue again.
     */
    private suspend fun sendWithConfirmation(
        sm: SmsManager,
        task: MessageTask,
        message: String,
        parts: ArrayList<String>
    ): Boolean {
        val phone = task.recipient.phoneNumber
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val groupId = UUID.randomUUID().toString()
        val totalParts = parts.size
        val confirmed = CompletableDeferred<Boolean>()
        val remainingParts = AtomicInteger(totalParts)

        fun forgetCallbacks() {
            SmsDeliveryReceiver.pendingSent.keys.removeAll { it.startsWith(groupId) }
        }

        fun intentFor(broadcastAction: String, callbackId: String): PendingIntent = PendingIntent.getBroadcast(
            context, nextRequestCode(),
            Intent(context, SmsDeliveryReceiver::class.java).apply {
                action = broadcastAction
                putExtra(SmsDeliveryReceiver.EXTRA_CALLBACK_ID, callbackId)
            },
            flags
        )

        val sentIntents = ArrayList<PendingIntent>(totalParts)
        val deliveryIntents = ArrayList<PendingIntent>(totalParts)
        for (i in parts.indices) {
            val callbackId = "${groupId}_part$i"
            SmsDeliveryReceiver.pendingSent[callbackId] = { success ->
                if (!success) {
                    // Any part failure means overall failure
                    forgetCallbacks()
                    confirmed.complete(false)
                } else if (remainingParts.decrementAndGet() == 0) {
                    confirmed.complete(true)
                }
            }
            sentIntents.add(intentFor(SmsDeliveryReceiver.ACTION_SMS_SENT, callbackId))
            deliveryIntents.add(intentFor(SmsDeliveryReceiver.ACTION_SMS_DELIVERED, "${groupId}_delivery$i"))
        }

        fun awaitLateReport() {
            lateScope.launch {
                val arrivedLate = withTimeoutOrNull(LATE_CONFIRM_MS) { confirmed.await() }
                forgetCallbacks()
                if (arrivedLate == true) {
                    queueManager.confirmLate(task)
                    listenForReply(task)
                }
                // Last: until the message has left the retry queue, a retry must still be held back
                unconfirmed.settled(task.uid, groupId)
            }
        }

        try {
            if (totalParts > 1) {
                sm.sendMultipartTextMessage(phone, null, parts, sentIntents, deliveryIntents)
            } else {
                sm.sendTextMessage(phone, null, message, sentIntents[0], deliveryIntents[0])
            }
            Log.d(TAG, "Handed to Android for ${maskPhone(phone)} ($totalParts part(s)) - awaiting SMS_SENT")
            unconfirmed.handedOver(task.uid, groupId)
        } catch (e: Exception) {
            Log.e(TAG, "SmsManager threw for ${maskPhone(phone)}: ${e.message}")
            forgetCallbacks()
            return false
        }

        val result = try {
            withTimeoutOrNull(CONFIRM_TIMEOUT_MS) { confirmed.await() }
        } catch (e: CancellationException) {
            awaitLateReport()
            throw e
        }
        if (result != null) {
            unconfirmed.settled(task.uid, groupId)
            return result
        }

        // No confirmation yet - treat as failure so Lazarus can retry
        Log.w(TAG, "SMS_SENT timeout for ${maskPhone(phone)} - treating as failure for retry")
        awaitLateReport()
        return false
    }

    private fun listenForReply(task: MessageTask) {
        if (!MessageQueueManager.isTestScenario(task.scenarioId)) SmsResponseReceiver.extendListening()
    }

    private companion object {
        const val CONFIRM_TIMEOUT_MS = 30_000L
        /** How long after the timeout a confirmation still counts. */
        const val LATE_CONFIRM_MS = LazarusRetrySystem.RETRY_WINDOW_MS
    }
}
