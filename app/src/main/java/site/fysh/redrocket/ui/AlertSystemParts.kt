package site.fysh.redrocket.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.util.ReadinessCheck
import site.fysh.redrocket.util.ReadinessItem
import site.fysh.redrocket.util.ReadinessLevel
import java.util.Date

private const val COOLDOWN_MS = 60_000L

/**
 * The first thing on the main screen: is the app watching, and would it send? Opens the readiness check.
 * With detection off it becomes a panel that can't be missed, with the button that fixes it.
 */
@Composable
internal fun WatchStatus(uiState: MainUiState, onOpenReadiness: () -> Unit, onTurnOnAccess: () -> Unit) {
    if (!uiState.isNotificationPermissionGranted) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.NotificationsPaused, contentDescription = null, modifier = Modifier.size(28.dp))
                    Text("Not watching for alerts", style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    "Notification access is off.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = onTurnOnAccess,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onErrorContainer,
                        contentColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Turn on access") }
                TextButton(
                    onClick = onOpenReadiness,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("See all checks") }
            }
        }
        return
    }

    val items = rememberReadiness(uiState)
    val worst = ReadinessCheck.worst(items)
    Surface(onClick = onOpenReadiness, shape = MaterialTheme.shapes.large, color = Color.Transparent) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(worst.icon(), contentDescription = null, tint = worst.color(), modifier = Modifier.size(32.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (worst == ReadinessLevel.NOT_READY) "Not ready yet" else "Watching for alerts",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    readinessLine(items),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open the readiness check",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

internal fun readinessLine(items: List<ReadinessItem>): String {
    val worst = ReadinessCheck.worst(items)
    val open = items.filter { it.level == worst && worst != ReadinessLevel.OK }
    val verb = if (worst == ReadinessLevel.NOT_READY) "fix" else "check"
    return when (open.size) {
        0 -> "All checks passed"
        1 -> "To $verb: ${open[0].title.lowercaseFirst()}"
        else -> "${open.size} things to $verb"
    }
}

/** "SIM card" keeps its capitals; "Battery" becomes "battery". */
internal fun String.lowercaseFirst() =
    if (length > 1 && this[1].isUpperCase()) this else replaceFirstChar { it.lowercase() }

/** One line the user should read, optionally with something to tap and a way to put it away. */
@Composable
internal fun Notice(
    text: String,
    container: Color,
    contentColor: Color,
    onClick: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    val body = @Composable {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(start = 16.dp, end = if (onDismiss == null) 16.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
            if (onDismiss != null) IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(20.dp))
            }
        }
    }
    val modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
    if (onClick != null) Surface(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.medium, color = container, contentColor = contentColor) { body() }
    else Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, color = container, contentColor = contentColor) { body() }
}

/** Who a send by hand would reach right now: it goes to every finished scenario that isn't locked. */
internal data class SendReach(val people: Int, val scenarios: Int)

private fun sendReach(scenarios: List<Scenario>): SendReach {
    val sendable = scenarios.filter { !it.isLocked && it.isValid() }
    val people = sendable
        .flatMap { s -> s.groups.filter { it.message.isNotBlank() }.flatMap { it.recipients } }
        .filter { it.isValid() }
        .distinctBy { it.getNormalizedNumber() }
    return SendReach(people.size, sendable.size)
}

/** The open scenario may hold edits that are not saved to the list yet. */
internal fun currentReach(uiState: MainUiState): SendReach {
    val open = uiState.currentScenario
    return sendReach(uiState.scenarios.map { if (it.id == open.id) open else it })
}

internal fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

/** Seconds until the next send by hand is allowed. */
@Composable
internal fun rememberWaitSeconds(lastSendCompletedAt: Long): Long {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastSendCompletedAt) {
        nowMs = System.currentTimeMillis()
        while (lastSendCompletedAt > 0L && nowMs - lastSendCompletedAt < COOLDOWN_MS) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }
    return if (lastSendCompletedAt > 0L) {
        ((COOLDOWN_MS - (nowMs - lastSendCompletedAt)) / 1000L).coerceIn(0L, COOLDOWN_MS / 1000L)
    } else 0L
}

/**
 * The send slider and whatever stands in for it: the lock after a send, the wait between sends,
 * or the reason there is nothing to send. Says who will be texted before anyone slides it.
 */
@Composable
internal fun LaunchArea(uiState: MainUiState, onSend: () -> Unit, onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val scenario = uiState.currentScenario

    val waitSeconds = rememberWaitSeconds(uiState.lastSendCompletedAt)
    val reach = remember(uiState.scenarios, scenario) { currentReach(uiState) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        uiState.errorMessage?.let { Notice(it, scheme.errorContainer, scheme.onErrorContainer) }

        if (scenario.isLocked) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = scheme.onSurfaceVariant)
                Column(Modifier.weight(1f)) {
                    Text("${scenario.name} is locked", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    Text(
                        if (scenario.unlockAt > 0) {
                            "Already sent. Unlocks at ${DateFormat.getTimeFormat(context).format(Date(scenario.unlockAt))}."
                        } else "Won't send until unlocked.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            Button(
                onClick = onUnlock,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) { Text("Unlock") }
        } else {
            val nobody = reach.people == 0
            Text(
                when {
                    waitSeconds > 0 -> "Just sent"
                    nobody -> "Add people and a message first"
                    reach.scenarios == 1 -> "Texts ${count(reach.people, "person", "people")}"
                    else -> "Texts ${count(reach.people, "person", "people")} in ${reach.scenarios} scenarios"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            SwipeToConfirm(
                text = if (waitSeconds > 0) "Ready in $waitSeconds s" else "Slide to send now",
                onConfirm = onSend,
                enabled = waitSeconds == 0L && !nobody,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** GitHub release notes without the Markdown signs. */
internal fun plainReleaseNotes(body: String): List<String> = body.lines()
    .map { it.trim().replace("**", "").replace("`", "") }
    .map { if (it.startsWith("- ") || it.startsWith("* ")) "\u2022 " + it.drop(2) else it.trimStart('#').trim() }
    .filter { it.isNotBlank() && it.any(Char::isLetterOrDigit) }
