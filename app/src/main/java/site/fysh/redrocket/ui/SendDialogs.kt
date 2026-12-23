package site.fysh.redrocket.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun AbuseLockoutDialog(
    secondsRemaining: Long,
    overrideAvailable: Boolean,
    onOverride: () -> Unit,
    onDismiss: () -> Unit
) {
    // Initialise once. The LaunchedEffect is the single source of truth for the
    // countdown — using `remember(secondsRemaining)` here would hard-reset secsLeft on
    // every parent recomposition that passes a new value, fighting the local decrement.
    var secsLeft by remember { mutableLongStateOf(secondsRemaining) }
    LaunchedEffect(secondsRemaining) {
        secsLeft = secondsRemaining   // sync on entry / when parent passes a new value
        while (secsLeft > 0) {
            delay(1_000L)
            secsLeft = (secsLeft - 1).coerceAtLeast(0L)
        }
    }

    var showOverrideConfirm by remember { mutableStateOf(false) }

    if (showOverrideConfirm) {
        AlertDialog(
            onDismissRequest = { showOverrideConfirm = false },
            title = { Text("Skip the wait?") },
            text = { Text("You can only skip once. Then slide to send again.") },
            confirmButton = {
                Button(
                    onClick = { showOverrideConfirm = false; onOverride() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                ) { Text("Skip the wait") }
            },
            dismissButton = {
                TextButton(onClick = { showOverrideConfirm = false }) { Text("Cancel") }
            }
        )
        return
    }

    val hours = secsLeft / 3600
    val mins = (secsLeft % 3600) / 60
    val secs = secsLeft % 60
    val timeText = if (hours > 0) "%d:%02d:%02d".format(hours, mins, secs)
                   else "%02d:%02d".format(mins, secs)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Too many sends") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Alerts still send by themselves.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("You can send again in", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(timeText, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 40.sp, lineHeight = 46.sp))
                    }
                }
                if (overrideAvailable) {
                    Text(
                        "Real emergency? Skip once.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        },
        confirmButton = {
            if (overrideAvailable) {
                Button(
                    onClick = { showOverrideConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                ) { Text("Skip the wait") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun ManualSendDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    captcha: String,
    recipientCount: Int
) {
    var input by remember { mutableStateOf(TextFieldValue("")) }
    val matches = input.text.trim().equals(captcha, ignoreCase = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Type the code to send") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = captcha,
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = 5.sp),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Texts ${count(recipientCount, "person", "people")}. Your carrier may charge.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Code") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (matches) onConfirm(input.text.trim()) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                waitForUpOrCancellation()
                                val secondDown = withTimeoutOrNull(400) {
                                    awaitFirstDown(requireUnconsumed = false)
                                }
                                if (secondDown != null) {
                                    input = input.copy(selection = TextRange(0, input.text.length))
                                }
                            }
                        }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(input.text.trim()) },
                enabled = matches,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
            ) { Text("Send now") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
