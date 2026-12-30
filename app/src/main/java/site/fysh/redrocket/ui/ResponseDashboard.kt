package site.fysh.redrocket.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import site.fysh.redrocket.model.LogEntry
import site.fysh.redrocket.model.PastAlert
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.ResponseRecord
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.service.SmsResponseReceiver
import site.fysh.redrocket.ui.theme.SafeGreen
import site.fysh.redrocket.ui.theme.UpdatesBlue
import site.fysh.redrocket.util.RegionSettings
import site.fysh.redrocket.util.normalizePhone
import java.util.Date
import java.util.concurrent.TimeUnit

/** Most rows an opened Logs or Alert history section shows. */
private const val MAX_HISTORY_ROWS = 20

internal fun timeAgo(millis: Long, now: Long): String {
    val diff = now - millis
    return when {
        diff < 60_000 -> "just now"
        diff < 3_600_000 -> "${TimeUnit.MILLISECONDS.toMinutes(diff)} min ago"
        diff < 86_400_000 -> "${TimeUnit.MILLISECONDS.toHours(diff)} hr ago"
        else -> "${count(TimeUnit.MILLISECONDS.toDays(diff).toInt(), "day", "days")} ago"
    }
}

/** Date and time in the reader's own language and 12- or 24-hour setting. */
internal fun dateTime(context: Context, millis: Long): String {
    val date = Date(millis)
    return "${DateFormat.getMediumDateFormat(context).format(date)}, ${DateFormat.getTimeFormat(context).format(date)}"
}

internal class PendingClear(val title: String, val text: String, val onConfirm: () -> Unit)

