package site.fysh.redrocket.ui.look3

import androidx.compose.runtime.saveable.listSaver
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.ui.TriggerPreset

/** The four questions, in the order they are asked. */
enum class Question { IF, UNLESS, THEN, MESSAGE }

/** Starts with no words: the person types their own. */
val SOMETHING_ELSE = TriggerPreset("Something else", emptyList())

/** How many kinds show before "More kinds". */
const val FIRST_KINDS = 5

private val KIND_ORDER = listOf(
    "Tornado", "Flood", "Hurricane / Cyclone", "Wildfire", "Earthquake",
    "Winter Storm", "Severe Thunderstorm", "Tsunami", "Volcano", "Chemical / Hazmat",
    "Nuclear / Radiological", "Nuclear Missile Strike", "General Emergency"
)

fun planKinds(presets: List<TriggerPreset>): List<TriggerPreset> =
    presets.sortedBy { KIND_ORDER.indexOf(it.name).let { i -> if (i < 0) KIND_ORDER.size else i } } + SOMETHING_ELSE

/** A plan while its questions are being answered. Nothing is saved before "Save plan". */
data class PlanDraft(
    val kind: String = "",
    val words: List<String> = emptyList(),
    val typed: List<String> = emptyList(),
    val people: List<Recipient> = emptyList(),
    val message: String = ""
) {
    val planName: String
        get() = (if (kind.isEmpty() || kind == SOMETHING_ELSE.name) words.firstOrNull() ?: "New plan" else kind)
            .replaceFirstChar { it.uppercase() }

    fun choose(preset: TriggerPreset) = copy(kind = preset.name, words = (preset.keywords + typed).distinct())

    fun addWord(text: String): PlanDraft {
        // Saved words are separated by commas, so a comma can never be part of one
        val new = text.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() && it !in words }.distinct()
        return copy(words = words + new, typed = typed + new)
    }

    fun removeWord(word: String) = copy(words = words - word, typed = typed - word)

    fun togglePerson(person: Recipient) = copy(people = if (person in people) people - person else people + person)

    /** What keeps Next from going on, or null. */
    fun missing(question: Question): String? = when (question) {
        Question.IF -> "Pick at least one word.".takeIf { words.isEmpty() }
        Question.UNLESS -> null
        Question.THEN -> "Pick at least one person.".takeIf { people.isEmpty() }
        Question.MESSAGE -> "Write a message first.".takeIf { message.isBlank() }
    }

    companion object {
        /** Keeps the answers through a rotation and when Android closes the app in the background. */
        val Saver = listSaver<PlanDraft, Any>(
            save = { d ->
                listOf(
                    d.kind, ArrayList(d.words), ArrayList(d.typed), d.message,
                    ArrayList(d.people.map { it.name }), ArrayList(d.people.map { it.phoneNumber })
                )
            },
            restore = { saved ->
                fun strings(i: Int) = (saved[i] as List<*>).map { it as String }
                PlanDraft(
                    kind = saved[0] as String, words = strings(1), typed = strings(2), message = saved[3] as String,
                    people = strings(4).zip(strings(5)) { name, phone -> Recipient(name, phone) }
                )
            }
        )
    }
}

fun joined(parts: List<String>, last: String): String =
    if (parts.size < 2) parts.joinToString("") else "${parts.dropLast(1).joinToString(", ")} $last ${parts.last()}"

fun shortWords(words: List<String>): String =
    if (words.size > 2) "${words[0]} or ${words.size - 1} more" else joined(words, "or")

fun stopsText(phrases: List<String>, builtIn: List<String>): String {
    val (known, own) = phrases.partition { it in builtIn }
    return joined(if (known.size > 2) listOf("${known.size} test phrases") + own else phrases, "or").ifEmpty { "no exceptions" }
}

val Recipient.label: String get() = name.ifBlank { phoneNumber }

/** The empty plan a new install starts with, while nobody has used it. */
fun unusedPlan(plans: List<Scenario>): Scenario? = plans.singleOrNull()?.takeIf { p ->
    p.name == "My Scenario" && !p.isLocked && !p.isFavorite && p.description.isBlank() &&
        p.groups.all { it.recipients.isEmpty() && it.message.isBlank() }
}

/** The unused plan becomes the first plan; after that every answer set is a new one. */
fun planToSave(draft: PlanDraft, plans: List<Scenario>): Scenario {
    return (unusedPlan(plans) ?: Scenario(name = "", orderIndex = plans.size)).copy(
        name = draft.planName,
        description = draft.words.joinToString(","),
        groups = listOf(Group(name = "Default", recipients = draft.people, message = draft.message.trim()))
    )
}

/** The plan and group that already hold this person, or null. [others] are the plans they may not be in either. */
fun alreadyIn(plan: Scenario, groupId: String, others: List<Scenario>, isSame: (Recipient) -> Boolean): Pair<String, String>? =
    (listOf(plan.copy(groups = plan.groups.filter { it.id != groupId })) + others.filter { it.id != plan.id })
        .firstNotNullOfOrNull { p -> p.groups.firstOrNull { it.recipients.any(isSame) }?.let { p.name to it.name } }
