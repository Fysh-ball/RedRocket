package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Test
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.util.DeviceReadiness
import site.fysh.redrocket.util.ReadinessCheck
import site.fysh.redrocket.util.SimStatus
import site.fysh.redrocket.util.planNeeds
import site.fysh.redrocket.util.planToFix

/** What each page says about the same plans. The expected words come from the repair brief of 2026-12-29. */
class PlanStateTableTest {
    private val phone = DeviceReadiness(
        alertAccess = true, canSendSms = true, canReceiveSms = true, sim = SimStatus.READY, noDefaultSmsSim = false,
        airplaneMode = false, batteryExempt = true, pausedIfUnused = false, notificationsOn = true, mayHaveRestrictedSettings = false
    )
    private val anna = Recipient("Anna", "780-555-0101")
    private val ben = Recipient("Ben", "780-555-0102")
    private val badBen = Recipient("Ben", "12")

    private fun group(name: String, message: String, vararg people: Recipient) =
        Group(id = name, name = name, recipients = people.toList(), message = message)

    private fun plan(name: String, vararg groups: Group, words: String = "tornado warning") =
        Scenario(id = name, name = name, description = words, groups = groups.toList())

    private val tornado = plan("Tornado", group("Default", "Help", anna, ben))

    /** [tile], [bottom] and [finish] are about the last plan. [opens] is the plan that a tap on the main page's line opens. */
    private data class Row(
        val state: String, val plans: List<Scenario>, val main: String, val line: String, val tile: String, val bottom: String,
        val finish: String, val opens: String? = null, val phone: DeviceReadiness? = null
    )

    private val table = listOf(
        Row("complete plan", listOf(tornado), "You’re set", "All checks passed", "2 people", "Done", "You’re set"),
        Row(
            "no person", listOf(plan("Tornado", group("Default", "Help"))), "Not ready yet", "Tornado needs a person.",
            "Not finished", "Still needed: a person", "Not ready yet", opens = "Tornado"
        ),
        Row(
            "no message", listOf(plan("Tornado", group("Default", "", anna))), "Not ready yet", "Tornado needs a message.",
            "Not finished", "Still needed: a message", "Not ready yet", opens = "Tornado"
        ),
        Row(
            "no person and no message", listOf(plan("Tornado", group("Default", ""))), "Not ready yet",
            "Tornado needs a person and a message.", "Not finished", "Still needed: a person and a message", "Not ready yet", opens = "Tornado"
        ),
        Row(
            "only a number that does not work", listOf(plan("Tornado", group("Default", "Help", badBen))), "Not ready yet",
            "Tornado needs a working number for Ben.", "Not finished", "Still needed: a working number for Ben", "Not ready yet", opens = "Tornado"
        ),
        Row(
            "one good and one bad number", listOf(plan("Tornado", group("Default", "Help", anna, badBen))), "Almost set",
            "Tornado needs a working number for Ben.", "Not finished", "Still needed: a working number for Ben", "Almost set", opens = "Tornado"
        ),
        Row(
            "two groups, one without a message", listOf(plan("Tornado", group("Default", "Help", anna), group("Neighbors", "", ben))),
            "Almost set", "Tornado needs a message for Neighbors.", "Not finished", "Still needed: a message for Neighbors", "Almost set",
            opens = "Tornado"
        ),
        Row(
            "a finished plan and an incomplete one", listOf(tornado, plan("Flood", group("Default", "Help"))), "Almost set",
            "Flood needs a person.", "Not finished", "Still needed: a person", "Almost set", opens = "Flood"
        ),
        Row(
            "a finished plan and an empty named one", listOf(tornado, plan("Flood", group("Default", ""), words = "")), "Almost set",
            "Flood needs a person and a message.", "Not finished", "Still needed: a person and a message", "Almost set", opens = "Flood"
        ),
        Row(
            "a finished plan after an incomplete one", listOf(plan("Flood", group("Default", "Help")), tornado), "Almost set",
            "Flood needs a person.", "2 people", "Done", "You’re set", opens = "Flood"
        ),
        Row(
            "one named plan, emptied", listOf(plan("Tornado", group("Default", ""), words = "")), "Not ready yet",
            "Tornado needs a person and a message.", "Not finished", "Still needed: a person and a message", "Not ready yet", opens = "Tornado"
        ),
        Row(
            "the only plan is locked", listOf(tornado.copy(isLocked = true)), "Not ready yet", "Tornado is locked.",
            "2 people, locked", "Locked, so it won’t send", "Not ready yet", opens = "Tornado"
        ),
        Row(
            "a second plan is locked", listOf(tornado, tornado.copy(id = "Flood", name = "Flood", isLocked = true)), "You’re set",
            "Flood is locked.", "2 people, locked", "Locked, so it won’t send", "Flood is locked", opens = "Flood"
        ),
        Row(
            "no alert words", listOf(tornado.copy(description = "")), "You’re set",
            "Tornado has no alert words, so any serious alert sends it.", "2 people", "Done", "You’re set", opens = "Tornado"
        ),
        Row(
            "no text permission", listOf(tornado), "Not ready yet", "To fix: text messages", "2 people", "Done", "Not ready yet",
            phone = phone.copy(canSendSms = false)
        ),
        Row(
            "no SIM", listOf(tornado), "Not ready yet", "To fix: SIM card", "2 people", "Done", "Not ready yet",
            phone = phone.copy(sim = SimStatus.MISSING)
        )
    )

    @Test
    fun `every page says the same thing about a plan`() {
        val wrong = table.mapNotNull { row ->
            val checks = ReadinessCheck.evaluate(row.phone ?: phone, row.plans, debugMode = false, isNewLook = true)
            val top = topWords(checks)
            val plan = row.plans.last()
            val said = row.copy(
                main = top.title, line = top.lines.first().text, tile = tileLine(plan),
                bottom = planNeeds(plan).let { if (it.isEmpty()) "Done" else missingLine(it) },
                finish = finishWords(plan, checks).title,
                opens = if (top.lines.first().opensPlan) planToFix(row.plans)?.id ?: "a new plan" else null
            )
            fun words(r: Row) = "${r.main} | ${r.line} | tile: ${r.tile} | plan: ${r.bottom} | finish: ${r.finish} | opens: ${r.opens}"
            println("${row.state} => ${words(said)}")
            if (said == row) null else "${row.state}\n  expected ${words(row)}\n  said     ${words(said)}"
        }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }
}
