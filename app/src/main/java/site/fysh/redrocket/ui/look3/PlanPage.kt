package site.fysh.redrocket.ui.look3

import android.text.format.DateFormat
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.model.BlockPhrase
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.ui.BlockPhrasePresetPicker
import site.fysh.redrocket.ui.DeletePlansDialog
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.MainViewModel
import site.fysh.redrocket.ui.PickerDialog
import site.fysh.redrocket.ui.PickerEntry
import site.fysh.redrocket.ui.RegionSheet
import site.fysh.redrocket.ui.RenameSheet
import site.fysh.redrocket.ui.TriggerPresetSheet
import site.fysh.redrocket.ui.WordSheet
import site.fysh.redrocket.ui.count
import site.fysh.redrocket.ui.regionPresetFor
import java.util.Date

private enum class PlanSheet { RENAME, WORDS, COMMON_WORDS, PHRASES, COMMON_PHRASES, REGION, PLANS }

private fun wordsOf(plan: Scenario) = plan.description.split(",").map { it.trim() }.filter { it.isNotEmpty() }

/**
 * Sets up the plan [planId], which the caller has selected with onScenarioSelected.
 * While another plan is still selected the page stays empty; when the plan is deleted [onBack] runs.
 */
@Composable
fun PlanPage(
    planId: String, uiState: MainUiState, viewModel: MainViewModel,
    onBack: () -> Unit, onOpenPlan: (String) -> Unit, onNewPlan: () -> Unit, toast: ToastState? = null
) {
    val plan = uiState.currentScenario.takeIf { it.id == planId && !uiState.isInitializing }
    // A new plan is selected before it is in the list, so only a plan missing from both is deleted
    val isDeleted = !uiState.isInitializing && plan == null && uiState.scenarios.none { it.id == planId }
    val leave by rememberUpdatedState(onBack)
    LaunchedEffect(isDeleted) { if (isDeleted) leave() }

    key(planId) {
        var sheet by remember { mutableStateOf<PlanSheet?>(null) }
        Look3Page(
            bar = {
                PlainBar(plan?.name.orEmpty(), onBack) {
                    if (plan != null) TapIcon(Look3Icons.Pencil, "Rename ${plan.name}", { sheet = PlanSheet.RENAME })
                }
            },
            toast = toast
        ) {
            if (plan != null) PlanBody(plan, viewModel) { sheet = it }
        }
        if (plan != null) PlanSheets(sheet, plan, uiState, viewModel, onOpenPlan, onNewPlan) { sheet = null }
    }
}

@Composable
private fun PlanBody(plan: Scenario, viewModel: MainViewModel, onOpen: (PlanSheet) -> Unit) {
    val phrases by viewModel.blockPhrases.collectAsState()
    val userRegion: String by viewModel.userRegion.collectAsState()
    val detectedRegion: String by viewModel.detectedRegion.collectAsState()
    var shownGroup by remember { mutableStateOf<String?>(null) }
    var managesGroups by remember { mutableStateOf(false) }
    val addGroup = {
        viewModel.onAddGroup()
        shownGroup = viewModel.uiState.value.currentScenario.groups.last().id
    }

    if (plan.isLocked) LockRow(plan) { viewModel.onToggleLock(plan.id) }

    Heading("When this alert comes in")
    AlertWords(plan, viewModel, onOpen)

    PlanGroups(plan.groups, viewModel, shownGroup) { shownGroup = null }

    Heading("But not if it says")
    StopPhrases(phrases, viewModel::deleteBlockPhrase, onOpen)
    Expander("What is always ignored?") {
        ExpanderText("Missing-child alerts, always. Test alerts too, unless you allow them in Settings.")
    }

    ListRow("Add a group", small = "Its own people and message", onClick = addGroup) { Chevron() }
    if (plan.groups.size > 1) ListRow("Manage groups", onClick = { managesGroups = true }) { Chevron() }
    ListRow("Region", onClick = { onOpen(PlanSheet.REGION) }) {
        ValueText(regionPresetFor(userRegion.ifEmpty { detectedRegion }).displayName, Look3Icons.Expand)
    }
    ListRow("Manage plans", onClick = { onOpen(PlanSheet.PLANS) }) { Chevron() }

    if (managesGroups) {
        ManageGroups(plan.groups, viewModel, onShow = { shownGroup = it }, onAdd = addGroup) { managesGroups = false }
    }
}

@Composable
private fun LockRow(plan: Scenario, onUnlock: () -> Unit) {
    val time = DateFormat.getTimeFormat(LocalContext.current)
    ListRow(
        "${plan.name} is locked",
        small = if (plan.unlockAt > 0) "Already sent. Unlocks at ${time.format(Date(plan.unlockAt))}." else "Won't send until unlocked."
    ) { LinkButton("Unlock", onUnlock, pad = 8.dp) }
}

