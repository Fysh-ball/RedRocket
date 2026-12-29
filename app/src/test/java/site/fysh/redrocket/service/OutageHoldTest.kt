package site.fysh.redrocket.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import site.fysh.redrocket.service.OutageHold.Radio

class OutageHoldTest {

    private var clock = 1_000_000L
    private var radio = Radio.READY
    private var keepTrying = true
    private val hold = OutageHold({ clock }, { keepTrying }, { radio })

    private fun after(minutes: Int): Boolean {
        clock += minutes * 60_000L
        return hold.mustWait()
    }

    @Test
    fun `texts go out at once with signal`() {
        assertFalse(hold.mustWait())
    }

    /** Found on a phone: a text handed over in airplane mode survived the restart and arrived as a second copy. */
    @Test
    fun `airplane mode holds texts for as long as it is on`() {
        radio = Radio.OFF
        assertTrue(hold.mustWait())
        assertTrue(after(minutes = 239))
        radio = Radio.READY
        assertFalse(hold.mustWait())
    }

    @Test
    fun `without signal texts are held for ten minutes at most`() {
        radio = Radio.NO_SIGNAL
        assertTrue(hold.mustWait())
        assertTrue(after(minutes = 9))
        assertFalse(after(minutes = 1))
    }

    @Test
    fun `a new outage starts a new ten minutes`() {
        radio = Radio.NO_SIGNAL
        assertTrue(hold.mustWait())
        assertFalse(after(minutes = 11))
        radio = Radio.READY
        assertFalse(hold.mustWait())
        radio = Radio.NO_SIGNAL
        assertTrue(hold.mustWait())
    }

    @Test
    fun `time in airplane mode does not use up the ten minutes`() {
        radio = Radio.OFF
        assertTrue(after(minutes = 60))
        radio = Radio.NO_SIGNAL
        assertTrue(hold.mustWait())
        assertTrue(after(minutes = 9))
    }

    /** With Keep trying off nothing tries again later, so a held text would never go out. */
    @Test
    fun `texts are not held when nothing will try them again`() {
        keepTrying = false
        radio = Radio.NO_SIGNAL
        assertFalse(hold.mustWait())
        radio = Radio.OFF
        assertFalse(hold.mustWait())
    }

    @Test
    fun `a phone that cannot report its signal still sends`() {
        val broken = OutageHold({ clock }, { true }, { throw UnsupportedOperationException() })
        assertFalse(broken.mustWait())
    }
}
