package site.fysh.redrocket.ui.look3

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.util.joined

/** What was answered before [question], each with a pencil back to it. */
@Composable
internal fun EarlierAnswers(question: Question, draft: PlanDraft, stops: String, onGoTo: (Question) -> Unit) {
    if (question > Question.IF) Said("If it says", shortWords(draft.words)) { onGoTo(Question.IF) }
    if (question > Question.UNLESS) Said("Unless it says", stops) { onGoTo(Question.UNLESS) }
    if (question > Question.THEN) Said("Then text", peopleText(draft)) { onGoTo(Question.THEN) }
}

private fun peopleText(draft: PlanDraft) = joined(draft.people.map { it.label }, "and")

@Composable
private fun Said(start: String, answer: String, onEdit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Edit", role = Role.Button, onClick = onEdit)
            .heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight(800))) { append(start) }
                append(" $answer")
            },
            Modifier.weight(1f), color = look3.ink, style = type(16)
        )
        Icon(Look3Icons.Pencil, null, Modifier.size(20.dp), tint = look3.soft)
    }
    HorizontalDivider(color = look3.line)
}

@Composable
internal fun ReviewPage(
    draft: PlanDraft, stops: String, isSaving: Boolean, onBack: () -> Unit, onGoTo: (Question) -> Unit, onSave: () -> Unit
) = Look3Page(
    status = topColor(RocketScene.REVIEW),
    foot = { Foot { MainButton("Finish setup", onClick = { if (!isSaving) onSave() }) } }
) {
    StepTop(RocketScene.REVIEW, "Check your plan", draft.planName, onBack)
    Heading("If an alert says")
    InBubble(onEdit = { onGoTo(Question.IF) }) { Text(joined(draft.words, "or")) }
    Heading("Unless it also says")
    InBubble(onEdit = { onGoTo(Question.UNLESS) }) { Text(stops) }
    Heading("Then text ${peopleText(draft)}")
    OutBubble(draft.message.trim(), onEdit = { onGoTo(Question.MESSAGE) })
    Heading("Otherwise")
    Text("Nothing is sent.", Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp), color = look3.ink, style = type(17))
}
