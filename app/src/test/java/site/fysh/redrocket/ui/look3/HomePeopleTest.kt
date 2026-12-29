package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario

class HomePeopleTest {
    private val mom = Recipient("Mom", "555-010-0001")
    private val dad = Recipient("Dad", "555-010-0002")
    private val sister = Recipient("Sister", "555-010-0003")
    private val grandpa = Recipient("Grandpa", "555-010-0004")
    private val neighbor = Recipient("Neighbor", "555-010-0005")
    private val foreman = Recipient("Foreman", "555-010-0006")
    private val nightShift = Recipient("Night shift", "555-010-0007")

    private fun plan(name: String, vararg people: Recipient, message: String = "Help") =
        Scenario(id = name, name = name, groups = listOf(Group(name = "Default", recipients = people.toList(), message = message)))

    private val tornado = plan("Tornado", mom, dad, sister, grandpa, neighbor)
    private val flood = plan("Flood", mom, dad, grandpa)
    private val crew = plan("Work crew", foreman, nightShift)

    private fun rows(vararg plans: Scenario) = homePeople(plans.toList()).map { it.name to it.plans }

    @Test
    fun `everyone is listed once with the names of their plans`() {
        assertEquals(
            listOf(
                "Mom" to "Tornado, Flood", "Dad" to "Tornado, Flood", "Sister" to "Tornado", "Grandpa" to "Tornado, Flood",
                "Neighbor" to "Tornado", "Foreman" to "Work crew", "Night shift" to "Work crew"
            ),
            rows(tornado, flood, crew)
        )
        assertEquals("7 people get your text", peopleHeading(homePeople(listOf(tornado, flood, crew)), true))
    }

    @Test
    fun `the same number written differently is one person, and one plan is named once`() {
        val twice = tornado.copy(groups = tornado.groups + Group(name = "Family", recipients = listOf(mom), message = "Hi"))
        assertEquals("Mom" to "Tornado, Flood", rows(twice, plan("Flood", Recipient("Mother", "(555) 010 0001"))).first())
    }

    @Test
    fun `nobody is listed who would get no text`() {
        assertTrue(rows(plan("Tornado", mom, message = " "), plan("Flood", Recipient("Typo", "12"))).isEmpty())
    }

    @Test
    fun `a person only in a locked plan stays listed but is not counted`() {
        val people = homePeople(listOf(tornado, crew.copy(isLocked = true)))
        assertEquals("Work crew (locked)", people.last().plans)
        assertEquals("5 people get your text", peopleHeading(people, true))
        assertEquals("7 people in your plans", peopleHeading(people, false))
        assertEquals("1 person gets your text", peopleHeading(homePeople(listOf(plan("Flood", mom))), true))
    }

    @Test
    fun `a tile counts each number once and says when the plan is locked`() {
        assertEquals("5 people", tileLine(tornado))
        assertEquals("1 person", tileLine(plan("Flood", mom, mom)))
        assertEquals("3 people, locked", tileLine(flood.copy(isLocked = true)))
        assertEquals("Not finished", tileLine(plan("Flood")))
        assertEquals("Not finished", tileLine(plan("Flood", mom, Recipient("Typo", "12"))))
    }

    @Test
    fun `the line above the slider`() {
        fun line(people: Int, vararg plans: Scenario, wait: Long = 0, canText: Boolean = true) = launchLine(wait, people, plans.toList(), canText)
        val locked = tornado.copy(isLocked = true)
        assertEquals("Texts 7 people in 3 plans", line(7, tornado, flood, crew))
        assertEquals("Texts 3 people in 1 plan", line(3, flood, plan("Tornado", Recipient("Typo", "12"))))
        assertEquals("Texts can’t go out yet", line(3, flood, canText = false))
        assertEquals("Just sent", line(0, locked, wait = 40))
        assertEquals("Tornado is locked", line(0, locked))
        assertEquals("2 plans are locked", line(0, locked, flood.copy(isLocked = true)))
        assertEquals("Add a person first", line(0, plan("Tornado")))
        assertEquals("Add a message first", line(0, plan("Tornado", mom, message = "")))
        assertEquals("Add a person and a message first", line(0, plan("Tornado", message = "")))
        assertEquals("Add a working number for Typo first", line(0, plan("Tornado", Recipient("Typo", "12"))))
        assertEquals("Make a plan first", line(0))
        assertEquals("Make a plan first", line(0, plan("My Scenario", message = "")))
    }

    @Test
    fun `shared texts say plan`() {
        assertEquals("To fix: locked plans", planWords("To fix: locked scenarios"))
        assertEquals("No valid unlocked plans to send", planWords("No valid unlocked scenarios to send"))
    }
}
