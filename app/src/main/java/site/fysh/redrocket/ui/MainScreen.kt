package site.fysh.redrocket.ui

import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.*
import site.fysh.redrocket.utils.AbuseLevel
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.delay
import site.fysh.redrocket.BuildConfig
import site.fysh.redrocket.util.ReadinessFix

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val responses by viewModel.allResponses.collectAsState()
    val pastAlerts by viewModel.pastAlerts.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val blockPhrases by viewModel.blockPhrases.collectAsState()
    val userRegion by viewModel.userRegion.collectAsState()
    val detectedRegion by viewModel.detectedRegion.collectAsState()
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        viewModel.countdownTickFlow.collect {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    var showSettings by remember { mutableStateOf(false) }
    var showReadiness by remember { mutableStateOf(false) }
    var scenarioToDelete by remember { mutableStateOf<List<String>?>(null) }
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    // 0 = Alert System, 1 = Dashboard
    var selectedTab by remember { mutableStateOf(0) }
    var lastSeenDashboardAt by remember { mutableLongStateOf(0L) }
    val hasUnreadResponses by remember { derivedStateOf { responses.any { it.receivedAt > lastSeenDashboardAt } } }

    // Hoisted so the tutorial step-4 LaunchedEffect can programmatically scroll to the message field.
    // verticalScroll(enabled=false) blocks gestures; the tutorial still brings each step into view.
    val scrollState = rememberScrollState()

    // One-shot user messages (export/import results, test send feedback) surfaced from the ViewModel.
    LaunchedEffect(uiState.userMessage) {
        val msg = uiState.userMessage ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        viewModel.clearUserMessage()
    }

    // Tutorial position tracking - store Rect directly (computed at layout time via boundsInRoot()
    // inside the onGloballyPositioned callback) so we never read a stale LayoutCoordinates
    // reference on a subsequent composition pass.
    var scenarioBoundsRect   by remember { mutableStateOf<ComposeRect?>(null) }
    var triggerBoundsRect    by remember { mutableStateOf<ComposeRect?>(null) }
    var groupHeaderBoundsRect by remember { mutableStateOf<ComposeRect?>(null) }
    var messageBoundsRect    by remember { mutableStateOf<ComposeRect?>(null) }
    var tabBarBoundsRect       by remember { mutableStateOf<ComposeRect?>(null) }

    // The page can't be scrolled by hand during the tutorial, so each step brings its own part into view
    val scenarioInView = remember { BringIntoViewRequester() }
    val triggerInView = remember { BringIntoViewRequester() }
    val groupInView = remember { BringIntoViewRequester() }
    val messageInView = remember { BringIntoViewRequester() }
    LaunchedEffect(uiState.tutorialStep, uiState.showTutorial) {
        if (!uiState.showTutorial) return@LaunchedEffect
        delay(150) // let the layout settle first
        when (uiState.tutorialStep) {
            0, 1 -> scenarioInView
            2 -> triggerInView
            3 -> groupInView
            4 -> messageInView
            else -> null
        }?.bringIntoView()
    }

    // Auto-advance tutorial step 0 when the user CLOSES the scenario dropdown
    var tutorialDropdownClosed by remember { mutableStateOf(false) }
    LaunchedEffect(tutorialDropdownClosed) {
        if (tutorialDropdownClosed && uiState.showTutorial && uiState.tutorialStep == 0) {
            delay(400)
            viewModel.advanceTutorialStep(6)
        }
        tutorialDropdownClosed = false
    }

    // Hiding lasts only while retrying: a new send or the final result shows the popup again
    var retryPopupHidden by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.statusIndicators.retrying, uiState.isManualCountdownActive) {
        if (!uiState.statusIndicators.retrying || uiState.isManualCountdownActive) retryPopupHidden = false
    }
    val showStatusPopup = uiState.isSending || uiState.isManualCountdownActive || uiState.showSuccessPopup

    // The send slider stays in reach above the tabs. On a short screen it would leave too little room
    // to work in, so there it sits at the end of the page instead.
    val pinLaunch = LocalConfiguration.current.run { screenHeightDp >= 520 && fontScale <= 1.3f }
    val showLaunch = !showStatusPopup || retryPopupHidden
    val launchArea = @Composable {
        LaunchArea(
            uiState = uiState,
            onSend = {
                focusManager.clearFocus()
                viewModel.initiateManualSend()
            },
            onUnlock = { viewModel.onToggleLock(uiState.currentScenario.id) }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        bottomBar = {
            Column {
            if (selectedTab == 0 && pinLaunch && showLaunch) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) { launchArea() }
                }
            }
            BrowserTabBar(
                selectedTab = selectedTab,
                onTabSelected = { tab ->
                    selectedTab = tab
                    if (tab == 1) lastSeenDashboardAt = System.currentTimeMillis()
                    // Auto-advance tutorial step 5 when the user taps the Dashboard tab
                    if (tab == 1 && uiState.showTutorial && uiState.tutorialStep == 5) {
                        viewModel.advanceTutorialStep(6)
                    }
                },
                hasUnreadResponses = hasUnreadResponses,
                onSettingsClick = { showSettings = true },
                onTabBarPositioned = { tabBarBoundsRect = it.boundsInRoot() }
            )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val up = waitForUpOrCancellation()
                        if (up != null && !down.isConsumed) {
                            focusManager.clearFocus()
                        }
                    }
                }
        ) {

            // Tab 1: Dashboard (shared across ALL scenarios)
            if (selectedTab == 1) {
                LaunchedEffect(Unit) {
                    lastSeenDashboardAt = System.currentTimeMillis()
                }
                ResponseDashboard(
                    allScenarios = uiState.scenarios,
                    responses = responses,
                    logs = logs,
                    pastAlerts = pastAlerts,
                    isWatching = uiState.isNotificationPermissionGranted,
                    onOpenAlertSystem = { selectedTab = 0 },
                    onClearResponses = { viewModel.clearAllResponses() },
                    onClearLogs = { viewModel.clearLogs() },
                    onClearPastAlerts = { viewModel.clearPastAlerts() },
                    onStopListening = { viewModel.stopListening() }
                )
            } else {
            // Tab 0: Alert System
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState, enabled = !uiState.showTutorial)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                WatchStatus(
                    uiState = uiState,
                    onOpenReadiness = { showReadiness = true },
                    onTurnOnAccess = { context.openFix(ReadinessFix.ALERT_ACCESS) }
                )

                // Scenario selector - placed directly under the status
                ScenarioDropdown(
                    scenarios = uiState.scenarios,
                    selectedScenario = uiState.currentScenario,
                    onScenarioSelected = { viewModel.onScenarioSelected(it) },
                    onAddScenario = { viewModel.onAddScenario() },
                    onDeleteScenarios = { ids -> scenarioToDelete = ids },
                    onToggleFavorite = { viewModel.onToggleFavorite(it) },
                    onRenameScenario = { id, name -> viewModel.onRenameScenario(id, name) },
                    onScenariosReordered = { viewModel.onScenariosReordered(it) },
                    onDropdownClosed = { tutorialDropdownClosed = true },
                    modifier = Modifier.bringIntoViewRequester(scenarioInView)
                        .onGloballyPositioned { scenarioBoundsRect = it.boundsInRoot() }
                )

                if (uiState.isDebugEnabled) {
                    Notice(
                        "Debug mode: no real texts are sent",
                        MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer,
                        onClick = { showSettings = true }
                    )
                }

                val abuseWarningText = when (uiState.abuseLevel) {
                    AbuseLevel.MEDIUM_WARNING -> "Please send only in emergencies."
                    AbuseLevel.HIGH_WARNING -> "Emergencies only. More sends will be paused."
                    else -> null
                }
                abuseWarningText?.let { Notice(it, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer) }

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

                // Shown once per session, dismissible
                uiState.updateAvailable?.let { version ->
                    Notice(
                        "Update to version $version",
                        MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = { context.openWeb("https://github.com/Fysh-ball/RedRocket/releases") },
                        onDismiss = { viewModel.dismissUpdate() }
                    )
                }

                // key() forces full recomposition of input sections when scenario switches,
                // clearing any stale local draft state (typed-but-not-committed text, open dialogs).
                key(uiState.currentScenario.id) {
                    // Alert filters
                    SectionCard(
                        title = "When an alert mentions",
                        modifier = Modifier.bringIntoViewRequester(triggerInView)
                            .onGloballyPositioned { triggerBoundsRect = it.boundsInRoot() }
                    ) {
                        TriggerInput(
                            keywordsString = uiState.currentScenario.description,
                            onKeywordsChange = { viewModel.onKeywordsChange(it) },
                            blockPhrases = blockPhrases,
                            onAddBlockPhrase = { viewModel.addBlockPhrase(it) },
                            onDeleteBlockPhrase = { viewModel.deleteBlockPhrase(it) },
                            onSheetDismissed = {
                                if (uiState.showTutorial && uiState.tutorialStep == 2 &&
                                    uiState.currentScenario.description.isNotBlank()) {
                                    viewModel.advanceTutorialStep(6)
                                }
                            },
                            userRegion = userRegion,
                            detectedRegion = detectedRegion,
                            onSetRegion = { viewModel.setUserRegion(it) }
                        )
                    }

                    // Two cards: the group's contacts, then its message
                    GroupsSection(
                        scenario = uiState.currentScenario,
                        onAddGroup = { viewModel.onAddGroup() },
                        onDeleteGroups = { ids -> viewModel.onDeleteGroups(ids) },
                        onRenameGroup = { groupId, name -> viewModel.onRenameGroup(groupId, name) },
                        onAddRecipientsToGroup = { groupId, recipients ->
                            viewModel.onAddRecipientsToGroup(groupId, recipients)
                        },
                        onRemoveRecipientFromGroup = { groupId, recipient ->
                            viewModel.onRemoveRecipientFromGroup(groupId, recipient)
                        },
                        onGroupMessageChange = { groupId, msg ->
                            viewModel.onGroupMessageChange(groupId, msg)
                        },
                        onToggleGroupFavorite = { groupId ->
                            viewModel.onToggleGroupFavorite(groupId)
                        },
                        onGroupsReordered = { groups ->
                            viewModel.onGroupsReordered(groups)
                        },
                        groupHeaderModifier = Modifier.bringIntoViewRequester(groupInView)
                            .onGloballyPositioned { groupHeaderBoundsRect = it.boundsInRoot() },
                        messageInputModifier = Modifier.bringIntoViewRequester(messageInView)
                            .onGloballyPositioned { messageBoundsRect = it.boundsInRoot() }
                    )
                }

                if (!pinLaunch && showLaunch) launchArea()
            } // end Alert System Column
            } // end selectedTab == 0 else

            // Undo Popup
            AnimatedVisibility(
                visible = uiState.showUndoPopup,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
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

            if (showStatusPopup && retryPopupHidden) {
                Button(
                    onClick = { retryPopupHidden = false },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text("Still trying. Show")
                }
            } else if (showStatusPopup) {
                Box(modifier = Modifier.align(Alignment.BottomCenter)) {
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
                        onHide = { retryPopupHidden = true },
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
            }

            if (showReadiness) {
                ReadinessDialog(
                    uiState = uiState,
                    onOpenSettings = {
                        showReadiness = false
                        showSettings = true
                    },
                    onDismiss = { showReadiness = false }
                )
            }

            if (showSettings) {
                SettingsDialog(
                    uiState = uiState,
                    onRunSimulation = { count, rate ->
                        viewModel.runDebugSimulation(count, rate)
                        showSettings = false
                    },
                    onToggleDebug = { viewModel.toggleDebug(it) },
                    onForceSequentialChange = { viewModel.toggleForceSequential(it) },
                    onWideSpreadToggle = { viewModel.toggleWideSpread(it) },
                    onAllowTestAlertsToggle = { viewModel.toggleAllowTestAlerts(it) },
                    onFailureRateChange = { viewModel.setFailureRate(it) },
                    onThemeChange = { viewModel.setTheme(it) },
                    onReplyListenHoursChange = { viewModel.setReplyListenHours(it) },
                    onAlertSensitivityChange = { viewModel.setAlertSensitivity(it) },
                    onSetAutoBackupFolder = { uri -> viewModel.setAutoBackupFolder(uri) },
                    onExportScenarios = { uri -> viewModel.exportScenarios(uri) },
                    onImportScenarios = { uri -> viewModel.importScenarios(uri) },
                    onSendTestMessage = { phone -> viewModel.sendTestMessage(phone) },
                    onLocationEnrichmentToggle = { viewModel.onLocationEnrichmentToggle(it) },
                    onReplayTutorial = {
                        showSettings = false
                        selectedTab = 0
                        viewModel.resetTutorial()
                    },
                    onDismiss = { showSettings = false }
                )
            }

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

            scenarioToDelete?.let { ids ->
                val chosen = uiState.scenarios.filter { it.id in ids }
                val starred = chosen.any { it.isFavorite }
                AlertDialog(
                    onDismissRequest = { scenarioToDelete = null },
                    title = {
                        Text(
                            when {
                                starred -> "Starred scenarios are protected"
                                chosen.size == 1 -> "Delete ${chosen[0].name}?"
                                else -> "Delete ${chosen.size} scenarios?"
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
                        if (starred) TextButton(onClick = { scenarioToDelete = null }) { Text("OK") }
                        else TextButton(
                            onClick = {
                                viewModel.onDeleteScenarios(ids)
                                scenarioToDelete = null
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) { Text("Delete") }
                    },
                    dismissButton = {
                        if (!starred) TextButton(onClick = { scenarioToDelete = null }) { Text("Keep") }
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

        }
    }

    if (uiState.showTutorial) {
        TutorialSpotlightOverlay(
            step = uiState.tutorialStep,
            scenarioBounds = scenarioBoundsRect,
            triggerBounds = triggerBoundsRect,
            groupHeaderBounds = groupHeaderBoundsRect,
            messageBounds = messageBoundsRect,
            tabBarBounds = tabBarBoundsRect,
            uiState = uiState,
            onAdvance = { viewModel.advanceTutorialStep(6) },
            onDismiss = { viewModel.dismissTutorial() }
        )
    }

    if (uiState.showTutorialComplete) {
        TutorialCompleteOverlay(onDismiss = { viewModel.completeTutorial() })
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
    } // closes outer Box
}

