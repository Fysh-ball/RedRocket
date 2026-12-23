package site.fysh.redrocket.util

/**
 * Stops one test broadcast from texting the same contacts twice.
 *
 * A test alert must not lock its scenarios: the lock lasts for hours and would block a real alert
 * that follows the test. But the same broadcast can reach the app both by radio and as a
 * notification with slightly different text, so only one of them may send, for all scenarios.
 */
object TestAlertGate {
    private const val WINDOW_MS = 10 * 60_000L

    private var lastSent: Long? = null

    /** Returns true, and claims the test, if nothing was sent for a test in the last 10 minutes. */
    @Synchronized
    fun tryAcquire(now: Long = System.currentTimeMillis()): Boolean {
        if (sentRecently(now)) return false
        lastSent = now
        return true
    }

    @Synchronized
    fun sentRecently(now: Long = System.currentTimeMillis()): Boolean =
        lastSent?.let { now - it in 0 until WINDOW_MS } == true
}
