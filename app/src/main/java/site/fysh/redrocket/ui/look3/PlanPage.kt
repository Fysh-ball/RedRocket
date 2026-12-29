package site.fysh.redrocket.ui.look3

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Date
import site.fysh.redrocket.model.BlockPhrase
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.ui.BlockPhrasePresetPicker
import site.fysh.redrocket.ui.DeletePlansDialog
import site.fysh.redrocket.ui.ListSheet
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.MainViewModel
import site.fysh.redrocket.ui.MessageEditSheet
import site.fysh.redrocket.ui.PickerDialog
import site.fysh.redrocket.ui.PickerEntry
import site.fysh.redrocket.ui.RegionSheet
import site.fysh.redrocket.ui.RenameSheet
import site.fysh.redrocket.ui.TriggerPresetSheet
import site.fysh.redrocket.ui.WordSheet
import site.fysh.redrocket.ui.regionPresetFor
import site.fysh.redrocket.util.PlanNeed
import site.fysh.redrocket.util.PlanNeedKind
import site.fysh.redrocket.util.alertWords
import site.fysh.redrocket.util.isFinished
import site.fysh.redrocket.util.joined
import site.fysh.redrocket.util.planNeeds

private enum class PlanSheet { RENAME, EDIT_WORDS, WORDS, COMMON_WORDS, PHRASES, COMMON_PHRASES, REGION, PLANS }

/**
 * Sets up the plan [planId], which the caller has selected with onScenarioSelected.
 * While another plan is still selected the page stays empty; when the plan is deleted [onBack] runs.
 * [onFinish] runs when a plan that was not finished now is.
 */
@Composable
fun PlanPage(
    planId: String, uiState: MainUiState, viewModel: MainViewModel,
    onBack: () -> Unit, onOpenPlan: (String) -> Unit, onNewPlan: () -> Unit,
    onFinish: () -> Unit, onFootHeight: (Int) -> Unit, toast: ToastState? = null
) {
    val plan = uiState.currentScenario.takeIf { it.id == planId && !uiState.isInitializing }
    // A new plan is selected before it is in the list, so only a plan missing from both is deleted
    val isDeleted = !uiState.isInitializing && plan == null && uiState.scenarios.none { it.id == planId }
    val leave by rememberUpdatedState(onBack)
    LaunchedEffect(isDeleted) { if (isDeleted) leave() }

    key(planId) {
        var sheet by remember { mutableStateOf<PlanSheet?>(null) }
        var writingIn by remember { mutableStateOf<String?>(null) }
        val needs = plan?.let(::planNeeds).orEmpty()
        var wasUnfinished by rememberSaveable { mutableStateOf(false) }
        // A lock comes after every send, it does not make a plan unfinished
        LaunchedEffect(needs) { if (plan != null && !isFinished(plan)) wasUnfinished = true }
        Look3Page(
            bar = {
                PlainBar(plan?.name.orEmpty(), onBack) {
                    if (plan != null) TapIcon(Look3Icons.Pencil, "Rename ${plan.name}", { sheet = PlanSheet.RENAME })
                }
            },
            foot = {
                if (plan != null) {
                    Box(Modifier.onSizeChanged { onFootHeight(it.height) }) {
                        PlanFoot(plan, needs, viewModel, onWrite = { writingIn = it }) {
                            if (wasUnfinished) MainButton("Finish setup", onFinish) else MainButton("Done", onBack)
                        }
                    }
                }
            },
            toast = toast
        ) {
            if (plan != null) PlanBody(plan, viewModel, onWrite = { writingIn = it }) { sheet = it }
        }
        plan?.groups?.find { it.id == writingIn }?.let { group ->
            MessageEditSheet(
                group.message, onSave = { viewModel.onGroupMessageChange(group.id, it) }, onDismiss = { writingIn = null }, canLoadFile = true
            )
        }
        if (plan != null) PlanSheets(sheet, plan, uiState, viewModel, onOpenPlan, onNewPlan) { sheet = it }
    }
}

