package site.fysh.redrocket.ui.look3

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.MainViewModel
import site.fysh.redrocket.ui.ReadinessDialog
import site.fysh.redrocket.ui.openFix
import site.fysh.redrocket.ui.rememberReadiness
import site.fysh.redrocket.util.ReadinessCheck
import site.fysh.redrocket.util.ReadinessFix
import site.fysh.redrocket.util.ReadyState
import site.fysh.redrocket.util.planToFix
import site.fysh.redrocket.util.unusedPlan

/**
 * The People tab. [isStatusHidden]: the user put the status of a retrying send away, so the slider is back.
 * With [onTipDone] set, the tip "See replies" lies over everything but [nav].
 */
@Composable
fun HomePage(
    uiState: MainUiState, viewModel: MainViewModel,
    onOpenPlan: (String) -> Unit, onNewPlan: () -> Unit, onOpenSettings: () -> Unit,
    nav: @Composable () -> Unit, isStatusHidden: Boolean = false, toast: ToastState? = null, onTipDone: (() -> Unit)? = null,
    onOpenDashboard: () -> Unit = {}, notices: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    var showChecks by rememberSaveable { mutableStateOf(false) }
    val plans = remember(uiState.scenarios, uiState.currentScenario) { currentPlans(uiState) }
    val people = remember(plans) { homePeople(plans) }
    val isWatching = uiState.isNotificationPermissionGranted
    val isBusy = (uiState.isSending || uiState.showSuccessPopup) && !isStatusHidden
    val isPinned = LocalConfiguration.current.run { screenHeightDp >= 520 && fontScale <= 1.3f }
    val checks = rememberReadiness(uiState)
    val state = ReadinessCheck.state(checks)
    val scene = if (isBusy || isWatching && state != ReadyState.NOT_READY) RocketScene.WATCHING else RocketScene.GROUNDED
    val fixPlans = { planToFix(plans)?.let { onOpenPlan(it.id) } ?: onNewPlan() }
    val slider = @Composable {
        if (isBusy) BusyFoot(sentBar(uiState), onOpenDashboard) else LaunchFoot(uiState, plans, canTextByHand(checks), onSend = viewModel::initiateManualSend)
    }

    Box(if (onTipDone != null) Modifier.clearAndSetSemantics { } else Modifier) {
        Look3Page(
            status = topColor(scene),
            foot = { if (isPinned) slider() }, nav = nav, toast = toast, scroll = null
        ) {
            LazyColumn(Modifier.fillMaxSize()) {
                item(key = "top") {
                    if (isBusy) BusyTop(uiState)
                    else if (isWatching) ReadyTop(scene, state, topWords(checks), onOpenChecks = { showChecks = true }, onFixPlans = fixPlans)
                    else GroundedTop(
                        onTurnOn = { context.openFix(ReadinessFix.ALERT_ACCESS) }, onOpenChecks = { showChecks = true }
                    )
                }
                item(key = "notices") { notices() }
                item(key = "plans") { PlanTiles(plans, onOpenPlan, onNewPlan) }
                if (people.isNotEmpty()) item(key = "heading") { Heading(peopleHeading(people, getTexts = isWatching && phoneStops(checks).isEmpty())) }
                items(people, key = { "person ${it.number}" }, contentType = { "person" }) { person ->
                    ListRow(person.name, dense = true) { ValueText(person.plans) }
                }
                if (!isPinned) item(key = "slider") { slider() }
            }
        }
    }
    if (onTipDone != null) TipOverlay(onTipDone, nav)
    if (showChecks) {
        ReadinessDialog(
            uiState, onOpenSettings = { showChecks = false; onOpenSettings() }, onDismiss = { showChecks = false }, onFixPlans = fixPlans
        )
    }
}

@Composable
private fun BusyTop(uiState: MainUiState) = TopArt(RocketScene.WATCHING) {
    TopTitle(homeSendTitle(uiState))
    Text(
        when {
            uiState.isSending -> sentBar(uiState).text
            uiState.failedCount > 0 -> FAILED_ADVICE
            else -> "Replies show in the dashboard."
        },
        Modifier.padding(top = 6.dp).widthIn(max = 230.dp)
    )
}

