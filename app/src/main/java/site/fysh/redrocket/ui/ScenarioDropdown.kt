package site.fysh.redrocket.ui

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import site.fysh.redrocket.model.Scenario

/** Shows the scenario being edited, and picks, renames, adds, orders and deletes scenarios. */
@Composable
fun ScenarioDropdown(
    scenarios: List<Scenario>,
    selectedScenario: Scenario?,
    onScenarioSelected: (Scenario) -> Unit,
    onAddScenario: () -> Unit,
    onDeleteScenarios: (List<String>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onRenameScenario: (String, String) -> Unit,
    onScenariosReordered: (List<Scenario>) -> Unit,
    onDropdownOpened: () -> Unit = {},
    onDropdownClosed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Scenario?>(null) }
    val closePicker = {
        showPicker = false
        onDropdownClosed()
    }

    PickerField(
        name = selectedScenario?.name ?: "Choose a scenario",
        openLabel = "Choose a scenario",
        onOpen = { showPicker = true; onDropdownOpened() },
        onRename = { renaming = selectedScenario },
        modifier = modifier
    )

    if (showPicker) {
        PickerDialog(
            noun = "scenario",
            entries = remember(scenarios) {
                scenarios.map { PickerEntry(it.id, it.name, it.allRecipients().size, it.isFavorite, it.isLocked) }
            },
            selectedId = selectedScenario?.id,
            keepOne = false,
            onSelect = { id ->
                scenarios.find { it.id == id }?.let(onScenarioSelected)
                closePicker()
            },
            onAdd = { onAddScenario(); closePicker() },
            onDelete = { ids -> closePicker(); onDeleteScenarios(ids) },
            onToggleFavorite = onToggleFavorite,
            onReordered = { ids -> onScenariosReordered(ids.mapNotNull { id -> scenarios.find { it.id == id } }) },
            onDismiss = closePicker
        )
    }

    renaming?.let { scenario ->
        RenameSheet(
            title = "Rename scenario",
            initialName = scenario.name,
            onRename = { onRenameScenario(scenario.id, it) },
            onDismiss = { renaming = null }
        )
    }
}
