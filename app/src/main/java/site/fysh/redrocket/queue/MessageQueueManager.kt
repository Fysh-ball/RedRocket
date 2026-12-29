package site.fysh.redrocket.queue

import android.util.Log
import site.fysh.redrocket.model.PendingMessage
import site.fysh.redrocket.util.maskPhone
import site.fysh.redrocket.model.PendingMessageDao
import site.fysh.redrocket.model.Recipient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.LinkedList
import java.util.Queue
import java.util.concurrent.atomic.AtomicLong

/**
 * Internal data class representing a single message task.
 * Fully immutable - prevents data races when SmsSender holds a reference
 * while handleFailure/requeueForLazarus create updated copies inside the mutex.
 */
data class MessageTask(
    val recipient: Recipient,
    val message: String,
    val scenarioId: String,
    val retryCount: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
    val lastAttemptAt: Long = 0,
    val persistenceId: Long = 0,
    /** Queue generation this task was created in - see MessageQueueManager.generation. */
    val generation: Int = 0,
    /** Same for every copy of this task, so a late confirmation can find it again. */
    val uid: Long = nextUid.getAndIncrement()
) {
    private companion object {
        val nextUid = AtomicLong(1)
    }
}

/**
 * Live per-message status emitted during active sending.
 */
data class MessageStatus(
    val phoneNumber: String,
    val statusText: String  // "Sending…", "Sent ✓", "Failed ✗", "Retrying…"
)

enum class TextState { WAITING, SENDING, SENT, RETRYING, FAILED, STOPPED }

/** One text of the current send, kept until the queue is cleared. The queue itself never uses [TextState.STOPPED]. */
data class QueuedText(val recipient: Recipient, val scenarioId: String, val state: TextState)

/**
 * Detailed status of the message queues.
 */
data class QueueStatus(
    val primarySize: Int,
    val retrySize: Int,
    val failedCount: Int,
    val successCount: Int,
    val retrySuccessCount: Int,   // messages that succeeded after being in the retry queue
    val totalEnqueued: Int,
    val inFlightCount: Int,
    val retryInFlight: Boolean = false,
    val texts: List<QueuedText> = emptyList()
) {
    val remaining = primarySize + retrySize + inFlightCount
    val processed = failedCount + successCount
    val isRetrying = retrySize > 0 || retryInFlight
}

/** Outcome of [MessageQueueManager.restoreFromDisk]: messages queued again, and messages too old to send. */
data class RestoreResult(val restored: Int = 0, val expired: Int = 0)

/**
 * Thread-safe manager for emergency message queues.
 * Exposes queueStatusFlow: StateFlow<QueueStatus> so observers can react to state
 * changes without polling loops (per AGENTS.md: no polling, use StateFlow collection).
 */
class MessageQueueManager(private val pendingDao: PendingMessageDao? = null) {
    private val TAG = "MessageQueueManager"
    private val mutex = Mutex()
    private val primaryQueue: Queue<MessageTask> = LinkedList()
    private val retryQueue: Queue<MessageTask> = LinkedList()
    private val failedQueue: MutableList<MessageTask> = mutableListOf()
    private val texts = LinkedHashMap<Long, QueuedText>()
    private var successCount = 0
    private var retrySuccessCount = 0
    private var totalEnqueued = 0
    private var inFlightCount = 0
    private var lastPolledIsRetry = false

    /**
     * Bumped every time the queues are cleared. A task polled before a clear can still report back
     * afterwards (the service coroutine is cancelled asynchronously); without this check the
     * stopped message would be put back in the retry queue and go out with the NEXT send.
     */
    private var generation = 0

    /**
     * Serializes "write rows + add to memory" against restoreFromDisk() and clears, so a row that is
     * on disk but not yet in memory can never be mistaken for one left behind by a dead process.
     * Always taken before [mutex], never after.
     */
    private val persistMutex = Mutex()

