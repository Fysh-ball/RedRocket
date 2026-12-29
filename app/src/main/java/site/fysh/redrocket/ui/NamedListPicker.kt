package site.fysh.redrocket.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** One scenario or group, as the picker shows it. */
data class PickerEntry(
    val id: String,
    val name: String,
    val contacts: Int,
    val isFavorite: Boolean,
    val isLocked: Boolean = false
)

/** Shows what is picked now. Tap to choose another; the pencil (or a long press) renames it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PickerField(
    name: String,
    openLabel: String,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    modifier: Modifier = Modifier,
    boxed: Boolean = true
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (boxed) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .combinedClickable(
                        onClickLabel = openLabel, onClick = onOpen,
                        onLongClickLabel = "Rename", onLongClick = onRename
                    )
                    .padding(start = if (boxed) 16.dp else 0.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            IconButton(onClick = onRename, modifier = Modifier.padding(end = 4.dp).size(48.dp)) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "Rename $name",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Choose, add, star, reorder or delete scenarios or groups. Starred entries can't be deleted.
 *
 * @param keepOne when true, at least one entry has to stay, so deleting all of them is switched off
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PickerDialog(
    noun: String,
    entries: List<PickerEntry>,
    selectedId: String?,
    keepOne: Boolean,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onDelete: (List<String>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onReordered: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var deleting by remember { mutableStateOf(false) }
    val marked = remember { mutableStateListOf<String>() }

    // Not keyed on `entries`: a database update must not reset the list under a finger that is dragging it
    val local = remember { mutableStateListOf<PickerEntry>().also { it.addAll(entries) } }
    var isReordering by remember { mutableStateOf(false) }
    LaunchedEffect(entries) {
        if (!isReordering) {
            local.clear()
            local.addAll(entries)
            marked.retainAll { id -> entries.any { it.id == id && !it.isFavorite } }
        }
    }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        isReordering = true
        local.add(to.index, local.removeAt(from.index))
    }
    val stopDeleting = { deleting = false; marked.clear() }
    fun mark(id: String) { if (!marked.remove(id)) marked.add(id) }

    Dialog(onDismissRequest = { if (deleting) stopDeleting() else onDismiss() }) {
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(vertical = 20.dp)) {
                Text(
                    if (deleting) "Delete which ${noun}s?" else "Choose a $noun",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() }
                )
                Spacer(Modifier.height(12.dp))

                LazyColumn(state = listState, modifier = Modifier.weight(1f, fill = false)) {
                    items(local, key = { it.id }) { entry ->
                        ReorderableItem(reorderState, key = entry.id) { isDragging ->
                            val lift by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "lift")
                            val isCurrent = !deleting && entry.id == selectedId
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                shadowElevation = lift,
                                color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                contentColor = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.medium)
                                        .combinedClickable(
                                            onClick = {
                                                if (!deleting) onSelect(entry.id)
                                                else if (!entry.isFavorite) mark(entry.id)
                                            },
                                            onLongClickLabel = "Select to delete",
                                            onLongClick = {
                                                if (!entry.isFavorite) {
                                                    deleting = true
                                                    if (entry.id !in marked) marked.add(entry.id)
                                                }
                                            }
                                        )
                                        .semantics { selected = isCurrent }
                                        .heightIn(min = 60.dp)
                                        .padding(start = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (deleting) {
                                        Checkbox(
                                            checked = entry.id in marked,
                                            onCheckedChange = { mark(entry.id) },
                                            enabled = !entry.isFavorite
                                        )
                                    } else {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.size(44.dp).draggableHandle(
                                                onDragStopped = {
                                                    onReordered(local.map { it.id })
                                                    isReordering = false
                                                }
                                            )
                                        ) {
                                            Icon(
                                                Icons.Default.DragHandle,
                                                contentDescription = "Drag to reorder ${entry.name}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                        Text(
                                            entry.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            when {
                                                deleting && entry.isFavorite -> "Starred, so it can't be deleted"
                                                entry.contacts == 0 -> "No contacts yet"
                                                entry.contacts == 1 -> "1 contact"
                                                else -> "${entry.contacts} contacts"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (entry.isLocked) {
                                        Icon(
                                            Icons.Default.Lock,
                                            contentDescription = "Locked",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.padding(horizontal = 8.dp).size(20.dp)
                                        )
                                    }
                                    if (!deleting) {
                                        IconButton(onClick = { onToggleFavorite(entry.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(
                                                if (entry.isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                                                contentDescription = if (entry.isFavorite) "Remove star from ${entry.name}"
                                                                     else "Star ${entry.name} to protect it from deletion",
                                                tint = if (entry.isFavorite) MaterialTheme.colorScheme.tertiary
                                                       else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val removesLast = keepOne && marked.size == local.size
                if (removesLast) {
                    Text(
                        "Keep at least one $noun.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (deleting) {
                        TextButton(onClick = { stopDeleting() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
                        Button(
                            onClick = { onDelete(marked.toList()) },
                            enabled = marked.isNotEmpty() && !removesLast,
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text(if (marked.isEmpty()) "Delete" else "Delete ${marked.size}") }
                    } else {
                        TextButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Add $noun")
                        }
                        if (local.any { !it.isFavorite } && !(keepOne && local.size == 1)) {
                            TextButton(onClick = { deleting = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Delete", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
