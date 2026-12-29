package site.fysh.redrocket.ui.look3

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.model.BlockPhrase
import site.fysh.redrocket.ui.AppDialogs
import site.fysh.redrocket.ui.AppEffects
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.MainViewModel
import site.fysh.redrocket.ui.UndoPopup
import site.fysh.redrocket.ui.currentReach
import site.fysh.redrocket.ui.localizedTriggerPresets
import site.fysh.redrocket.ui.openWeb
import site.fysh.redrocket.ui.startingStopPhrases
import site.fysh.redrocket.utils.AbuseLevel

/** The new look: which page shows, and what lies over every page. */
@Composable
fun Look3App(viewModel: MainViewModel, isSendingAsked: Boolean = false, onSendingOpened: () -> Unit = {}) {
    val uiState by viewModel.uiState.collectAsState()
    // The database always holds a plan, so an empty list is one that is still loading
    if (uiState.scenarios.isEmpty()) {
        Box(Modifier.fillMaxSize().background(look3.page))
        return
    }
    val isFirstStart = uiState.isFirstLaunch
    var route by rememberSaveable(stateSaver = Look3Route.Saver) {
        mutableStateOf(Look3Route(if (isFirstStart) Page.WELCOME else Page.TABS))
    }
    var draft by rememberSaveable(stateSaver = PlanDraft.Saver) { mutableStateOf(PlanDraft()) }
    val toast = rememberToast()
    val tabs = rememberSaveableStateHolder()
    var navHeight by remember { mutableIntStateOf(0) }
    var planFootHeight by remember { mutableIntStateOf(0) }

    // Hiding lasts only while retrying: a new send or the final result shows the status again
    var isStatusHidden by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.statusIndicators.retrying, uiState.isManualCountdownActive) {
        if (!uiState.statusIndicators.retrying || uiState.isManualCountdownActive) isStatusHidden = false
    }
    val hasStatus = uiState.isSending || uiState.showSuccessPopup

    val goBack: () -> Unit = { route.back(isFirstStart)?.let { route = it } }
    val newPlan: () -> Unit = {
        draft = PlanDraft()
        route = route.ask()
    }
    val openDashboard: () -> Unit = {
        isStatusHidden = false
        route = route.copy(page = Page.SENDING)
    }
    val openPlan: (String) -> Unit = { id ->
        uiState.scenarios.find { it.id == id }?.let {
            viewModel.onScenarioSelected(it)
            route = route.copy(page = Page.PLAN, planId = id)
        }
    }
    val nav: @Composable () -> Unit = {
        Column(Modifier.onSizeChanged { navHeight = it.height }) {
            if (hasStatus && (isStatusHidden || route.tab != Tab.PEOPLE)) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { MainButton(if (uiState.statusIndicators.retrying) "Still trying. Show" else "Open dashboard", openDashboard) }
            }
            NavBar(route.tab) { route = route.choose(it) }
        }
    }

    LaunchedEffect(isSendingAsked) {
        if (!isSendingAsked) return@LaunchedEffect
        if (!isFirstStart) openDashboard()
        onSendingOpened()
    }

    // Before the pages, so the tip's own back handler comes first
    BackHandler(enabled = route.back(isFirstStart) != null, onBack = goBack)

    Box(Modifier.fillMaxSize()) {
        if (uiState.isManualCountdownActive && uiState.manualCountdownSeconds > 0) {
            BackHandler(onBack = viewModel::onCancelManualSend)
            CountdownPage(uiState.manualCountdownSeconds, currentReach(uiState), viewModel::onCancelManualSend)
        } else when (route.page) {
            Page.WELCOME -> WelcomePage(onNext = { route = route.copy(page = Page.ACCESS) })
            Page.ACCESS -> AccessPage(goBack, onNext = { route = route.copy(page = Page.READY) })
            Page.READY -> ReadyPage(
                onMakePlan = { route = route.ask() },
                onSkip = {
                    viewModel.completeFirstLaunch()
                    route = route.home()
                }
            )
            Page.QUESTION -> Questions(
                route.question, draft, { draft = it }, uiState, viewModel, goBack, onGoTo = { route = route.ask(it) },
                onSave = {
                    // A second tap can land before the page is gone
                    if (route.page == Page.QUESTION) {
                        val id = viewModel.savePlan(draft)
                        if (isFirstStart) viewModel.completeFirstLaunch()
                        route = route.saved(isFirstStart, id)
                    }
                }
            )
            Page.TABS -> tabs.SaveableStateProvider(route.tab.name) {
                when (route.tab) {
                    Tab.PEOPLE -> HomePage(
                        uiState, viewModel, openPlan, newPlan, onOpenSettings = { route = route.choose(Tab.SETTINGS) },
                        nav = nav, isStatusHidden = isStatusHidden, toast = toast,
                        onTipDone = if (route.showsTip) ({ route = route.copy(hasTip = false) }) else null, onOpenDashboard = openDashboard,
                        notices = { Notices(uiState, viewModel, onOpenSettings = { route = route.choose(Tab.SETTINGS) }) }
                    )
                    Tab.MESSAGES -> MessagesPage(
                        uiState, viewModel, onOpenDashboard = openDashboard, nav = nav, toast = toast
                    )
                    Tab.SETTINGS -> SettingsPage(
                        uiState, viewModel,
                        onReplay = {
                            draft = PlanDraft()
                            route = route.replay()
                        },
                        nav = nav, toast = toast
                    )
                }
            }
            Page.PLAN -> PlanPage(
                route.planId, uiState, viewModel, goBack, openPlan, newPlan, onFinish = { route = route.finish(route.planId) },
                onFootHeight = { planFootHeight = it }, toast = toast
            )
            Page.FINISH -> FinishPage(
                route.planId, uiState, onHome = { route = route.home() }, onOpenPlan = openPlan,
                onOpenSettings = { route = route.choose(Tab.SETTINGS) }
            )
            Page.SENDING -> SendingPage(
                uiState, viewModel, goBack, onHome = { route = route.home() },
                onHide = {
                    isStatusHidden = true
                    route = route.home()
                },
                toast = toast
            )
        }

        if (!isFirstStart) {
            // One modifier for both: adding or removing an inset modifier when the page changes crashes Compose
            val below = when (route.page) {
                Page.TABS -> WindowInsets(bottom = navHeight)
                Page.PLAN -> WindowInsets.navigationBars.add(WindowInsets(bottom = planFootHeight))
                else -> WindowInsets.navigationBars
            }
            Box(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(below).imePadding()) {
                // Only edits on the plan page can be undone, and on People it would cover the slider
                if (route.page == Page.PLAN) UndoPopup(uiState, viewModel)
            }
        }
    }

    if (!isFirstStart) {
        AppEffects(viewModel, uiState, showMessage = toast::show)
        AppDialogs(uiState, viewModel)
    }
}