/** Who has replied, across all scenarios, then the logs and the alerts seen so far. */
@Composable
fun ResponseDashboard(
    allScenarios: List<Scenario>,
    responses: List<ResponseRecord>,
    logs: List<LogEntry>,
    pastAlerts: List<PastAlert>,
    isWatching: Boolean,
    onOpenAlertSystem: () -> Unit,
    onClearResponses: () -> Unit,
    onClearLogs: () -> Unit,
    onClearPastAlerts: () -> Unit,
    onStopListening: () -> Unit
) {
    // Same region-aware matching the reply receiver uses, so "07…" and "+44 7…" are one person here too.
    val region = RegionSettings.effectiveRegion

    val responseMap = remember(responses, region) {
        responses
            .sortedByDescending { it.receivedAt }
            .distinctBy { normalizePhone(it.phoneNumber, region) }
            .associateBy { normalizePhone(it.phoneNumber, region) }
    }
    // Everyone in every scenario once, the most urgent reply first and those yet to reply last
    val people = remember(allScenarios, responseMap, region) {
        allScenarios
            .flatMap { it.allRecipients() }
            .distinctBy { normalizePhone(it.phoneNumber, region) }
            .map { it to responseMap[normalizePhone(it.phoneNumber, region)] }
            .sortedByDescending { it.second?.responseCode ?: 0 }
    }
    val repliedCount = people.count { it.second != null }

    // Driven by StateFlow, so it follows startListening()/stopListening() at once, also after a restart.
    val listenStartTime by SmsResponseReceiver.listenStartTimeFlow.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(listenStartTime) {
        while (true) {
            now = System.currentTimeMillis()
            delay(if (listenStartTime != 0L && SmsResponseReceiver.isListening()) 1000L else 30_000L)
        }
    }
    val isListening = listenStartTime != 0L && SmsResponseReceiver.isListening()

    var logsExpanded by remember { mutableStateOf(false) }
    var alertHistoryExpanded by remember { mutableStateOf(false) }
    var pendingClear by remember { mutableStateOf<PendingClear?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Text(
                "Dashboard",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(bottom = 16.dp).semantics { heading() }
            )
        }

        if (isListening) {
            item { ListeningCard(now - listenStartTime, onStopListening) }
        }

        when {
            people.isEmpty() -> item {
                EmptyCard(
                    title = "Nobody to hear from yet",
                    text = "Replies show up here.",
                    action = "Add people",
                    onAction = onOpenAlertSystem
                )
            }
            repliedCount == 0 && !isListening -> item {
                if (isWatching) StandbyCard(people.size)
                else EmptyCard(
                    title = "Not watching for alerts",
                    text = "Notification access is off.",
                    action = "Go to Alert System",
                    onAction = onOpenAlertSystem
                )
            }
            else -> {
                item { ReplyTally(people.mapNotNull { it.second?.responseCode }, people.size) }
                val names = people.groupingBy { it.first.name.trim().lowercase() }.eachCount()
                items(people, key = { normalizePhone(it.first.phoneNumber, region) }) { (recipient, response) ->
                    PersonRow(recipient, response, now, showNumber = (names[recipient.name.trim().lowercase()] ?: 0) > 1)
                }
            }
        }

        if (responses.isNotEmpty()) {
            item {
                TextButton(
                    onClick = {
                        pendingClear = PendingClear(
                            "Clear all replies?",
                            "This can't be undone.",
                            onClearResponses
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Clear replies") }
            }
        }

        // Section contents fade only: animating their height makes the list jump
        item {
            Spacer(Modifier.height(16.dp))
            HistoryHeader("Logs", logs.size, logsExpanded, { logsExpanded = !logsExpanded }) {
                pendingClear = PendingClear("Clear the logs?", "This can't be undone.", onClearLogs)
            }
        }
        item {
            AnimatedVisibility(visible = logsExpanded, enter = fadeIn(), exit = fadeOut()) {
                HistoryList(logs, "Nothing yet") { LogRow(it) }
            }
        }
        item {
            HistoryHeader("Alert history", pastAlerts.size, alertHistoryExpanded, { alertHistoryExpanded = !alertHistoryExpanded }) {
                pendingClear = PendingClear("Clear the alert history?", "This can't be undone.", onClearPastAlerts)
            }
        }
        item {
            AnimatedVisibility(visible = alertHistoryExpanded, enter = fadeIn(), exit = fadeOut()) {
                HistoryList(pastAlerts, "No alerts yet") { AlertRow(it) }
            }
        }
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

/** "06:12", or "1:06:12" from an hour on. */
internal fun listeningTime(elapsed: Long): String {
    val seconds = TimeUnit.MILLISECONDS.toSeconds(elapsed.coerceAtLeast(0))
    return if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds % 3600 / 60, seconds % 60)
    else "%02d:%02d".format(seconds / 60, seconds % 60)
}

/** Opens the phone app with the number filled in; nothing is dialled until they press call there. */
internal fun Context.openDialer(number: String) {
    try {
        startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, "No phone app found. Call $number another way.", Toast.LENGTH_LONG).show()
    } catch (_: SecurityException) {
        Toast.makeText(this, "Couldn't open the phone app. Call $number another way.", Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun ListeningCard(elapsed: Long, onStop: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        shape = MaterialTheme.shapes.large,
        color = SafeGreen.copy(alpha = 0.12f),
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Listening for replies", style = MaterialTheme.typography.titleMedium)
                Text(listeningTime(elapsed), style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(
                onClick = onStop,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
            ) { Text("Stop listening") }
        }
    }
}

@Composable
private fun StandbyCard(peopleCount: Int) {
    val pulse by rememberInfiniteTransition(label = "standby").animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "standbyPulse"
    )
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(14.dp)
                        .graphicsLayer { alpha = pulse }
                        .background(SafeGreen, CircleShape)
                )
                Text("On standby", style = MaterialTheme.typography.titleLarge)
            }
            Text(
                "Replies from ${count(peopleCount, "contact", "contacts")} show up here.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyCard(title: String, text: String, action: String, onAction: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onAction,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) { Text(action) }
        }
    }
}

