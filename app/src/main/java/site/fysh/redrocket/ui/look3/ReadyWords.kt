package site.fysh.redrocket.ui.look3

import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.count
import site.fysh.redrocket.ui.lowercaseFirst
import site.fysh.redrocket.util.PlanNeed
import site.fysh.redrocket.util.ReadinessCheck
import site.fysh.redrocket.util.ReadinessFix
import site.fysh.redrocket.util.ReadinessItem
import site.fysh.redrocket.util.ReadinessLevel
import site.fysh.redrocket.util.ReadyState
import site.fysh.redrocket.util.alertWords
import site.fysh.redrocket.util.canText
import site.fysh.redrocket.util.isFinished
import site.fysh.redrocket.util.joined
import site.fysh.redrocket.util.named
import site.fysh.redrocket.util.neededWords
import site.fysh.redrocket.util.planNeeds
import site.fysh.redrocket.util.planToFix

private const val NAMED_WORDS = 3

/** A tap on the line opens the plan to fix, or else the checks. */
internal data class TopLine(val text: String, val opensPlan: Boolean)
internal data class TopWords(val title: String, val lines: List<TopLine>)

/** [isSet]: this plan is finished and nothing on the phone stops it, also while another plan is unfinished. */
internal data class FinishWords(val title: String, val line: String, val isSet: Boolean = false)

private val ReadyState.title: String
    get() = when (this) {
        ReadyState.NOT_READY -> "Not ready yet"
        ReadyState.ALMOST -> "Almost set"
        ReadyState.SET -> "You’re set"
    }

/** The big words on People, with what to fix or to be reminded of, the plan first. */
internal fun topWords(checks: List<ReadinessItem>): TopWords {
    val worst = ReadinessCheck.worst(checks)
    val (plans, others) = checks.filter { it.level == worst && worst != ReadinessLevel.OK }.partition { it.fix == ReadinessFix.SCENARIOS }
    val isStop = worst == ReadinessLevel.NOT_READY
    val other = when {
        others.isEmpty() -> null
        others.size > 1 -> if (isStop) "${others.size} things to fix" else "${others.size} reminders"
        else -> "${if (isStop) "To fix" else "Reminder"}: ${others[0].title.lowercaseFirst()}"
    }
    val lines = plans.map { TopLine(it.detail, opensPlan = true) } + listOfNotNull(other?.let { TopLine(it, opensPlan = false) })
    return TopWords(ReadinessCheck.state(checks).title, lines.ifEmpty { listOf(TopLine("All checks passed", opensPlan = false)) })
}

/** What on the phone, not in a plan, keeps an alert from sending texts. */
internal fun phoneStops(checks: List<ReadinessItem>): List<ReadinessItem> =
    checks.filter { it.fix != ReadinessFix.SCENARIOS && it.level == ReadinessLevel.NOT_READY }

/** The slider works without alert access; everything else that is not ready stops it too. */
internal fun canTextByHand(checks: List<ReadinessItem>): Boolean = phoneStops(checks).all { it.fix == ReadinessFix.ALERT_ACCESS }

/** The saved plans, with the edits of the open one that are not saved to the list yet. */
internal fun currentPlans(uiState: MainUiState): List<Scenario> =
    uiState.scenarios.map { if (it.id == uiState.currentScenario.id) uiState.currentScenario else it }

/** The end of setup for [plan]. */
internal fun finishWords(plan: Scenario, checks: List<ReadinessItem>): FinishWords {
    val state = ReadinessCheck.state(checks)
    val stops = phoneStops(checks)
    return when {
        planNeeds(plan).isEmpty() && stops.isEmpty() ->
            FinishWords(ReadyState.SET.title, if (state == ReadyState.ALMOST) "${plan.name} is finished." else "Setup is finished.", isSet = true)
        state != ReadyState.NOT_READY && isFinished(plan) -> FinishWords("${plan.name} is locked", "It won’t send until you unlock it.")
        state != ReadyState.NOT_READY -> FinishWords(state.title, "${plan.name} is saved, but not finished.")
        stops.isNotEmpty() && canTextByHand(checks) -> FinishWords(state.title, "${plan.name} is saved, but an alert would send nothing.")
        else -> FinishWords(state.title, "${plan.name} is saved, but no text can go out.")
    }
}

/** "Still needed: a person and a message." */
internal fun missingLine(needs: List<PlanNeed>): String =
    neededWords(needs).let { if (it.isEmpty()) "Locked, so it won’t send" else "Still needed: $it" }

/** What happens now, one sentence for each group that gets a text, with its message. */
internal fun finishLines(plan: Scenario): List<Pair<String, String>> {
    val words = alertWords(plan)
    val said = if (words.size > NAMED_WORDS) shortWords(words) else joined(words, "or")
    val alert = if (words.isEmpty()) "When any serious alert comes in" else "When an alert says $said"
    return plan.groups.filter { it.canText() }.mapIndexed { i, group ->
        val people = named(group.recipients.filter { it.isValid() })
        (if (i == 0) "$alert, your phone texts $people:" else "It also texts $people:") to group.message.trim()
    }
}

/** Who a send by hand would text, or why it would text no one. */
internal fun launchLine(waitSeconds: Long, people: Int, plans: List<Scenario>, canText: Boolean): String {
    val locked = plans.filter { it.isLocked && isFinished(it) }
    return when {
        waitSeconds > 0 -> "Just sent"
        people > 0 && !canText -> "Texts can’t go out yet"
        people > 0 -> "Texts ${count(people, "person", "people")} in ${count(plans.count { it.canText() }, "plan", "plans")}"
        locked.size == 1 -> "${locked[0].name} is locked"
        locked.isNotEmpty() -> "${locked.size} plans are locked"
        else -> planToFix(plans)?.let { "Add ${neededWords(planNeeds(it))} first" } ?: "Make a plan first"
    }
}
