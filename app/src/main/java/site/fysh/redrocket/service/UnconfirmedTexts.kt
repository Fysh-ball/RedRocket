package site.fysh.redrocket.service

/**
 * Texts Android accepted but has not reported on. Without signal, Android can hold such a text and
 * send it when the signal returns, so handing it over again would text the contact twice.
 *
 * A text may be repeated once the phone has had signal for [SIGNAL_WAIT_MS] and Android is still
 * silent: it may have lost the text.
 */
class UnconfirmedTexts(
    private val now: () -> Long,
    private val hasSignal: () -> Boolean
) {
    private class Handoff(val id: String, val at: Long)

    private val handoffs = HashMap<Long, Handoff>()
    private var signalSince: Long? = null

    @Synchronized
    fun handedOver(taskUid: Long, handoffId: String) {
        handoffs[taskUid] = Handoff(handoffId, now())
    }

    /** Android reported on this hand-off, or it is too old to matter. */
    @Synchronized
    fun settled(taskUid: Long, handoffId: String) {
        if (handoffs[taskUid]?.id == handoffId) handoffs.remove(taskUid)
    }

    @Synchronized
    fun maySend(taskUid: Long): Boolean {
        signalSince = if (hasSignal()) signalSince ?: now() else null
        val handoff = handoffs[taskUid] ?: return true
        val since = signalSince ?: return false
        return now() - maxOf(since, handoff.at) >= SIGNAL_WAIT_MS
    }

    companion object {
        const val SIGNAL_WAIT_MS = 2 * 60_000L
    }
}
