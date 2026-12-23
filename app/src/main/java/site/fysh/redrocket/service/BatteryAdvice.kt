package site.fysh.redrocket.service

/**
 * Asks the phone's owner to save battery while failed messages are being retried. The retries can
 * go on for hours, and they stop if the phone dies.
 */
object BatteryAdvice {
    /** Long enough that one bad number or a short signal drop does not raise it. */
    private const val SEVERE_AFTER_MS = 60_000L
    private const val NORMAL_AFTER_MS = 30 * 60_000L

    /** Returns the text to show, or null. [lifeThreatening] shows it sooner and words it more strongly. */
    fun forRetrying(lifeThreatening: Boolean, retryingForMs: Long): String? = when {
        lifeThreatening && retryingForMs >= SEVERE_AFTER_MS ->
            "SAVE YOUR BATTERY: some messages are not sent yet. Dim the screen, close other apps and keep the phone on so it can keep trying."
        !lifeThreatening && retryingForMs >= NORMAL_AFTER_MS ->
            "Still trying to send. Consider saving battery until the messages get through."
        else -> null
    }
}
