package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.ResponseRecord
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.queue.MessageQueueManager
import site.fysh.redrocket.queue.QueuedText
import site.fysh.redrocket.queue.TextState
import site.fysh.redrocket.queue.TextState.FAILED
import site.fysh.redrocket.queue.TextState.RETRYING
import site.fysh.redrocket.queue.TextState.SENDING
import site.fysh.redrocket.queue.TextState.SENT
import site.fysh.redrocket.queue.TextState.STOPPED
import site.fysh.redrocket.queue.TextState.WAITING
import site.fysh.redrocket.ui.CompletionStats
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.StatusIndicators

/** The expected words come from the approved sample, sending.html. */
class SendingWordsTest {
    private val now = 1_000_000_000L
    private val mom = Recipient("Mom", "555-010-0101")
    private val dad = Recipient("Dad", "555-010-0102")
    private val sister = Recipient("Sister", "555-010-0103")
    private val grandpa = Recipient("Grandpa", "555-010-0104")
    private val neighbor = Recipient("Neighbor", "555-010-0105")
    private val family = listOf(mom, dad, sister, grandpa, neighbor)
    private val tornado = Scenario(id = "t", name = "Tornado", groups = listOf(Group(name = "Default", recipients = family, message = "Go down")))
    private val flood = Scenario(id = "f", name = "Flood", groups = listOf(Group(name = "Default", recipients = listOf(mom), message = "Go up")))

    private fun texts(vararg states: TextState) = family.zip(states).map { (person, state) -> QueuedText(person, "t", state) }

    private fun running(texts: List<QueuedText>, seconds: Long, isRetrying: Boolean = false, advice: String? = null) = MainUiState(
        scenarios = listOf(tornado, flood), isSending = true, texts = texts, totalCount = texts.size,
        processedCount = texts.count { it.state == SENT || it.state == FAILED }, failedCount = texts.count { it.state == FAILED },
        elapsedTimeSeconds = seconds, batteryAdvice = advice,
        statusIndicators = StatusIndicators(sending = !isRetrying, retrying = isRetrying)
    )

    private fun finished(texts: List<QueuedText>) = MainUiState(
        scenarios = listOf(tornado, flood), showSuccessPopup = true, texts = texts,
        completionStats = CompletionStats(texts.count { it.state == SENT }, 0, texts.count { it.state == FAILED })
    )

    private fun closed(texts: List<QueuedText>) = MainUiState(scenarios = listOf(tornado, flood), texts = texts)

    private fun reply(person: Recipient, code: Int, minutes: Int) =
        ResponseRecord(0, "t", person.phoneNumber, person.name, code, "$code", now - minutes * 60_000L)

    private fun talk(vararg replies: ResponseRecord) = SentTalk(
        null, now - 7 * 60_000L, listOf(SentPlan("t", "Tornado", listOf("Go down"))),
        family.map { person -> TalkPerson(person, replies.find { it.phoneNumber == person.phoneNumber }, wasSent = true) }
            .sortedWith(compareByDescending<TalkPerson> { it.reply?.responseCode ?: 0 }.thenByDescending { it.reply?.receivedAt ?: 0L })
    )

    private fun view(uiState: MainUiState, talk: SentTalk? = null) = sendingView(uiState, talk, "US", now)!!
    private fun SendingView.lines() = people.map { "${it.name}: ${it.label}" }

    @Test
    fun `while it sends every person has a state`() {
        val view = view(running(texts(SENT, SENT, SENT, SENDING, WAITING), 8))
        assertEquals(SendingState.SENDING, view.state)
        assertEquals("Dashboard, Tornado", view.heading)
        assertEquals("Sending", view.title)
        assertEquals(SendingBar("3 of 5 sent", 3, 5, "8 s"), view.bar)
        assertEquals(listOf("Mom: Sent", "Dad: Sent", "Sister: Sent", "Grandpa: Sending…", "Neighbor: Waiting"), view.lines())
        assertEquals("555-010-0101", view.people[0].small)
        assertEquals(listOf(Tone.GOOD, Tone.GOOD, Tone.GOOD, Tone.BUSY, Tone.PLAIN), view.people.map { it.tone })
        assertEquals(emptyList<String>(), view.people.filter { it.canCall }.map { it.name })
        assertNull(view.failedLine)
    }

    @Test
    fun `a retried person comes first and can be called`() {
        val advice = "Save your battery. Some texts are still not sent."
        val view = view(running(texts(SENT, SENT, SENT, SENT, RETRYING), 130, isRetrying = true, advice = advice))
        assertEquals(SendingState.RETRYING, view.state)
        assertEquals("Trying again", view.title)
        assertEquals(SendingBar("4 of 5 sent", 4, 5, "2 min 10 s"), view.bar)
        assertEquals("1 text failed", view.failedLine)
        assertEquals(advice, view.lead)
        assertEquals(listOf("Neighbor: Retrying…", "Mom: Sent", "Dad: Sent", "Sister: Sent", "Grandpa: Sent"), view.lines())
        assertEquals(Tone.BAD, view.people[0].tone)
        assertEquals(listOf("Neighbor"), view.people.filter { it.canCall }.map { it.name })
    }

