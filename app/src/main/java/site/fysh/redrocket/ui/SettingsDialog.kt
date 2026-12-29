package site.fysh.redrocket.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import site.fysh.redrocket.BuildConfig
import site.fysh.redrocket.R
import site.fysh.redrocket.util.AlertSensitivity

/** Taps on the version number that unlock the debug tools. */
internal const val DEV_TAPS = 7

private val THEMES = listOf(
    null to "New look",
    AppTheme.SYSTEM to "Same as phone",
    AppTheme.GRAY to "Graphite gray",
    AppTheme.LIGHT to "Pure light",
    AppTheme.NIGHT to "Deep night"
)

internal val SENSITIVITIES = listOf(
    AlertSensitivity.HIGH to "All alerts",
    AlertSensitivity.MEDIUM to "Serious emergencies",
    AlertSensitivity.LOW to "Critical only"
)

private val MANUAL = listOf(
    "Quick start" to "1. Add alert words.\n2. Add people.\n3. Write a message.\n\nWhen an alert matches, they get your text.",
    "Scenarios" to "One plan per situation, such as family or work. Each has its own words, people and message.",
    "Alert words" to "Tap + to pick common emergencies, or type your own. An alert with a phrase to ignore never sends.",
    "Replies" to "People reply 1 for safe, 2 for updates, 3 for urgent. See them on the Dashboard.",
    "All apps" to "Off by default. When on, words in any app's notifications can send your texts.",
    "Phone locked or off" to "Works while locked. When the phone is off, nothing is sent.",
    "Your data" to "Your plans and contacts stay on your phone. I don't want your data."
)

@Composable
fun SettingsDialog(
    uiState: MainUiState,
    onRunSimulation: (Int, Double) -> Unit,
    onToggleDebug: (Boolean) -> Unit,
    onForceSequentialChange: (Boolean) -> Unit,
    onWideSpreadToggle: (Boolean) -> Unit,
    onAllowTestAlertsToggle: (Boolean) -> Unit,
    onFailureRateChange: (Double) -> Unit,
    onThemeChange: (AppTheme) -> Unit,
    onReplyListenHoursChange: (Int) -> Unit,
    onAlertSensitivityChange: (AlertSensitivity) -> Unit,
    onSetAutoBackupFolder: (Uri) -> Unit = {},
    onExportScenarios: (Uri) -> Unit = {},
    onImportScenarios: (Uri) -> Unit = {},
    onSendTestMessage: (String) -> Unit = {},
    onLocationEnrichmentToggle: (Boolean) -> Unit = {},
    onReplayTutorial: () -> Unit = {},
    onNewLook: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var showTestSend by remember { mutableStateOf(false) }
    var devTapCount by remember { mutableIntStateOf(0) }
    // Production always sends real texts, so it has no debug mode
    val devUnlocked = !BuildConfig.IS_PRODUCTION && (uiState.isDebugEnabled || devTapCount >= DEV_TAPS)
    val context = LocalContext.current

    val files = rememberSettingsActions(onSetAutoBackupFolder, onExportScenarios, onImportScenarios, onLocationEnrichmentToggle)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.87f)
        ) {
            Column {
                Text(
                    "Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp).semantics { heading() }
                )
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    Section("Appearance") {
                        ChoiceRow("Theme", THEMES, uiState.theme) { if (it == null) onNewLook() else onThemeChange(it) }
                    }

                    Section("Alerts") {
                        ChoiceRow("Watch for", SENSITIVITIES, uiState.alertSensitivity, onAlertSensitivityChange)
                        SwitchRow(
                            "Send on test alerts", if (uiState.allowTestAlerts) "Texts real people, marked TEST ONLY. Also turn on test alerts in your phone's settings."
                            else "Texts real people, marked TEST ONLY",
                            uiState.allowTestAlerts, onAllowTestAlertsToggle
                        )
                        SwitchRow("Watch all apps", "May cause false alarms", uiState.isWideSpreadEnabled, onWideSpreadToggle)
                    }

                    Section("After sending") {
                        HoursRow(uiState.replyListenHours, onReplyListenHoursChange)
                        SwitchRow(
                            "Add nearby events", "Sends your location to Event Horizon",
                            uiState.isLocationEnrichmentEnabled, files.setLocation
                        )
                    }

                    Section("Test") {
                        WideButton("Send a test text") { showTestSend = true }
                    }

                    Section("Backup") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            WideButton("Export", Modifier.weight(1f)) { files.export() }
                            WideButton("Import", Modifier.weight(1f)) { files.import() }
                        }
                        Hint("Importing keeps what you have and updates matching scenarios.")
                        BackupFolderRow(uiState.autoBackupUri) { files.chooseFolder() }
                    }

                    if (devUnlocked) {
                        Section("Debug") {
                            DebugTools(uiState, onToggleDebug, onForceSequentialChange, onFailureRateChange, onRunSimulation)
                        }
                    }

                    Section("Help") {
                        Column { MANUAL.forEach { (title, text) -> ManualEntry(title, text) } }
                        WideButton("Replay the tutorial", onClick = onReplayTutorial)
                        WideButton("Check for updates", icon = R.drawable.ic_github) { context.openWeb("https://github.com/Fysh-ball/RedRocket/releases") }
                        WideButton("Buy me a cup of rice", icon = R.drawable.ic_kofi) { context.openWeb("https://ko-fi.com/fysh_yum") }
                    }

                    Text(
                        "Red Rocket ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !BuildConfig.IS_PRODUCTION && !devUnlocked) {
                                devTapCount++
                                val left = DEV_TAPS - devTapCount
                                if (left == 0) onToggleDebug(true)
                                val text = when (left) {
                                    0 -> "Debug mode is on"
                                    in 1..3 -> "${count(left, "tap", "taps")} to debug mode"
                                    else -> return@clickable
                                }
                                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 16.dp)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                Button(
                    onClick = onDismiss,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 52.dp)
                ) { Text("Done") }
            }
        }
        if (showTestSend) TestSendSheet(onSendTestMessage) { showTestSend = false }
    }
}

