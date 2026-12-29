package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Test
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.util.DeviceReadiness
import site.fysh.redrocket.util.PlanNeed
import site.fysh.redrocket.util.PlanNeedKind
import site.fysh.redrocket.util.ReadinessCheck
import site.fysh.redrocket.util.SimStatus

class FinishWordsTest {
    private val people = listOf("Mom", "Dad", "Sister", "Grandpa").mapIndexed { i, name -> Recipient(name, "780-555-010$i") }

    private fun plan(words: String, vararg groups: Group) = Scenario(name = "Tornado", description = words, groups = groups.toList())

    @Test
    fun `the end of setup says what happens now`() {
        val plan = plan("tornado warning", Group(name = "Default", recipients = people.take(2), message = " Go down. "))
        assertEquals(listOf("When an alert says tornado warning, your phone texts Mom and Dad:" to "Go down."), finishLines(plan))
    }

    @Test
    fun `up to three alert words are all named`() {
        fun sentence(words: String) = finishLines(plan(words, Group(name = "Default", recipients = people.take(1), message = "Go")))[0].first
        assertEquals("When an alert says flood, tsunami or surge, your phone texts Mom:", sentence("flood,tsunami,surge"))
        assertEquals("When an alert says flood or 3 more, your phone texts Mom:", sentence("flood,tsunami,surge,dam"))
    }

    @Test
    fun `only people who get a text are named`() {
        val plan = plan(
            "", Group(name = "A", recipients = people + Recipient("Typo", "12"), message = "One"),
            Group(name = "B", recipients = people.take(1), message = "Two"), Group(name = "C", recipients = people)
        )
        assertEquals(
            listOf("When any serious alert comes in, your phone texts Mom, Dad and 2 more:" to "One", "It also texts Mom:" to "Two"),
            finishLines(plan)
        )
    }

    @Test
    fun `what is missing is said in plain words`() {
        fun line(vararg kinds: PlanNeedKind) = missingLine(kinds.map { PlanNeed(it) })
        assertEquals("Still needed: a person", line(PlanNeedKind.PERSON))
        assertEquals("Still needed: a person and a message", line(PlanNeedKind.PERSON, PlanNeedKind.MESSAGE, PlanNeedKind.UNLOCK))
        assertEquals("Locked, so it won’t send", line(PlanNeedKind.UNLOCK))
    }

    private val phone = DeviceReadiness(
        alertAccess = true, canSendSms = true, canReceiveSms = true, sim = SimStatus.READY, noDefaultSmsSim = false,
        airplaneMode = false, batteryExempt = false, pausedIfUnused = false, notificationsOn = true, mayHaveRestrictedSettings = false
    )
    private val done = plan("tornado", Group(name = "Default", recipients = people, message = "Go down."))
    private val noPerson = plan("tornado", Group(name = "Default", message = "Go down."))

    private fun checks(device: DeviceReadiness, vararg plans: Scenario) =
        ReadinessCheck.evaluate(device, plans.toList(), debugMode = false, isNewLook = true)

    @Test
    fun `the lines on People name the plan first, then one thing or a count`() {
        fun lines(device: DeviceReadiness, vararg plans: Scenario) =
            topWords(checks(device, *plans)).lines.map { it.text to it.opensPlan }

        assertEquals(listOf("All checks passed" to false), lines(phone.copy(batteryExempt = true), done))
        assertEquals(listOf("Reminder: battery" to false), lines(phone, done))
        assertEquals(listOf("2 reminders" to false), lines(phone.copy(pausedIfUnused = true), done))
        assertEquals(listOf("Tornado needs a person." to true), lines(phone, noPerson))
        assertEquals(listOf("Tornado needs a person." to true, "To fix: SIM card" to false), lines(phone.copy(airplaneMode = true), noPerson))
        assertEquals(
            listOf("Flood needs a person." to true, "Reminder: battery" to false), lines(phone, done, noPerson.copy(name = "Flood"))
        )
    }

    @Test
    fun `the end of setup never says no text can go out while one can`() {
        fun words(device: DeviceReadiness, plan: Scenario, vararg others: Scenario) =
            finishWords(plan, checks(device, plan, *others)).run { Triple(title, line, isSet) }

        val flood = noPerson.copy(name = "Flood")
        assertEquals(Triple("You’re set", "Setup is finished.", true), words(phone, done))
        assertEquals(Triple("You’re set", "Tornado is finished.", true), words(phone, done, flood))
        assertEquals(Triple("Almost set", "Flood is saved, but not finished.", false), words(phone, flood, done))
        assertEquals(Triple("Not ready yet", "Flood is saved, but no text can go out.", false), words(phone, flood))
        assertEquals(
            Triple("Not ready yet", "Tornado is saved, but an alert would send nothing.", false), words(phone.copy(alertAccess = false), done)
        )
        assertEquals(
            Triple("Not ready yet", "Tornado is saved, but no text can go out.", false), words(phone.copy(sim = SimStatus.MISSING), done)
        )
        assertEquals(
            Triple("Flood is locked", "It won’t send until you unlock it.", false),
            words(phone, done.copy(name = "Flood", isLocked = true), done)
        )
    }

    @Test
    fun `a text can go out by hand without alert access, but not without a SIM or the permission`() {
        assertEquals(true, canTextByHand(checks(phone, done)))
        assertEquals(true, canTextByHand(checks(phone.copy(alertAccess = false), done)))
        assertEquals(false, canTextByHand(checks(phone.copy(canSendSms = false), done)))
        assertEquals(false, canTextByHand(checks(phone.copy(sim = SimStatus.UNSUPPORTED), done)))
    }
}
