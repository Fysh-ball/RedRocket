package site.fysh.redrocket.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.app.ActivityCompat
import site.fysh.redrocket.ui.theme.SafeGreen
import site.fysh.redrocket.util.DeviceReadiness
import site.fysh.redrocket.util.ReadinessCheck
import site.fysh.redrocket.util.ReadinessFix
import site.fysh.redrocket.util.ReadinessItem
import site.fysh.redrocket.util.ReadinessLevel
import site.fysh.redrocket.utils.ReadinessReader

internal fun ReadinessLevel.icon(): ImageVector = when (this) {
    ReadinessLevel.OK -> Icons.Default.CheckCircle
    ReadinessLevel.CHECK -> Icons.Default.Warning
    ReadinessLevel.NOT_READY -> Icons.Default.Error
}

@Composable
internal fun ReadinessLevel.color(): Color = when (this) {
    ReadinessLevel.OK -> SafeGreen
    ReadinessLevel.CHECK -> MaterialTheme.colorScheme.onSurfaceVariant
    ReadinessLevel.NOT_READY -> MaterialTheme.colorScheme.error
}

/**
 * The current readiness items. The phone is read again each time this window gains or loses the focus:
 * around a settings page, a permission prompt or the quick settings panel. No polling.
 */
@Composable
fun rememberReadiness(uiState: MainUiState, refresh: Int = 0): List<ReadinessItem> {
    val context = LocalContext.current
    val focused = LocalWindowInfo.current.isWindowFocused
    var device by remember { mutableStateOf<DeviceReadiness?>(null) }
    val current = device ?: ReadinessReader.read(context).also { device = it }
    LaunchedEffect(focused, refresh) { device = ReadinessReader.read(context) }
    return remember(current, uiState.scenarios, uiState.currentScenario, uiState.isDebugEnabled, uiState.classicLook) {
        // The open scenario may hold edits that are not saved to the list yet
        val scenarios = uiState.scenarios.map { if (it.id == uiState.currentScenario.id) uiState.currentScenario else it }
        ReadinessCheck.evaluate(current, scenarios, uiState.isDebugEnabled, isNewLook = !uiState.classicLook)
    }
}

/** With [onFixPlans] the button for a plan opens it; without, it only closes this dialog. */
@Composable
fun ReadinessDialog(uiState: MainUiState, onOpenSettings: () -> Unit, onDismiss: () -> Unit, onFixPlans: (() -> Unit)? = null) {
    Dialog(onDismissRequest = onDismiss) {
        var refresh by remember { mutableIntStateOf(0) }
        val items = rememberReadiness(uiState, refresh)
        val context = LocalContext.current

        val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            refresh++
            // After two refusals Android stops asking, and the button would appear to do nothing
            val activity = context.findActivity()
            val blocked = results.any { (permission, granted) ->
                !granted && activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
            }
            if (blocked) context.openAppInfo()
        }

        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    "Ready to send?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    ReadinessCheck.summary(items),
                    style = MaterialTheme.typography.titleMedium,
                    color = ReadinessCheck.worst(items).color()
                )
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items.forEach { item ->
                        ReadinessRow(item, plansLabel = if (onFixPlans != null) "Fix the plan" else "Fix in Alert System") {
                            when (item.fix) {
                                ReadinessFix.SMS_PERMISSION ->
                                    smsLauncher.launch(arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS))
                                ReadinessFix.SCENARIOS -> {
                                    onDismiss()
                                    onFixPlans?.invoke()
                                }
                                ReadinessFix.APP_SETTINGS -> onOpenSettings()
                                else -> context.openFix(item.fix)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Text(
                        "Not checked: signal, credit and your phone's own alert settings. If your phone has an AutoStart setting, turn it on for Red Rocket. To be sure, send a test text from Settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { refresh++ }) { Text("Check again") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = onDismiss, shape = MaterialTheme.shapes.medium) { Text("Done") }
                }
            }
        }
    }
}

@Composable
private fun ReadinessRow(item: ReadinessItem, plansLabel: String, onFix: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(
            item.level.icon(),
            contentDescription = when (item.level) {
                ReadinessLevel.OK -> "OK"
                ReadinessLevel.CHECK -> "Worth checking"
                ReadinessLevel.NOT_READY -> "Needs fixing"
            },
            tint = item.level.color(),
            modifier = Modifier.size(28.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (item.detail.isNotEmpty()) Text(item.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val label = when (item.fix) {
                ReadinessFix.NONE -> null
                ReadinessFix.ALERT_ACCESS -> "Turn on access"
                ReadinessFix.SMS_PERMISSION -> "Allow texts"
                ReadinessFix.AIRPLANE_MODE -> "Turn it off"
                ReadinessFix.SIM_SETTINGS -> if (item.level == ReadinessLevel.NOT_READY) "Open SIM settings" else "Choose a SIM"
                ReadinessFix.BATTERY -> "Allow background use"
                ReadinessFix.APP_INFO -> "Open App info"
                ReadinessFix.NOTIFICATIONS -> "Turn on notifications"
                ReadinessFix.SCENARIOS -> plansLabel
                ReadinessFix.APP_SETTINGS -> "Open Settings"
            }
            if (label != null) {
                Button(onClick = onFix, shape = MaterialTheme.shapes.medium, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                    Text(label)
                }
            }
        }
    }
}

internal fun Context.findActivity(): Activity? {
    var context: Context? = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

internal fun Context.openAppInfo() = openFix(ReadinessFix.APP_INFO)

internal fun Context.openWeb(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        Log.w("OpenWeb", "Failed to open URL: ${e.message}")
        Toast.makeText(this, "No app here can open web pages", Toast.LENGTH_SHORT).show()
    }
}

/** Opens the settings page for [fix], or the main settings page on phones that lack it. */
internal fun Context.openFix(fix: ReadinessFix) {
    val packageUri = Uri.parse("package:$packageName")
    val intent = when (fix) {
        ReadinessFix.ALERT_ACCESS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        ReadinessFix.AIRPLANE_MODE -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
        ReadinessFix.SIM_SETTINGS -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
        ReadinessFix.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri)
        ReadinessFix.APP_INFO -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        ReadinessFix.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        else -> return
    }
    for (candidate in listOf(intent, Intent(Settings.ACTION_SETTINGS))) {
        try {
            startActivity(candidate)
            return
        } catch (e: Exception) {
            Log.w("ReadinessDialog", "Could not open ${candidate.action}: ${e.message}")
        }
    }
    Toast.makeText(this, "Change this in your phone's Settings", Toast.LENGTH_LONG).show()
}