@Composable
private fun AlertWords(plan: Scenario, viewModel: MainViewModel, onOpen: (PlanSheet) -> Unit) = InBubble {
    val words = remember(plan.description) { wordsOf(plan) }
    if (words.isEmpty()) Text("No words yet")
    else ChipFlow(Modifier) {
        words.forEach { word ->
            key(word) { Chip(word, look3.chip) { viewModel.changeWords(plan.id) { it - word } } }
        }
    }
    LinkButton("Add words", { onOpen(PlanSheet.WORDS) }, icon = Look3Icons.Plus, pad = 0.dp)
    LinkButton("Pick from common emergencies", { onOpen(PlanSheet.COMMON_WORDS) }, color = look3.soft, pad = 0.dp)
}

@Composable
private fun StopPhrases(phrases: List<BlockPhrase>, onDelete: (BlockPhrase) -> Unit, onOpen: (PlanSheet) -> Unit) {
    val title = if (phrases.isEmpty()) "No test phrases" else count(phrases.size, "test phrase", "test phrases")
    Expander(title, small = "One list for every plan", startOpen = true) {
        if (phrases.isNotEmpty()) ChipFlow {
            phrases.forEach { phrase -> key(phrase.phrase) { Chip(phrase.phrase) { onDelete(phrase) } } }
        }
    }
    LinkButton("Add a phrase", { onOpen(PlanSheet.PHRASES) }, icon = Look3Icons.Plus)
    LinkButton("Pick from common phrases", { onOpen(PlanSheet.COMMON_PHRASES) }, color = look3.soft)
}

/** Starts from the newest words, so two quick changes do not undo each other. */
private fun MainViewModel.changeWords(planId: String, change: (List<String>) -> List<String>) {
    val open = uiState.value.currentScenario
    if (open.id == planId) onKeywordsChange(change(wordsOf(open)).distinct().joinToString(","))
}

@Composable
private fun PlanSheets(
    sheet: PlanSheet?, plan: Scenario, uiState: MainUiState, viewModel: MainViewModel,
    onOpenPlan: (String) -> Unit, onNewPlan: () -> Unit, onDismiss: () -> Unit
) {
    val phrases by viewModel.blockPhrases.collectAsState()
    val userRegion: String by viewModel.userRegion.collectAsState()
    val detectedRegion: String by viewModel.detectedRegion.collectAsState()
    val region = userRegion.ifEmpty { detectedRegion }
    var deleting by remember { mutableStateOf<List<String>?>(null) }

    when (sheet) {
        PlanSheet.RENAME -> RenameSheet("Rename plan", plan.name, { viewModel.onRenameScenario(plan.id, it) }, onDismiss)
        PlanSheet.WORDS -> WordSheet(
            "Alert words", "For example: earthquake warning",
            onAdd = { new -> viewModel.changeWords(plan.id) { it + new } }, onDismiss = onDismiss
        )
        PlanSheet.COMMON_WORDS -> TriggerPresetSheet(
            region, wordsOf(plan), onWordsChange = { new -> viewModel.changeWords(plan.id) { new } }, onDismiss = onDismiss
        )
        PlanSheet.PHRASES -> WordSheet(
            "Phrases to ignore", "For example: this is a drill",
            onAdd = { it.forEach(viewModel::addBlockPhrase) }, onDismiss = onDismiss
        )
        PlanSheet.COMMON_PHRASES -> BlockPhrasePresetPicker(
            region, phrases.map { it.phrase }, onAddPhrase = viewModel::addBlockPhrase,
            onRemovePhrase = { text -> phrases.find { it.phrase == text }?.let(viewModel::deleteBlockPhrase) }, onDismiss = onDismiss
        )
        PlanSheet.REGION -> RegionSheet(userRegion, detectedRegion, viewModel::setUserRegion, onDismiss)
        PlanSheet.PLANS -> ManagePlans(
            plan, uiState.scenarios, viewModel, onOpenPlan, onNewPlan, onDelete = { deleting = it }, onDismiss = onDismiss
        )
        null -> Unit
    }
    deleting?.let { ids -> DeletePlansDialog(ids, "plan", uiState, viewModel) { deleting = null } }
}

@Composable
private fun ManagePlans(
    open: Scenario, saved: List<Scenario>, viewModel: MainViewModel,
    onOpenPlan: (String) -> Unit, onNewPlan: () -> Unit, onDelete: (List<String>) -> Unit, onDismiss: () -> Unit
) = PickerDialog(
    noun = "plan",
    entries = remember(saved, open) {
        // The open plan may hold edits that are not saved to the list yet
        saved.map { if (it.id == open.id) open else it }
            .map { PickerEntry(it.id, it.name, it.allRecipients().size, it.isFavorite, it.isLocked) }
    },
    selectedId = open.id,
    keepOne = false,
    onSelect = { onDismiss(); if (it != open.id) onOpenPlan(it) },
    onAdd = { onDismiss(); onNewPlan() },
    onDelete = { onDismiss(); onDelete(it) },
    onToggleFavorite = viewModel::onToggleFavorite,
    onReordered = { ids -> viewModel.onScenariosReordered(ids.mapNotNull { id -> saved.find { it.id == id } }) },
    onDismiss = onDismiss
)
