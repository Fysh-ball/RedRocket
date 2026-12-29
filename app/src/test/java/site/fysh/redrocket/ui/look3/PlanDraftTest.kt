package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.ui.TriggerPreset
import site.fysh.redrocket.ui.localizedTriggerPresets
import site.fysh.redrocket.util.joined

/** Expected texts come from the locked sample, prototypes/three-looks/look-3.html at c605d43. */
class PlanDraftTest {

    private val tornado = TriggerPreset(
        "Tornado", listOf("tornado warning", "tornado emergency", "confirmed tornado", "radar indicated tornado")
    )
    private val flood = TriggerPreset("Flood", listOf("flash flood warning", "flood warning"))
    private val nineTests = (1..9).map { "test $it" }

    @Test
    fun `the first five kinds are the sample's, then the other eight, then Something else`() {
        assertEquals(
            listOf(
                "Tornado", "Flood", "Hurricane / Cyclone", "Wildfire", "Earthquake",
                "Winter Storm", "Severe Thunderstorm", "Tsunami", "Volcano", "Chemical / Hazmat",
                "Nuclear / Radiological", "Nuclear Missile Strike", "General Emergency", "Something else"
            ),
            planKinds(localizedTriggerPresets("US")).map { it.name }
        )
    }

    @Test
    fun `every region keeps all its kinds and ends with Something else`() {
        listOf("US", "FR", "DE", "JP", "IN", "SA", "RU").forEach { region ->
            val presets = localizedTriggerPresets(region)
            val kinds = planKinds(presets)
            assertEquals(region, presets.map { it.name }.toSet() + "Something else", kinds.map { it.name }.toSet())
            assertEquals(region, presets.size + 1, kinds.size)
            assertEquals(region, "Something else", kinds.last().name)
        }
    }

    @Test
    fun `changing the kind swaps its words and keeps the typed ones`() {
        val draft = PlanDraft().choose(tornado).addWord("Sirens").choose(flood)
        assertEquals(listOf("flash flood warning", "flood warning", "sirens"), draft.words)
    }

    @Test
    fun `a removed typed word does not come back with the next kind`() {
        val draft = PlanDraft().choose(tornado).addWord("sirens").removeWord("sirens").choose(flood)
        assertEquals(listOf("flash flood warning", "flood warning"), draft.words)
    }

    @Test
    fun `typed words are trimmed, lower case, split at commas and never doubled`() {
        val draft = PlanDraft().choose(flood).addWord("  Flood Warning , Dam Failure,, ")
        assertEquals(listOf("flash flood warning", "flood warning", "dam failure"), draft.words)
    }

    @Test
    fun `an earlier answer is short above two words and the read-back lists all`() {
        assertEquals("tornado warning or 3 more", shortWords(tornado.keywords))
        assertEquals("flash flood warning or flood warning", shortWords(flood.keywords))
        assertEquals(
            "tornado warning, tornado emergency, confirmed tornado or radar indicated tornado",
            joined(tornado.keywords, "or")
        )
    }

    @Test
    fun `test phrases are counted above two, typed ones are named`() {
        assertEquals("9 test phrases", stopsText(nineTests, nineTests))
        assertEquals("9 test phrases or no action needed", stopsText(nineTests + "no action needed", nineTests))
        assertEquals("test 1 or test 2", stopsText(listOf("test 1", "test 2"), nineTests))
        assertEquals("no exceptions", stopsText(emptyList(), nineTests))
    }

    @Test
    fun `people are joined with and`() {
        assertEquals("Mom, Dad, Sister, Grandpa and Neighbor", joined(listOf("Mom", "Dad", "Sister", "Grandpa", "Neighbor"), "and"))
        assertEquals("Mom", joined(listOf("Mom"), "and"))
    }

    @Test
    fun `a plan is named after its kind, or its first word for Something else`() {
        assertEquals("Tornado", PlanDraft().choose(tornado).planName)
        assertEquals("Dam failure", PlanDraft().choose(SOMETHING_ELSE).addWord("dam failure").planName)
        assertEquals("New plan", PlanDraft().choose(SOMETHING_ELSE).planName)
    }

    @Test
    fun `Next says what is missing`() {
        val empty = PlanDraft()
        assertEquals("Pick at least one word.", empty.missing(Question.IF))
        assertNull(empty.missing(Question.UNLESS))
        assertEquals("Pick at least one person.", empty.missing(Question.THEN))
        assertEquals("Write a message first.", empty.copy(message = "  ").missing(Question.MESSAGE))
        val full = empty.choose(tornado).togglePerson(Recipient("Mom", "+15550101")).copy(message = "Come home")
        Question.entries.forEach { assertNull(full.missing(it)) }
    }

    @Test
    fun `a tap picks a person and a second tap drops them`() {
        val mom = Recipient("Mom", "+15550101")
        val picked = PlanDraft().togglePerson(mom)
        assertEquals(listOf(mom), picked.people)
        assertEquals(emptyList<Recipient>(), picked.togglePerson(mom).people)
    }
}
