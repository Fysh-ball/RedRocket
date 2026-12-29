package site.fysh.redrocket.ui.look3

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.model.BlockPhrase
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.ui.MAX_MESSAGE_LENGTH
import site.fysh.redrocket.ui.TriggerPreset
import site.fysh.redrocket.ui.rememberMessageFile
import site.fysh.redrocket.ui.rememberPeopleAdder
import site.fysh.redrocket.ui.smsLengthLabel
import site.fysh.redrocket.util.RegionSettings
import site.fysh.redrocket.util.normalizePhone
import site.fysh.redrocket.util.smsStats

private val PeopleSaver = listSaver<List<Recipient>, String>(
    save = { people -> people.flatMap { listOf(it.name, it.phoneNumber) } },
    restore = { saved -> saved.chunked(2) { (name, phone) -> Recipient(name, phone) } }
)

private fun numberKey(person: Recipient) = normalizePhone(person.phoneNumber, RegionSettings.effectiveRegion)

/**
 * One question of a new plan, or with a null [question] the review after the last one.
 * [onGoTo] gets the question to show, null for the review. [knownPeople] are the people of all plans, repeats allowed.
 */
@Composable
fun QuestionPage(
    question: Question?, draft: PlanDraft, onDraft: (PlanDraft) -> Unit,
    presets: List<TriggerPreset>, blockPhrases: List<BlockPhrase>, startPhrases: List<String>, knownPeople: List<Recipient>,
    isSaving: Boolean, onBack: () -> Unit, onGoTo: (Question?) -> Unit,
    onAddPhrase: (String) -> Unit, onDeletePhrase: (BlockPhrase) -> Unit, onSave: () -> Unit
) {
    // Both keep what was turned off or unticked on the page, so it can be chosen again
    var seenPhrases by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var addedPeople by rememberSaveable(stateSaver = PeopleSaver) { mutableStateOf(emptyList<Recipient>()) }
    LaunchedEffect(blockPhrases) { seenPhrases = (seenPhrases + blockPhrases.map { it.phrase }).distinct() }

    val active = blockPhrases.map { it.phrase }
    val phrases = (startPhrases + seenPhrases + active).distinct()
    val stops = stopsText(phrases.filter { it in active }, startPhrases)

    if (question == null) {
        ReviewPage(draft, stops, isSaving, onBack, onGoTo, onSave)
        return
    }
    // A new question starts at its top
    key(question) {
        val toast = rememberToast()
        val scene = when (question) {
            Question.IF -> RocketScene.STEP_1
            Question.UNLESS -> RocketScene.STEP_2
            Question.THEN -> RocketScene.STEP_3
            Question.MESSAGE -> RocketScene.STEP_4
        }
        Look3Page(
            status = topColor(scene),
            toast = toast,
            foot = {
                Foot {
                    MainButton("Next", onClick = {
                        val missing = draft.missing(question)
                        if (missing != null) toast.show(missing) else onGoTo(Question.entries.getOrNull(question.ordinal + 1))
                    })
                }
            }
        ) {
            StepTop(scene, "Step ${question.ordinal + 1} of ${Question.entries.size}", questionTitle(question), onBack)
            EarlierAnswers(question, draft, stops, onGoTo)
            when (question) {
                Question.IF -> IfAnswers(draft, onDraft, presets)
                Question.UNLESS -> UnlessAnswers(phrases, active, onAddPhrase) { phrase ->
                    blockPhrases.find { it.phrase == phrase }?.let(onDeletePhrase)
                }
                Question.THEN -> ThenAnswers(draft, onDraft, knownPeople, addedPeople) { addedPeople = addedPeople + it }
                Question.MESSAGE -> MessageAnswer(draft, onDraft)
            }
        }
    }
}

private fun questionTitle(question: Question) = when (question) {
    Question.IF -> "If an alert says"
    Question.UNLESS -> "Unless it also says"
    Question.THEN -> "Then text these people"
    Question.MESSAGE -> "With this message"
}

@Composable
private fun Lead(text: String) = Text(
    text, Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp), color = look3.soft, style = type(16)
)

