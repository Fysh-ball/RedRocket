package site.fysh.redrocket.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FalseAlarmDetectorTest {

    private fun fires(text: String, trusted: Boolean = true) =
        FalseAlarmDetector.shouldTrigger(text, emptyList(), isTrustedSource = trusted)

    @Test
    fun `real warnings trigger`() {
        listOf(
            "Tornado warning in this area until 5 PM. Take shelter now.",
            "Emergency alert: Flash flood warning. Evacuate immediately."
        ).forEach { assertTrue(it, fires(it)) }
    }

    @Test
    fun `tests and small talk do not trigger`() {
        assertFalse(fires("This is a test of the emergency alert system. No action is required."))
        assertFalse(fires("Your parcel will be delivered this afternoon", trusted = false))
    }

    /** normalize() strips accents, so phrases written with й, ё, ї or dotless ı never matched. */
    @Test
    fun `keywords survive accent stripping`() {
        fun hit(keyword: String, text: String) = assertTrue(
            keyword,
            FalseAlarmDetector.keywordMatchesContent(FalseAlarmDetector.normalize(keyword), FalseAlarmDetector.normalize(text))
        )
        hit("сильный пожар", "Внимание! Сильный пожар в городе")
        hit("yangın", "Dikkat: YANGIN bölgesi")
        hit("地震", "緊急地震速報です強い揺れに警戒")
    }

    @Test
    fun `short keywords do not match inside other words`() {
        fun match(k: String, t: String) = FalseAlarmDetector.keywordMatchesContent(k, FalseAlarmDetector.normalize(t))
        assertFalse(match("fire", "You were fired from the group"))
        assertTrue(match("fire", "Fire, evacuate"))
    }

    @Test
    fun `latest is not read as test`() {
        val base = "Severe weather advisory for your county, heavy rain expected"
        assertEquals(fires("$base. Get the news"), fires("$base. Get the latest"))
    }

    private val testAlert = "TEST of the Wireless Emergency Alert system. Tornado warning drill. No action is required."

    @Test
    fun `AMBER alerts never trigger`() {
        listOf(
            "AMBER Alert: Springfield, white Honda Civic, plate ABC123. Emergency alert.",
            "Emergency Alert: AMBER ALERT child abduction, take action",
            "Child abduction emergency issued for this area"
        ).forEach {
            assertFalse(it, fires(it))
            assertTrue(it, FalseAlarmDetector.isBlockedDespiteKeywordMatch(it, emptyList()))
            assertTrue(it, FalseAlarmDetector.isBlockedDespiteKeywordMatch(it, emptyList(), allowTestAlerts = true))
        }
        assertTrue(fires("Amber weather warning: extreme wind, danger to life. Take shelter now."))
    }

    @Test
    fun `test alerts trigger only when allowed`() {
        assertTrue(FalseAlarmDetector.isTestAlert(testAlert))
        assertFalse(FalseAlarmDetector.isTestAlert("Tornado warning. Take shelter now. Latest update."))
        assertTrue(FalseAlarmDetector.isBlockedDespiteKeywordMatch(testAlert, emptyList()))
        assertFalse(FalseAlarmDetector.isBlockedDespiteKeywordMatch(testAlert, emptyList(), allowTestAlerts = true))
        assertTrue(FalseAlarmDetector.markAsTest("Fire").startsWith("TEST ONLY"))
    }

    @Test
    fun `severity for the battery reminder`() {
        assertTrue(FalseAlarmDetector.isLifeThreatening("Tornado warning. Take shelter now."))
        assertFalse(FalseAlarmDetector.isLifeThreatening("Heat advisory until 8 PM"))
    }

    @Test
    fun `one test alert sends only once in ten minutes`() {
        val start = 1_000_000L
        assertFalse(TestAlertGate.sentRecently(start))
        assertTrue(TestAlertGate.tryAcquire(start))
        assertTrue(TestAlertGate.sentRecently(start + 1))
        assertFalse(TestAlertGate.tryAcquire(start + 9 * 60_000))
        assertTrue(TestAlertGate.tryAcquire(start + 11 * 60_000))
    }

    @Test
    fun `an allowed test triggers at every sensitivity but never as an AMBER alert`() {
        val plain = "THIS IS A TEST of the National Wireless Emergency Alert System. No action is needed."
        AlertSensitivity.entries.forEach {
            assertTrue(FalseAlarmDetector.shouldTrigger(plain, emptyList(), true, it, allowTestAlerts = true))
            assertFalse(FalseAlarmDetector.shouldTrigger(plain, emptyList(), true, it))
        }
        assertFalse(FalseAlarmDetector.shouldTrigger("AMBER Alert. $plain", emptyList(), true, allowTestAlerts = true))
    }

    // First lines of the real alerts from an Alberta phone's history, 2025 and 2026
    @Test
    fun albertaSystemTestsAreTestsAndRealAlbertaAlertsAreNot() {
        assertTrue(FalseAlarmDetector.isTestAlert("EMERGENCY ALERT / ALERTE D’URGENCE This is a test of the Alberta Emergency Alert system."))
        assertTrue(FalseAlarmDetector.isTestAlert("EMERGENCY ALERT / ALERTE D’URGENCE This is a scheduled test of the Alberta Emergency Alert system."))
        assertFalse(FalseAlarmDetector.isTestAlert("EMERGENCY ALERT / ALERTE D’URGENCE This is an Alberta Emergency Alert. Valleyview RCMP have issued"))
        assertFalse(FalseAlarmDetector.isTestAlert("EMERGENCY ALERT / ALERTE D’URGENCE Environment Canada: DESTRUCTIVE WINDS in this mobile coverage"))
    }
}
