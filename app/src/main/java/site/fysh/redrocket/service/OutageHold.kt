package site.fysh.redrocket.service

/**
 * Keeps texts in the app's own queue while the phone surely cannot send them. A text handed over
 * without signal is kept by the phone's messaging app, even through a restart, where Red Rocket can
 * neither see nor stop it: the contact then gets it next to the copy sent after the restart.
 *
 * Without signal the hold ends after [MAX_HOLD_MS], in case the phone reports its signal wrongly:
 * a text that arrives twice is better than one that is never sent. For the same reason nothing is
 * held when the phone cannot tell its signal, or when no retry would follow.
 */
class OutageHold(
    private val now: () -> Long,
    private val keepTrying: () -> Boolean,
    private val radio: () -> Radio
) {
    enum class Radio { OFF, NO_SIGNAL, READY }

    private var noSignalSince: Long? = null

    @Synchronized
    fun mustWait(): Boolean {
        if (!keepTrying()) return false
        val state = runCatching(radio).getOrDefault(Radio.READY)
        if (state != Radio.NO_SIGNAL) {
            noSignalSince = null
            return state == Radio.OFF
        }
        val since = noSignalSince ?: now().also { noSignalSince = it }
        return now() - since < MAX_HOLD_MS
    }

    companion object {
        const val MAX_HOLD_MS = 10 * 60_000L
    }
}
