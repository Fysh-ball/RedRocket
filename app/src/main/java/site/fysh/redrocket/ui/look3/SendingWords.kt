package site.fysh.redrocket.ui.look3

import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.queue.MessageQueueManager
import site.fysh.redrocket.queue.QueuedText
import site.fysh.redrocket.queue.TextState
import site.fysh.redrocket.ui.CompletionStats
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.count
import site.fysh.redrocket.ui.duration
import site.fysh.redrocket.ui.timeAgo
import site.fysh.redrocket.util.joined
import site.fysh.redrocket.util.normalizePhone

enum class SendingState { SENDING, RETRYING, SENT, FAILED }

enum class Tone { PLAIN, BUSY, GOOD, WANT, URGENT, BAD }

data class SendingPerson(
    val number: String, val name: String, val small: String?, val label: String, val tone: Tone, val canCall: Boolean = false
)

data class SendingBar(val text: String, val done: Int, val total: Int, val time: String = "")

data class ReplyTally(val urgent: Int, val want: Int, val safe: Int)

/** Everything the sending dashboard shows, apart from the live listening time. */
data class SendingView(
    val state: SendingState,
    val heading: String,
    val title: String,
    val people: List<SendingPerson>,
    val bar: SendingBar? = null,
    val failedLine: String? = null,
    val lead: String? = null,
    val tally: ReplyTally? = null
)

/** Null when nothing was ever sent. [talk] is the newest send as the Messages page tells it. */
fun sendingView(uiState: MainUiState, talk: SentTalk?, region: String, now: Long): SendingView? = when {
    uiState.isSending -> runningView(uiState, region)
    uiState.showSuccessPopup -> finishedView(uiState, uiState.texts, talk?.takeIf { it.isAbout(uiState.texts) }, region, now)
    talk != null -> finishedView(uiState, uiState.texts.filter { text -> talk.plans.any { it.id == text.scenarioId } }, talk, region, now)
    else -> null
}

fun homeSendTitle(uiState: MainUiState): String {
    val names = planNames(uiState.texts, uiState.scenarios)
    return when {
        !uiState.isSending -> resultTitle(uiState.texts, uiState.completionStats)
        uiState.statusIndicators.retrying -> "Trying again"
        names.isEmpty() -> "Sending"
        names == listOf(TEST) -> "Sending a test"
        names.size == 1 -> "Sending ${names[0]}"
        else -> "Sending ${names.size} plans"
    }
}

fun sentBar(uiState: MainUiState): SendingBar {
    val sent = (uiState.processedCount - uiState.failedCount).coerceAtLeast(0)
    return SendingBar("$sent of ${uiState.totalCount}${noun(uiState.texts)} sent", sent, uiState.totalCount, duration(uiState.elapsedTimeSeconds))
}

private const val TEST = "test"
internal const val FAILED_ADVICE = "Check your signal and send again, or call."
private val UNSENT = setOf(TextState.RETRYING, TextState.FAILED)

private fun SentTalk.isAbout(texts: List<QueuedText>) = plans.any { plan -> texts.any { it.scenarioId == plan.id } }

private fun planNames(texts: List<QueuedText>, plans: List<Scenario>): List<String> =
    texts.map { it.scenarioId }.distinct().mapNotNull { id ->
        if (MessageQueueManager.isTestScenario(id)) TEST else plans.find { it.id == id }?.name
    }.distinct()

private fun dashboardHeading(names: List<String>) = if (names.isEmpty()) "Dashboard" else "Dashboard, ${joined(names, "and")}"

/** Someone in two plans gets two texts, so then the counts say what they count. */
private fun noun(texts: List<QueuedText>) =
    if (texts.size > texts.distinctBy { it.recipient.getNormalizedNumber() }.size) " texts" else ""

private fun resultTitle(texts: List<QueuedText>, stats: CompletionStats?): String {
    val sent = stats?.run { sentSuccessfully + requiredRetries } ?: texts.count { it.state == TextState.SENT }
    val failed = stats?.failedPermanently ?: texts.count { it.state == TextState.FAILED }
    return when {
        sent == 0 -> "Nothing was sent"
        texts.any { it.state == TextState.STOPPED } -> "$sent of ${texts.size}${noun(texts)} sent"
        failed > 0 -> "$sent${noun(texts)} sent, $failed failed"
        sent == 1 -> "Text sent"
        else -> "All $sent${noun(texts)} sent"
    }
}

private fun runningView(uiState: MainUiState, region: String): SendingView {
    val isRetrying = uiState.statusIndicators.retrying
    val failed = uiState.texts.count { it.state in UNSENT }
    val people = uiState.texts.byPerson(region).values.map { texts ->
        val (label, tone) = stateLabel(texts.map { it.state })
        texts.first().recipient.row(texts.first().recipient.phoneNumber, label, tone, canCall = tone == Tone.BAD)
    }
    return SendingView(
        if (isRetrying) SendingState.RETRYING else SendingState.SENDING,
        dashboardHeading(planNames(uiState.texts, uiState.scenarios)), if (isRetrying) "Trying again" else "Sending",
        people.sortedByDescending { it.tone == Tone.BAD }, sentBar(uiState),
        failedLine = if (failed > 0) count(failed, "text failed", "texts failed") else null, lead = uiState.batteryAdvice
    )
}

