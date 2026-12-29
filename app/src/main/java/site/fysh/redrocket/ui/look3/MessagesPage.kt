package site.fysh.redrocket.ui.look3

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import site.fysh.redrocket.model.PastAlert
import site.fysh.redrocket.service.SmsResponseReceiver
import site.fysh.redrocket.ui.LogsDialog
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.MainViewModel
import site.fysh.redrocket.ui.PendingClear
import site.fysh.redrocket.ui.openDialer
import site.fysh.redrocket.ui.timeAgo
import site.fysh.redrocket.util.RegionSettings
import java.text.SimpleDateFormat

private const val REFRESH_MS = 30_000L
private const val SHORT_LINES = 2
private val REPLY_SHAPE = RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp)

/** The Messages tab: the last send and its replies, then the alerts seen before. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessagesPage(
    uiState: MainUiState, viewModel: MainViewModel, onOpenDashboard: () -> Unit,
    nav: @Composable () -> Unit, toast: ToastState? = null
) {
    val responses by viewModel.allResponses.collectAsState()
    val pastAlerts by viewModel.pastAlerts.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val listenStart by SmsResponseReceiver.listenStartTimeFlow.collectAsState()
    val region = RegionSettings.effectiveRegion
    val talk: SentTalk? = remember(uiState.scenarios, pastAlerts, logs, responses, uiState.replyListenHours, region) {
        sentTalk(uiState.scenarios, pastAlerts, logs, responses, uiState.replyListenHours, region)
    }
    val older = remember(pastAlerts, talk) { pastAlerts.filter { it.id != talk?.alert?.id } }
    val now by produceState(System.currentTimeMillis(), listenStart) {
        while (true) {
            value = System.currentTimeMillis()
            delay(REFRESH_MS)
        }
    }
    val isListening = remember(listenStart, now) { listenStart != 0L && SmsResponseReceiver.isListening() }
    val clock = rememberTalkClock(now)
    var showLogs by rememberSaveable { mutableStateOf(false) }
    var pendingClear by remember { mutableStateOf<PendingClear?>(null) }

    Look3Page(
        bar = {
            PlainBar(messagesTitle(talk)) {
                if (isListening) LinkButton("Stop listening", viewModel::stopListening)
            }
        },
        nav = nav, toast = toast, scroll = null
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (talk != null) {
                item(key = "sent") { Sent(talk, clock, now, onOpenDashboard) }
                val names = talk.people.groupingBy { it.person.name.trim().lowercase() }.eachCount()
                items(talk.people, key = { "person ${it.person.phoneNumber}" }, contentType = { "person" }) { talker: TalkPerson ->
                    val isShared = (names[talker.person.name.trim().lowercase()] ?: 0) > 1
                    PersonReply(talker, showNumber = isShared, clock, now)
                }
            } else if (older.isEmpty()) {
                item(key = "empty") {
                    Heading("Nothing sent yet")
                    Note("Alerts, your texts and the replies show up here.")
                }
            }
            if (older.isNotEmpty()) item(key = "heading") { Heading("Past alerts") }
            items(older, key = { "alert ${it.id}" }, contentType = { "alert" }) { alert ->
                val line = remember(alert, uiState.scenarios) { alertLine(alert, uiState.scenarios) }
                OlderAlert(alert, line, clock.text(alert.triggeredAt, now))
            }
            item(key = "actions") {
                FlowRow {
                    if (pastAlerts.isNotEmpty()) LinkButton("Clear past alerts", {
                        pendingClear = PendingClear("Clear past alerts?", "This can't be undone.", viewModel::clearPastAlerts)
                    })
                    LinkButton("Logs", { showLogs = true })
                }
            }
        }
    }

    if (showLogs) LogsDialog(logs, onClearAll = viewModel::clearLogs, onDismiss = { showLogs = false })
    pendingClear?.let { clear ->
        AlertDialog(
            onDismissRequest = { pendingClear = null },
            title = { Text(clear.title) },
            text = { Text(clear.text) },
            confirmButton = { TextButton(onClick = { pendingClear = null; clear.onConfirm() }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { pendingClear = null }) { Text("Keep") } }
        )
    }
}

/** Made again with [now], because a change of the 12 or 24 hour setting restarts nothing. */
@Composable
private fun rememberTalkClock(now: Long): TalkClock {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return remember(context, locale, now) {
        fun day(parts: String) = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, parts), locale)
        TalkClock(day("MMMd"), day("yMMMd"), DateFormat.getTimeFormat(context))
    }
}

