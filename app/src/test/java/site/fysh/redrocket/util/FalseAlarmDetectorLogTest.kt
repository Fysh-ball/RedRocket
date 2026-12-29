package site.fysh.redrocket.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FalseAlarmDetectorLogTest {

    /** One message per way out of the detector, each carrying the same private words. */
    private val messages = listOf(
        "priya zanzibar",
        "priya zanzibar amber alert child abduction",
        "priya zanzibar take shelter now",
        "priya zanzibar this is not a test",
        "priya zanzibar this is only a test",
        "priya zanzibar tornado warning emergency evacuate",
        "priya zanzibar is home for dinner at seven"
    )

    @Test
    fun `no message text reaches the system log`() {
        for (message in messages) for (trusted in listOf(true, false)) {
            FalseAlarmDetector.shouldTrigger(message, listOf("dinner"), isTrustedSource = trusted)
            FalseAlarmDetector.isBlockedDespiteKeywordMatch(message, listOf("zanzibar"))
        }

        val logged = ShadowLog.getLogs().map { it.msg.lowercase() }
        assertTrue("the detector logged nothing", logged.any { it.startsWith("evaluating") })
        assertEquals(emptyList<String>(), logged.filter { "priya" in it || "zanzibar" in it })
    }
}
