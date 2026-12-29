package site.fysh.redrocket.util

import org.junit.Assert.assertEquals
import org.junit.Test
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario

/** What the new look calls ready, a reminder or not ready. Classic's levels are in ReadinessCheckTest. */
class ReadinessNewLookTest {
    private val goodPhone = DeviceReadiness(
        alertAccess = true, canSendSms = true, canReceiveSms = true, sim = SimStatus.READY, noDefaultSmsSim = false,
        airplaneMode = false, batteryExempt = true, pausedIfUnused = false, notificationsOn = true,
        mayHaveRestrictedSettings = false
    )
    private val mom = Recipient("Mom", "780-555-0101")

    private fun plan(name: String, message: String, vararg people: Recipient, words: String = "tornado warning") = Scenario(
        name = name, description = words, groups = listOf(Group(name = "Default", recipients = people.toList(), message = message))
    )

    private val tornado = plan("Tornado", "Help", mom)

    private fun check(phone: DeviceReadiness = goodPhone, vararg plans: Scenario = arrayOf(tornado)) =
        ReadinessCheck.evaluate(phone, plans.toList(), debugMode = false, isNewLook = true)

    private fun List<ReadinessItem>.problem() = single { it.level != ReadinessLevel.OK }

    @Test
    fun `a finished plan on a phone that allows everything is ready`() {
        assertEquals(ReadinessLevel.OK, ReadinessCheck.worst(check()))
    }

    @Test
    fun `what stops texts is not ready`() {
        listOf(
            goodPhone.copy(alertAccess = false) to ReadinessFix.ALERT_ACCESS,
            goodPhone.copy(canSendSms = false) to ReadinessFix.SMS_PERMISSION,
            goodPhone.copy(airplaneMode = true) to ReadinessFix.AIRPLANE_MODE,
            goodPhone.copy(sim = SimStatus.MISSING) to ReadinessFix.SIM_SETTINGS,
            goodPhone.copy(sim = SimStatus.LOCKED) to ReadinessFix.SIM_SETTINGS,
            goodPhone.copy(sim = SimStatus.UNSUPPORTED) to ReadinessFix.NONE
        ).forEach { (phone, fix) ->
            assertEquals(ReadinessLevel.NOT_READY, check(phone).problem().level)
            assertEquals(fix, check(phone).problem().fix)
        }
    }

    @Test
    fun `what only makes it less sure is a reminder`() {
        listOf(
            goodPhone.copy(batteryExempt = false) to ReadinessFix.BATTERY,
            goodPhone.copy(pausedIfUnused = true) to ReadinessFix.APP_INFO,
            goodPhone.copy(notificationsOn = false) to ReadinessFix.NOTIFICATIONS
        ).forEach { (phone, fix) ->
            assertEquals(ReadinessLevel.CHECK, check(phone).problem().level)
            assertEquals(fix, check(phone).problem().fix)
        }
    }

    @Test
    fun `no person, no message, no plan and only locked plans are not ready`() {
        listOf(
            arrayOf(plan("Tornado", "Help")),
            arrayOf(plan("Tornado", "", mom)),
            emptyArray(),
            arrayOf(tornado.copy(isLocked = true))
        ).forEach { plans ->
            val item = check(goodPhone, *plans).problem()
            assertEquals(ReadinessLevel.NOT_READY, item.level)
            assertEquals(ReadinessFix.SCENARIOS, item.fix)
        }
    }

    @Test
    fun `the plan and its missing part are named`() {
        assertEquals("Tornado needs a person.", check(goodPhone, plan("Tornado", "Help")).problem().detail)
        assertEquals("Tornado needs a message.", check(goodPhone, plan("Tornado", "", mom)).problem().detail)
        assertEquals("Tornado is locked.", check(goodPhone, tornado.copy(isLocked = true)).problem().detail)
    }

    @Test
    fun `an unfinished plan beside a finished one is almost set and names it`() {
        val item = check(goodPhone, tornado, plan("Flood", "Help")).problem()
        assertEquals(ReadinessLevel.CHECK, item.level)
        assertEquals("Flood needs a person.", item.detail)
        assertEquals(ReadyState.ALMOST, ReadinessCheck.state(check(goodPhone, tornado, plan("Flood", "Help"))))
        assertEquals("Almost set, 1 to check", ReadinessCheck.summary(check(goodPhone, tornado, plan("Flood", "Help"))))
    }

    @Test
    fun `an empty plan beside a finished one is unfinished too`() {
        val item = check(goodPhone, tornado, plan("New", "", words = "")).problem()
        assertEquals("New needs a person and a message.", item.detail)
    }

    @Test
    fun `only the plan nobody has used asks for a first plan`() {
        assertEquals("Make a plan first.", check(goodPhone, plan("My Scenario", "", words = "")).problem().detail)
        assertEquals("Tornado needs a person and a message.", check(goodPhone, plan("Tornado", "", words = "")).problem().detail)
    }

    @Test
    fun `a missing SIM says what to do`() {
        val item = check(goodPhone.copy(sim = SimStatus.MISSING)).problem()
        assertEquals("No SIM card found. Put one in, or turn on an eSIM.", item.detail)
    }

    @Test
    fun `the battery reminder says what can happen and how to prevent it`() {
        val limited = goodPhone.copy(batteryExempt = false)
        assertEquals(
            "To save battery, Android can hold a text back until you tap a notification. Allow background use to prevent this.",
            check(limited).problem().detail
        )
        assertEquals(
            "To save battery, Android can hold a text back. Allow background use to prevent this.",
            check(limited.copy(notificationsOn = false)).single { it.fix == ReadinessFix.BATTERY }.detail
        )
    }

    @Test
    fun `a locked plan and a plan without words do not make a plan unfinished`() {
        assertEquals(ReadyState.SET, ReadinessCheck.state(check(goodPhone, tornado, tornado.copy(id = "2", isLocked = true))))
        assertEquals(ReadyState.SET, ReadinessCheck.state(check(goodPhone, tornado.copy(description = ""))))
    }

    @Test
    fun `a plan without alert words sends on any serious alert, so it is a reminder`() {
        val item = check(goodPhone, plan("Tornado", "Help", mom, words = " , ")).problem()
        assertEquals(ReadinessLevel.CHECK, item.level)
        assertEquals("Tornado has no alert words, so any serious alert sends it.", item.detail)
    }
}
