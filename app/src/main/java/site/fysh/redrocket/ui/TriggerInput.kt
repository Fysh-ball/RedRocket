package site.fysh.redrocket.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import site.fysh.redrocket.model.BlockPhrase
import site.fysh.redrocket.util.FalseAlarmDetector

/** Preset trigger word categories with optional emoji icon. */
data class TriggerPreset(
    val name: String,
    val keywords: List<String>,
    val icon: String = ""
)

/** What sets a scenario off: the words an alert must mention, the ones that cancel it, and the region both suit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TriggerInput(
    keywordsString: String,
    onKeywordsChange: (String) -> Unit,
    blockPhrases: List<BlockPhrase> = emptyList(),
    onAddBlockPhrase: (String) -> Unit = {},
    onDeleteBlockPhrase: (BlockPhrase) -> Unit = {},
    onSheetDismissed: () -> Unit = {},
    userRegion: String = "",
    detectedRegion: String = "US",
    onSetRegion: (String) -> Unit = {}
) {
    val keywords = remember(keywordsString) {
        keywordsString.split(",").filter { it.isNotBlank() }.map { it.trim() }
    }
    val effectiveRegion = userRegion.ifEmpty { detectedRegion }
    var showPresetPicker by remember { mutableStateOf(false) }
    var showKeywordSheet by remember { mutableStateOf(false) }
    var showBlockPhraseSheet by remember { mutableStateOf(false) }
    var showBlockPhrasePresetPicker by remember { mutableStateOf(false) }
    var showRegionPicker by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FieldWithButton(
            onOpen = { showKeywordSheet = true },
            openLabel = "Type alert words",
            buttonIcon = Icons.Default.Add,
            buttonLabel = "Pick from common emergencies",
            onButton = { showPresetPicker = true }
        ) {
            if (keywords.isEmpty()) FieldHint("For example: tornado")
            else Chips {
                keywords.forEach { keyword ->
                    RemovableChip(keyword, colors.primaryContainer, colors.onPrimaryContainer, onRemove = {
                        onKeywordsChange((keywords - keyword).joinToString(","))
                    })
                }
            }
        }

        if (keywords.any { FalseAlarmDetector.isAmberAlert(it) }) {
            Text(
                "Missing-child alerts never send a text.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error
            )
        }

        Text(
            "Unless it also says",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 4.dp).semantics { heading() }
        )
        FieldWithButton(
            onOpen = { showBlockPhraseSheet = true },
            openLabel = "Type a phrase to ignore",
            buttonIcon = Icons.Default.Add,
            buttonLabel = "Pick from common phrases",
            onButton = { showBlockPhrasePresetPicker = true }
        ) {
            if (blockPhrases.isEmpty()) FieldHint("For example: this is a drill")
            else Chips {
                blockPhrases.forEach { bp ->
                    RemovableChip(bp.phrase, colors.surfaceVariant, colors.onSurfaceVariant, onRemove = { onDeleteBlockPhrase(bp) })
                }
            }
        }

        AlwaysIgnored()

        RegionRow(regionPresetFor(effectiveRegion), isAutomatic = userRegion.isEmpty()) { showRegionPicker = true }
    }

    if (showKeywordSheet) {
        WordSheet(
            title = "Alert words",
            placeholder = "For example: earthquake warning",
            // One call for the lot: separate calls would each start from the same old list and keep only the last word
            onAdd = { words -> onKeywordsChange((keywords + words).distinct().joinToString(",")) },
            onDismiss = {
                showKeywordSheet = false
                onSheetDismissed()
            }
        )
    }

    if (showBlockPhraseSheet) {
        WordSheet(
            title = "Phrases to ignore",
            placeholder = "For example: this is a drill",
            onAdd = { phrases -> phrases.forEach(onAddBlockPhrase) },
            onDismiss = { showBlockPhraseSheet = false }
        )
    }

    if (showBlockPhrasePresetPicker) {
        BlockPhrasePresetPicker(
            regionCode = effectiveRegion,
            currentPhrases = blockPhrases.map { it.phrase },
            onAddPhrase = onAddBlockPhrase,
            onRemovePhrase = { phrase -> blockPhrases.find { it.phrase == phrase }?.let(onDeleteBlockPhrase) },
            onDismiss = { showBlockPhrasePresetPicker = false }
        )
    }

    if (showRegionPicker) {
        RegionSheet(
            userRegion = userRegion,
            detectedRegion = detectedRegion,
            onSelect = onSetRegion,
            onDismiss = { showRegionPicker = false }
        )
    }

    if (showPresetPicker) {
        TriggerPresetSheet(
            region = effectiveRegion,
            words = keywords,
            onWordsChange = { onKeywordsChange(it.joinToString(",")) },
            onDismiss = {
                showPresetPicker = false
                scope.launch {
                    delay(600)
                    onSheetDismissed()
                }
            }
        )
    }
}

/** The kinds of emergency of a region. Tapping one adds or removes its words. */
@Composable
internal fun TriggerPresetSheet(region: String, words: List<String>, onWordsChange: (List<String>) -> Unit, onDismiss: () -> Unit) {
    val presets = remember(region) { localizedTriggerPresets(region) }
    ListSheet("Common emergencies", onDismiss) {
        items(presets, key = { it.name }) { preset ->
            val added = preset.keywords.all { it in words }
            ToggleRow(
                title = preset.name,
                detail = preset.keywords.joinToString(", "),
                leading = preset.icon,
                checked = added,
                onToggle = {
                    onWordsChange(if (added) words.filter { it !in preset.keywords } else (words + preset.keywords).distinct())
                }
            )
        }
    }
}

