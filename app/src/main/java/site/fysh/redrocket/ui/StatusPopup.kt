package site.fysh.redrocket.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.fysh.redrocket.model.SendState
import site.fysh.redrocket.queue.MessageStatus
import site.fysh.redrocket.ui.theme.SafeGreen

/** The panel over the bottom of the screen during a send: the countdown, the progress, then the result. */
@Composable
fun StatusPopup(
    sendState: SendState,
    processed: Int,
    total: Int,
    failedCount: Int,
    elapsedTime: Long,
    isKeepTrying: Boolean,
    onKeepTryingToggle: (Boolean) -> Unit,
    statusIndicators: StatusIndicators,
    completionStats: CompletionStats? = null,
    currentMessageStatus: MessageStatus? = null,
    countdownSeconds: Int? = null,
    batteryAdvice: String? = null,
    onHide: () -> Unit = {},
    onCancel: () -> Unit = {},
    onDismiss: () -> Unit = {}
) {
    val isActive = statusIndicators.sending || statusIndicators.retrying

    Surface(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when {
                countdownSeconds != null && countdownSeconds > 0 -> Countdown(countdownSeconds, onCancel)
                completionStats != null && !isActive -> Result(completionStats, onDismiss)
                else -> {
                    val sent = (processed - failedCount).coerceAtLeast(0)
                    Text(
                        if (statusIndicators.retrying) "Trying again" else "Sending",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                    LinearProgressIndicator(
                        progress = { if (total > 0) sent.toFloat() / total else 0f },
                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(MaterialTheme.shapes.small),
                        color = SafeGreen,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "$sent of $total sent",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            duration(elapsedTime),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (failedCount > 0) {
                        Text(
                            if (failedCount == 1) "1 text failed" else "$failedCount texts failed",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (currentMessageStatus != null && isActive) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                currentMessageStatus.phoneNumber,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                currentMessageStatus.statusText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = when {
                                    "Sent" in currentMessageStatus.statusText -> SafeGreen
                                    "Failed" in currentMessageStatus.statusText -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    if (isActive) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .toggleable(value = isKeepTrying, role = Role.Switch, onValueChange = onKeepTryingToggle),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "Keep trying",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(checked = isKeepTrying, onCheckedChange = null)
                        }
                        if (batteryAdvice != null) {
                            Notice(
                                batteryAdvice,
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Retrying can take hours - the rest of the app, replies included, must stay reachable
                            if (statusIndicators.retrying) {
                                PopupButton("Hide", onHide)
                            }
                            OutlinedButton(
                                onClick = onCancel,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) { Text("Stop") }
                        }
                    } else {
                        PopupButton("Close", onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun Countdown(seconds: Int, onCancel: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Sending in", style = MaterialTheme.typography.titleLarge)
        Text(
            "$seconds",
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 72.sp, lineHeight = 76.sp),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
        )
        Button(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            )
        ) { Text("Cancel", style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun Result(stats: CompletionStats, onDismiss: () -> Unit) {
    val sent = stats.sentSuccessfully + stats.requiredRetries
    val failed = stats.failedPermanently
    Column(
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            when {
                failed == 0 -> "All $sent sent".takeIf { sent != 1 } ?: "Text sent"
                sent == 0 -> "Nothing was sent"
                else -> "$sent sent, $failed failed"
            },
            style = MaterialTheme.typography.headlineSmall,
            color = if (failed == 0) SafeGreen else MaterialTheme.colorScheme.error
        )
        Text(
            if (failed > 0) "Check your signal and send again, or call." else "Replies show on the Dashboard.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    PopupButton("Close", onDismiss)
}

@Composable
private fun PopupButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.medium
    ) { Text(label) }
}

/** "42 s", "3 min 5 s" or "2 hr 10 min". */
internal fun duration(seconds: Long): String = when {
    seconds < 60 -> "$seconds s"
    seconds < 3600 -> "${seconds / 60} min ${seconds % 60} s"
    else -> "${seconds / 3600} hr ${seconds % 3600 / 60} min"
}