internal class SettingsActions(
    val export: () -> Unit,
    val import: () -> Unit,
    val chooseFolder: () -> Unit,
    val setLocation: (Boolean) -> Unit
)

@Composable
internal fun rememberSettingsActions(
    onSetAutoBackupFolder: (Uri) -> Unit,
    onExportScenarios: (Uri) -> Unit,
    onImportScenarios: (Uri) -> Unit,
    onLocationEnrichmentToggle: (Boolean) -> Unit
): SettingsActions {
    val context = LocalContext.current
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(onExportScenarios)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onImportScenarios)
    }
    val backupFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(onSetAutoBackupFolder)
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onLocationEnrichmentToggle(true)
        else Toast.makeText(context, "Location is blocked for Red Rocket", Toast.LENGTH_SHORT).show()
    }
    fun <I> open(launcher: ManagedActivityResultLauncher<I, *>, input: I) {
        try {
            launcher.launch(input)
        } catch (e: ActivityNotFoundException) {
            Log.w("SettingsDialog", "No file picker: ${e.message}")
            Toast.makeText(context, "No app here can open files", Toast.LENGTH_SHORT).show()
        }
    }
    return SettingsActions(
        export = { open(exportLauncher, "redrocket-backup.json") },
        import = { open(importLauncher, arrayOf("application/json", "application/octet-stream", "*/*")) },
        chooseFolder = { open(backupFolderLauncher, null) },
        setLocation = { enabled ->
            val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            if (!enabled || allowed) onLocationEnrichmentToggle(enabled)
            else locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    )
}

