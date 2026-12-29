package site.fysh.redrocket.ui.look3

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.BuildConfig
import site.fysh.redrocket.ui.AppTheme
import site.fysh.redrocket.ui.DEV_TAPS
import site.fysh.redrocket.ui.DebugTools
import site.fysh.redrocket.ui.INFO
import site.fysh.redrocket.ui.InfoDialog
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.MainViewModel
import site.fysh.redrocket.ui.SENSITIVITIES
import site.fysh.redrocket.ui.TestSendSheet
import site.fysh.redrocket.ui.count
import site.fysh.redrocket.ui.openWeb
import site.fysh.redrocket.ui.rememberBackupFolderName
import site.fysh.redrocket.ui.rememberSettingsActions

private const val MAX_REPLY_HOURS = 24

/** [stored] is what a tap saves; Classic is a look of its own and saves no colours. */
internal enum class ThemeChoice(val label: String, val stored: AppTheme?) {
    SYSTEM("Same as phone", AppTheme.SYSTEM),
    LIGHT("Light", AppTheme.LIGHT),
    DARK("Dark", AppTheme.NIGHT),
    CLASSIC("Classic", null)
}

internal fun shownTheme(stored: AppTheme): ThemeChoice = when (stored) {
    AppTheme.SYSTEM -> ThemeChoice.SYSTEM
    AppTheme.LIGHT -> ThemeChoice.LIGHT
    AppTheme.GRAY, AppTheme.NIGHT -> ThemeChoice.DARK
}

/** The Settings tab. [onReplay] opens the first question and then the tip about replies. */
@Composable
fun SettingsPage(
    uiState: MainUiState, viewModel: MainViewModel, onReplay: () -> Unit,
    nav: @Composable () -> Unit, toast: ToastState? = null
) {
    val context = LocalContext.current
    val actions = rememberSettingsActions(
        viewModel::setAutoBackupFolder, viewModel::exportScenarios, viewModel::importScenarios, viewModel::onLocationEnrichmentToggle
    )
    var isTestSendOpen by remember { mutableStateOf(false) }
    var openInfo by rememberSaveable { mutableStateOf<String?>(null) }

    Look3Page(bar = { PlainBar("Settings") }, nav = nav, toast = toast) {
        AlertSettings(uiState, viewModel)

        Heading("After sending")
        ReplyHours(uiState.replyListenHours, viewModel::setReplyListenHours)
        SwitchRow("Add nearby events", uiState.isLocationEnrichmentEnabled, "Sends your location to Event Horizon", actions.setLocation)

        Heading("Try it")
        ListRow("Send a test text", small = "One real text to your own number", onClick = { isTestSendOpen = true }) { Chevron() }
        ListRow("Replay the tutorial", onClick = onReplay) { Chevron() }

        Heading("Backup")
        ListRow("Export", onClick = actions.export) { Chevron() }
        ListRow("Import", small = "Keeps what you have and updates matching plans", onClick = actions.import) { Chevron() }
        ListRow("Automatic backup", small = rememberBackupFolderName(uiState.autoBackupUri), onClick = actions.chooseFolder) { Chevron() }

        Heading("Appearance")
        ChoiceRow("Theme", ThemeChoice.entries.map { it to it.label }, shownTheme(uiState.theme)) { choice ->
            if (choice.stored == null) viewModel.setClassicLook(true) else viewModel.setTheme(choice.stored)
        }

        Heading("Help")
        Expander("How replies work") { ExpanderText("People reply 1 for safe, 2 for updates, 3 for urgent.") }
        Expander("Phone locked or off") { ExpanderText("Works while locked. When the phone is off, nothing is sent.") }
        ListRow("Check for updates", onClick = { context.openWeb("https://github.com/Fysh-ball/RedRocket/releases") }) { Chevron() }
        ListRow("Buy me a cup of rice", onClick = { context.openWeb("https://ko-fi.com/fysh_yum") }) { Chevron() }
        INFO.keys.forEach { title -> ListRow(title, onClick = { openInfo = title }) { Chevron() } }

        VersionAndDebug(uiState, viewModel)
    }

    if (isTestSendOpen) TestSendSheet(viewModel::sendTestMessage) { isTestSendOpen = false }
    openInfo?.let { title -> InfoDialog(title) { openInfo = null } }
}

@Composable
private fun AlertSettings(uiState: MainUiState, viewModel: MainViewModel) {
    Heading("Alerts")
    ChoiceRow("Watch for", SENSITIVITIES, uiState.alertSensitivity, viewModel::setAlertSensitivity)
    SwitchRow(
        "Send on test alerts", uiState.allowTestAlerts,
        if (uiState.allowTestAlerts) "Texts real people, marked TEST ONLY. Also turn on test alerts in your phone's settings."
        else "Texts real people, marked TEST ONLY",
        viewModel::toggleAllowTestAlerts
    )
    SwitchRow("Watch all apps", uiState.isWideSpreadEnabled, "May cause false alarms", viewModel::toggleWideSpread)
}

@Composable
private fun ReplyHours(hours: Int, onChange: (Int) -> Unit) =
    ListRow("Listen for replies", small = if (hours > 1) "Longer uses more battery" else null) {
        Stepper(
            "$hours hr", "One hour less", "One hour more",
            onLess = if (hours > 1) ({ onChange(hours - 1) }) else null,
            onMore = if (hours < MAX_REPLY_HOURS) ({ onChange(hours + 1) }) else null
        )
    }

@Composable
private fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    ListRow(title, Modifier.semantics { role = Role.DropdownList }, onClick = { isOpen = true }) {
        Box {
            ValueText(options.first { it.first == chosen }.second, Look3Icons.Expand)
            DropdownMenu(isOpen, { isOpen = false }, containerColor = look3.raise) {
                options.forEach { (value, label) ->
                    val isChosen = value == chosen
                    DropdownMenuItem(
                        text = { Text(label, color = look3.ink, style = type(16, 600)) },
                        onClick = { isOpen = false; onChoose(value) },
                        modifier = Modifier.semantics { role = Role.RadioButton; selected = isChosen },
                        trailingIcon = if (isChosen) ({ Icon(Look3Icons.Check, null, Modifier.size(20.dp), tint = look3.ink) }) else null
                    )
                }
            }
        }
    }
}

/** Test builds open the debug tools after [DEV_TAPS] taps on the version. */
@Composable
private fun VersionAndDebug(uiState: MainUiState, viewModel: MainViewModel) {
    val context = LocalContext.current
    var taps by rememberSaveable { mutableIntStateOf(0) }
    val isUnlocked = !BuildConfig.IS_PRODUCTION && (uiState.isDebugEnabled || taps >= DEV_TAPS)

    if (isUnlocked) {
        Heading("Debug")
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DebugTools(
                uiState, viewModel::toggleDebug, viewModel::toggleForceSequential, viewModel::setFailureRate, viewModel::runDebugSimulation
            )
        }
    }
    val onTap = {
        taps++
        val left = DEV_TAPS - taps
        if (left == 0) viewModel.toggleDebug(true)
        val text = when (left) {
            0 -> "Debug mode is on"
            in 1..3 -> "${count(left, "tap", "taps")} to debug mode"
            else -> null
        }
        if (text != null) Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }
    Text(
        "Red Rocket ${BuildConfig.VERSION_NAME}",
        Modifier.fillMaxWidth()
            .then(if (BuildConfig.IS_PRODUCTION || isUnlocked) Modifier else Modifier.clickable(onClick = onTap))
            .padding(20.dp),
        color = look3.soft, style = type(14)
    )
}
