package site.fysh.redrocket.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.util.SmsStats
import site.fysh.redrocket.util.smsStats

/** Who gets texted and what they are told. Each group has its own contacts and message. */
@Composable
fun GroupsSection(
    scenario: Scenario,
    onAddGroup: () -> Unit,
    onDeleteGroups: (List<String>) -> Unit,
    onRenameGroup: (groupId: String, newName: String) -> Unit,
    onAddRecipientsToGroup: (groupId: String, recipients: List<Recipient>) -> Unit,
    onRemoveRecipientFromGroup: (groupId: String, recipient: Recipient) -> Unit,
    onGroupMessageChange: (groupId: String, message: String) -> Unit,
    onToggleGroupFavorite: (groupId: String) -> Unit,
    onGroupsReordered: (List<Group>) -> Unit,
    groupHeaderModifier: Modifier = Modifier,
    messageInputModifier: Modifier = Modifier
) {
    val groups = scenario.groups

    // Selected group ID - defaults to first group
    var selectedGroupId by remember(scenario.id) {
        mutableStateOf(groups.firstOrNull()?.id ?: "")
    }

    // Auto-select newly added group
    var prevGroupIds by remember(scenario.id) { mutableStateOf(groups.map { it.id }.toSet()) }
    LaunchedEffect(groups) {
        val currentIds = groups.map { it.id }.toSet()
        val newIds = currentIds - prevGroupIds
        if (newIds.isNotEmpty()) {
            selectedGroupId = newIds.first()
        }
        prevGroupIds = currentIds
    }

    // If selected group was deleted, fall back to first
    val selectedGroup: Group? = groups.find { it.id == selectedGroupId } ?: groups.firstOrNull()
    SideEffect {
        if (selectedGroup != null && selectedGroupId != selectedGroup.id) {
            selectedGroupId = selectedGroup.id
        }
    }

    var showPicker by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Group?>(null) }

    ScreenSection(title = "Text these people") {
        PickerField(
            name = selectedGroup?.name ?: "Choose a group",
            openLabel = "Choose a group",
            onOpen = { showPicker = true },
            onRename = { renaming = selectedGroup },
            boxed = false,
            modifier = groupHeaderModifier
        )
        if (selectedGroup != null) {
            key(selectedGroup.id) {
                RecipientsInput(
                    recipients = selectedGroup.recipients,
                    onAddRecipients = { onAddRecipientsToGroup(selectedGroup.id, it) },
                    onRemoveRecipient = { onRemoveRecipientFromGroup(selectedGroup.id, it) }
                )
            }
        }
    }

    if (selectedGroup != null) {
        key(selectedGroup.id) {
            SubSection(
                title = "With this message",
                modifier = messageInputModifier
            ) {
                // Without this, someone with several groups can't tell whose message they are writing
                if (groups.size > 1) {
                    Text(
                        "For ${selectedGroup.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                MessageInput(
                    message = selectedGroup.message,
                    onMessageChange = { onGroupMessageChange(selectedGroup.id, it) }
                )
                if (selectedGroup.message.isNotEmpty()) {
                    Text(
                        smsLengthLabel(smsStats(selectedGroup.message)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showPicker) {
        PickerDialog(
            noun = "group",
            entries = remember(groups) { groups.map { PickerEntry(it.id, it.name, it.recipients.size, it.isFavorite) } },
            selectedId = selectedGroup?.id,
            keepOne = true,
            onSelect = { selectedGroupId = it; showPicker = false },
            onAdd = { onAddGroup(); showPicker = false },
            // Closed first, so the Undo button on the main screen can be reached
            onDelete = { showPicker = false; onDeleteGroups(it) },
            onToggleFavorite = onToggleGroupFavorite,
            onReordered = { ids -> onGroupsReordered(ids.mapNotNull { id -> groups.find { it.id == id } }) },
            onDismiss = { showPicker = false }
        )
    }

    renaming?.let { group ->
        RenameSheet(
            title = "Rename group",
            initialName = group.name,
            onRename = { onRenameGroup(group.id, it) },
            onDismiss = { renaming = null }
        )
    }
}

/** What a message costs to send, in words: how many texts it becomes and why. */
internal fun smsLengthLabel(stats: SmsStats): String {
    val left = (stats.capacity - stats.units).coerceAtLeast(0)
    val size = if (stats.parts == 1) "1 text, $left characters left" else "${stats.parts} texts each"
    return if (stats.isUnicode) "$size. Emoji and some letters use more space." else size
}
