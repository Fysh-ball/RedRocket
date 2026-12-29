package site.fysh.redrocket.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.util.RegionSettings
import site.fysh.redrocket.util.normalizePhone
import java.text.Collator

@Composable
fun RecipientsInput(
    recipients: List<Recipient>,
    onAddRecipients: (List<Recipient>) -> Unit,
    onRemoveRecipient: (Recipient) -> Unit = {}
) {
    val adder = rememberPeopleAdder(recipients, onAddRecipients)
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    FieldWithButton(
        onOpen = adder.typeNumber,
        openLabel = "Type a phone number",
        buttonIcon = Icons.Default.PersonAdd,
        buttonLabel = "Choose from contacts",
        onButton = adder.fromContacts
    ) {
        if (recipients.isEmpty()) FieldHint("No one yet")
        else Chips {
            recipients.forEach { recipient ->
                RemovableChip(
                    recipient.name.ifEmpty { recipient.phoneNumber },
                    colors.secondaryContainer,
                    colors.onSecondaryContainer,
                    onRemove = { onRemoveRecipient(recipient) },
                    onClick = {
                        // Opens the SMS app with the number filled in
                        try {
                            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${recipient.phoneNumber}")))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, recipient.phoneNumber, Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
    }
}

internal class PeopleAdder(val fromContacts: () -> Unit, val typeNumber: () -> Unit)

/** The two ways to add people, with the permission they need and the pages they open. */
@Composable
internal fun rememberPeopleAdder(existing: List<Recipient>, onAdd: (List<Recipient>) -> Unit): PeopleAdder {
    var showContactPicker by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showContactsBlocked by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showContactPicker = true
        // No rationale after a refusal means Android won't ask again, so the button would do nothing from now on
        else if (context.findActivity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_CONTACTS) } == false) {
            showContactsBlocked = true
        }
    }

    if (showContactsBlocked) {
        AlertDialog(
            onDismissRequest = { showContactsBlocked = false },
            title = { Text("Contacts are turned off") },
            text = { Text("In settings, tap Permissions, then Contacts.") },
            confirmButton = { TextButton(onClick = { showContactsBlocked = false; context.openAppInfo() }) { Text("Open settings") } },
            dismissButton = { TextButton(onClick = { showContactsBlocked = false; showAddSheet = true }) { Text("Type a number") } }
        )
    }

    if (showAddSheet) {
        NumberSheet(existing = existing, onAdd = { onAdd(listOf(Recipient("", it))) }, onDismiss = { showAddSheet = false })
    }

    if (showContactPicker) {
        MultiContactPickerDialog(
            existingRecipients = existing,
            onDismiss = { showContactPicker = false },
            onContactsSelected = { selected ->
                onAdd(selected)
                showContactPicker = false
            }
        )
    }

    return PeopleAdder(
        fromContacts = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
                showContactPicker = true
            } else {
                permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        },
        typeNumber = { showAddSheet = true }
    )
}

/** Digits, with a '+' only in front. */
private fun phoneCharacters(raw: String) = raw.filterIndexed { i, c -> c.isDigit() || (c == '+' && i == 0) }

/** A comma or the keyboard's Done adds a number and stays open; swiping away adds it too, Cancel drops it. */
@Composable
private fun NumberSheet(existing: List<Recipient>, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var problem by remember { mutableStateOf<String?>(null) }
    var added by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    /** True when the field is dealt with: added, or empty. */
    fun submit(): Boolean {
        val number = value.text
        if (number.isEmpty()) return true
        val region = RegionSettings.effectiveRegion
        // Compared in one format, or the same person could be added twice and texted twice
        val normalized = normalizePhone(number, region)
        problem = when {
            number.count { it.isDigit() } !in 7..15 -> "A phone number has 7 to 15 digits"
            existing.any { normalizePhone(it.phoneNumber, region) == normalized } -> "That number is already in this group"
            else -> null
        }
        if (problem != null) return false
        onAdd(number)
        added = number
        value = TextFieldValue("")
        return true
    }

    InputSheet("Add a number", onDismiss, focusRequester, onSwipeAway = {
        val typed = value.text
        if (!submit()) Toast.makeText(context, "$typed wasn't added. $problem.", Toast.LENGTH_LONG).show()
    }) { close ->
        OutlinedTextField(
            value = value,
            onValueChange = { new ->
                val clean = phoneCharacters(new.text).take(16)
                if (clean != value.text) problem = null
                value = new.copy(
                    text = clean,
                    selection = TextRange(new.selection.start.coerceAtMost(clean.length), new.selection.end.coerceAtMost(clean.length))
                )
                if (new.text.endsWith(",")) submit()
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            placeholder = { Text("Phone number") },
            isError = problem != null,
            supportingText = { Text(problem ?: added?.let { "Added $it" } ?: "Abroad? Start with + and country code") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() })
        )
        SheetButtons("Done", onConfirm = { if (submit()) close() }, onCancel = close)
    }
}

/** A contact with its number in the one format used to compare numbers. */
private data class PickableContact(val recipient: Recipient, val normalized: String)

private fun loadContacts(context: Context): List<PickableContact> {
    val found = mutableListOf<Recipient>()
    context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
        null, null, null
    )?.use {
        val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
        // -1 when an OEM ROM lacks the column; getString(-1) would throw
        if (nameIndex >= 0 && numberIndex >= 0) {
            while (it.moveToNext()) {
                val name = it.getString(nameIndex) ?: continue
                val number = (it.getString(numberIndex) ?: continue).replace(Regex("[^\\d+]"), "")
                Recipient(name, number).takeIf { r -> r.isValid() }?.let(found::add)
            }
        }
    }
    val region = RegionSettings.effectiveRegion
    val byName = Collator.getInstance()
    return found.map { PickableContact(it, normalizePhone(it.phoneNumber, region)) }
        .distinctBy { it.normalized }
        .sortedWith { a, b -> byName.compare(a.recipient.name, b.recipient.name) }
}

