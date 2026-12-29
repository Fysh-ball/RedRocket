package site.fysh.redrocket.util

import android.telephony.TelephonyManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario

class ReadinessCheckTest {

    private val goodPhone = DeviceReadiness(
        alertAccess = true, canSendSms = true, canReceiveSms = true, sim = SimStatus.READY, noDefaultSmsSim = false,
        airplaneMode = false, batteryExempt = true, pausedIfUnused = false, notificationsOn = true,
        mayHaveRestrictedSettings = false
    )
    private val ana = Recipient("Ana", "+1 555 010 2030")
    private val ben = Recipient("Ben", "555 010 4050")

    private fun scenario(name: String, vararg groups: Group, locked: Boolean = false) =
        Scenario(name = name, groups = groups.toList(), isLocked = locked)

    private val home = scenario("Home", Group(name = "Family", recipients = listOf(ana, ben), message = "Help"))

    private fun check(device: DeviceReadiness = goodPhone, scenarios: List<Scenario> = listOf(home), debug: Boolean = false) =
        ReadinessCheck.evaluate(device, scenarios, debug)

    private fun List<ReadinessItem>.problem() = single { it.level != ReadinessLevel.OK }

    @Test
    fun `everything set up is ready`() {
        val items = check()
        assertTrue(items.all { it.level == ReadinessLevel.OK && it.fix == ReadinessFix.NONE })
        assertEquals("Ready", ReadinessCheck.summary(items))
        assertEquals("2 contacts in 1 scenario", items.single { it.title == "Contacts and messages" }.detail)
    }

    @Test
    fun `each blocking phone problem is not ready`() {
        val blocking = mapOf(
            goodPhone.copy(alertAccess = false) to ReadinessFix.ALERT_ACCESS,
            goodPhone.copy(canSendSms = false) to ReadinessFix.SMS_PERMISSION,
            goodPhone.copy(batteryExempt = false) to ReadinessFix.BATTERY,
            goodPhone.copy(airplaneMode = true) to ReadinessFix.AIRPLANE_MODE,
            goodPhone.copy(sim = SimStatus.MISSING) to ReadinessFix.NONE,
            goodPhone.copy(sim = SimStatus.LOCKED) to ReadinessFix.NONE,
            goodPhone.copy(sim = SimStatus.NOT_READY) to ReadinessFix.NONE,
            goodPhone.copy(sim = SimStatus.UNSUPPORTED) to ReadinessFix.NONE
        )
        blocking.forEach { (device, fix) ->
            val items = check(device)
            assertEquals(device.toString(), ReadinessLevel.NOT_READY, items.problem().level)
            assertEquals(device.toString(), fix, items.problem().fix)
            assertEquals("Not ready: 1 to fix", ReadinessCheck.summary(items))
        }
    }

    @Test
    fun `problems that do not stop texts only ask for a check`() {
        listOf(
            goodPhone.copy(canReceiveSms = false),
            goodPhone.copy(noDefaultSmsSim = true),
            goodPhone.copy(pausedIfUnused = true),
            goodPhone.copy(notificationsOn = false)
        ).forEach { device ->
            val items = check(device)
            assertEquals(device.toString(), ReadinessLevel.CHECK, items.problem().level)
            assertEquals("Ready, 1 to check", ReadinessCheck.summary(items))
        }
    }

    @Test
    fun `airplane mode is named even when it switched the SIM off`() {
        val item = check(goodPhone.copy(airplaneMode = true, sim = SimStatus.MISSING)).problem()
        assertTrue(item.detail.startsWith("Airplane mode"))
    }

    @Test
    fun `debug mode is not ready`() {
        assertEquals(ReadinessFix.APP_SETTINGS, check(debug = true).problem().fix)
    }

    @Test
    fun `without a scenario that can send, not ready`() {
        val noMessage = scenario("A", Group(name = "G", recipients = listOf(ana)))
        val noContacts = scenario("B", Group(name = "G", message = "Help"))
        val badNumber = scenario("C", Group(name = "G", recipients = listOf(Recipient("Cat", "12")), message = "Help"))
        listOf(emptyList(), listOf(noMessage, noContacts), listOf(badNumber)).forEach {
            assertEquals(ReadinessLevel.NOT_READY, check(scenarios = it).problem().level)
        }
    }

    @Test
    fun `locked scenarios`() {
        val locked = home.copy(id = "x", name = "Work", isLocked = true)
        val all = check(scenarios = listOf(locked)).problem()
        assertEquals(ReadinessLevel.NOT_READY, all.level)
        assertEquals("Locked scenarios", all.title)
        assertEquals("Locked, so won't send: \"Work\".", all.detail)

        val some = check(scenarios = listOf(home, locked)).problem()
        assertEquals(ReadinessLevel.CHECK, some.level)
        assertEquals("Locked, so won't send: \"Work\".", some.detail)
    }

    @Test
    fun `contacts who would be left out are named`() {
        val mixed = scenario(
            "Home",
            Group(name = "Family", recipients = listOf(ana, Recipient("Cat", "12")), message = "Help"),
            Group(name = "Friends", recipients = listOf(ben))
        )
        val item = check(scenarios = listOf(mixed)).problem()
        assertEquals(ReadinessLevel.CHECK, item.level)
        assertEquals("Contacts but no message: \"Home - Friends\". Bad phone number: \"Cat\".", item.detail)
    }

    @Test
    fun `an unused empty scenario is not a problem`() {
        assertEquals("Ready", ReadinessCheck.summary(check(scenarios = listOf(home, scenario("New", Group(name = "G"))))))
    }

    @Test
    fun `sim status`() {
        val absent = TelephonyManager.SIM_STATE_ABSENT
        val ready = TelephonyManager.SIM_STATE_READY
        val pin = TelephonyManager.SIM_STATE_PIN_REQUIRED
        assertEquals(SimStatus.READY, ReadinessCheck.simStatus(listOf(absent, ready)))
        assertEquals(SimStatus.READY, ReadinessCheck.simStatus(listOf(pin, ready)))
        assertEquals(SimStatus.LOCKED, ReadinessCheck.simStatus(listOf(pin, absent)))
        assertEquals(SimStatus.MISSING, ReadinessCheck.simStatus(listOf(absent, absent)))
        assertEquals(SimStatus.NOT_READY, ReadinessCheck.simStatus(listOf(absent, TelephonyManager.SIM_STATE_UNKNOWN)))
        assertEquals(SimStatus.NOT_READY, ReadinessCheck.simStatus(emptyList()))
    }
}
