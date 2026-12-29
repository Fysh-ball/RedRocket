package site.fysh.redrocket.service

import android.util.Log
import site.fysh.redrocket.queue.AdaptiveSendController
import site.fysh.redrocket.util.maskPhone
import site.fysh.redrocket.queue.MessageQueueManager
import site.fysh.redrocket.queue.MessageStatus
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min

/**
 * Manages the Lazarus retry logic for failed messages per PROJECT_SPEC.md:
 *
 *  - Pass 1+: retry at 200ms intervals (enforced by RateLimiter inside send())
 *  - Failures go to END of retry queue - no retry-count limit
 *  - After each complete pass: if isKeepTrying=ON, wait with exponential backoff and loop again
 *  - If isKeepTrying=OFF, stop after the first complete pass and move remaining to failed queue
 *  - When the signal returns, the wait ends and the backoff starts over
 *  - A message is given up RETRY_WINDOW_MS after it was queued: an outage can last hours
 *  - Returns early when new messages arrive, so the service sends those first and then comes back
 *
 * [sleep] and [now] are replaced in tests. In the app, [sleep] lets the phone sleep during long waits.
 */
class LazarusRetrySystem(
    private val queueManager: MessageQueueManager,
    private val adaptiveController: AdaptiveSendController,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val signalReturns: Flow<Unit> = emptyFlow(),
    private val now: () -> Long = System::currentTimeMillis,
    private val providerFactory: () -> SmsProvider
) {
    private val TAG = "AdaptiveEngine"

    companion object {
        /** How long a message keeps being retried. Android 15+ allows the service 6 hours a day. */
        const val RETRY_WINDOW_MS = 4 * 60 * 60_000L
        /** Initial inter-pass delay (ms). */
        const val INITIAL_DELAY_MS = 5_000L
        /** Maximum inter-pass delay (ms). */
        const val MAX_DELAY_MS = 5 * 60_000L
    }

    /** When the current stretch of retrying began, 0 while not retrying. */
    @Volatile private var retryingSince = 0L

    /** Battery reminder for the notification and the sending popup, or null if none is due. */
    fun batteryAdvice(): String? {
        val since = retryingSince
        if (since == 0L) return null
        return BatteryAdvice.forRetrying(queueManager.isLifeThreatening, now() - since)
    }

    suspend fun processRetryQueue() {
        if (!queueManager.hasRetries()) return

        Log.i(TAG, "Lazarus mode activated.")
        adaptiveController.enterLazarusMode()
        retryingSince = now()

        var currentDelayMs = INITIAL_DELAY_MS
        var isFirstPass = true

        try {
            while (queueManager.hasRetries()) {
                // Between passes: check keep-trying, message age and backoff delay
                if (!isFirstPass) {
                    if (giveUpIfDone()) break

                    Log.d(TAG, "Lazarus: waiting ${currentDelayMs}ms before next pass.")
                    val signalReturned = waitForNextPass(currentDelayMs)
                    // Exponential backoff: 5s, 10s, 20s, 40s ... capped at 5 min
                    currentDelayMs = if (signalReturned) INITIAL_DELAY_MS else min(currentDelayMs * 2, MAX_DELAY_MS)

                    // The wait ends early for any of these
                    if (!adaptiveController.isKeepTrying()) continue
                    if (hasNewMessages() || !queueManager.hasRetries()) break
                }
                isFirstPass = false

                // Reset backoff on progress
                if (runPass() > 0) currentDelayMs = INITIAL_DELAY_MS

                if (hasNewMessages()) break
            }
        } finally {
            retryingSince = 0L
            adaptiveController.exitLazarusMode()
            queueManager.updateCurrentMessageStatus(null)
        }
    }

    private suspend fun hasNewMessages() = queueManager.getDetailedStatus().primarySize > 0

    /** Moves messages that will not be retried any more to the failed queue. True if none are left. */
    private suspend fun giveUpIfDone(): Boolean {
        if (!adaptiveController.isKeepTrying()) {
            Log.i(TAG, "Lazarus: Keep Trying is OFF - stopping.")
            queueManager.moveRetriesToFailed()
            return true
        }
        queueManager.moveRetriesToFailed(queuedBefore = now() - RETRY_WINDOW_MS)
        return !queueManager.hasRetries()
    }

    /**
     * Waits [ms], or less if new messages arrive, nothing is left to retry, Keep Trying goes off or
     * the signal returns. True if the signal returned.
     */
    private suspend fun waitForNextPass(ms: Long): Boolean = coroutineScope {
        var signalReturned = false
        val sleeper = launch { sleep(ms) }
        val interrupt = launch {
            val queueChanged = combine(queueManager.queueStatusFlow, adaptiveController.keepTryingFlow) { status, keepTrying ->
                status.primarySize > 0 || status.retrySize == 0 || !keepTrying
            }.filter { it }.map { false }
            signalReturned = merge(queueChanged, signalReturns.map { true }).first()
            sleeper.cancel()
        }
        sleeper.join()
        interrupt.cancelAndJoin()
        signalReturned
    }

    /** Tries every message once and returns how many were sent. */
    private suspend fun runPass(): Int {
        // Snapshot queue size so re-queued failures aren't processed in this pass
        val passSize = queueManager.getDetailedStatus().retrySize
        Log.d(TAG, "Lazarus pass starting: $passSize message(s) in retry queue.")

        var passSuccessCount = 0
        val provider = providerFactory()
        for (i in 0 until passSize) {
            if (hasNewMessages()) break  // first attempts go before repeats
            val task = queueManager.nextRetryTask() ?: break

            queueManager.updateCurrentMessageStatus(
                MessageStatus(task.recipient.phoneNumber, "Retrying…")
            )

            // send() handles the 200ms rate-limit delay and calls markSuccess() internally
            var resolved = false
            val success = try {
                provider.send(task).also { resolved = true }
            } finally {
                // Service stopped mid-send: put the message back, or it would count as in flight forever
                if (!resolved) withContext(NonCancellable) { queueManager.requeueForLazarus(task) }
            }
            if (success) {
                passSuccessCount++
                queueManager.noteRetrySucceeded()
                queueManager.updateCurrentMessageStatus(
                    MessageStatus(task.recipient.phoneNumber, "Sent ✓")
                )
                Log.d(TAG, "Lazarus: delivered to ${maskPhone(task.recipient.phoneNumber)}")
            } else {
                // Cycle failed message to end of queue
                queueManager.requeueForLazarus(task)
                queueManager.updateCurrentMessageStatus(
                    MessageStatus(task.recipient.phoneNumber, "Failed ✗")
                )
                Log.w(TAG, "Lazarus: failed ${maskPhone(task.recipient.phoneNumber)}, re-queued")
            }
        }

        adaptiveController.incrementLazarusPass()
        Log.d(
            TAG,
            "Lazarus pass complete. Pass #${adaptiveController.getLazarusPassCount()} done. " +
                "Successes this pass: $passSuccessCount. " +
                "Remaining: ${queueManager.getDetailedStatus().retrySize}"
        )
        return passSuccessCount
    }
}
