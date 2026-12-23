package site.fysh.redrocket.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ParseResponseCodeTest {

    private fun check(expected: Int?, vararg replies: String) = replies.forEach {
        assertEquals("reply: \"$it\"", expected, SmsResponseReceiver.parseResponseCode(it))
    }

    @Test
    fun `plain codes`() {
        check(1, "1", " 1 ", "1.", "1 - safe")
        check(2, "2", "2 please")
        check(3, "3", "3!")
    }

    /** AGENTS.md: "help", "sos" and "urgent" map to 3 unless they are negated. */
    @Test
    fun `calls for help are urgent`() =
        check(3, "help", "HELP!!", "sos", "urgent", "No, need help", "I need help, 2 people hurt",
            "help me at 123 Main St", "call 911", "I'm not safe", "we are unsafe", "I'm hurt, not ok")

    @Test
    fun `turning help down is not a call for help`() {
        listOf(
            "I don't need help", "I don\u2019t need any help", "dont need help", "I do not need help", "no help needed",
            "No need for help", "we don't need your help", "not an emergency", "help not needed",
            "don't need help right now", "we didn't need help", "nobody needs help", "nothing urgent", "not urgent"
        ).forEach { assertNotEquals("reply: \"$it\"", 3, SmsResponseReceiver.parseResponseCode(it)) }
        check(1, "I'm safe, don't need help", "I'm ok, no help needed")
    }

    /** When in doubt it is urgent: these contain a negation but ask for help. */
    @Test
    fun `a negation elsewhere does not hide a call for help`() =
        check(3, "No, help!", "no, emergency!", "no sos", "no no help me", "I can't move, need help", "not safe, need help",
            "please don't leave, we need help", "I don't have water, help", "help, I don't know where I am",
            "why is no one helping, help us", "don't need food, need help",
            "never needed help more than now")

    @Test
    fun `a typed code wins over a negated emergency word`() =
        check(1, "1, no help needed", "1 not hurt", "1 no emergency here")

    @Test
    fun `negated emergency words are not urgent`() {
        check(1, "I'm safe, not in danger", "We are safe, nobody hurt", "ok", "All good")
        check(null, "is this an actual thing?", "thanks, that was helpful")
    }

    /** A copy of our own alert contains "EMERGENCY" and must not trigger the urgent auto-reply. */
    @Test
    fun `reactions and quotes of our own message are ignored`() {
        val sent = "Fire near me\n\nReply:\n1 = Safe\n2 = Safe, want updates\n3 = EMERGENCY\n\nAUTO MESSAGE SENT AT 10:00"
        check(null, "Liked \u201c$sent\u201d", sent)
        check(1, "1\n\n$sent")
    }

    @Test
    fun `numbers in ordinary chat are not codes`() = check(null, "okay see you at 5", "call me on 5551234567")
}
