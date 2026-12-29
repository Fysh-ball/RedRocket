package site.fysh.redrocket.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun TutorialSpotlightOverlay(
    step: Int,
    scenarioBounds: ComposeRect?,
    triggerBounds: ComposeRect?,
    groupHeaderBounds: ComposeRect?,
    messageBounds: ComposeRect?,
    tabBarBounds: ComposeRect?,
    uiState: MainUiState,
    onAdvance: () -> Unit,
    onDismiss: () -> Unit
) {
    val totalSteps = 6
    val stepIndex = step.coerceIn(0, totalSteps - 1)

    val (title, body) = when (stepIndex) {
        0 -> "Your scenarios" to "One plan per situation. Tap to see them."
        1 -> "Name it" to "Tap the pencil. Try \"Family\"."
        2 -> "Pick alert words" to "An alert with one of these sends your texts."
        3 -> "Name your group" to "Tap the pencil. Each group gets its own message."
        4 -> "Write your message" to "Everyone in this group gets it."
        else -> "See replies" to "Tap Dashboard to see who is safe."
    }
    val isComplete = when (stepIndex) {
        1 -> uiState.currentScenario.name != uiState.tutorialInitialScenarioName
        // Step 2: advance only via onSheetDismissed callback (not while the sheet is still open)
        3 -> uiState.currentScenario.groups.any { it.name != "Default" }
        4 -> uiState.currentScenario.groups.any { it.message.isNotBlank() }
        else -> false  // steps 0, 2, and 5 handled via external callbacks
    }

    val prevComplete = remember(stepIndex) { mutableStateOf(isComplete) }
    LaunchedEffect(isComplete) {
        if (isComplete && !prevComplete.value && stepIndex < totalSteps - 1) {
            delay(700)
            onAdvance()
        }
        prevComplete.value = isComplete
    }

    val density = LocalDensity.current
    // Parts without a box of their own need some room around their text
    val room = with(density) { 6.dp.toPx() }
    val targetBounds = when (stepIndex) {
        0, 1 -> scenarioBounds
        2 -> triggerBounds?.inflate(room)
        3 -> groupHeaderBounds?.inflate(room)
        4 -> messageBounds?.inflate(room)
        5 -> tabBarBounds
        else -> null
    }
    // Match the corner radius of the highlighted element for each step
    val spotlightCornerPx = with(density) {
        when (stepIndex) {
            0, 1, 3 -> 12.dp.toPx()  // PickerField: shapes.medium
            2, 4    -> 16.dp.toPx()  // A section: rounded a little more
            else -> 0f  // Full tab bar — flat edges align exactly with the HorizontalDivider line
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenHeightDp = maxHeight
        val screenWidthDp  = maxWidth

        // Touch-blocking modifier (no visual - only used for pointer interception)
        val touchBlock = Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false).consume()
                waitForUpOrCancellation()
            }
        }

        if (targetBounds != null) {
            val leftPx   = targetBounds.left
            val topPx    = targetBounds.top
            val rightPx  = targetBounds.right
            val bottomPx = targetBounds.bottom

            val topDp             = with(density) { topPx.toDp() }
            val leftDp            = with(density) { leftPx.toDp() }
            val spotlightWidthDp  = with(density) { (rightPx - leftPx).toDp() }
            val spotlightHeightDp = with(density) { (bottomPx - topPx).toDp() }
            val rightDp           = (screenWidthDp - leftDp - spotlightWidthDp).coerceAtLeast(0.dp)

            // Visual dim with a rounded hole where the highlighted element is
            Canvas(modifier = Modifier.fillMaxSize()) {
                val hole = Rect(leftPx, topPx, rightPx, bottomPx)
                val dim = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                    addRoundRect(RoundRect(hole, CornerRadius(spotlightCornerPx)))
                }
                drawPath(dim, Color.Black.copy(alpha = 0.70f))
            }

            // Touch blockers - invisible, 5-region layout so the spotlight gap has no
            // composable on top of it and touches fall through to the Scaffold below.
            Column(modifier = Modifier.fillMaxSize()) {
                if (topDp > 0.dp) {
                    Box(modifier = Modifier.fillMaxWidth().height(topDp).then(touchBlock))
                }
                Row(modifier = Modifier.fillMaxWidth().height(spotlightHeightDp)) {
                    if (leftDp > 0.dp) {
                        Box(modifier = Modifier.width(leftDp).fillMaxHeight().then(touchBlock))
                    }
                    Spacer(modifier = Modifier.width(spotlightWidthDp).fillMaxHeight())
                    if (rightDp > 0.dp) {
                        Box(modifier = Modifier.width(rightDp).fillMaxHeight().then(touchBlock))
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().weight(1f).then(touchBlock))
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.70f))
                    .then(touchBlock)
            )
        }

        // The card goes below the highlight, or above it. If neither side has room, it covers the
        // highlight's lower end, because its buttons must stay in reach.
        val spaceAbove = with(density) { targetBounds?.top?.toDp() } ?: 0.dp
        val bottomEdge = with(density) { targetBounds?.bottom?.toDp() } ?: maxHeight
        val placement = when {
            maxHeight - bottomEdge >= CARD_SPACE ->
                Modifier.align(Alignment.TopCenter).padding(top = bottomEdge + CARD_GAP)
            spaceAbove >= CARD_SPACE ->
                Modifier.align(Alignment.BottomCenter).padding(bottom = maxHeight - spaceAbove + CARD_GAP)
            else -> Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = CARD_GAP)
        }
        TutorialCard(
            title = title,
            body = body,
            step = stepIndex,
            totalSteps = totalSteps,
            onAdvance = onAdvance,
            onDismiss = onDismiss,
            modifier = placement.padding(horizontal = 16.dp).fillMaxWidth()
        )
    }
}

private val CARD_GAP = 12.dp
private val CARD_SPACE = 180.dp

@Composable
private fun TutorialCard(
    title: String,
    body: String,
    step: Int,
    totalSteps: Int,
    onAdvance: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${step + 1} of $totalSteps",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (step < totalSteps - 1) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Skip") }
                }
                Button(onClick = onAdvance, shape = MaterialTheme.shapes.medium, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (step == totalSteps - 1) "Done" else "Next")
                }
            }
        }
    }
}

/** Ends the tutorial. It can't know whether the plan is complete, so it points to the check instead of promising. */
@Composable
fun TutorialCompleteOverlay(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("That's it") },
        text = { Text("The line at the top shows if anything is missing.", style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            Button(onClick = onDismiss, shape = MaterialTheme.shapes.medium, modifier = Modifier.heightIn(min = 48.dp)) { Text("Got it") }
        }
    )
}