@Composable
private fun Questions(
    question: Question?, draft: PlanDraft, onDraft: (PlanDraft) -> Unit, uiState: MainUiState, viewModel: MainViewModel,
    onBack: () -> Unit, onGoTo: (Question?) -> Unit, onSave: () -> Unit
) {
    val blockPhrases: List<BlockPhrase> by viewModel.blockPhrases.collectAsState()
    val userRegion: String by viewModel.userRegion.collectAsState()
    val detectedRegion: String by viewModel.detectedRegion.collectAsState()
    val region = userRegion.ifEmpty { detectedRegion }
    QuestionPage(
        question, draft, onDraft,
        presets = remember(region) { localizedTriggerPresets(region) },
        blockPhrases = blockPhrases,
        startPhrases = remember(region) { startingStopPhrases(region) },
        knownPeople = remember(uiState.scenarios) { uiState.scenarios.flatMap { it.allRecipients() } },
        isSaving = false, onBack = onBack, onGoTo = onGoTo,
        onAddPhrase = { viewModel.addBlockPhrase(it) }, onDeletePhrase = { viewModel.deleteBlockPhrase(it) }, onSave = onSave
    )
}

@Composable
private fun Notices(uiState: MainUiState, viewModel: MainViewModel, onOpenSettings: () -> Unit) = Column {
    val context = LocalContext.current
    val spoken = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    if (uiState.isDebugEnabled) ListRow("Debug mode: no real texts are sent", spoken, onClick = onOpenSettings) { Chevron() }
    when (uiState.abuseLevel) {
        AbuseLevel.MEDIUM_WARNING -> ListRow("Please send only in emergencies.", spoken)
        AbuseLevel.HIGH_WARNING -> ListRow("Emergencies only. More sends will be paused.", spoken)
        else -> Unit
    }
    uiState.updateAvailable?.let { version ->
        ListRow(
            "Update to version $version", spoken,
            onClick = { context.openWeb("https://github.com/Fysh-ball/RedRocket/releases") }
        ) { TapIcon(Look3Icons.Close, "Dismiss", { viewModel.dismissUpdate() }, size = 20.dp) }
    }
}
