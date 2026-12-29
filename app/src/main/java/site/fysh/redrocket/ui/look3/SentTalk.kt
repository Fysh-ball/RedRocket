package site.fysh.redrocket.ui.look3

import site.fysh.redrocket.model.AUTO_UNLOCK_MS
import site.fysh.redrocket.model.LogEntry
import site.fysh.redrocket.model.PastAlert
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.ResponseRecord
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.util.normalizePhone

/** Written by EmergencyNotificationListener in place of plan names when nothing could be sent. */
internal const val LOAD_FAILED = "[scenario load timed out]"

private const val URGENT = 3

/** Plans are locked just before the send is logged; queueing many people takes a moment. */
private const val LOCK_TO_LOG_MS = 60_000L

/** The newest send and who answered it, for the top of the Messages page. */
data class SentTalk(
    /** Null when the plans were sent by hand, or when only replies are left. */
    val alert: PastAlert?,
    /** Null when only replies are left. */
    val sentAt: Long?,
    val plans: List<SentPlan>,
    val people: List<TalkPerson>
) {
    val sentCount: Int get() = people.count { it.wasSent }
    val repliedCount: Int get() = people.count { it.wasSent && it.reply != null && !it.isEarlier }
}

/** [id] is null when the plan was deleted or renamed since. */
data class SentPlan(val id: String?, val name: String, val messages: List<String>)

data class TalkPerson(
    val person: Recipient,
    val reply: ResponseRecord?,
    /** False for someone who replied but is in none of the sent plans. */
    val wasSent: Boolean,
    /** An urgent reply from shortly before this send: shown, but no answer to it. */
    val isEarlier: Boolean = false
)

fun sentTalk(
    scenarios: List<Scenario>,
    pastAlerts: List<PastAlert>,
    logs: List<LogEntry>,
    responses: List<ResponseRecord>,
    replyListenHours: Int,
    region: String
): SentTalk? {
    val alert = pastAlerts
        .filter { it.scenariosTriggered.isNotBlank() && it.scenariosTriggered != LOAD_FAILED }
        .maxByOrNull { it.triggeredAt }
    val byHand = logs
        .filter { it.eventType == "manual_send" || it.eventType == "scenario_triggered" }
        .maxByOrNull { it.timestamp }
        ?.takeIf { it.eventType == "manual_send" && (alert == null || it.timestamp > alert.triggeredAt) }
    val sentAt = byHand?.timestamp ?: alert?.triggeredAt
    if (sentAt == null && responses.isEmpty()) return null

    val sent = when {
        byHand != null -> scenarios.filter { it.wasSentByHand(byHand.timestamp) }.map { it.name to it }
        alert != null -> triggeredPlans(alert.scenariosTriggered, scenarios)
        else -> emptyList()
    }

    // Same order and same check as the send, so each number gets every different message once
    val sentPeople = linkedMapOf<String, Recipient>()
    val sentTexts = mutableSetOf<Pair<String, String>>()
    val plans = sent.map { (name, plan) ->
        val messages = plan?.groups.orEmpty().filter { it.message.isNotBlank() }.filter { group ->
            group.recipients.count {
                val phone = normalizePhone(it.phoneNumber, region)
                sentPeople.putIfAbsent(phone, it)
                sentTexts.add(phone to group.message)
            } > 0
        }.map { it.message }
        SentPlan(plan?.id, name, messages.distinct())
    }

    val urgentSince = (sentAt ?: 0L) - replyListenHours * 3_600_000L
    val replies = responses
        .sortedByDescending { it.receivedAt }
        .distinctBy { normalizePhone(it.phoneNumber, region) }
        .filter { sentAt == null || it.receivedAt >= sentAt || (it.responseCode == URGENT && it.receivedAt >= urgentSince) }
        .associateBy { normalizePhone(it.phoneNumber, region) }

    val people = (sentPeople.keys + replies.keys).map { phone ->
        val reply = replies[phone]
        TalkPerson(
            person = sentPeople[phone] ?: Recipient(reply!!.recipientName, reply.phoneNumber),
            reply = reply,
            wasSent = phone in sentPeople,
            isEarlier = reply != null && sentAt != null && reply.receivedAt < sentAt
        )
    }.sortedWith(compareByDescending<TalkPerson> { it.reply?.responseCode ?: 0 }.thenByDescending { it.reply?.receivedAt ?: 0L })

    return SentTalk(alert.takeIf { byHand == null }, sentAt, plans, people)
}

/** The send locks its own plans, so a plan locked at that moment was sent and one locked before it was not. */
private fun Scenario.wasSentByHand(at: Long): Boolean =
    isValid() && (!isLocked || (unlockAt > 0L && unlockAt - AUTO_UNLOCK_MS >= at - LOCK_TO_LOG_MS))

/** Names are joined by a bare comma and can hold commas themselves, so known plans are matched first, longest first. */
internal fun triggeredPlans(names: String, scenarios: List<Scenario>): List<Pair<String, Scenario?>> {
    val known = scenarios.filter { it.name.isNotBlank() }.sortedByDescending { it.name.length }.toMutableList()
    val found = mutableListOf<Pair<String, Scenario?>>()
    var rest = names
    while (rest.isNotEmpty()) {
        val plan = known.firstOrNull { rest == it.name || rest.startsWith("${it.name},") }
        val name = plan?.name ?: rest.substring(0, unknownNameEnd(rest))
        if (plan != null) known.remove(plan)
        if (name.isNotBlank()) found += name to plan
        rest = rest.drop(name.length + 1)
    }
    return found
}

/** A comma followed by a space is taken as part of a deleted plan's name. */
private fun unknownNameEnd(text: String): Int =
    text.indices.firstOrNull { text[it] == ',' && text.getOrNull(it + 1) != ' ' } ?: text.length