    @Test
    fun `after the send it shows who replied`() {
        val answers = talk(reply(grandpa, 3, 3), reply(sister, 2, 5), reply(mom, 1, 5), reply(dad, 1, 6))
        val view = view(finished(texts(SENT, SENT, SENT, SENT, SENT)), answers)
        assertEquals(SendingState.SENT, view.state)
        assertEquals("All 5 sent", view.title)
        assertEquals(ReplyTally(urgent = 1, want = 1, safe = 2), view.tally)
        assertEquals(SendingBar("4 of 5 replied", 4, 5), view.bar)
        assertEquals(listOf("Grandpa: Urgent", "Sister: Wants updates", "Mom: Safe", "Dad: Safe", "Neighbor: No reply yet"), view.lines())
        assertEquals(listOf("3 min ago", "5 min ago", "5 min ago", "6 min ago", "555-010-0105"), view.people.map { it.small })
        assertEquals(5, view.people.count { it.canCall })
        assertEquals(view, view(closed(texts(SENT, SENT, SENT, SENT, SENT)), answers))
    }

    @Test
    fun `a failed text comes first with what to do`() {
        val view = view(finished(texts(SENT, SENT, SENT, SENT, FAILED)), talk())
        assertEquals(SendingState.FAILED, view.state)
        assertEquals("4 sent, 1 failed", view.title)
        assertEquals("Check your signal and send again, or call.", view.lead)
        assertEquals(listOf("Neighbor: Failed", "Mom: Sent", "Dad: Sent", "Sister: Sent", "Grandpa: Sent"), view.lines())
        assertEquals(listOf("Neighbor"), view.people.filter { it.canCall }.map { it.name })
        assertNull(view.tally)
        assertNull(view.bar)
    }

    @Test
    fun `replies stay in reach when a text failed`() {
        val view = view(finished(texts(SENT, SENT, SENT, SENT, FAILED)), talk(reply(grandpa, 3, 3)))
        assertEquals(listOf("Neighbor: Failed", "Grandpa: Urgent", "Mom: Sent", "Dad: Sent", "Sister: Sent"), view.lines())
        assertEquals("1 of 4 replied", view.bar?.text)
        assertEquals(1, view.tally?.urgent)
    }

    @Test
    fun `a person in two plans gets two texts but one row`() {
        val both = texts(SENT, SENT, SENT, SENT, SENT) + QueuedText(mom, "f", WAITING)
        val view = view(running(both, 8))
        assertEquals("5 of 6 texts sent", view.bar?.text)
        assertEquals("Dashboard, Tornado and Flood", view.heading)
        assertEquals(5, view.people.size)
        assertEquals("Mom: 1 of 2 sent", view.lines()[0])
        assertEquals("All 6 texts sent", view(finished(both.map { it.copy(state = SENT) })).title)
    }

    @Test
    fun `nothing sent, one sent and a stopped send`() {
        assertEquals("Nothing was sent", view(finished(texts(FAILED, FAILED))).title)
        assertEquals("Text sent", view(finished(texts(SENT))).title)
        val stopped = view(closed(texts(SENT, SENT, SENT, STOPPED, STOPPED)), talk())
        assertEquals("3 of 5 sent", stopped.title)
        assertEquals(listOf("No reply yet", "Stopped"), stopped.people.map { it.label }.distinct())
        assertEquals("0 of 3 replied", stopped.bar?.text)
    }

    @Test
    fun `after a restart only the send and the replies are known`() {
        val view = view(closed(emptyList()), talk(reply(mom, 1, 5)))
        assertEquals("Sent to 5 people", view.title)
        assertEquals("The app no longer knows which texts went out, only who replied.", view.lead)
        assertEquals("1 of 5 replied", view.bar?.text)
        assertEquals("Mom: Safe", view.lines()[0])
    }

    @Test
    fun `a test text says nothing about the last plan`() {
        val test = listOf(QueuedText(mom, "${MessageQueueManager.TEST_SEND_PREFIX}1", SENT))
        val live = view(finished(test), talk(reply(mom, 1, 5)))
        assertEquals("Dashboard, test", live.heading)
        assertEquals(listOf("Mom: Sent"), live.lines())
        assertEquals("Sent to 5 people", view(closed(test), talk()).title)
        assertNull(sendingView(closed(test), null, "US", now))
    }

    @Test
    fun `home names what it sends`() {
        assertEquals("Sending Tornado", homeSendTitle(running(texts(SENT), 1)))
        assertEquals("Sending 2 plans", homeSendTitle(running(texts(SENT) + QueuedText(mom, "f", WAITING), 1)))
        assertEquals("Sending", homeSendTitle(running(emptyList(), 0)))
        assertEquals("Trying again", homeSendTitle(running(texts(RETRYING), 1, isRetrying = true)))
        assertEquals("4 sent, 1 failed", homeSendTitle(finished(texts(SENT, SENT, SENT, SENT, FAILED))))
    }
}
