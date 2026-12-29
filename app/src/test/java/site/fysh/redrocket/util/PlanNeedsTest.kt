package site.fysh.redrocket.util

import org.junit.Assert.assertEquals
import org.junit.Test
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario

class PlanNeedsTest {
    private val mom = Recipient("Mom", "780-555-0101")
    private val typo = Recipient("Dad", "12")

    private fun plan(vararg groups: Group, words: String = "tornado warning", isLocked: Boolean = false) =
        Scenario(name = "Tornado", description = words, groups = groups.toList(), isLocked = isLocked)

    private fun group(id: String, message: String, vararg people: Recipient) =
        Group(id = id, name = id, recipients = people.toList(), message = message)

    private fun needs(plan: Scenario) = planNeeds(plan).map { it.kind }

    @Test
    fun `a plan with a person and a message needs nothing`() {
        assertEquals(emptyList<PlanNeedKind>(), needs(plan(group("a", "Help", mom))))
    }

    @Test
    fun `each missing part is named, the person first`() {
        assertEquals(listOf(PlanNeedKind.PERSON), needs(plan(group("a", "Help"))))
        assertEquals(listOf(PlanNeedKind.MESSAGE), needs(plan(group("a", " ", mom))))
        assertEquals(listOf(PlanNeedKind.PERSON, PlanNeedKind.MESSAGE), needs(plan(group("a", ""))))
        assertEquals(listOf(PlanNeedKind.PERSON, PlanNeedKind.MESSAGE), needs(plan()))
    }

    @Test
    fun `someone whose number can not be texted is named, also beside someone who can`() {
        val need = PlanNeed(PlanNeedKind.WORKING_NUMBER, "a", "Dad")
        assertEquals(listOf(need), planNeeds(plan(group("a", "Help", typo))))
        assertEquals(listOf(need), planNeeds(plan(group("a", "Help", typo, mom))))
    }

    @Test
    fun `a locked plan has to be unlocked`() {
        assertEquals(listOf(PlanNeedKind.UNLOCK), needs(plan(group("a", "Help", mom), isLocked = true)))
        assertEquals(listOf(PlanNeedKind.PERSON, PlanNeedKind.UNLOCK), needs(plan(group("a", "Help"), isLocked = true)))
    }

    /** Both alert receivers send a plan without words on any serious alert. */
    @Test
    fun `a plan without alert words still sends, so it needs nothing`() {
        assertEquals(emptyList<PlanNeedKind>(), needs(plan(group("a", "Help", mom), words = "")))
    }

    @Test
    fun `people in a second group without a message would get nothing`() {
        val need = planNeeds(plan(group("a", "Help", mom), group("b", "", mom))).single()
        assertEquals(PlanNeed(PlanNeedKind.MESSAGE, "b", "b"), need)
        assertEquals("a message for b", need.words)
    }

    /** The plan page writes "To these people" above that group. */
    @Test
    fun `a group that was never named is named by its people`() {
        val need = planNeeds(plan(group("a", "Help", mom), group("Default", "", mom, Recipient("", "780-555-0102")))).single()
        assertEquals("a message for Mom and 780-555-0102", need.words)
    }

    @Test
    fun `the plan to fix is an unfinished one, then a locked one, then one without words`() {
        val noWords = plan(group("a", "Help", mom), words = "")
        val locked = plan(group("a", "Help", mom), isLocked = true)
        val unfinished = plan(group("a", "Help"))
        assertEquals(unfinished, planToFix(listOf(noWords, locked, unfinished)))
        assertEquals(locked, planToFix(listOf(noWords, locked)))
        assertEquals(noWords, planToFix(listOf(noWords)))
        assertEquals(null, planToFix(listOf(plan(group("a", "Help", mom)))))
    }

    @Test
    fun `a second group without people keeps no one from a text`() {
        assertEquals(emptyList<PlanNeedKind>(), needs(plan(group("a", "Help", mom), group("b", ""), group("c", "Hello"))))
    }

    @Test
    fun `the group that is nearly done is the one to finish`() {
        assertEquals(listOf(PlanNeed(PlanNeedKind.PERSON, "b")), planNeeds(plan(group("a", ""), group("b", "Help"))))
    }
}
