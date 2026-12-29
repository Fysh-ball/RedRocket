package site.fysh.redrocket.ui.look3

import site.fysh.redrocket.model.PastAlert
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.ui.count
import site.fysh.redrocket.ui.resolveAlertBadge
import site.fysh.redrocket.util.joined
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** Writes "Today, 4:46 PM", "Dec 9, 7:15 PM", and the year only when it is another one. */
internal class TalkClock(private val day: DateFormat, private val dayAndYear: DateFormat, private val time: DateFormat) {
    fun text(at: Long, now: Long): String {
        val date = Date(at)
        val then = calendar(at)
        val today = calendar(now)
        val isThisYear = then[Calendar.YEAR] == today[Calendar.YEAR]
        val dayText = when {
            isThisYear && then[Calendar.DAY_OF_YEAR] == today[Calendar.DAY_OF_YEAR] -> "Today"
            isThisYear -> day.format(date)
            else -> dayAndYear.format(date)
        }
        return "$dayText, ${time.format(date)}"
    }

    private fun calendar(millis: Long) = Calendar.getInstance(time.timeZone).apply { timeInMillis = millis }
}

internal fun messagesTitle(talk: SentTalk?): String {
    val replied = talk?.people.orEmpty().count { it.reply != null }
    return when {
        talk != null && talk.sentCount > 0 -> "${talk.repliedCount} of ${talk.sentCount} replied"
        replied > 0 -> "$replied replied"
        else -> "Messages"
    }
}

/** [people] is 0 when the plan is gone or changed, so nobody knows how many it reached. */
internal fun planLine(names: List<String>, people: Int): String {
    if (names.isEmpty()) return "Sent by hand"
    val plans = "${joined(names, "and")} ${if (names.size == 1) "plan" else "plans"}, sent"
    return if (people == 0) plans else "$plans to ${count(people, "person", "people")}"
}

internal fun alertLine(alert: PastAlert, scenarios: List<Scenario>): String {
    val kind = when (val label = resolveAlertBadge(alert.source, alert.messageContent).label) {
        "Test Alert" -> "Test"
        "Missing child", "Notification" -> label
        else -> null
    }
    val result = when (alert.scenariosTriggered) {
        "" -> "Nothing sent"
        LOAD_FAILED -> "Nothing sent. Your plans could not be loaded."
        else -> planLine(triggeredPlans(alert.scenariosTriggered, scenarios).map { it.first }, 0)
    }
    return if (kind == null) result else "$kind. ${result.removeSuffix(".")}."
}
