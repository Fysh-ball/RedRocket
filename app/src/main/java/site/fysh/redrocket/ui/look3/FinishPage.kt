package site.fysh.redrocket.ui.look3

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.ReadinessDialog
import site.fysh.redrocket.ui.openFix
import site.fysh.redrocket.ui.rememberReadiness
import site.fysh.redrocket.util.ReadinessCheck
import site.fysh.redrocket.util.ReadinessFix
import site.fysh.redrocket.util.ReadinessItem
import site.fysh.redrocket.util.ReadinessLevel
import site.fysh.redrocket.util.ReadyState
import site.fysh.redrocket.util.planNeeds
import site.fysh.redrocket.util.planToFix

/** The end of setup. It says "You’re set" only when everyone in the plan would get a text. */
@Composable
fun FinishPage(
    planId: String, uiState: MainUiState, onHome: () -> Unit, onOpenPlan: (String) -> Unit, onOpenSettings: () -> Unit
) {
    val plan = uiState.currentScenario.takeIf { it.id == planId } ?: uiState.scenarios.find { it.id == planId }
    if (plan == null) {
        Look3Page { }
        return
    }
    val context = LocalContext.current
    val checks = rememberReadiness(uiState)
    val stops = phoneStops(checks)
    val needs = planNeeds(plan)
    val words = finishWords(plan, checks)
    var showChecks by remember { mutableStateOf(false) }
    val fix: (ReadinessItem) -> Unit = {
        // The checks page can ask for the permission and leads to the app's own Settings
        if (it.fix in listOf(ReadinessFix.SMS_PERMISSION, ReadinessFix.APP_SETTINGS)) showChecks = true
        else context.openFix(it.fix)
    }
    val scene = if (ReadinessCheck.state(checks) == ReadyState.NOT_READY) RocketScene.GROUNDED else RocketScene.WATCHING
    val firstFix = stops.firstOrNull { it.fix != ReadinessFix.NONE }
    val canFix = needs.isNotEmpty() || firstFix != null

    Look3Page(
        status = topColor(scene),
        foot = {
            Foot {
                if (!canFix) MainButton("Done", onHome)
                else MainButton("Fix it now", { if (needs.isNotEmpty()) onOpenPlan(plan.id) else firstFix?.let(fix) })
            }
            if (canFix) QuietButton("Later", onHome)
        }
    ) {
        TopArt(scene) {
            TopTitle(words.title)
            Text(words.line, Modifier.padding(top = 6.dp).widthIn(max = 230.dp))
        }
        if (words.isSet) {
            finishLines(plan).forEach { (sentence, message) ->
                Text(sentence, Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp), style = type(20, 600))
                OutBubble(message)
            }
            Text(
                "You can close the app. Your phone keeps watching.",
                Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp), color = look3.soft, style = type(17)
            )
            FixList("To make it more sure", checks.filter { it.level == ReadinessLevel.CHECK && it.fix != ReadinessFix.SCENARIOS }, fix)
        } else {
            if (needs.isNotEmpty()) {
                Heading("Fix this first")
                ListRow(plan.name, small = missingLine(needs), onClick = { onOpenPlan(plan.id) }) { Chevron() }
            }
            FixList(if (needs.isEmpty()) "Fix this first" else "Then this", stops, fix)
        }
        Spacer(Modifier.height(16.dp))
    }
    if (showChecks) {
        ReadinessDialog(
            uiState, onOpenSettings = onOpenSettings, onDismiss = { showChecks = false }, onFixPlans = { onOpenPlan((planToFix(currentPlans(uiState)) ?: plan).id) }
        )
    }
}

@Composable
private fun FixList(title: String, items: List<ReadinessItem>, onFix: (ReadinessItem) -> Unit) {
    if (items.isEmpty()) return
    Heading(title)
    items.forEach { item ->
        val canFix = item.fix != ReadinessFix.NONE
        ListRow(item.title, small = item.detail, onClick = if (canFix) ({ onFix(item) }) else null) { if (canFix) Chevron() }
    }
}
