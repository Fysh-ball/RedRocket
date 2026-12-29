package site.fysh.redrocket.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnconfirmedTextsTest {

    private var clock = 1_000_000L
    private var signal = false
    private val texts = UnconfirmedTexts({ clock }, { signal })

    private fun after(seconds: Int): Boolean {
        clock += seconds * 1_000L
        return texts.maySend(1)
    }

    /** Found on a phone: every copy handed over in airplane mode went out when the signal returned. */
    @Test
    fun `a text Android is holding is not handed over again during an outage`() {
        assertTrue(texts.maySend(1))
        texts.handedOver(1, "a")
        repeat(48) { assertFalse(after(seconds = 300)) }
    }

    @Test
    fun `other texts are not held back`() {
        texts.handedOver(1, "a")
        assertTrue(texts.maySend(2))
    }

    @Test
    fun `a text Android reported as failed is sent again at once`() {
        texts.handedOver(1, "a")
        texts.settled(1, "a")
        assertTrue(texts.maySend(1))
    }

    @Test
    fun `a text Android lost is sent again after two minutes with signal`() {
        texts.handedOver(1, "a")
        assertFalse(after(seconds = 3_600))
        signal = true
        assertFalse(after(seconds = 10))
        assertFalse(after(seconds = 119))
        assertTrue(after(seconds = 1))
    }

    @Test
    fun `losing the signal starts the wait again`() {
        texts.handedOver(1, "a")
        signal = true
        assertFalse(after(seconds = 10))
        signal = false
        assertFalse(after(seconds = 60))
        signal = true
        assertFalse(after(seconds = 60))
        assertFalse(after(seconds = 119))
        assertTrue(after(seconds = 1))
    }

    @Test
    fun `with signal all along the wait counts from the hand-over`() {
        signal = true
        assertTrue(texts.maySend(1))
        clock += 3_600_000L
        texts.handedOver(1, "a")
        assertFalse(after(seconds = 119))
        assertTrue(after(seconds = 1))
    }

    @Test
    fun `a report on an older copy does not release the newer one`() {
        texts.handedOver(1, "a")
        texts.handedOver(1, "b")
        texts.settled(1, "a")
        assertFalse(texts.maySend(1))
    }
}
