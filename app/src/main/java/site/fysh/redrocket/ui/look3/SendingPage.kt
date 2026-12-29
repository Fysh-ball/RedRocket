package site.fysh.redrocket.ui.look3

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import site.fysh.redrocket.service.SmsResponseReceiver
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.MainViewModel
import site.fysh.redrocket.ui.PendingClear
import site.fysh.redrocket.ui.SendReach
import site.fysh.redrocket.ui.count
import site.fysh.redrocket.ui.listeningTime
import site.fysh.redrocket.ui.openDialer
import site.fysh.redrocket.util.RegionSettings

private val SAVE_YELLOW = Color(0xFFFFD23E)
private const val TICK_MS = 1_000L

/** The dashboard of the running send, or of the newest one. */
@Composable
fun SendingPage(
    uiState: MainUiState, viewModel: MainViewModel, onBack: () -> Unit, onHome: () -> Unit, onHide: () -> Unit,
    toast: ToastState? = null
) {
    val responses by viewModel.allResponses.collectAsState()
    val pastAlerts by viewModel.pastAlerts.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val listenStart by SmsResponseReceiver.listenStartTimeFlow.collectAsState()
    val region = RegionSettings.effectiveRegion
    val talk = remember(uiState.scenarios, pastAlerts, logs, responses, uiState.replyListenHours, region) {
        sentTalk(uiState.scenarios, pastAlerts, logs, responses, uiState.replyListenHours, region)
    }
    val now by produceState(System.currentTimeMillis(), listenStart) {
        while (true) {
            value = System.currentTimeMillis()
            delay(TICK_MS)
        }
    }
    val isListening = remember(listenStart, now) { listenStart != 0L && SmsResponseReceiver.isListening() }
    var pendingClear by remember { mutableStateOf<PendingClear?>(null) }
    val view = sendingView(uiState, talk, region, now)

    if (view == null) {
        Look3Page(bar = { PlainBar("Dashboard", onBack) }, toast = toast) {
            Heading("Nothing sent yet")
            Note("Alerts, your texts and the replies show up here.")
        }
    } else {
        Dashboard(
            view, uiState.isKeepTryingEnabled, if (isListening) listeningTime(now - listenStart) else null, responses.isNotEmpty(),
            DashboardActions(
                onBack = onBack,
                onKeepTrying = viewModel::toggleKeepTrying,
                onHide = onHide,
                onStop = {
                    viewModel.onStopSending()
                    onHome()
                },
                onStopListening = viewModel::stopListening,
                onClearReplies = {
                    pendingClear = PendingClear("Clear all replies?", "This can't be undone.", viewModel::clearAllResponses)
                },
                onClose = {
                    if (uiState.showSuccessPopup) viewModel.dismissSuccessPopup()
                    onHome()
                }
            ),
            toast
        )
    }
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

internal class DashboardActions(
    val onBack: () -> Unit = {}, val onKeepTrying: (Boolean) -> Unit = {}, val onHide: () -> Unit = {}, val onStop: () -> Unit = {},
    val onStopListening: () -> Unit = {}, val onClearReplies: () -> Unit = {}, val onClose: () -> Unit = {}
)

/** [listening] is how long the app has listened for replies, null when it does not. */
@Composable
internal fun Dashboard(
    view: SendingView, isKeepTrying: Boolean, listening: String?, hasReplies: Boolean, actions: DashboardActions, toast: ToastState? = null
) {
    val scene = when (view.state) {
        SendingState.SENDING -> RocketScene.STEP_4
        SendingState.RETRYING -> RocketScene.STEP_3
        SendingState.SENT -> RocketScene.REVIEW
        SendingState.FAILED -> RocketScene.GROUNDED
    }
    val isRunning = view.state == SendingState.SENDING || view.state == SendingState.RETRYING
    Look3Page(status = topColor(scene), foot = { DashboardFoot(view.state, actions) }, toast = toast) {
        StepTop(scene, view.heading, view.title, actions.onBack)
        if (isRunning) Running(view)
        else {
            view.lead?.let { Text(it, Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp), color = look3.soft) }
            if (view.tally != null && listening != null) {
                ListRow("Listening for replies", small = listening) { LinkButton("Stop listening", actions.onStopListening) }
            }
            view.tally?.let { Tally(it) }
            view.bar?.let { Progress(it) }
        }
        view.people.forEach { person -> key(person.number) { PersonRow(person) } }
        if (isRunning) SwitchRow("Keep trying", isKeepTrying, onChange = actions.onKeepTrying)
        else if (hasReplies) LinkButton("Clear replies", actions.onClearReplies)
    }
}

