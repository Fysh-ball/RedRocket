package site.fysh.redrocket.ui

import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.BuildConfig

/** What every look does around its screens: count down by touch, show one-off messages, look at access again on return. */
@Composable
internal fun AppEffects(
    viewModel: MainViewModel, uiState: MainUiState,
    showMessage: (String) -> Unit = LocalContext.current.let { context -> { Toast.makeText(context, it, Toast.LENGTH_LONG).show() } }
) {
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        viewModel.countdownTickFlow.collect {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    // One-shot user messages (export/import results, test send feedback) surfaced from the ViewModel.
    LaunchedEffect(uiState.userMessage) {
        val msg = uiState.userMessage ?: return@LaunchedEffect
        showMessage(msg)
        viewModel.clearUserMessage()
    }
    // Re-check notification permission on resume so returning from the system
    // Notification Access settings page reflects instantly.
    val notifLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(notifLifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshNotificationPermission()
        }
        notifLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { notifLifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@Composable
internal fun UndoPopup(uiState: MainUiState, viewModel: MainViewModel, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = uiState.showUndoPopup,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = modifier.padding(bottom = 16.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shape = MaterialTheme.shapes.medium,
            shadowElevation = 6.dp,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { viewModel.onUndo() },
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Undo")
                }
                IconButton(
                    onClick = { viewModel.onUndoPopupDismissed() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
internal fun SendStatus(uiState: MainUiState, viewModel: MainViewModel, onHide: () -> Unit) {
    StatusPopup(
        sendState = uiState.currentSendState,
        processed = uiState.processedCount,
        total = uiState.totalCount,
        failedCount = uiState.failedCount,
        elapsedTime = uiState.elapsedTimeSeconds,
        isKeepTrying = uiState.isKeepTryingEnabled,
        onKeepTryingToggle = { viewModel.toggleKeepTrying(it) },
        statusIndicators = uiState.statusIndicators,
        batteryAdvice = uiState.batteryAdvice,
        onHide = onHide,
        countdownSeconds = if (uiState.isManualCountdownActive) uiState.manualCountdownSeconds else null,
        onCancel = {
            if (uiState.isManualCountdownActive) {
                viewModel.onCancelManualSend()
            } else {
                viewModel.onStopSending()
            }
        },
        onDismiss = { viewModel.dismissSuccessPopup() },
        completionStats = if (uiState.showSuccessPopup) uiState.completionStats else null,
        currentMessageStatus = uiState.currentMessageStatus
    )
}

@Composable
internal fun DeletePlansDialog(ids: List<String>, noun: String, uiState: MainUiState, viewModel: MainViewModel, onDismiss: () -> Unit) {
                val chosen = uiState.scenarios.filter { it.id in ids }
    val starred = chosen.any { it.isFavorite }
    AlertDialog(
        onDismissRequest = { onDismiss() },
        title = {
            Text(
                when {
                    starred -> "Starred ${noun}s are protected"
                    chosen.size == 1 -> "Delete ${chosen[0].name}?"
                    else -> "Delete ${chosen.size} ${noun}s?"
                }
            )
        },
        text = {
            Text(
                if (starred) "Remove the star first."
                else "Deletes its people, messages and alert words."
            )
        },
        confirmButton = {
            if (starred) TextButton(onClick = { onDismiss() }) { Text("OK") }
            else TextButton(
                onClick = {
                    viewModel.onDeleteScenarios(ids)
                    onDismiss()
                },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) { Text("Delete") }
        },
        dismissButton = {
            if (!starred) TextButton(onClick = { onDismiss() }) { Text("Keep") }
        }
    )
}

@Composable
internal fun AppDialogs(uiState: MainUiState, viewModel: MainViewModel) {
    uiState.duplicateContactError?.let { error ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissDuplicateError() },
            title = { Text("Already added") },
            text = {
                Text("${error.contactName} is already in the group ${error.groupName}, in ${error.scenarioName}.")
            },
            confirmButton = {
                Button(onClick = { viewModel.dismissDuplicateError() }) { Text("OK") }
            }
        )
    }

    if (uiState.showManualSendDialog) {
        ManualSendDialog(
            onDismiss = { viewModel.dismissManualSend() },
            onConfirm = { captcha -> viewModel.onManualSendConfirmed(captcha) },
            captcha = uiState.currentCaptcha,
            recipientCount = remember(uiState.scenarios, uiState.currentScenario) { currentReach(uiState).people }
        )
    }

    if (uiState.showAbuseLockoutDialog) {
        AbuseLockoutDialog(
            secondsRemaining = uiState.abuseLockoutSecondsRemaining,
            overrideAvailable = uiState.abuseOverrideAvailable,
            onOverride = { viewModel.onAbuseOverride() },
            onDismiss = { viewModel.dismissAbuseLockout() }
        )
    }

    if (uiState.showWhatsNew) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissWhatsNew() },
            title = {
                Text("What's new in version ${BuildConfig.VERSION_NAME}")
            },
            text = {
                when (val body = uiState.whatsNewBody) {
                    null -> {
                        // Still loading from GitHub
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                        }
                    }
                    else -> Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        plainReleaseNotes(body).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.dismissWhatsNew() }) {
                    Text("Got it")
                }
            }
        )
    }
}
