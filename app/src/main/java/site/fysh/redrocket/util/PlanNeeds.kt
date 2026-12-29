package site.fysh.redrocket.util

import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario

private const val NAMED = 3

enum class PlanNeedKind { PERSON, WORKING_NUMBER, MESSAGE, UNLOCK }

/** One thing a plan still needs. A null [groupId] is the plan itself. [who] names the people or the group it is about. */
data class PlanNeed(val kind: PlanNeedKind, val groupId: String? = null, val who: String = "") {
    val words: String
        get() = when (kind) {
            PlanNeedKind.PERSON -> "a person"
            PlanNeedKind.WORKING_NUMBER -> "a working number for $who"
            PlanNeedKind.MESSAGE -> if (who.isEmpty()) "a message" else "a message for $who"
            PlanNeedKind.UNLOCK -> "unlocking"
        }
}

/** What is still missing before [plan] texts everyone in it, in the order to fix it. Empty when it is finished. */
fun planNeeds(plan: Scenario): List<PlanNeed> = buildList {
    val groups = plan.groups.filter { it.recipients.isNotEmpty() }
    if (groups.isEmpty()) {
        val group = plan.groups.firstOrNull { it.message.isNotBlank() } ?: plan.groups.firstOrNull()
        add(PlanNeed(PlanNeedKind.PERSON, group?.id))
        if (group?.message.isNullOrBlank()) add(PlanNeed(PlanNeedKind.MESSAGE, group?.id))
    }
    groups.forEach { group ->
        val unreachable = group.recipients.filter { !it.isValid() }
        if (unreachable.isNotEmpty()) add(PlanNeed(PlanNeedKind.WORKING_NUMBER, group.id, named(unreachable)))
    }
    groups.filter { it.message.isBlank() }.forEach { group ->
        // The plan page shows the group "Default" without a name
        val who = if (plan.groups.size == 1) "" else if (group.name == "Default") named(group.recipients) else group.name
        add(PlanNeed(PlanNeedKind.MESSAGE, group.id, who))
    }
    if (plan.isLocked) add(PlanNeed(PlanNeedKind.UNLOCK))
}

/** Everyone in [plan] would get a text. A lock comes after every send, so it does not make a plan unfinished. */
fun isFinished(plan: Scenario): Boolean = planNeeds(plan).all { it.kind == PlanNeedKind.UNLOCK }

/** The sending queue drops numbers that fail Recipient.isValid(). */
fun Group.canText(): Boolean = message.isNotBlank() && recipients.any { it.isValid() }

/** At least one person would get a text. */
fun Scenario.canText(): Boolean = isValid() && !isLocked && groups.any { it.canText() }

fun alertWords(plan: Scenario): List<String> = plan.description.split(",").map { it.trim() }.filter { it.isNotEmpty() }

/** One sentence on what is wrong with [plan], or null. */
fun planProblem(plan: Scenario): String? = when {
    !isFinished(plan) -> "${plan.name} needs ${neededWords(planNeeds(plan))}."
    plan.isLocked -> "${plan.name} is locked."
    alertWords(plan).isEmpty() -> "${plan.name} has no alert words, so any serious alert sends it."
    else -> null
}

/** "a person and a message", without the lock. */
fun neededWords(needs: List<PlanNeed>): String =
    joined(needs.filter { it.kind != PlanNeedKind.UNLOCK }.map { it.words }.distinct(), "and")

/** The plan to open to fix what [planProblem] says: an unfinished one first, then a locked one. Null when there is no plan to fix. */
fun planToFix(plans: List<Scenario>): Scenario? =
    if (unusedPlan(plans) != null) null
    else plans.filter { planProblem(it) != null }.minByOrNull { if (!isFinished(it)) 0 else if (it.isLocked) 1 else 2 }

/** The empty plan a new install starts with, while nobody has used it. */
fun unusedPlan(plans: List<Scenario>): Scenario? = plans.singleOrNull()?.takeIf { p ->
    p.name == "My Scenario" && !p.isLocked && !p.isFavorite && p.description.isBlank() &&
        p.groups.all { it.recipients.isEmpty() && it.message.isBlank() }
}

fun joined(parts: List<String>, last: String): String =
    if (parts.size < 2) parts.joinToString("") else "${parts.dropLast(1).joinToString(", ")} $last ${parts.last()}"

/** Up to three people by name, else two and a count. */
fun named(people: List<Recipient>): String {
    val names = people.map { it.name.ifBlank { it.phoneNumber } }
    return if (names.size > NAMED) "${names.take(2).joinToString(", ")} and ${names.size - 2} more" else joined(names, "and")
}
