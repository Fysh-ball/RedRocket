package site.fysh.redrocket.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import site.fysh.redrocket.ui.theme.SafeGreen
import site.fysh.redrocket.util.ReadinessFix
import site.fysh.redrocket.utils.PermissionUtils

private const val PAGES = 3

@Composable
fun FirstLaunchScreen(viewModel: MainViewModel) {
    val pagerState = rememberPagerState(pageCount = { PAGES })
    val scope = rememberCoroutineScope()
    // Back goes to the previous page. On the first page the system default applies, so it leaves the app.
    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f), userScrollEnabled = false) { page ->
                when (page) {
                    0 -> WelcomePage(onNext = { scope.launch { pagerState.animateScrollToPage(1) } })
                    1 -> PermissionsPage(onComplete = { scope.launch { pagerState.animateScrollToPage(2) } })
                    2 -> ReadyPage(
                        onLaunch = { viewModel.completeFirstLaunch() },
                        onStartTutorial = {
                            viewModel.startTutorial()
                            viewModel.completeFirstLaunch()
                        }
                    )
                }
            }
            Row(
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(PAGES) { index ->
                    val isActive = pagerState.currentPage == index
                    val width by animateDpAsState(if (isActive) 24.dp else 8.dp, label = "dotWidth")
                    val color by animateColorAsState(
                        if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                        label = "dotColor"
                    )
                    Box(Modifier.size(width, 8.dp).clip(CircleShape).background(color))
                }
            }
        }
    }
}

/** Content that scrolls when it has to, above buttons that always stay in view. */
@Composable
private fun OnboardingPage(
    centered: Boolean,
    buttons: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (centered) Arrangement.spacedBy(16.dp, Alignment.CenterVertically) else Arrangement.spacedBy(12.dp),
            content = content
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = buttons
        )
    }
}

@Composable
private fun Headline(title: String, text: String) {
    Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

@Composable
private fun MainButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable
fun WelcomePage(onNext: () -> Unit) {
    var openInfo by remember { mutableStateOf<String?>(null) }
    OnboardingPage(
        centered = true,
        buttons = {
            Row {
                INFO.keys.forEach { title -> TextButton(onClick = { openInfo = title }) { Text(title) } }
            }
            MainButton("Next", onClick = onNext)
        }
    ) {
        RedRocketLogo()
        Headline("Red Rocket", "Texts your people when an emergency alert arrives.")
    }
    openInfo?.let { title -> InfoDialog(title) { openInfo = null } }
}

/** The only page until its button is tapped. It catches no Back, so Back leaves the app. */
@Composable
fun AgreePage(onAgree: () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        OnboardingPage(centered = false, buttons = { MainButton("I agree", onClick = onAgree) }) {
            Text(DISCLAIMER, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** One of the [INFO] texts. */
@Composable
internal fun InfoDialog(title: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Text(
                INFO.getValue(title),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun PermissionsPage(onComplete: () -> Unit) {
    val access = rememberAccess()
    val canProceed = access.canProceed
    OnboardingPage(
        centered = false,
        buttons = {
            if (!canProceed) {
                Text(
                    "Allow the first two to continue",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            MainButton("Next", enabled = canProceed, onClick = onComplete)
        }
    ) {
        Headline("Allow access", "So texts can go out without you.")
        Spacer(Modifier.height(4.dp))
        access.items.forEach { PermissionCard(it.title, it.reason, it.isGranted, it.onAllow) }
    }
}

internal class AccessItem(val title: String, val reason: String, val isGranted: Boolean, val onAllow: () -> Unit)

internal class Access(val items: List<AccessItem>, val canProceed: Boolean)

/** Every permission the app asks for on the first start, and how to ask for it. */
@Composable
internal fun rememberAccess(): Access {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    // Read again whenever a prompt or a settings page closes, so nothing has to poll
    val focused = LocalWindowInfo.current.isWindowFocused
    fun granted(vararg permissions: String) =
        permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    val alerts = remember(focused, refresh) { PermissionUtils.isNotificationServiceEnabled(context) }
    val sms = remember(focused, refresh) { granted(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS) }
    val contacts = remember(focused, refresh) { granted(Manifest.permission.READ_CONTACTS) }
    val notifications = remember(focused, refresh) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS)
    }
    val battery = remember(focused, refresh) {
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    val asked = remember { mutableSetOf<String>() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        refresh++
        // After two refusals Android stops asking, and the button would appear to do nothing.
        // Closing the first prompt without an answer looks the same, so only a second try counts.
        val activity = context.findActivity()
        val blocked = results.any { (permission, ok) ->
            !ok && permission in asked && activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        }
        asked += results.keys
        if (blocked) context.openAppInfo()
    }

    fun ask(vararg permissions: String) = launcher.launch(arrayOf(*permissions))
    return Access(
        listOfNotNull(
            AccessItem("Read alerts", "Needed", alerts) { context.openFix(ReadinessFix.ALERT_ACCESS) },
            AccessItem("Send and receive texts", "Needed", sms) { ask(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS) },
            AccessItem("Run in the background", "Helps texts go out while the phone sleeps", battery) { context.openFix(ReadinessFix.BATTERY) },
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null
            else AccessItem("Show notifications", "See what was sent", notifications) { ask(Manifest.permission.POST_NOTIFICATIONS) },
            AccessItem("Contacts", "Pick people from your list", contacts) { ask(Manifest.permission.READ_CONTACTS) }
        ),
        canProceed = sms && alerts
    )
}

@Composable
private fun PermissionCard(title: String, reason: String, isGranted: Boolean, onAllow: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (isGranted) Icon(Icons.Default.CheckCircle, contentDescription = "Allowed", tint = SafeGreen, modifier = Modifier.size(28.dp))
            else Button(onClick = onAllow, shape = MaterialTheme.shapes.medium, modifier = Modifier.heightIn(min = 48.dp)) { Text("Allow") }
        }
    }
}

@Composable
fun ReadyPage(onLaunch: () -> Unit, onStartTutorial: () -> Unit = {}) {
    OnboardingPage(
        centered = true,
        buttons = {
            MainButton("Show me how", onClick = onStartTutorial)
            TextButton(onClick = onLaunch, modifier = Modifier.heightIn(min = 48.dp)) { Text("Skip") }
        }
    ) {
        RedRocketLogo()
        Headline("Make your plan", "Pick alert words, people and a message.")
    }
}

/** Raise it when [DISCLAIMER] changes: everyone is then asked to agree again. */
internal const val DISCLAIMER_VERSION = 1

internal const val DISCLAIMER = """IMPORTANT: PLEASE READ

Red Rocket is designed for legitimate emergency communications only. You, the user, take sole responsibility for all messages sent through this app. By using Red Rocket you agree to use the app only for lawful purposes and that you'll only send messages to people that have given you explicit consent in receiving emergency notifications from you.

Misuse through harassment, spam messaging, or other violations is strictly prohibited and may violate applicable laws.

The developers of Red Rocket accept no liability for any misuse of this application or for any failed message deliveries during an actual emergency."""

internal val INFO = linkedMapOf(
    "About" to "Red Rocket watches for emergency alerts. When one matches your words, it texts the people you chose.",
    "FAQ" to """Do you take my data?
No. Your plans and contacts stay on your phone.

Do texts send by themselves?
Yes, when an alert matches your words and doesn't look like a test or false alarm.

Does it work when the phone is locked?
Yes. When the phone is off, nothing is sent.""",
    "Disclaimer" to DISCLAIMER
)