@Composable
private fun Sent(talk: SentTalk, clock: TalkClock, now: Long, onOpenDashboard: () -> Unit) = Column(Modifier.padding(bottom = 8.dp)) {
    if (talk.sentAt != null) TimeLine(clock.text(talk.sentAt, now))
    talk.alert?.let { AlertBubble(it.messageContent) }
    talk.plans.flatMap { it.messages }.distinct().forEach { OutBubble(it, hug = true) }
    LinkButton(
        if (talk.sentAt == null) "All replies" else planLine(talk.plans.map { it.name }, talk.sentCount),
        onOpenDashboard, Modifier.align(Alignment.End), endIcon = Look3Icons.Chevron
    )
}

@Composable
private fun OlderAlert(alert: PastAlert, line: String, time: String) = Column {
    TimeLine(time)
    AlertBubble(alert.messageContent)
    Note(line)
}

@Composable
private fun TimeLine(text: String) = Text(
    text, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
    color = look3.soft, style = type(14), textAlign = TextAlign.Center
)

/** Shows two lines of a long alert until it is tapped. */
@Composable
private fun AlertBubble(text: String) {
    var isOpen by rememberSaveable(text) { mutableStateOf(false) }
    var isLong by rememberSaveable(text) { mutableStateOf(false) }
    val tap = if (isLong) {
        Modifier.clickable(onClickLabel = if (isOpen) "Show less" else "Show all of it", role = Role.Button) { isOpen = !isOpen }
    } else Modifier
    InBubble(tap, hug = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text, Modifier.weight(1f, fill = false),
                maxLines = if (isOpen) Int.MAX_VALUE else SHORT_LINES, overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (it.hasVisualOverflow) isLong = true }
            )
            if (isLong) Icon(Look3Icons.Expand, null, Modifier.size(24.dp).rotate(if (isOpen) 180f else 0f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonReply(talker: TalkPerson, showNumber: Boolean, clock: TalkClock, now: Long) {
    val c = look3
    val context = LocalContext.current
    val person = talker.person
    val name = person.name.ifBlank { person.phoneNumber }
    val code = talker.reply?.responseCode
    val (label, labelColor) = when (code) {
        1 -> "Safe" to c.safe
        2 -> "Wants updates" to c.want
        3 -> "Urgent" to c.urgentInk
        else -> "No reply yet" to c.soft
    }
    val fill = when (code) {
        1, 2 -> Modifier.background(c.grey, REPLY_SHAPE).padding(start = 16.dp)
        3 -> Modifier.background(c.urgent, REPLY_SHAPE).padding(start = 16.dp)
        else -> Modifier
    }
    val nameColor = when (code) {
        1, 2 -> c.ink
        else -> labelColor
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.weight(1f).semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            FlowRow(
                Modifier.weight(1f, fill = false).then(fill).heightIn(min = 44.dp).padding(end = 16.dp, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.Center
            ) {
                Text(name, color = nameColor, style = type(16, 700))
                if (showNumber && person.name.isNotBlank()) Text(person.phoneNumber, color = nameColor, style = type(16))
                Text(label, color = labelColor, style = type(16, if (code == 1 || code == 2) 600 else 400))
            }
            talker.reply?.let {
                val time = if (talker.isEarlier) clock.text(it.receivedAt, now) else timeAgo(it.receivedAt, now)
                Text(time, color = c.soft, style = type(14))
            }
        }
        TapIcon(Look3Icons.Phone, "Call $name", { context.openDialer(person.phoneNumber) }, size = 20.dp)
    }
}