@Composable
fun MultiContactPickerDialog(
    existingRecipients: List<Recipient>,
    onDismiss: () -> Unit,
    onContactsSelected: (List<Recipient>) -> Unit
) {
    val context = LocalContext.current
    var contacts by remember { mutableStateOf<List<PickableContact>?>(null) }  // null while loading
    var failed by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<PickableContact>() }
    val alreadyAdded = remember(existingRecipients) {
        existingRecipients.map { normalizePhone(it.phoneNumber, RegionSettings.effectiveRegion) }.toSet()
    }

    LaunchedEffect(Unit) {
        contacts = withContext(Dispatchers.IO) {
            try {
                loadContacts(context)
            } catch (e: Exception) {
                // Permission withdrawn meanwhile, or a contacts app that misbehaves
                Log.w("RecipientsInput", "Contacts could not be read: ${e.message}")
                failed = true
                emptyList()
            }
        }
    }

    val shown = remember(contacts, query) {
        val q = query.trim()
        val digits = q.filter { it.isDigit() }
        contacts.orEmpty().filter {
            it.recipient.name.contains(q, ignoreCase = true) || (digits.isNotEmpty() && it.recipient.phoneNumber.contains(digits))
        }
    }
    val available = shown.filter { it.normalized !in alreadyAdded }
    val allPicked = available.isNotEmpty() && selected.containsAll(available)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.9f),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Who should be texted?", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search by name or number") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (query.isEmpty()) null else {
                        { IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear search") } }
                    },
                    shape = MaterialTheme.shapes.medium,
                    singleLine = true
                )

                val message = when {
                    contacts == null -> null
                    failed -> "Couldn't open contacts. Type the number instead."
                    contacts.orEmpty().isEmpty() -> "No contacts with a phone number."
                    shown.isEmpty() -> "No contact matches \"${query.trim()}\"."
                    else -> ""
                }
                if (message.isNullOrEmpty().not() || contacts == null) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (contacts == null) CircularProgressIndicator()
                        else Text(
                            message.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    // Only the contacts on screen change: ones ticked under another search stay ticked
                    TextButton(
                        onClick = {
                            if (allPicked) selected.removeAll(available) else selected.addAll(available.filter { it !in selected })
                        },
                        enabled = available.isNotEmpty(),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            when {
                                query.isBlank() -> if (allPicked) "Untick everyone" else "Tick everyone"
                                allPicked -> "Untick these ${available.size}"
                                else -> "Tick these ${available.size}"
                            }
                        )
                    }
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(shown, key = { it.normalized }) { contact ->
                            val added = contact.normalized in alreadyAdded
                            ContactRow(contact.recipient, checked = added || contact in selected, added = added) {
                                if (!selected.remove(contact)) selected.add(contact)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                SheetButtons(
                    confirmLabel = when (selected.size) {
                        0 -> "Add"
                        1 -> "Add 1 person"
                        else -> "Add ${selected.size} people"
                    },
                    onConfirm = { onContactsSelected(selected.map { it.recipient }) },
                    onCancel = onDismiss,
                    confirmEnabled = selected.isNotEmpty()
                )
            }
        }
    }
}

@Composable
private fun ContactRow(contact: Recipient, checked: Boolean, added: Boolean, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(value = checked, enabled = !added, role = Role.Checkbox, onValueChange = { onToggle() })
            .heightIn(min = 60.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = !added)
        Column(Modifier.weight(1f)) {
            Text(contact.name, style = MaterialTheme.typography.titleMedium, color = if (added) colors.onSurfaceVariant else colors.onSurface)
            Text(contact.phoneNumber, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (added) Text("Already added", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
    }
}
