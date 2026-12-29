package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Test
import site.fysh.redrocket.model.PastAlert
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.ResponseRecord
import site.fysh.redrocket.model.Scenario
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class MessageWordsTest {
    private fun format(pattern: String) =
        SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("America/Chicago") }

    private fun at(text: String) = format("yyyy-MM-dd HH:mm").parse(text)!!.time

    private fun clock(time: String) = TalkClock(format("MMM d"), format("MMM d, yyyy"), format(time))

    @Test
    fun `times read as in the sample`() {
        val now = at("2026-12-26 16:52")
        val clock = clock("h:mm a")
        assertEquals("Today, 4:46 PM", clock.text(at("2026-12-26 16:46"), now))
        assertEquals("Dec 9, 7:15 PM", clock.text(at("2026-12-09 19:15"), now))
        assertEquals("Dec 25, 11:59 PM", clock.text(at("2026-12-25 23:59"), now))
    }

    @Test
    fun `a phone on 24 hours and an alert from another year`() {
        val now = at("2026-12-26 16:52")
        assertEquals("Today, 16:46", clock("HH:mm").text(at("2026-12-26 16:46"), now))
        assertEquals("Dec 26, 2025, 16:46", clock("HH:mm").text(at("2025-12-26 16:46"), now))
    }

    @Test
    fun `the line under a sent message`() {
        assertEquals("Tornado plan, sent to 5 people", planLine(listOf("Tornado"), 5))
        assertEquals("Tornado and Flood plans, sent to 1 person", planLine(listOf("Tornado", "Flood"), 1))
        assertEquals("Tornado plan, sent", planLine(listOf("Tornado"), 0))
        assertEquals("Sent by hand", planLine(emptyList(), 0))
    }

    private fun line(content: String, triggered: String = "") =
        alertLine(PastAlert(messageContent = content, source = "alert", scenariosTriggered = triggered), listOf(Scenario(name = "Wind, hail")))

    @Test
    fun `the line under a past alert`() {
        assertEquals("Nothing sent", line("Flash flood watch until 6 AM Tuesday."))
        assertEquals("Test. Nothing sent.", line("This is a required monthly test."))
        assertEquals("Missing child. Nothing sent.", line("Child abduction. Silver sedan, last seen going north."))
        assertEquals("Wind, hail and Flood plans, sent", line("Storm warning.", "Wind, hail,Flood"))
        assertEquals("Nothing sent. Your plans could not be loaded.", line("Storm warning.", "[scenario load timed out]"))
    }

    private fun talk(sentAt: Long?, vararg people: TalkPerson) = SentTalk(null, sentAt, emptyList(), people.toList())

    private fun person(replied: Boolean, wasSent: Boolean) = TalkPerson(
        Recipient("Mom", "555-010-0001"),
        if (replied) ResponseRecord(scenarioId = "", phoneNumber = "555-010-0001", recipientName = "Mom", responseCode = 1, responseText = "1") else null,
        wasSent
    )

    @Test
    fun `the title counts replies and never says 0 of 0`() {
        assertEquals("1 of 2 replied", messagesTitle(talk(1L, person(true, true), person(false, true))))
        assertEquals("1 replied", messagesTitle(talk(null, person(true, false))))
        assertEquals("Messages", messagesTitle(talk(1L)))
        assertEquals("Messages", messagesTitle(null))
    }
}