    /** Row ids already loaded into memory by this process. Guarded by [persistMutex]. */
    private val knownRowIds = HashSet<Long>()

    /**
     * Tasks confirmed as sent after their send() had already been given up, but not yet back in a
     * queue. Guarded by [mutex].
     */
    private val confirmedLate = HashSet<Long>()

    /** True if the current batch was triggered by a threat to life. Only changes wording, never sending. */
    @Volatile var isLifeThreatening = false
        private set

    /** Call after enqueueing. Once a batch is life-threatening it stays so until the queue is empty. */
    fun noteSeverity(lifeThreatening: Boolean) {
        if (lifeThreatening) isLifeThreatening = true
    }

    // Live queue status StateFlow
    private val _queueStatus = MutableStateFlow(QueueStatus(0, 0, 0, 0, 0, 0, 0))
    val queueStatusFlow: StateFlow<QueueStatus> = _queueStatus.asStateFlow()

    /** Snapshot current state into the flow - must be called inside mutex. */
    private fun emitStatus() {
        _queueStatus.value = snapshot()
    }

    private fun snapshot() = QueueStatus(
        primaryQueue.size, retryQueue.size, failedQueue.size,
        successCount, retrySuccessCount, totalEnqueued, inFlightCount,
        retryInFlight = inFlightCount > 0 && lastPolledIsRetry, texts = texts.values.toList()
    )

    private fun note(task: MessageTask, state: TextState) {
        texts[task.uid] = QueuedText(task.recipient, task.scenarioId, state)
    }

    // Live per-message status
    private val _currentMessageStatus = MutableStateFlow<MessageStatus?>(null)
    val currentMessageStatus: StateFlow<MessageStatus?> = _currentMessageStatus.asStateFlow()

    /** Update the live per-message status (thread-safe, non-suspend). */
    fun updateCurrentMessageStatus(status: MessageStatus?) {
        _currentMessageStatus.value = status
    }

    // Queue operations
    suspend fun enqueueScenario(recipients: List<Recipient>, message: String, scenarioId: String) {
        if (recipients.isEmpty()) {
            Log.w(TAG, "Attempted to enqueue scenario $scenarioId with NO recipients.")
            return
        }

        val validRecipients = recipients.filter { it.isValid() }
        if (validRecipients.isEmpty()) {
            Log.w(TAG, "Attempted to enqueue scenario $scenarioId but all recipients are invalid.")
            return
        }
        if (validRecipients.size < recipients.size) {
            Log.w(TAG, "Filtered ${recipients.size - validRecipients.size} invalid recipient(s) from scenario $scenarioId")
        }

        // Persist to Room outside the main mutex to avoid blocking queue operations during I/O
        persistMutex.withLock {
            val dbIds = validRecipients.map { recipient ->
                try {
                    pendingDao?.insert(
                        PendingMessage(
                            recipientName = recipient.name,
                            recipientPhone = recipient.phoneNumber,
                            message = message,
                            scenarioId = scenarioId
                        )
                    ) ?: 0L
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to persist pending message for ${maskPhone(recipient.phoneNumber)}", e)
                    0L
                }
            }

            mutex.withLock {
                if (primaryQueue.isEmpty() && retryQueue.isEmpty() && inFlightCount == 0) isLifeThreatening = false
                Log.i(TAG, "Enqueuing $scenarioId: adding ${validRecipients.size} recipients to primary queue.")
                validRecipients.forEachIndexed { index, recipient ->
                    val task = MessageTask(recipient, message, scenarioId, persistenceId = dbIds[index], generation = generation)
                    primaryQueue.add(task)
                    note(task, TextState.WAITING)
                }
                totalEnqueued += validRecipients.size
                emitStatus()
            }
            knownRowIds.addAll(dbIds)
        }
    }