/** How many said what, and how many are still to answer. */
@Composable
private fun ReplyTally(codes: List<Int>, total: Int) {
    val urgent = codes.count { it == 3 }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth()) {
                TallyNumber("Urgent", urgent, MaterialTheme.colorScheme.error, Modifier.weight(1f), pulse = urgent > 0)
                TallyNumber("Want updates", codes.count { it == 2 }, UpdatesBlue, Modifier.weight(1.3f))
                TallyNumber("Safe", codes.count { it == 1 }, SafeGreen, Modifier.weight(0.8f))
            }
            LinearProgressIndicator(
                progress = { if (total > 0) codes.size.toFloat() / total else 0f },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.small),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                gapSize = 0.dp,
                drawStopIndicator = {}
            )
            Text(
                "${codes.size} of $total replied",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TallyNumber(label: String, value: Int, color: Color, modifier: Modifier, pulse: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    // A slow 3.6 s breath, far below the 3 Hz that can trigger photosensitive epilepsy
    val alpha = if (pulse) rememberInfiniteTransition(label = "urgent").animateFloat(
        initialValue = 0.75f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "urgentAlpha"
    ) else null
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(
            value.toString(),
            style = MaterialTheme.typography.displaySmall,
            color = if (value > 0) color else scheme.onSurfaceVariant,
            modifier = Modifier.graphicsLayer { this.alpha = alpha?.value ?: 1f }
        )
        Text(label, style = MaterialTheme.typography.bodyMedium, color = if (value > 0) color else scheme.onSurfaceVariant)
    }
}

@Composable
private fun PersonRow(recipient: Recipient, response: ResponseRecord?, now: Long, showNumber: Boolean) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val name = recipient.name.ifBlank { recipient.phoneNumber }
    val (status, color, container) = when (response?.responseCode) {
        1 -> Triple("Safe", SafeGreen, SafeGreen.copy(alpha = 0.12f))
        2 -> Triple("Wants updates", UpdatesBlue, UpdatesBlue.copy(alpha = 0.12f))
        3 -> Triple("Urgent", MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
        else -> Triple("No reply yet", scheme.onSurfaceVariant, Color.Transparent)
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (response?.responseCode == 3) container else scheme.surface,
        contentColor = scheme.onSurface
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                // Two people with the same name: the number tells them apart
                if (showNumber && recipient.name.isNotBlank()) {
                    Text(recipient.phoneNumber, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                if (response != null) {
                    Text(timeAgo(response.receivedAt, now), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            Surface(shape = MaterialTheme.shapes.small, color = container, contentColor = color) {
                Text(status, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            IconButton(
                onClick = { context.openDialer(recipient.phoneNumber) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.Call,
                    contentDescription = "Call $name",
                    tint = if (response?.responseCode == 3) MaterialTheme.colorScheme.error else scheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HistoryHeader(title: String, size: Int, expanded: Boolean, onToggle: () -> Unit, onClear: () -> Unit) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = onToggle,
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f).semantics { stateDescription = if (expanded) "Open" else "Closed" }
            ) {
                Row(
                    Modifier.heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text("$size", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Icon(
                        if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (expanded && size > 0) {
                TextButton(onClick = onClear, modifier = Modifier.heightIn(min = 48.dp)) { Text("Clear") }
            }
        }
    }
}

@Composable
private fun <T> HistoryList(entries: List<T>, emptyText: String, row: @Composable (T) -> Unit) {
    Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (entries.isEmpty()) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        entries.take(MAX_HISTORY_ROWS).forEach { row(it) }
        if (entries.size > MAX_HISTORY_ROWS) {
            Text(
                "Showing the latest $MAX_HISTORY_ROWS of ${entries.size}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun LogRow(entry: LogEntry) {
    val context = LocalContext.current
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                entry.eventType.replace('_', ' ').replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                dateTime(context, entry.timestamp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (entry.description.isNotBlank()) {
                Text(entry.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AlertRow(alert: PastAlert) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val badge = remember(alert.source, alert.messageContent) {
        resolveAlertBadge(alert.source, alert.messageContent)
    }
    Surface(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(shape = MaterialTheme.shapes.small, color = badge.badgeBackground, contentColor = badge.badgeText) {
                    Text(badge.label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
                Text(
                    dateTime(context, alert.triggeredAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Show less" else "Show all of it",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                alert.messageContent,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis
            )
            if (alert.scenariosTriggered.isNotBlank()) {
                Text("Set off ${alert.scenariosTriggered}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