/** Says what is missing with the button that fixes the first of it, or shows [finish]. */
@Composable
private fun PlanFoot(
    plan: Scenario, needs: List<PlanNeed>, viewModel: MainViewModel, onWrite: (String) -> Unit, finish: @Composable () -> Unit
) = Foot(line = true) {
    val need = needs.firstOrNull()
    if (need == null) {
        finish()
        return@Foot
    }
    Text(
        missingLine(needs), Modifier.fillMaxWidth().padding(bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
        color = look3.ink, style = type(17, 600), textAlign = TextAlign.Center
    )
    val group = plan.groups.find { it.id == need.groupId }
    when {
        need.kind == PlanNeedKind.UNLOCK -> MainButton("Unlock", { viewModel.onToggleLock(plan.id) })
        group == null -> MainButton("Add a group", viewModel::onAddGroup)
        need.kind == PlanNeedKind.MESSAGE -> MainButton("Write the message", { onWrite(group.id) })
        need.kind == PlanNeedKind.WORKING_NUMBER -> AddPeopleButton("Fix the number", existing = group.recipients, isMain = true) {
            viewModel.replaceNumber(group.id, it)
        }
        else -> AddPeopleButton("Add people", existing = group.recipients, isMain = true) { viewModel.onAddRecipientsToGroup(group.id, it) }
    }
}

/** Puts [new] in place of the first person whose number does not work. A typed number keeps that person's name. */
private fun MainViewModel.replaceNumber(groupId: String, new: List<Recipient>) {
    fun people() = uiState.value.currentScenario.groups.find { it.id == groupId }?.recipients.orEmpty()
    val before = people()
    val old = before.firstOrNull { !it.isValid() } ?: return
    onAddRecipientsToGroup(groupId, new.map { if (it.name.isBlank()) it.copy(name = old.name) else it })
    // A number that is already in the plan is refused; then the person stays
    if (people().size > before.size) onRemoveRecipientFromGroup(groupId, old, undoWithLastEdit = true)
}

@Composable
private fun PlanBody(plan: Scenario, viewModel: MainViewModel, onWrite: (String) -> Unit, onOpen: (PlanSheet) -> Unit) {
    val phrases by viewModel.blockPhrases.collectAsState()
    var shownGroup by remember { mutableStateOf<String?>(null) }

    if (plan.isLocked) LockRow(plan) { viewModel.onToggleLock(plan.id) }

    Heading("When this alert comes in")
    InBubble(onEdit = { onOpen(PlanSheet.EDIT_WORDS) }) {
        Text(joined(alertWords(plan), "or").ifEmpty { "Any serious alert. Add words to narrow it down." })
    }

    PlanGroups(plan.groups, viewModel, shownGroup, onShown = { shownGroup = null }, onWrite = onWrite)

    Spacer(Modifier.height(20.dp))
    StopPhrases(phrases, viewModel::deleteBlockPhrase, onOpen)
    MoreOptions(plan, viewModel, onOpen) { shownGroup = it }
}

/** What few people need: groups, the region and the list of plans. */
@Composable
private fun MoreOptions(plan: Scenario, viewModel: MainViewModel, onOpen: (PlanSheet) -> Unit, onShowGroup: (String) -> Unit) {
    val userRegion: String by viewModel.userRegion.collectAsState()
    val detectedRegion: String by viewModel.detectedRegion.collectAsState()
    var managesGroups by remember { mutableStateOf(false) }
    val addGroup = {
        viewModel.onAddGroup()
        onShowGroup(viewModel.uiState.value.currentScenario.groups.last().id)
    }

    Expander("More options", small = "Groups, region, all plans") {
        ListRow("Add a group", small = "Its own people and message", onClick = addGroup) { Chevron() }
        if (plan.groups.size > 1) ListRow("Manage groups", onClick = { managesGroups = true }) { Chevron() }
        ListRow("Region", onClick = { onOpen(PlanSheet.REGION) }) {
            ValueText(regionPresetFor(userRegion.ifEmpty { detectedRegion }).displayName, Look3Icons.Expand)
        }
        ListRow("Manage plans", onClick = { onOpen(PlanSheet.PLANS) }) { Chevron() }
    }

    if (managesGroups) {
        ManageGroups(plan.groups, viewModel, onShow = onShowGroup, onAdd = addGroup) { managesGroups = false }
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
private fun EditWordsSheet(plan: Scenario, viewModel: MainViewModel, onOpen: (PlanSheet) -> Unit, onDismiss: () -> Unit) =
    ListSheet("Alert words", onDismiss) {
        item {
            val words = alertWords(plan)
            Text(
                if (words.isEmpty()) "No words, so any serious alert sends this plan." else "Any one of these sends this plan.",
                color = look3.soft, style = type(16)
            )
            ChipFlow(Modifier.padding(vertical = 8.dp)) {
                words.forEach { word ->
                    key(word) { Chip(word) { viewModel.changeWords(plan.id) { it - word } } }
                }
            }
            LinkButton("Add words", { onOpen(PlanSheet.WORDS) }, icon = Look3Icons.Plus, pad = 0.dp)
            LinkButton("Pick from common emergencies", { onOpen(PlanSheet.COMMON_WORDS) }, pad = 0.dp)
        }
    }

@Composable
private fun StopPhrases(phrases: List<BlockPhrase>, onDelete: (BlockPhrase) -> Unit, onOpen: (PlanSheet) -> Unit) {
    val title = when (phrases.size) {
        0 -> "No test phrases"
        1 -> "1 test phrase stops it"
        else -> "${phrases.size} test phrases stop it"
    }
    Expander(title, small = "One list for every plan") {
        if (phrases.isNotEmpty()) ChipFlow {
            phrases.forEach { phrase -> key(phrase.phrase) { Chip(phrase.phrase) { onDelete(phrase) } } }
        }
        LinkButton("Add a phrase", { onOpen(PlanSheet.PHRASES) }, icon = Look3Icons.Plus)
        LinkButton("Pick from common phrases", { onOpen(PlanSheet.COMMON_PHRASES) })
        ExpanderText("Always ignored: missing-child alerts. Test alerts too, unless you allow them in Settings.")
    }
}

/** Starts from the newest words, so two quick changes do not undo each other. */
private fun MainViewModel.changeWords(planId: String, change: (List<String>) -> List<String>) {
    val open = uiState.value.currentScenario
    if (open.id == planId) onKeywordsChange(change(alertWords(open)).distinct().joinToString(","))
}

@Composable
private fun PlanSheets(
    sheet: PlanSheet?, plan: Scenario, uiState: MainUiState, viewModel: MainViewModel,
    onOpenPlan: (String) -> Unit, onNewPlan: () -> Unit, onOpen: (PlanSheet?) -> Unit
) {
    val onDismiss = { onOpen(null) }
    val backToWords = { onOpen(PlanSheet.EDIT_WORDS) }
    val phrases by viewModel.blockPhrases.collectAsState()
    val userRegion: String by viewModel.userRegion.collectAsState()
    val detectedRegion: String by viewModel.detectedRegion.collectAsState()
    val region = userRegion.ifEmpty { detectedRegion }
    var deleting by remember { mutableStateOf<List<String>?>(null) }

    when (sheet) {
        PlanSheet.RENAME -> RenameSheet("Rename plan", plan.name, { viewModel.onRenameScenario(plan.id, it) }, onDismiss)
        PlanSheet.EDIT_WORDS -> EditWordsSheet(plan, viewModel, onOpen, onDismiss)
        PlanSheet.WORDS -> WordSheet(
            "Alert words", "For example: earthquake warning",
            onAdd = { new -> viewModel.changeWords(plan.id) { it + new } }, onDismiss = backToWords
        )
        PlanSheet.COMMON_WORDS -> TriggerPresetSheet(
            region, alertWords(plan), onWordsChange = { new -> viewModel.changeWords(plan.id) { new } }, onDismiss = backToWords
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