    suspend fun nextTask(): MessageTask? = mutex.withLock {
        // Only poll from the primary queue. The retry queue is managed exclusively by
        // LazarusRetrySystem via nextRetryTask(). Falling back to retryQueue here would
        // allow a race (status.primarySize snapshot vs actual poll) to bypass the Lazarus
        // inter-pass delay and "Keep Trying" logic.
        val task = primaryQueue.poll()
        if (task != null) {
            inFlightCount++
            lastPolledIsRetry = false
            note(task, TextState.SENDING)
            Log.d(TAG, "Polling next task for ${maskPhone(task.recipient.phoneNumber)}. In-flight: $inFlightCount")
            emitStatus()
        }
        task
    }

    /** Polls only from the retry queue (used exclusively by LazarusRetrySystem). */
    suspend fun nextRetryTask(): MessageTask? = mutex.withLock {
        val task = retryQueue.poll()
        if (task != null) {
            inFlightCount++
            lastPolledIsRetry = true
            Log.d(TAG, "Lazarus polling retry task for ${maskPhone(task.recipient.phoneNumber)}. In-flight: $inFlightCount")
            emitStatus()
        }
        task
    }

    suspend fun handleFailure(task: MessageTask) {
        if (settleIfConfirmedLate(task)) return
        mutex.withLock {
            if (task.generation != generation) return  // queue was cleared while this was in flight
            inFlightCount = (inFlightCount - 1).coerceAtLeast(0)
            val updated = task.copy(
                retryCount = task.retryCount + 1,
                lastAttemptAt = System.currentTimeMillis()
            )
            if (updated.retryCount <= 5) {
                Log.w(TAG, "Task for ${maskPhone(task.recipient.phoneNumber)} failed (attempt ${updated.retryCount}). Moving to retry queue.")
                retryQueue.add(updated)
                note(updated, TextState.RETRYING)
            } else {
                Log.e(TAG, "Task for ${maskPhone(task.recipient.phoneNumber)} failed definitively after 5 retries.")
                failedQueue.add(updated)
                note(updated, TextState.FAILED)
            }
            emitStatus()
        }
        if (task.persistenceId != 0L) {
            try {
                val updated = task.copy(retryCount = task.retryCount + 1)
                if (updated.retryCount <= 5) {
                    pendingDao?.markRetry(task.persistenceId)
                } else {
                    pendingDao?.markFailed(task.persistenceId)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update persisted message id=${task.persistenceId}", e)
            }
        }
    }

    /**
     * Re-queues a failed task at the end of the retry queue without incrementing retryCount
     * or enforcing limits. Lazarus decides when a message is given up.
     */
    suspend fun requeueForLazarus(task: MessageTask) {
        if (settleIfConfirmedLate(task)) return
        mutex.withLock {
            if (task.generation != generation) return  // queue was cleared while this was in flight
            inFlightCount = (inFlightCount - 1).coerceAtLeast(0)
            retryQueue.add(task.copy(lastAttemptAt = System.currentTimeMillis()))
            note(task, TextState.RETRYING)
            Log.d(TAG, "Lazarus re-queued ${maskPhone(task.recipient.phoneNumber)}. Retry queue size: ${retryQueue.size}")
            emitStatus()
        }
    }

    /**
     * Android confirmed [task] as sent after send() had stopped waiting and reported a failure.
     * Takes it out of the retry or failed queue, so the contact is not texted again.
     */
    suspend fun confirmLate(task: MessageTask) {
        val found = mutex.withLock {
            if (task.generation != generation) return
            val waiting = retryQueue.removeAll { it.uid == task.uid } || failedQueue.removeAll { it.uid == task.uid }
            if (waiting) {
                successCount++
                note(task, TextState.SENT)
                Log.i(TAG, "Late confirmation for ${maskPhone(task.recipient.phoneNumber)} - not retrying.")
                emitStatus()
            } else {
                confirmedLate.add(task.uid)  // being retried right now, or about to be queued
            }
            waiting
        }
        if (found) deleteRow(task)
    }

    /** If the send that just failed was confirmed meanwhile, counts it as sent and returns true. */
    private suspend fun settleIfConfirmedLate(task: MessageTask): Boolean {
        val confirmed = mutex.withLock { task.generation == generation && confirmedLate.remove(task.uid) }
        if (confirmed) markSuccess(task)
        return confirmed
    }

    private suspend fun deleteRow(task: MessageTask) {
        if (task.persistenceId == 0L) return
        try {
            pendingDao?.delete(task.persistenceId)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete persisted message id=${task.persistenceId}", e)
        }
    }

    suspend fun markSuccess(task: MessageTask? = null) {
        mutex.withLock {
            if (task != null && task.generation != generation) return  // queue was cleared while in flight
            inFlightCount = (inFlightCount - 1).coerceAtLeast(0)
            successCount++
            if (task != null) note(task, TextState.SENT)
            Log.i(TAG, "Task marked as success. Total success: $successCount, In-flight: $inFlightCount")
            emitStatus()
        }
        if (task != null) deleteRow(task)
    }

    /** Called by LazarusRetrySystem when a retried message eventually succeeds. */
    suspend fun noteRetrySucceeded() = mutex.withLock {
        retrySuccessCount++
        Log.i(TAG, "Retry success noted. Total retry successes: $retrySuccessCount")
        emitStatus()
    }

    suspend fun clearQueue() = persistMutex.withLock {
        mutex.withLock {
            generation++
            Log.i(TAG, "Clearing all queues.")
            confirmedLate.clear()
            isLifeThreatening = false
            primaryQueue.clear()
            retryQueue.clear()
            failedQueue.clear()
            texts.clear()
            successCount = 0
            retrySuccessCount = 0
            totalEnqueued = 0
            inFlightCount = 0
            emitStatus()
        }
        try {
            pendingDao?.deleteAll()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear persisted messages", e)
        }
        updateCurrentMessageStatus(null)
    }

    suspend fun clearStats() {
        mutex.withLock {
            Log.d(TAG, "Clearing success/failure stats.")
            successCount = 0
            retrySuccessCount = 0
            failedQueue.clear()
            totalEnqueued = primaryQueue.size + retryQueue.size + inFlightCount
            texts.values.removeAll { it.state == TextState.SENT || it.state == TextState.FAILED }
            emitStatus()
        }
    }

    suspend fun hardReset() = persistMutex.withLock {
        mutex.withLock {
            generation++
            Log.i(TAG, "Hard reset: clearing all queues and counters.")
            confirmedLate.clear()
            isLifeThreatening = false
            primaryQueue.clear()
            retryQueue.clear()
            failedQueue.clear()
            texts.clear()
            inFlightCount = 0
            successCount = 0
            retrySuccessCount = 0
            totalEnqueued = 0
            _currentMessageStatus.value = null
            emitStatus()
        }
        try {
            pendingDao?.deleteAll()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear persisted messages on hard reset", e)
        }
        Unit
    }

    /**
     * Clears the counters of a finished send. Returns false and changes nothing if messages are
     * queued or in flight, e.g. an alert that fired while the completion screen was open.
     */
    suspend fun resetIfIdle(): Boolean = persistMutex.withLock {
        val idle = mutex.withLock {
            val isIdle = primaryQueue.isEmpty() && retryQueue.isEmpty() && inFlightCount == 0
            if (isIdle) {
                confirmedLate.clear()
                failedQueue.clear()
                texts.clear()
                successCount = 0
                retrySuccessCount = 0
                totalEnqueued = 0
                _currentMessageStatus.value = null
                emitStatus()
            }
            isIdle
        }
        if (idle) {
            try {
                pendingDao?.deleteAll()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to clear finished messages", e)
            }
        }
        idle
    }

    /**
     * Moves retry-queue items added at or before [queuedBefore] into the failed queue; all of them by
     * default. Called by LazarusRetrySystem when it gives messages up (keepTrying=OFF or too old)
     * so the service's processQueue loop does not re-enter Lazarus.
     */
    suspend fun moveRetriesToFailed(queuedBefore: Long = Long.MAX_VALUE) {
        val moved = mutex.withLock {
            val old = retryQueue.filter { it.addedAt <= queuedBefore }
            if (old.isEmpty()) return
            retryQueue.removeAll(old)
            failedQueue.addAll(old)
            old.forEach { note(it, TextState.FAILED) }
            Log.w(TAG, "Moved ${old.size} retry item(s) to failed queue.")
            emitStatus()
            old
        }
        moved.filter { it.persistenceId != 0L }.forEach { task ->
            try {
                pendingDao?.markFailed(task.persistenceId)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to mark persisted message id=${task.persistenceId} as failed", e)
            }
        }
    }

    suspend fun hasRetries(): Boolean = mutex.withLock {
        retryQueue.isNotEmpty()
    }

    suspend fun isEmpty(): Boolean = mutex.withLock {
        primaryQueue.isEmpty() && retryQueue.isEmpty() && inFlightCount == 0
    }

    suspend fun getDetailedStatus(): QueueStatus = mutex.withLock { snapshot() }

    /**
     * Loads messages a dead process left unsent (reboot, crash, app update) into the in-memory queues.
     * enqueueScenario() writes the same rows for messages that are already in memory, so rows this
     * process has loaded before are skipped - otherwise every contact would be messaged twice.
     *
     * Rows queued at or before [queuedBefore] are marked failed instead: an old alert must not go out
     * as if it were new. Test rows are deleted, since nobody is waiting for them.
     */
    suspend fun restoreFromDisk(queuedBefore: Long = Long.MIN_VALUE): RestoreResult {
        val dao = pendingDao ?: return RestoreResult()
        return persistMutex.withLock {
            try {
                val (tests, unsent) = (dao.getPending() + dao.getRetries())
                    .filter { it.id !in knownRowIds }
                    .partition { isTestScenario(it.scenarioId) }
                val (expired, fresh) = unsent.partition { it.createdAt <= queuedBefore }

                if (fresh.isNotEmpty()) {
                    mutex.withLock {
                        fresh.forEach { pm ->
                            val queue = if (pm.status == "RETRY") retryQueue else primaryQueue
                            val task = MessageTask(
                                recipient = Recipient(pm.recipientName, pm.recipientPhone),
                                message = pm.message,
                                scenarioId = pm.scenarioId,
                                retryCount = pm.retryCount,
                                addedAt = pm.createdAt,
                                persistenceId = pm.id,
                                generation = generation
                            )
                            queue.add(task)
                            note(task, if (pm.status == "RETRY") TextState.RETRYING else TextState.WAITING)
                        }
                        totalEnqueued += fresh.size
                        emitStatus()
                    }
                    fresh.forEach { knownRowIds.add(it.id) }
                    Log.i(TAG, "Restored ${fresh.size} unsent message(s) from disk.")
                }

                // After the queues are filled: a database error here must not hold back fresh messages
                try {
                    expired.forEach { dao.markFailed(it.id) }
                    tests.forEach { dao.delete(it.id) }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to clean up old persisted messages", e)
                }
                if (expired.isNotEmpty()) Log.w(TAG, "${expired.size} unsent message(s) too old to send.")
                RestoreResult(fresh.size, expired.size)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to restore messages from disk", e)
                RestoreResult()
            }
        }
    }

    companion object {
        /** Prefix of the scenario id used by Settings > test message. */
        const val TEST_SEND_PREFIX = "test-send-"
        /** Scenario id used by the developer load test. */
        const val LOAD_TEST_ID = "debug_scenario"

        /** True for messages that belong to a test, not to one of the user's scenarios. */
        fun isTestScenario(scenarioId: String) =
            scenarioId.startsWith(TEST_SEND_PREFIX) || scenarioId == LOAD_TEST_ID
    }
}