@Composable
private fun AlwaysIgnored() {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = !open }, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
        Text("What is always ignored?")
        Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
    }
    if (open) {
        Text(
            "Missing-child alerts, always. Test alerts too, unless you allow them in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Chips(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(end = 8.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

@Composable
private fun RegionRow(region: RegionPreset, isAutomatic: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(region.flag, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (isAutomatic) "${region.displayName} (automatic)" else region.displayName,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Default.ArrowDropDown, contentDescription = "Change region")
        }
    }
}

/**
 * Adds words one after another: a comma or the keyboard's Done adds one and stays open, the button adds and closes.
 * Swiping the sheet away adds what was typed; Cancel drops it.
 */
@Composable
internal fun WordSheet(title: String, placeholder: String, onAdd: (List<String>) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var justAdded by remember { mutableStateOf(emptyList<String>()) }
    val focusRequester = remember { FocusRequester() }
    fun add(words: List<String>) {
        val clean = words.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isNotEmpty()) {
            onAdd(clean)
            justAdded = justAdded + clean
        }
    }

    InputSheet(title, onDismiss, focusRequester, onSwipeAway = { add(listOf(text)) }) { close ->
        OutlinedTextField(
            value = text,
            onValueChange = { new ->
                val parts = new.split(",")
                add(parts.dropLast(1))
                text = if (parts.size > 1) parts.last().trimStart() else new
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            placeholder = { Text(placeholder) },
            supportingText = {
                Text(
                    if (justAdded.isEmpty()) "Separate with commas" else "Added ${justAdded.joinToString(", ")}",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add(listOf(text)); text = "" })
        )
        SheetButtons("Done", onConfirm = { add(listOf(text)); text = ""; close() }, onCancel = close)
    }
}

/** A bottom sheet holding one scrolling list and a Done button. [header] stays put above the list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ListSheet(
    title: String,
    onDismiss: () -> Unit,
    header: @Composable ColumnScope.() -> Unit = {},
    list: LazyListScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedTopSheet,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                TextButton(
                    onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Done") }
            }
            header()
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                content = list
            )
        }
    }
}

/** A row that is either in or out of the user's list; tapping flips it. */
@Composable
internal fun ToggleRow(
    title: String,
    checked: Boolean,
    onToggle: () -> Unit,
    detail: String = "",
    leading: String = ""
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onToggle,
        shape = MaterialTheme.shapes.medium,
        color = if (checked) colors.primaryContainer else colors.surface,
        contentColor = if (checked) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.fillMaxWidth().semantics {
            role = Role.Checkbox
            stateDescription = if (checked) "Added" else "Not added"
        }
    ) {
        Row(
            modifier = Modifier.heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (leading.isNotEmpty()) Text(leading, style = MaterialTheme.typography.titleLarge)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (detail.isNotEmpty()) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (checked) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (checked) Icon(Icons.Default.Check, contentDescription = null)
            else Icon(Icons.Default.Add, contentDescription = null, tint = colors.primary)
        }
    }
}

/** The region decides which preset words are offered and how local phone numbers are read. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RegionSheet(userRegion: String, detectedRegion: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val matches = remember(query) {
        REGION_PRESETS.filter {
            it.displayName.contains(query.trim(), ignoreCase = true) || it.countryCode.equals(query.trim(), ignoreCase = true)
        }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val pick = { code: String ->
        onSelect(code)
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
        Unit
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedTopSheet,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        // A fixed height, so the sheet doesn't jump while a search narrows the list
        Column(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f).padding(horizontal = 16.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Where are you?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text(
                "Sets alert words and phone number format.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search countries") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium
            )
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (query.isBlank()) {
                    item(key = "auto") {
                        val detected = regionPresetFor(detectedRegion)
                        RegionChoice(detected.flag, "Automatic", "Now ${detected.displayName}", userRegion.isEmpty()) { pick("") }
                    }
                }
                items(matches, key = { it.countryCode }) { region ->
                    RegionChoice(region.flag, region.displayName, region.dialCode, region.countryCode == userRegion) { pick(region.countryCode) }
                }
                if (matches.isEmpty()) {
                    item(key = "none") {
                        Text(
                            "Not listed. Pick one with the same language.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RegionChoice(flag: String, name: String, detail: String, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = isSelected,
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) colors.primaryContainer else colors.surface,
        contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(flag, style = MaterialTheme.typography.titleLarge)
            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(detail, style = MaterialTheme.typography.bodySmall)
            if (isSelected) Icon(Icons.Default.Check, contentDescription = null)
        }
    }
}