/** [texts] is empty when the app was restarted since the send. */
private fun finishedView(uiState: MainUiState, texts: List<QueuedText>, talk: SentTalk?, region: String, now: Long): SendingView {
    val byPerson = texts.byPerson(region)
    val talkers = talk?.people.orEmpty().associateBy { normalizePhone(it.person.phoneNumber, region) }
    val hasFailed = texts.any { it.state == TextState.FAILED }
    val isGrounded = hasFailed || (texts.isNotEmpty() && texts.none { it.state == TextState.SENT })
    val names = (talkers.mapValues { it.value.person } + byPerson.mapValues { it.value.first().recipient }).values.map { it.label.lowercase() }
    val sharedNames = names.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    val people = (talkers.keys + byPerson.keys).map { phone ->
        val states = byPerson[phone].orEmpty().map { it.state }
        finishedRow(talkers[phone], sharedNames, byPerson[phone]?.first()?.recipient, states, isGrounded, now)
    }
    val texted = talkers.filter { (phone, talker) ->
        talker.wasSent && (texts.isEmpty() || byPerson[phone].orEmpty().any { it.state == TextState.SENT })
    }.values
    val replied = texted.count { it.reply != null && !it.isEarlier }
    val codes = talkers.values.mapNotNull { it.reply?.responseCode }
    val showsReplies = talk != null && (codes.isNotEmpty() || !isGrounded)
    return SendingView(
        if (isGrounded) SendingState.FAILED else SendingState.SENT,
        dashboardHeading(if (texts.isEmpty()) talk?.plans.orEmpty().map { it.name } else planNames(texts, uiState.scenarios)),
        title = when {
            texts.isNotEmpty() -> resultTitle(texts, null)
            talk?.sentAt == null -> "All replies"
            talk.sentCount == 0 -> "Sent"
            else -> "Sent to ${count(talk.sentCount, "person", "people")}"
        },
        people.sortedByDescending { it.tone == Tone.BAD },
        bar = if (showsReplies && texted.isNotEmpty()) SendingBar("$replied of ${texted.size} replied", replied, texted.size) else null,
        lead = when {
            hasFailed -> FAILED_ADVICE
            texts.isEmpty() && talk?.sentAt != null -> "The app no longer knows which texts went out, only who replied."
            else -> null
        },
        tally = if (showsReplies) ReplyTally(codes.count { it == 3 }, codes.count { it == 2 }, codes.count { it == 1 }) else null
    )
}

private fun finishedRow(
    talker: TalkPerson?, sharedNames: Set<String>, texted: Recipient?, states: List<TextState>, isGrounded: Boolean, now: Long
): SendingPerson {
    val (stateText, stateTone) = stateLabel(states)
    val reply = talker?.reply
    val (label, tone) = when (reply?.responseCode) {
        1 -> "Safe" to Tone.GOOD
        2 -> "Wants updates" to Tone.WANT
        3 -> "Urgent" to Tone.URGENT
        else -> if (talker != null && !isGrounded && states.all { it == TextState.SENT }) "No reply yet" to Tone.PLAIN else stateText to stateTone
    }
    val person = talker?.person ?: texted!!
    val hasFailed = states.any { it in UNSENT }
    val small = listOfNotNull(
        person.phoneNumber.takeIf { person.label.lowercase() in sharedNames }, reply?.let { timeAgo(it.receivedAt, now) }, if (reply != null && hasFailed) stateText.lowercase() else null
    ).joinToString().ifEmpty { person.phoneNumber }
    return person.row(small, label, tone, canCall = !isGrounded || hasFailed || reply != null)
}

private fun Recipient.row(small: String, label: String, tone: Tone, canCall: Boolean) =
    SendingPerson(phoneNumber, this.label, small.takeIf { it != this.label }, label, tone, canCall)

private fun List<QueuedText>.byPerson(region: String) = groupBy { normalizePhone(it.recipient.phoneNumber, region) }

private fun stateLabel(states: List<TextState>): Pair<String, Tone> {
    val failed = states.count { it == TextState.FAILED }
    return when {
        TextState.RETRYING in states -> "Retrying…" to Tone.BAD
        TextState.SENDING in states -> "Sending…" to Tone.BUSY
        failed > 0 -> (if (failed == states.size) "Failed" else "$failed of ${states.size} failed") to Tone.BAD
        states.all { it == TextState.SENT } -> "Sent" to Tone.GOOD
        TextState.SENT in states -> "${states.count { it == TextState.SENT }} of ${states.size} sent" to Tone.PLAIN
        TextState.WAITING in states -> "Waiting" to Tone.PLAIN
        else -> "Stopped" to Tone.PLAIN
    }
}
