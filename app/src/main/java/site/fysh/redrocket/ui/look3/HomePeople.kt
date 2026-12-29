package site.fysh.redrocket.ui.look3

import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.ui.count
import site.fysh.redrocket.util.isFinished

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

/** [getTexts] is false while something on the phone keeps an alert from sending. */
fun peopleHeading(people: List<HomePerson>, getTexts: Boolean): String =
    if (getTexts) count(people.count { it.isTexted }, "person gets your text", "people get your text")
    else count(people.size, "person in your plans", "people in your plans")

fun tileLine(plan: Scenario): String {
    val people = count(plan.allRecipients().distinctBy { it.getNormalizedNumber() }.size, "person", "people")
    return when {
        !isFinished(plan) -> "Not finished"
        plan.isLocked -> "$people, locked"
        else -> people
    }
}

/** Texts shared with Classic call a plan a scenario. */
fun planWords(text: String): String = text.replace("scenario", "plan").replace("Scenario", "Plan")
