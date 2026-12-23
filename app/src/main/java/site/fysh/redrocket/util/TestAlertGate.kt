package site.fysh.redrocket.util

/**
 * Stops one test broadcast from texting the same contacts twice.
 *
 * A test alert must not lock its scenario: the lock lasts for hours and would block a real alert
 * that follows the test. But the same broadcast can reach the app both by radio and as a
 * notification with slightly different text, so sends for tests are limited per scenario here.
 */
object TestAlertGate {
    private const val WINDOW_MS = 10 * 60_000L

    private val lastSent = HashMap<String, Long>()

    /** Returns true, and claims the scenario, if it has not been sent for a test in the last 10 minutes. */
    @Synchronized
    fun tryAcquire(scenarioId: String, now: Long = System.currentTimeMillis()): Boolean {
        val last = lastSent[scenarioId]
        if (last != null && now - last in 0 until WINDOW_MS) return false
        lastSent[scenarioId] = now
        return true
    }
}
