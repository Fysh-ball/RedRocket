package site.fysh.redrocket.ui.look3

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.ui.MainViewModel
import site.fysh.redrocket.ui.MessageEditSheet
import site.fysh.redrocket.ui.PickerDialog
import site.fysh.redrocket.ui.PickerEntry
import site.fysh.redrocket.ui.RenameSheet
import site.fysh.redrocket.ui.count
import site.fysh.redrocket.ui.rememberMessageFile
import site.fysh.redrocket.util.smsStats

/** Every group's message and people. The group with the id [shownId] scrolls into view, then [onShown] runs. */
@Composable
internal fun PlanGroups(groups: List<Group>, viewModel: MainViewModel, shownId: String?, onShown: () -> Unit) {
    groups.forEach { group ->
        key(group.id) {
            GroupBlock(group, viewModel, isOneOfMany = groups.size > 1, isShown = group.id == shownId, onShown = onShown)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupBlock(group: Group, viewModel: MainViewModel, isOneOfMany: Boolean, isShown: Boolean, onShown: () -> Unit) {
    var isWriting by remember { mutableStateOf(false) }
    var isRenaming by remember { mutableStateOf(false) }
    val loadFile = rememberMessageFile { viewModel.onGroupMessageChange(group.id, it) }
    val place = remember { BringIntoViewRequester() }
    LaunchedEffect(isShown) {
        if (isShown) {
            // A group that was just added has no place on the page before the next frame
            withFrameNanos { }
            place.bringIntoView()
            onShown()
        }
    }

    Column(Modifier.fillMaxWidth().bringIntoViewRequester(place)) {
        Heading("Your phone sends this")
        OutBubble(group.message.ifBlank { "No message yet" }, onEdit = { isWriting = true })
        if (group.message.isNotBlank()) Note(count(smsStats(group.message).parts, "text", "texts"), end = true)
        LinkButton("Load message from a text file", loadFile, Modifier.align(Alignment.End), color = look3.soft)

        Row(
            Modifier.fillMaxWidth().padding(end = if (isOneOfMany) 4.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Heading(if (group.name == "Default") "To these people" else "To ${group.name}", Modifier.weight(1f))
            if (isOneOfMany) TapIcon(Look3Icons.Pencil, "Rename ${group.name}", { isRenaming = true }, size = 20.dp)
        }
        if (group.recipients.isEmpty()) Note("No people yet")
        else ChipFlow {
            group.recipients.forEach { person ->
                key(person.phoneNumber) {
                    Chip(person.label) { viewModel.onRemoveRecipientFromGroup(group.id, person) }
                }
            }
        }
        AddPeopleButton("Add people", existing = group.recipients) { viewModel.onAddRecipientsToGroup(group.id, it) }
    }

    if (isWriting) {
        MessageEditSheet(group.message, onSave = { viewModel.onGroupMessageChange(group.id, it) }, onDismiss = { isWriting = false })
    }
    if (isRenaming) {
        RenameSheet("Rename group", group.name, onRename = { viewModel.onRenameGroup(group.id, it) }, onDismiss = { isRenaming = false })
    }
}

/** Star, order and delete the groups of the open plan. */
@Composable
internal fun ManageGroups(groups: List<Group>, viewModel: MainViewModel, onShow: (String) -> Unit, onAdd: () -> Unit, onDismiss: () -> Unit) =
    PickerDialog(
        noun = "group",
        entries = remember(groups) { groups.map { PickerEntry(it.id, it.name, it.recipients.size, it.isFavorite) } },
        selectedId = null,
        keepOne = true,
        onSelect = { onDismiss(); onShow(it) },
        onAdd = { onDismiss(); onAdd() },
        // Closed first, so the Undo button on the page can be reached
        onDelete = { onDismiss(); viewModel.onDeleteGroups(it) },
        onToggleFavorite = viewModel::onToggleGroupFavorite,
        onReordered = { ids -> viewModel.onGroupsReordered(ids.mapNotNull { id -> groups.find { it.id == id } }) },
        onDismiss = onDismiss
    )