@Composable
private fun Running(view: SendingView) {
    view.bar?.let { Progress(it) }
    view.failedLine?.let { Text(it, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp), color = look3.redText, style = type(16, 700)) }
    view.lead?.let {
        Text(
            it, Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp).fillMaxWidth()
                .background(SAVE_YELLOW, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
            color = FIX_INK, style = type(16, 600)
        )
    }
}

@Composable
private fun DashboardFoot(state: SendingState, actions: DashboardActions) = Foot {
    val stop = @Composable { modifier: Modifier ->
        MainButton("Stop", actions.onStop, modifier, fill = look3.redText, ink = look3.redText, outlined = true)
    }
    when (state) {
        SendingState.SENDING -> stop(Modifier)
        SendingState.RETRYING -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MainButton("Hide", actions.onHide, Modifier.weight(1f))
            stop(Modifier.weight(1f))
        }
        else -> MainButton("Close", actions.onClose)
    }
}

/** The bar with its words below, also above "Open dashboard" on the People page. */
@Composable
internal fun Progress(bar: SendingBar, padding: PaddingValues = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp)) {
    val c = look3
    val part = if (bar.total > 0) (bar.done.toFloat() / bar.total).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth().padding(padding)) {
        Box(
            Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.track).semantics {
                contentDescription = bar.text
                progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f)
            }
        ) { Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(c.on, RoundedCornerShape(6.dp))) }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(bar.text, Modifier.weight(1f).alignByBaseline(), color = c.ink, style = type(19, 800))
            if (bar.time.isNotEmpty()) Text(bar.time, Modifier.alignByBaseline(), color = c.soft, style = type(16))
        }
    }
}

@Composable
private fun Tally(tally: ReplyTally) = Row(
    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween
) {
    listOf("Urgent" to tally.urgent, "Want updates" to tally.want, "Safe" to tally.safe).forEach { (label, number) ->
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text("$number", color = look3.ink, style = type(34, 900, 1.1f))
            Text(label, color = look3.ink, style = type(16))
        }
    }
}

@Composable
private fun PersonRow(person: SendingPerson) {
    val c = look3
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth()
            .drawBehind { drawRect(c.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }
            .heightIn(min = 60.dp).padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.weight(1f).semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(person.name, color = c.ink, style = type(17, 600))
                person.small?.let { Text(it, color = c.soft, style = type(14)) }
            }
            StateLabel(person)
        }
        if (person.canCall) TapIcon(Look3Icons.Phone, "Call ${person.name}", { context.openDialer(person.number) }, size = 20.dp)
    }
}

@Composable
private fun StateLabel(person: SendingPerson) {
    val c = look3
    val color = when (person.tone) {
        Tone.PLAIN -> c.soft
        Tone.BUSY -> c.ink
        Tone.GOOD -> c.safe
        Tone.WANT -> c.want
        Tone.URGENT -> c.urgentInk
        Tone.BAD -> c.redText
    }
    val shape = if (person.tone == Tone.URGENT) Modifier.background(c.urgent, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 6.dp)
    else Modifier.padding(end = 12.dp)
    Text(person.label, shape, color = color, style = type(16, 700), textAlign = TextAlign.End)
}

/** The last seconds before a send by hand. */
@Composable
internal fun CountdownPage(seconds: Int, reach: SendReach, onCancel: () -> Unit) =
    Look3Page(status = topColor(RocketScene.WELCOME), foot = { Foot { MainButton("Cancel", onCancel) } }, scroll = null) {
        TopArt(RocketScene.WELCOME, Modifier.weight(1f)) {
            Text("Sending in", Modifier.semantics { heading() }, style = type(52, 900, 1f, -.03f))
            // Android keeps the font's own height for one line, which is taller than the sample's
            val height = with(LocalDensity.current) { 150.sp.toDp() }
            Text("$seconds", Modifier.height(height).wrapContentHeight(unbounded = true).semantics { liveRegion = LiveRegionMode.Assertive }, style = type(150, 900, 1f, -.03f))
            Text(
                "Texts ${count(reach.people, "person", "people")} in ${count(reach.scenarios, "plan", "plans")}",
                color = LocalContentColor.current, style = type(20)
            )
        }
    }

/** Takes the slider's place on the People page during a send, and until its result is closed. */
@Composable
internal fun BusyFoot(bar: SendingBar, onOpenDashboard: () -> Unit) = Foot(line = true) {
    Progress(bar, PaddingValues(start = 4.dp, end = 4.dp, bottom = 14.dp))
    MainButton("Open dashboard", onOpenDashboard)
}