@Composable
internal fun rememberBackupFolderName(folderUri: String): String {
    val context = LocalContext.current
    val folder by produceState("App storage", folderUri) {
        value = if (folderUri.isEmpty()) "App storage" else withContext(Dispatchers.IO) {
            DocumentFile.fromTreeUri(context, Uri.parse(folderUri))?.name ?: folderUri
        }
    }
    return folder
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() }
        )
        content()
    }
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun SwitchRow(title: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (hint != null) Hint(hint)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = "Change", role = Role.DropdownList) { expanded = true },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Box(modifier = Modifier.weight(1f).padding(start = 16.dp), contentAlignment = Alignment.CenterEnd) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    options.first { it.first == selected }.second,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        trailingIcon = { RadioButton(selected = value == selected, onClick = null) },
                        onClick = { expanded = false; onSelect(value) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HoursRow(hours: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Listen for replies", style = MaterialTheme.typography.bodyLarge)
            if (hours > 1) Hint("Longer uses more battery")
        }
        IconButton(onClick = { onChange(hours - 1) }, enabled = hours > 1) { Icon(Icons.Default.Remove, contentDescription = "One hour less") }
        Text("$hours hr", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 48.dp))
        IconButton(onClick = { onChange(hours + 1) }, enabled = hours < 24) { Icon(Icons.Default.Add, contentDescription = "One hour more") }
    }
}

@Composable
private fun BackupFolderRow(folderUri: String, onChange: () -> Unit) {
    val folder = rememberBackupFolderName(folderUri)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Automatic backup", style = MaterialTheme.typography.bodyLarge)
            Hint(folder)
        }
        TextButton(onClick = onChange) { Text("Change") }
    }
}

@Composable
private fun WideButton(label: String, modifier: Modifier = Modifier, icon: Int? = null, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
        }
        Text(label)
    }
}

@Composable
private fun ManualEntry(title: String, text: String) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(
                if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "Hide" else "Show",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(expanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Box(Modifier.padding(bottom = 12.dp)) { Hint(text) }
        }
    }
}

@Composable
internal fun TestSendSheet(onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var phone by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    // Same range as a contact's number
    val valid = phone.count { it.isDigit() } in 7..15
    InputSheet("Send a test text", onDismiss, focusRequester) { close ->
        val send = { if (valid) { onSend(phone.trim()); close() } }
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            placeholder = { Text("Your phone number") },
            supportingText = { Text("Sends one real text, marked TEST. Your carrier may charge.") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
        )
        SheetButtons("Send", onConfirm = send, onCancel = close, confirmEnabled = valid)
    }
}

@Composable
internal fun DebugTools(
    uiState: MainUiState,
    onToggleDebug: (Boolean) -> Unit,
    onForceSequentialChange: (Boolean) -> Unit,
    onFailureRateChange: (Double) -> Unit,
    onRunSimulation: (Int, Double) -> Unit
) {
    var batch by remember { mutableStateOf("10") }
    var failure by remember { mutableStateOf("${(uiState.failureRate * 100).toInt()}") }
    SwitchRow("Debug mode", "No real texts are sent", uiState.isDebugEnabled, onToggleDebug)
    if (!uiState.isDebugEnabled) return
    SwitchRow("One text at a time", null, uiState.isForceSequential, onForceSequentialChange)
    NumberField("Texts to simulate", batch, 1..1000) { batch = it }
    NumberField("Failures in percent", failure, 0..100) {
        failure = it
        onFailureRateChange((it.toDoubleOrNull() ?: 0.0) / 100)
    }
    WideButton("Run a mock send") { onRunSimulation(batch.toIntOrNull() ?: 10, (failure.toDoubleOrNull() ?: 0.0) / 100) }
}

@Composable
private fun NumberField(label: String, value: String, range: IntRange, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onChange(typed.filter { it.isDigit() }.toIntOrNull()?.coerceIn(range)?.toString() ?: "") },
        label = { Text(label) },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth()
    )
}
