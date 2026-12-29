package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario

class SavePlanTest {
    private val mom = Recipient("Mom", "5550101")
    private val draft = PlanDraft(
        kind = "Tornado", words = listOf("tornado warning", "tornado emergency"),
        people = listOf(mom), message = " Tornado warning here. "
    )
    private val empty = Scenario(id = "first", name = "My Scenario", groups = listOf(Group(name = "Default")))

    @Test
    fun `the first plan fills the empty one the app starts with`() {
        val plan = planToSave(draft, listOf(empty))
        assertEquals("first", plan.id)
        assertEquals("Tornado", plan.name)
        assertEquals("tornado warning,tornado emergency", plan.description)
        assertEquals(listOf(mom), plan.groups.single().recipients)
        assertEquals("Tornado warning here.", plan.groups.single().message)
    }

    @Test
    fun `a plan in use is never written over`() {
        for (used in listOf(
            empty.copy(description = "flood warning"),
            empty.copy(groups = listOf(Group(name = "Default", recipients = listOf(mom)))),
            empty.copy(groups = listOf(Group(name = "Default", message = "Hello"))),
            empty.copy(isLocked = true),
            empty.copy(isFavorite = true),
            empty.copy(name = "Work crew")
        )) {
            val plan = planToSave(draft, listOf(used))
            assertNotEquals("first", plan.id)
            assertEquals(1, plan.orderIndex)
        }
    }

    @Test
    fun `one person may be in two plans but not twice in one`() {
        val flood = Scenario(id = "f", name = "Flood", groups = listOf(Group(id = "g", name = "Default", recipients = listOf(mom))))
        val tornado = Scenario(id = "t", name = "Tornado", groups = listOf(Group(id = "a", name = "Default"), Group(id = "b", name = "Work", recipients = listOf(mom))))
        val same = { other: Recipient -> other.phoneNumber == mom.phoneNumber }

        assertNull(alreadyIn(flood.copy(id = "x", groups = listOf(Group(id = "n", name = "Default"))), "n", emptyList(), same))
        assertEquals("Tornado" to "Work", alreadyIn(tornado, "a", emptyList(), same))
        assertEquals("Flood" to "Default", alreadyIn(tornado.copy(groups = tornado.groups.take(1)), "a", listOf(flood), same))
    }
}
