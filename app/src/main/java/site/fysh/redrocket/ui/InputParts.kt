package site.fysh.redrocket.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A box showing what has been entered, which opens its editor on tap, with a 56dp button beside it. */
@Composable
internal fun FieldWithButton(
    onOpen: () -> Unit,
    openLabel: String,
    buttonIcon: ImageVector,
    buttonLabel: String,
    onButton: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            onClick = onOpen,
            modifier = Modifier.weight(1f).semantics { onClick(label = openLabel) { onOpen(); true } },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            InputBoxContainer(modifier = Modifier.padding(4.dp), content = content)
        }
        Button(
            onClick = onButton,
            modifier = Modifier.size(56.dp),
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(0.dp)
        ) {
            Icon(buttonIcon, contentDescription = buttonLabel, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
internal fun FieldHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)
    )
}

/** A chip with its own 40dp remove button. */
@Composable
internal fun RemovableChip(
    text: String,
    container: Color,
    contentColor: Color,
    onRemove: () -> Unit,
    onClick: (() -> Unit)? = null
) {
    val body = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            IconButton(onClick = onRemove, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Remove $text", modifier = Modifier.size(16.dp))
            }
        }
    }
    val shape = MaterialTheme.shapes.small
    if (onClick != null) Surface(onClick = onClick, shape = shape, color = container, contentColor = contentColor) { body() }
    else Surface(shape = shape, color = container, contentColor = contentColor) { body() }
}

/**
 * The bottom sheet behind every text field in the app. It floats above the keyboard, focuses the field once
 * it has settled, and slides away when closed. [content] gets a `close` that hides the sheet, then calls [onDismiss].
 *
 * @param onSwipeAway runs first when the sheet is swiped or backed out of, so typed text is kept
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InputSheet(
    title: String,
    onDismiss: () -> Unit,
    focusRequester: FocusRequester,
    onSwipeAway: () -> Unit = {},
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val close: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { currentOnDismiss() }
    }
    ModalBottomSheet(
        onDismissRequest = { onSwipeAway(); onDismiss() },
        sheetState = sheetState,
        shape = RoundedTopSheet,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .imePadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            content(close)
        }
    }
    LaunchedEffect(Unit) {
        delay(200)
        // The field can already be gone if the sheet was closed straight away
        runCatching { focusRequester.requestFocus() }
    }
}

internal val RoundedTopSheet = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

/** The two buttons at the foot of an [InputSheet]. */
@Composable
internal fun SheetButtons(
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    cancelLabel: String = "Cancel",
    confirmEnabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) { Text(cancelLabel) }
        Button(
            onClick = onConfirm,
            enabled = confirmEnabled,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.heightIn(min = 48.dp)
        ) { Text(confirmLabel) }
    }
}

/** Asks for one short name. A blank name is ignored; swiping the sheet away keeps the new one. */
@Composable
internal fun RenameSheet(title: String, initialName: String, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initialName, TextRange(0, initialName.length))) }
    val focusRequester = remember { FocusRequester() }
    val save = {
        val name = value.text.trim()
        if (name.isNotEmpty() && name != initialName) onRename(name)
    }
    InputSheet(title, onDismiss, focusRequester, onSwipeAway = save) { close ->
        OutlinedTextField(
            value = value,
            onValueChange = { if (it.text.length <= 100) value = it },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save(); close() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
        )
        SheetButtons("Rename", onConfirm = { save(); close() }, onCancel = close, confirmEnabled = value.text.isNotBlank())
    }
}
