package site.fysh.redrocket.queue

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import site.fysh.redrocket.model.PendingMessage
import site.fysh.redrocket.model.PendingMessageDao
import site.fysh.redrocket.model.Recipient

class MessageQueueManagerTest {

    class FakeDao : PendingMessageDao {
        val rows = linkedMapOf<Long, PendingMessage>()
        private var nextId = 1L
        override suspend fun insert(msg: PendingMessage): Long = nextId++.also { rows[it] = msg.copy(id = it) }
        override suspend fun insertAll(msgs: List<PendingMessage>) = msgs.forEach { insert(it) }
        override suspend fun getPending() = rows.values.filter { it.status == "PENDING" }
        override suspend fun getRetries() = rows.values.filter { it.status == "RETRY" }
        override suspend fun markRetry(id: Long) { rows[id]?.let { rows[id] = it.copy(status = "RETRY", retryCount = it.retryCount + 1) } }
        override suspend fun markFailed(id: Long) { rows[id]?.let { rows[id] = it.copy(status = "FAILED") } }
        override suspend fun delete(id: Long) { rows.remove(id) }
        override suspend fun deleteByScenarioIds(scenarioIds: List<String>) { rows.values.removeAll { it.scenarioId in scenarioIds } }
        override suspend fun deleteAll() = rows.clear()
    }

    private val dao = FakeDao()
    private val queue = MessageQueueManager(dao)
    private val people = listOf(Recipient("A", "5551234567"), Recipient("B", "5551234568"))

    /** The service restores on every start; that used to message every contact twice. */
    @Test
    fun `restore does not duplicate messages already in memory`() = runBlocking {
        queue.enqueueScenario(people, "msg", "s1")
        queue.restoreFromDisk()
        assertEquals(2, queue.getDetailedStatus().primarySize)
    }

    @Test
    fun `restore recovers messages from a dead process`() = runBlocking {
        queue.enqueueScenario(people, "msg", "s1")
        val afterRestart = MessageQueueManager(dao)
        afterRestart.restoreFromDisk()
        afterRestart.restoreFromDisk()
        assertEquals(2, afterRestart.getDetailedStatus().primarySize)
    }

    /** Stop used to be undone by the message in flight: its failure put it back in the queue. */
    @Test
    fun `a message in flight during stop is not queued again`() = runBlocking {
        queue.enqueueScenario(people, "msg", "s1")
        val inFlight = queue.nextTask()!!
        queue.clearQueue()
        queue.handleFailure(inFlight)
        queue.requeueForLazarus(inFlight)
        queue.markSuccess(inFlight)
        assertTrue(queue.isEmpty())
        assertEquals(0, queue.getDetailedStatus().successCount)
        assertNull(queue.nextRetryTask())
    }

    @Test
    fun `resetIfIdle leaves queued and in-flight messages alone`() = runBlocking {
        queue.enqueueScenario(people.take(1), "msg", "s1")
        assertFalse(queue.resetIfIdle())
        val task = queue.nextTask()
        assertNotNull(task)
        assertFalse(queue.resetIfIdle())
        assertEquals(1, dao.rows.size)
        queue.markSuccess(task)
        assertTrue(queue.resetIfIdle())
        assertEquals(0, queue.getDetailedStatus().successCount)
    }

