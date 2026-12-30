package site.fysh.redrocket.service

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.TestPhone
import site.fysh.redrocket.TestPhone.await
import site.fysh.redrocket.model.PendingMessage
import site.fysh.redrocket.model.PendingMessageDao
import site.fysh.redrocket.queue.MessageQueueManager
import java.util.concurrent.CopyOnWriteArrayList

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

/** The owner's card of 2026-12-29 keeps the 4 hour plan lock: it stops double texts, not people. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS")
class PlanLockTest {
    private lateinit var app: EmergencyApp
    private lateinit var phone: AlertTestPhone
    private val plan get() = runBlocking { app.database.scenarioDao().getScenarioById(TestPhone.tornado.id)!! }
    private val history = CopyOnWriteArrayList<String>()
    private val releaseInsert = CompletableDeferred<Unit>()
    private var warningMinute = 11

    @Before
    fun setUp() {
        app = TestPhone.start()
        runBlocking { app.database.scenarioDao().insertScenario(TestPhone.tornado) }
        val dao = app.database.pendingMessageDao()
        app.queueManager = MessageQueueManager(object : PendingMessageDao by dao {
            override suspend fun insert(msg: PendingMessage): Long {
                releaseInsert.await()
                return dao.insert(msg).also { history.add(msg.message) }
            }
        })
        phone = AlertTestPhone(app)
    }

    @After
    fun tearDown() = TestPhone.stop(app)

    @Test
    fun `a plan that sent on an alert stays locked for 4 hours and Unlock opens it`() {
        val sentAt = System.currentTimeMillis()
        assertTrue("the first alert sent nothing", alertSends())
        assertTrue(plan.isLocked)
        assertEquals((sentAt + 4 * HOUR).toDouble(), plan.unlockAt.toDouble(), 10_000.0)

        later(MINUTE)
        assertEquals("a second alert a minute later sent again", false, alertSends())
        later(3 * HOUR + 58 * MINUTE)
        assertEquals("an alert after 3 h 59 min sent again", false, alertSends())
        later(2 * MINUTE)
        assertEquals("the lock did not end after 4 hours", true, alertSends())

        later(MINUTE)
        assertEquals("the plan was not locked again", false, alertSends())
        runBlocking { app.database.scenarioDao().setLocked(plan.id, false) }
        assertEquals("Unlock did not open the plan", true, alertSends())
    }

    @Test
    fun delayedSend() {
        val sent = alertSends("Tornado warning until 8:30 PM. Take shelter now.", holdForSettles = 31)
        assertTrue("a text queued after 30 settles was missed", sent)
        assertEquals(listOf("Go to the cellar"), history.toList())
        assertTrue(phone.queuedTexts().isEmpty())
    }

    /** Each alert has its own words, so the filter for the same alert arriving twice stays out of it. */
    private fun alertSends(
        text: String = "Tornado warning until 5:${warningMinute++} PM. Take shelter now.",
        holdForSettles: Int = 0
    ): Boolean {
        history.clear()
        var settles = 0
        phone.cellBroadcast(text) {
            if (settles++ == holdForSettles) releaseInsert.complete(Unit)
        }
        assertEquals(history.size, runBlocking { app.queueManager.getDetailedStatus().totalEnqueued })
        val sent = history.isNotEmpty()
        runBlocking { app.queueManager.hardReset() }
        await("the queue did not empty") { phone.queuedTexts().isEmpty() }
        return sent
    }

    /** The test can't move the phone's clock, so the stored end of the lock moves the other way. */
    private fun later(ms: Long) = runBlocking {
        val locked = plan
        if (locked.isLocked) app.database.scenarioDao().insertScenario(locked.copy(unlockAt = locked.unlockAt - ms))
    }
}
