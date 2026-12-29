package site.fysh.redrocket.service

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.queue.AdaptiveSendController
import site.fysh.redrocket.queue.MessageQueueManager
import site.fysh.redrocket.queue.MessageQueueManagerTest
import site.fysh.redrocket.queue.MessageTask

class LazarusRetrySystemTest {

    private val dao = MessageQueueManagerTest.FakeDao()
    private val queue = MessageQueueManager(dao)
    private val controller = AdaptiveSendController()
    private val start = System.currentTimeMillis()
    private var clock = start
    private val waits = mutableListOf<Long>()
    private var attempts = 0

    private fun lazarus(
        sleep: suspend (Long) -> Unit = { waits.add(it); clock += it },
        signalReturns: Flow<Unit> = emptyFlow(),
        send: suspend (MessageTask) -> Boolean
    ) = LazarusRetrySystem(queue, controller, sleep, signalReturns, { clock }) {
        object : SmsProvider {
            override suspend fun send(task: MessageTask): Boolean {
                attempts++
                return send(task).also { if (it) queue.markSuccess(task) }
            }
        }
    }

    private suspend fun oneFailedMessage() {
        queue.enqueueScenario(listOf(Recipient("A", "5551234567")), "msg", "s1")
        queue.handleFailure(queue.nextTask()!!)
    }

    /** Retrying used to end after 5 failed passes, about 75 seconds into an outage. */
    @Test
    fun `an outage of three hours is survived`() = runBlocking {
        oneFailedMessage()
        lazarus { clock - start > 3 * 60 * 60_000L }.processRetryQueue()
        assertEquals(1, queue.getDetailedStatus().successCount)
        assertEquals(listOf(5_000L, 10_000L, 20_000L, 40_000L, 80_000L, 160_000L, 300_000L, 300_000L), waits.take(8))
        assertTrue("attempts: $attempts", attempts < 50)
    }

    @Test
    fun `a message is given up after four hours`() = runBlocking {
        oneFailedMessage()
        lazarus { false }.processRetryQueue()
        assertFalse(queue.hasRetries())
        assertEquals(1, queue.getDetailedStatus().failedCount)
        assertEquals("FAILED", dao.rows.values.single().status)
        assertTrue(clock - start in 4 * 60 * 60_000L..4 * 60 * 60_000L + 5 * 60_000L)
    }

    @Test
    fun `keep trying off stops after one pass`() = runBlocking {
        oneFailedMessage()
        controller.setKeepTrying(false)
        lazarus { false }.processRetryQueue()
        assertEquals(1, attempts)
        assertEquals(1, queue.getDetailedStatus().failedCount)
    }

    /** New alerts must not sit behind a five-minute wait. */
    @Test
    fun `a new message ends the wait`() = runBlocking {
        oneFailedMessage()
        val job = launch { lazarus(sleep = { awaitCancellation() }) { false }.processRetryQueue() }
        while (attempts == 0) kotlinx.coroutines.yield()
        queue.enqueueScenario(listOf(Recipient("B", "5551234568")), "msg", "s2")
        withTimeout(5_000) { job.join() }
        assertTrue(queue.hasRetries())
        assertEquals(1, queue.getDetailedStatus().primarySize)
    }

    @Test
    fun `a returning signal ends the wait and starts the backoff over`() = runBlocking {
        oneFailedMessage()
        val signal = MutableSharedFlow<Unit>()
        val sleep: suspend (Long) -> Unit = {
            waits.add(it)
            if (waits.size == 4) {
                signal.subscriptionCount.first { it > 0 }
                signal.emit(Unit)
                awaitCancellation()
            }
        }
        withTimeout(5_000) { lazarus(sleep, signal) { waits.size == 5 }.processRetryQueue() }
        assertEquals(listOf(5_000L, 10_000L, 20_000L, 40_000L, 5_000L), waits)
        assertEquals(1, queue.getDetailedStatus().successCount)
    }

    @Test
    fun `turning keep trying off ends the wait`() = runBlocking {
        oneFailedMessage()
        val job = launch { lazarus(sleep = { awaitCancellation() }) { false }.processRetryQueue() }
        while (attempts == 0) kotlinx.coroutines.yield()
        controller.setKeepTrying(false)
        withTimeout(5_000) { job.join() }
        assertEquals(1, queue.getDetailedStatus().failedCount)
    }

    @Test
    fun `stopping during a retry leaves nothing in flight`() = runBlocking {
        oneFailedMessage()
        val job = launch { lazarus { awaitCancellation() }.processRetryQueue() }
        while (attempts == 0) kotlinx.coroutines.yield()
        job.cancel()
        job.join()
        assertTrue(queue.hasRetries())
        queue.moveRetriesToFailed()
        assertTrue(queue.resetIfIdle())
    }

    @Test
    fun `battery advice depends on severity`() {
        assertNull(BatteryAdvice.forRetrying(true, 30_000))
        assertNotNull(BatteryAdvice.forRetrying(true, 60_000))
        assertNull(BatteryAdvice.forRetrying(false, 29 * 60_000L))
        assertNotNull(BatteryAdvice.forRetrying(false, 30 * 60_000L))
    }
}
