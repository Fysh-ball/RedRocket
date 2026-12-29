package site.fysh.redrocket.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Send on test alerts" is on and the test phrases are filled in: an official test must still send.
 * The phrases are the nine in the approved sample (look-3.html, "Unless it also says").
 */
class OfficialTestSendTest {

    private val filledIn = listOf(
        "this is a test", "this is only a test", "this is a required monthly test",
        "this is a required weekly test", "this is a drill", "nationwide test",
        "test of the emergency alert system", "test of the emergency broadcasting system", "ipaws"
    )

    private val officialTests = listOf(
        // FEMA IPAWS archive, Required Monthly Test
        "Test! This is a State Wide Required Monthly Test of the Emergency Alert System",
        // Dec 2 alert in the approved sample
        "This is a required monthly test.",
        // FEMA, nationwide test of Oct 4, 2023
        "THIS IS A TEST of the National Wireless Emergency Alert System. No action is needed."
    )

    private fun sends(text: String, phrases: List<String>, allowTests: Boolean): Boolean {
        val isTestSend = allowTests && FalseAlarmDetector.isTestAlert(text)
        return !FalseAlarmDetector.isBlockedDespiteKeywordMatch(text, phrases, isTestSend) &&
            FalseAlarmDetector.shouldTrigger(text, emptyList(), isTrustedSource = true, allowTestAlerts = isTestSend)
    }

    @Test
    fun `an official test sends when test alerts are allowed`() {
        officialTests.forEach {
            assertTrue("marked as a test: $it", FalseAlarmDetector.isTestAlert(it))
            assertTrue("sends: $it", sends(it, filledIn, allowTests = true))
        }
    }

    @Test
    fun `an official test stays silent when test alerts are not allowed`() {
        officialTests.forEach { assertFalse(it, sends(it, filledIn, allowTests = false)) }
    }

    @Test
    fun `a phrase the person typed still stops an allowed test`() {
        officialTests.forEach { assertFalse(it, sends(it, filledIn + "test", allowTests = true)) }
    }

    @Test
    fun `other countries' filled in phrases do not stop their own test`() {
        val german = "Bundesweiter Warntag: Probealarm. Es besteht keine Gefahr."
        assertTrue(FalseAlarmDetector.isTestAlert(german))
        assertTrue(sends(german, listOf("probealarm", "warntag", "bundesweiter warntag"), allowTests = true))
        assertFalse(sends(german, listOf("probealarm"), allowTests = false))
    }

    @Test
    fun `a real alert is not taken for a test because it names an alert system`() {
        listOf(
            "IPAWS: Tornado warning in this area until 5:30 PM. Take shelter now.",
            "Standard Emergency Warning Signal. Severe tropical cyclone approaching the coast.",
            "AlertReady: tornado warning in effect. Take cover immediately.",
            "Boil water. Be alert, tests show the water is contaminated."
        ).forEach { assertFalse(it, FalseAlarmDetector.isTestAlert(it)) }
    }
}