@Composable
private fun IfAnswers(draft: PlanDraft, onDraft: (PlanDraft) -> Unit, presets: List<TriggerPreset>) {
    val kinds = remember(presets) { planKinds(presets) }
    var showsAll by rememberSaveable { mutableStateOf(kinds.drop(FIRST_KINDS).any { it.name == draft.kind }) }

    Lead("Pick a danger. It brings its own words.")
    ChipFlow(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 4.dp).selectableGroup()) {
        (if (showsAll) kinds else kinds.take(FIRST_KINDS)).forEach { kind ->
            PickChip(kind.name, selected = kind.name == draft.kind) { onDraft(draft.choose(kind)) }
        }
        if (!showsAll) LinkButton("More kinds", { showsAll = true }, endIcon = Look3Icons.Expand, pad = 12.dp)
    }
    Heading("Any one of these sets it off")
    ChipFlow {
        draft.words.forEach { word -> key(word) { Chip(word) { onDraft(draft.removeWord(word)) } } }
    }
    AddField("Type your own alert word") { onDraft(draft.addWord(it)) }
}

@Composable
private fun UnlessAnswers(
    phrases: List<String>, active: List<String>, onAdd: (String) -> Unit, onDelete: (String) -> Unit
) {
    Lead("These stop the text. One list for every plan.")
    ChipFlow(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 4.dp)) {
        phrases.forEach { phrase ->
            val isOn = phrase in active
            key(phrase) {
                PickChip(phrase, isOn, many = true) { if (isOn) onDelete(phrase) else onAdd(phrase) }
            }
        }
    }
    AddField("Type your own phrase", onAdd = onAdd)
    Expander("What is always ignored?") {
        ExpanderText(
            "Missing-child alerts, always. Test alerts too, even with a phrase turned off here, unless you allow them in Settings."
        )
    }
}

@Composable
private fun ThenAnswers(
    draft: PlanDraft, onDraft: (PlanDraft) -> Unit, known: List<Recipient>, added: List<Recipient>,
    onAdded: (List<Recipient>) -> Unit
) {
    val offered: List<Recipient> = remember(known, added, draft.people) { (known + added + draft.people).distinctBy(::numberKey) }
    val chosen: Map<String, Recipient> = remember(draft.people) { draft.people.associateBy(::numberKey) }

    offered.forEach { person ->
        val number = numberKey(person)
        key(number) {
            CheckRow(person.label, number in chosen, person.phoneNumber.takeIf { person.name.isNotBlank() }) {
                onDraft(draft.togglePerson(chosen[number] ?: person))
            }
        }
    }
    AddPeopleButton("Add someone else", existing = draft.people) { new ->
        onAdded(new)
        onDraft(draft.copy(people = (draft.people + new).distinctBy(::numberKey)))
    }
}

/** Opens the two ways to add people: red words, or with [isMain] the big button. [existing] can not be added again. */
@Composable
fun AddPeopleButton(
    text: String, existing: List<Recipient>, modifier: Modifier = Modifier, isMain: Boolean = false, onAdd: (List<Recipient>) -> Unit
) {
    val adder = rememberPeopleAdder(existing, onAdd)
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        if (isMain) MainButton(text, { isOpen = true }) else LinkButton(text, { isOpen = true }, icon = Look3Icons.Plus)
        DropdownMenu(isOpen, { isOpen = false }, containerColor = look3.raise) {
            listOf("Choose from contacts" to adder.fromContacts, "Type a phone number" to adder.typeNumber).forEach { (label, open) ->
                DropdownMenuItem(
                    text = { Text(label, color = look3.ink, style = type(16, 600)) },
                    onClick = { isOpen = false; open() }
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.MessageAnswer(draft: PlanDraft, onDraft: (PlanDraft) -> Unit) {
    val loadFile = rememberMessageFile { onDraft(draft.copy(message = it)) }
    TextArea("Your message", draft.message) {
        onDraft(draft.copy(message = it.replace("\u0000", "").take(MAX_MESSAGE_LENGTH)))
    }
    Note("They all get this same text.", end = true)
    if (draft.message.isNotEmpty()) Note(smsLengthLabel(smsStats(draft.message)), end = true)
    LinkButton("Load message from a text file", loadFile, Modifier.align(Alignment.End), color = look3.soft)
}