    /** A text confirmed after the 30s timeout used to be sent again by the next retry pass. */
    @Test
    fun `a late confirmation takes the message out of the retry queue`() = runBlocking {
        queue.enqueueScenario(people.take(1), "msg", "s1")
        val task = queue.nextTask()!!
        queue.handleFailure(task)
        queue.confirmLate(task)
        assertFalse(queue.hasRetries())
        assertEquals(1, queue.getDetailedStatus().successCount)
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun `a late confirmation before the failure is recorded still counts`() = runBlocking {
        queue.enqueueScenario(people.take(1), "msg", "s1")
        val task = queue.nextTask()!!
        queue.confirmLate(task)
        queue.handleFailure(task)
        assertTrue(queue.isEmpty())
        assertEquals(1, queue.getDetailedStatus().successCount)
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun `a late confirmation during a failing retry is counted once`() = runBlocking {
        queue.enqueueScenario(people.take(1), "msg", "s1")
        val task = queue.nextTask()!!
        queue.handleFailure(task)
        val retry = queue.nextRetryTask()!!
        queue.confirmLate(task)
        queue.requeueForLazarus(retry)
        assertTrue(queue.isEmpty())
        assertEquals(1, queue.getDetailedStatus().successCount)
    }

    @Test
    fun `a late confirmation after stop is ignored`() = runBlocking {
        queue.enqueueScenario(people.take(1), "msg", "s1")
        val task = queue.nextTask()!!
        queue.handleFailure(task)
        queue.clearQueue()
        queue.confirmLate(task)
        assertEquals(0, queue.getDetailedStatus().successCount)
    }

    @Test
    fun `severity lasts for the batch only`() = runBlocking {
        queue.enqueueScenario(people.take(1), "msg", "s1")
        queue.noteSeverity(true)
        queue.enqueueScenario(people.drop(1), "msg", "s2")
        queue.noteSeverity(false)
        assertTrue(queue.isLifeThreatening)
        repeat(2) { queue.markSuccess(queue.nextTask()) }
        queue.enqueueScenario(people, "msg", "s3")
        assertFalse(queue.isLifeThreatening)
    }

    private suspend fun row(scenarioId: String, createdAt: Long, status: String = "PENDING") =
        dao.insert(PendingMessage(recipientName = "A", recipientPhone = "5551234567", message = "msg",
            scenarioId = scenarioId, status = status, createdAt = createdAt))

    /** A phone switched on days later must not text an old alert as if it were happening now. */
    @Test
    fun `restore does not send messages that are too old`() = runBlocking {
        val old = row("s1", createdAt = 1_000)
        val oldRetry = row("s1", createdAt = 999, status = "RETRY")
        row("s2", createdAt = 1_001)
        row("s2", createdAt = 1_002, status = "RETRY")

        assertEquals(RestoreResult(restored = 2, expired = 2), queue.restoreFromDisk(queuedBefore = 1_000))

        val status = queue.getDetailedStatus()
        assertEquals(1, status.primarySize)
        assertEquals(1, status.retrySize)
        assertEquals(2, status.totalEnqueued)
        assertEquals("FAILED", dao.rows[old]!!.status)
        assertEquals("FAILED", dao.rows[oldRetry]!!.status)
        // Reported once, so the user is not told again on every start
        assertEquals(0, MessageQueueManager(dao).restoreFromDisk(queuedBefore = 1_000).expired)
    }

    /** Right after a reboot the clock can still be behind, so a message can seem to be from the future. */
    @Test
    fun `restore keeps messages when the clock is behind`() = runBlocking {
        row("s1", createdAt = 5_000)
        assertEquals(1, queue.restoreFromDisk(queuedBefore = -9_000).restored)
    }

    @Test
    fun `restore deletes test messages`() = runBlocking {
        row(MessageQueueManager.TEST_SEND_PREFIX + "1", createdAt = 5_000)
        row(MessageQueueManager.LOAD_TEST_ID, createdAt = 5_000, status = "RETRY")
        assertEquals(RestoreResult(), queue.restoreFromDisk())
        assertTrue(queue.isEmpty())
        assertTrue(dao.rows.isEmpty())
    }

    /** The service restores while a test send is running in this process; that must not cancel it. */
    @Test
    fun `restore leaves a running test send alone`() = runBlocking {
        queue.enqueueScenario(people.take(1), "msg", MessageQueueManager.TEST_SEND_PREFIX + "1")
        queue.restoreFromDisk()
        assertEquals(1, queue.getDetailedStatus().primarySize)
        assertEquals(1, dao.rows.size)
    }

    @Test
    fun `stopped messages do not come back after a restart`() = runBlocking {
        queue.enqueueScenario(people, "msg", "s1")
        queue.handleFailure(queue.nextTask()!!)
        queue.hardReset()
        assertEquals(RestoreResult(), MessageQueueManager(dao).restoreFromDisk())
    }

    /** The age counts from when the message was queued, not from the restart. */
    @Test
    fun `a restored retry is still given up on time`() = runBlocking {
        row("s1", createdAt = 1_000, status = "RETRY")
        queue.restoreFromDisk(queuedBefore = 500)
        queue.moveRetriesToFailed(queuedBefore = 1_000)
        assertFalse(queue.hasRetries())
        assertEquals(1, queue.getDetailedStatus().failedCount)
    }

    /** Stop and Hide must stay on screen while the only message is being sent or retried. */
    @Test
    fun `a message in flight still counts as sending or retrying`() = runBlocking {
        queue.enqueueScenario(people.take(1), "msg", "s1")
        val first = queue.nextTask()!!
        assertEquals(1, queue.queueStatusFlow.value.remaining)
        assertFalse(queue.queueStatusFlow.value.isRetrying)

        queue.handleFailure(first)
        assertTrue(queue.queueStatusFlow.value.isRetrying)
        val retry = queue.nextRetryTask()!!
        assertEquals(0, queue.queueStatusFlow.value.retrySize)
        assertTrue(queue.queueStatusFlow.value.isRetrying)

        queue.markSuccess(retry)
        assertFalse(queue.queueStatusFlow.value.isRetrying)
    }

    @Test
    fun `every text keeps its state until the queue is cleared`() = runBlocking {
        val queue = MessageQueueManager(FakeDao())
        fun states() = queue.queueStatusFlow.value.texts.map { it.state }
        queue.enqueueScenario(listOf(Recipient("A", "555-010-0001"), Recipient("B", "555-010-0002")), "msg", "s1")
        assertEquals(listOf(TextState.WAITING, TextState.WAITING), states())
        val first = queue.nextTask()!!
        assertEquals(listOf(TextState.SENDING, TextState.WAITING), states())
        queue.markSuccess(first)
        queue.handleFailure(queue.nextTask()!!)
        assertEquals(listOf(TextState.SENT, TextState.RETRYING), states())
        queue.requeueForLazarus(queue.nextRetryTask()!!)
        assertEquals(listOf(TextState.SENT, TextState.RETRYING), states())
        queue.moveRetriesToFailed()
        assertEquals(listOf(TextState.SENT, TextState.FAILED), states())
        queue.resetIfIdle()
        assertEquals(emptyList<TextState>(), states())
    }
}
