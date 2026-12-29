package site.fysh.redrocket.ui

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.util.smsStats

/** 31 parts of 153 characters minus headroom: the most this app puts in one text. */
internal const val MAX_MESSAGE_LENGTH = 4683

@Composable
fun MessageInput(
    message: String,
    onMessageChange: (String) -> Unit
) {
    var showSheet by remember { mutableStateOf(false) }
    val loadFile = rememberMessageFile(onMessageChange)

    FieldWithButton(
        onOpen = { showSheet = true },
        openLabel = "Edit message",
        buttonIcon = Icons.Default.UploadFile,
        buttonLabel = "Load message from a text file",
        onButton = loadFile
    ) {
        if (message.isBlank()) FieldHint("No message yet")
        else Text(
            message,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(end = 12.dp, top = 14.dp, bottom = 14.dp)
        )
    }

    if (showSheet) {
        MessageEditSheet(initialMessage = message, onSave = onMessageChange, onDismiss = { showSheet = false })
    }
}

/** Opens the file picker; the text of the chosen file goes to [onLoaded]. */
@Composable
internal fun rememberMessageFile(onLoaded: (String) -> Unit): () -> Unit {
    val context = LocalContext.current

    // File picker - loads text file directly into message field, no dialog needed.
    // Read is bounded at 16K characters so a user accidentally selecting a large file (e.g. a 50MB
    // log) cannot OOM the app — readText() would otherwise pull the entire file into
    // memory before take() discards everything beyond the 31-part SMS limit.
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            try {
                val MAX_READ_BYTES = 16384
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buf = CharArray(MAX_READ_BYTES)
                    val reader = stream.bufferedReader()
                    val n = reader.read(buf, 0, MAX_READ_BYTES)
                    if (n <= 0) "" else String(buf, 0, n)
                } ?: ""
                val smsSafe = raw
                    .replace("\r\n", "\n")
                    .replace("\r", "\n")
                    .replace("\u0000", "")
                    .replace(Regex("\\n{3,}"), "\n\n")
                    .trim()
                    .take(MAX_MESSAGE_LENGTH)
                onLoaded(smsSafe)
            } catch (e: Exception) {
                Toast.makeText(context, "Couldn't read that file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    return {
        // Phones without a file app have nothing to answer this
        try { filePicker.launch("text/plain") } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No app here can open files", Toast.LENGTH_SHORT).show()
        }
    }
}

/** Swiping the sheet away keeps what was typed; Cancel puts the old message back. */
@Composable
internal fun MessageEditSheet(initialMessage: String, onSave: (String) -> Unit, onDismiss: () -> Unit, canLoadFile: Boolean = false) {
    var value by remember { mutableStateOf(TextFieldValue(initialMessage, TextRange(initialMessage.length))) }
    val focusRequester = remember { FocusRequester() }
    val save = { if (value.text != initialMessage) onSave(value.text) }

    InputSheet("Message", onDismiss, focusRequester, onSwipeAway = save) { close ->
        OutlinedTextField(
            value = value,
            onValueChange = { new ->
                val clean = new.text.replace("\u0000", "").take(MAX_MESSAGE_LENGTH)
                value = if (clean == new.text) new else new.copy(
                    text = clean,
                    selection = TextRange(
                        new.selection.start.coerceAtMost(clean.length),
                        new.selection.end.coerceAtMost(clean.length)
                    )
                )
            },
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).focusRequester(focusRequester),
            minLines = 6,
            shape = MaterialTheme.shapes.medium,
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            placeholder = { Text("For example: Emergency here. Stay put and call me.") },
            supportingText = { if (value.text.isNotEmpty()) Text(smsLengthLabel(smsStats(value.text))) }
        )
        if (canLoadFile) {
            val loadFile = rememberMessageFile { value = TextFieldValue(it, TextRange(it.length)) }
            TextButton(onClick = loadFile, modifier = Modifier.heightIn(min = 48.dp)) { Text("Load from a text file") }
        }
        SheetButtons("Save", onConfirm = { save(); close() }, onCancel = close)
    }
}
