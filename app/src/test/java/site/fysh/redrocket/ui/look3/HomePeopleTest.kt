package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.ui.SendReach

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
        assertEquals("7 people get your text", peopleHeading(homePeople(listOf(tornado, flood, crew))))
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
        assertEquals("5 people get your text", peopleHeading(people))
        assertEquals("1 person gets your text", peopleHeading(homePeople(listOf(plan("Flood", mom)))))
    }

    @Test
    fun `a tile counts each number once and says when the plan is locked`() {
        assertEquals("5 people", tileLine(tornado))
        assertEquals("1 person", tileLine(plan("Flood", mom, mom)))
        assertEquals("3 people, locked", tileLine(flood.copy(isLocked = true)))
    }

    @Test
    fun `the line above the slider`() {
        val none = SendReach(0, 0)
        assertEquals("Texts 7 people in 3 plans", launchLine(0, SendReach(7, 3), emptyList()))
        assertEquals("Texts 5 people in 1 plan", launchLine(0, SendReach(5, 1), listOf(flood)))
        assertEquals("Just sent", launchLine(40, none, listOf(tornado.copy(isLocked = true))))
        assertEquals("Add people and a message first", launchLine(0, none, listOf(plan("Tornado"))))
        assertEquals("Tornado is locked", launchLine(0, none, listOf(tornado.copy(isLocked = true))))
        assertEquals("2 plans are locked", launchLine(0, none, listOf(tornado, flood).map { it.copy(isLocked = true) }))
    }

    @Test
    fun `shared texts say plan`() {
        assertEquals("To fix: locked plans", planWords("To fix: locked scenarios"))
        assertEquals("No valid unlocked plans to send", planWords("No valid unlocked scenarios to send"))
    }
}
