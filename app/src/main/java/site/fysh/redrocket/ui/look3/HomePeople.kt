package site.fysh.redrocket.ui.look3

import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.ui.SendReach
import site.fysh.redrocket.ui.count

/** [isTexted] is false for someone who is only in locked plans. */
data class HomePerson(val number: String, val name: String, val plans: String, val isTexted: Boolean)

/** Everyone the finished plans text, once per number, in the order of the plans. */
fun homePeople(plans: List<Scenario>): List<HomePerson> =
    plans.filter { it.isValid() }
        .flatMap { plan ->
            plan.groups.filter { it.message.isNotBlank() }.flatMap { it.recipients }.filter { it.isValid() }.map { it to plan }
        }
        .groupBy { (person, _) -> person.getNormalizedNumber() }
        .map { (number, entries) ->
            val theirs = entries.map { it.second }.distinctBy { it.id }
            HomePerson(
                number, entries.first().first.label,
                theirs.joinToString { if (it.isLocked) "${it.name} (locked)" else it.name },
                isTexted = theirs.any { !it.isLocked }
            )
        }

fun peopleHeading(people: List<HomePerson>): String =
    count(people.count { it.isTexted }, "person gets your text", "people get your text")

fun tileLine(plan: Scenario): String {
    val people = count(plan.allRecipients().distinctBy { it.getNormalizedNumber() }.size, "person", "people")
    return if (plan.isLocked) "$people, locked" else people
}

internal fun launchLine(waitSeconds: Long, reach: SendReach, plans: List<Scenario>): String {
    val locked = plans.filter { it.isLocked && it.isValid() }
    return when {
        waitSeconds > 0 -> "Just sent"
        reach.people > 0 -> "Texts ${count(reach.people, "person", "people")} in ${count(reach.scenarios, "plan", "plans")}"
        locked.size == 1 -> "${locked[0].name} is locked"
        locked.isNotEmpty() -> "${locked.size} plans are locked"
        else -> "Add people and a message first"
    }
}

/** Texts shared with Classic call a plan a scenario. */
fun planWords(text: String): String = text.replace("scenario", "plan").replace("Scenario", "Plan")
