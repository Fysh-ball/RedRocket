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

    private class FakeDao : PendingMessageDao {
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
        override suspend fun moveAllRetriesToFailed() = getRetries().forEach { markFailed(it.id) }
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
}