@Composable
private fun ReadyTop(scene: RocketScene, state: ReadyState, words: TopWords, onOpenChecks: () -> Unit, onFixPlans: () -> Unit) = TopArt(scene) {
    TopTitle(words.title)
    if (state == ReadyState.SET) Text("Watching for alerts.", Modifier.padding(top = 6.dp))
    Column(Modifier.offset(y = (-6).dp).widthIn(max = 240.dp)) {
        words.lines.forEach { line ->
            Row(
                Modifier.clickable(role = Role.Button, onClick = if (line.opensPlan) onFixPlans else onOpenChecks).heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Text(line.text, Modifier.weight(1f, fill = false).padding(vertical = 6.dp), style = type(if (state == ReadyState.SET) 15 else 16))
                Icon(Look3Icons.Chevron, null, Modifier.size(24.dp), tint = LocalContentColor.current)
            }
        }
    }
}

@Composable
private fun GroundedTop(onTurnOn: () -> Unit, onOpenChecks: () -> Unit) = Column {
    TopArt(RocketScene.GROUNDED) {
        TopTitle("Not watching")
        Text("Notification access is off. An alert would send nothing.", Modifier.padding(top = 6.dp).widthIn(max = 230.dp))
    }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        MainButton("Turn on access", onTurnOn, fill = look3.fix, ink = FIX_INK)
        LinkButton("See all checks", onOpenChecks, color = look3.ink)
    }
}

@Composable
private fun PlanTiles(plans: List<Scenario>, onOpenPlan: (String) -> Unit, onNewPlan: () -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
) {
    if (plans.isEmpty() || unusedPlan(plans) != null) PlanTile("No plan yet", "Tap + to make one", onNewPlan)
    else plans.forEach { plan -> key(plan.id) { PlanTile(plan.name, tileLine(plan)) { onOpenPlan(plan.id) } } }
    TapIcon(Look3Icons.Plus, "Add a plan", onNewPlan)
}

@Composable
private fun PlanTile(name: String, small: String, onClick: () -> Unit) = Column(
    Modifier.clip(RoundedCornerShape(12.dp)).background(look3.grey).clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 56.dp).widthIn(max = 240.dp).padding(horizontal = 11.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.Center
) {
    Text(name, color = look3.ink, style = type(17, 700), maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(small, color = look3.soft, style = type(14), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Dims the page but not [nav], which is drawn again exactly over the page's own. */
@Composable
private fun TipOverlay(onDone: () -> Unit, nav: @Composable () -> Unit) {
    BackHandler(onBack = onDone)
    val raise = look3.raise
    Column(Modifier.fillMaxSize().semantics { paneTitle = "See replies" }) {
        Box(
            Modifier.weight(1f).fillMaxWidth().background(look3.shade).pointerInput(Unit) { detectTapGestures { } }
                .safeDrawingSides().statusBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 20.dp).fillMaxWidth()
                    .drawBehind {
                        val side = 20.dp.toPx()
                        val middle = Offset(size.width / 2, size.height - 1.dp.toPx())
                        rotate(45f, middle) { drawRect(raise, middle - Offset(side / 2, side / 2), Size(side, side)) }
                    }
                    .background(raise, RoundedCornerShape(20.dp)).verticalScroll(rememberScrollState()).padding(16.dp)
            ) {
                Text("See replies", Modifier.semantics { heading() }, color = look3.ink, style = type(19, 800))
                Text(
                    "After a text goes out, tap Messages to see who is safe.",
                    Modifier.padding(top = 4.dp, bottom = 14.dp), color = look3.ink, style = type(17)
                )
                MainButton("Got it", onDone)
            }
        }
        Box(Modifier.background(look3.page).safeDrawingSides()) { nav() }
    }
}

@Composable
private fun Modifier.safeDrawingSides() = windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
