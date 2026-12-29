package site.fysh.redrocket.ui.look3

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp

private val EDGE = 20.dp
private const val TURN_MS = 150

/** Text of the sample: [size] in sp, CSS weight, line height as a multiple, spacing in em. */
fun type(size: Int, weight: Int = 400, line: Float = 1.4f, spacing: Float = 0f) = TextStyle(
    fontSize = size.sp, fontWeight = FontWeight(weight), lineHeight = (size * line).sp, letterSpacing = spacing.em,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.padding(start = EDGE, end = EDGE, top = 18.dp, bottom = 4.dp).semantics { heading() },
    color = look3.ink, style = type(19, 800)
)

@Composable
fun Note(text: String, modifier: Modifier = Modifier, end: Boolean = false) = Text(
    text, modifier.fillMaxWidth().padding(horizontal = EDGE),
    color = look3.soft, style = type(14), textAlign = if (end) TextAlign.End else TextAlign.Start
)

/** An icon alone, on a 48 dp touch area. */
@Composable
fun TapIcon(
    icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    size: Dp = 24.dp, enabled: Boolean = true
) = Box(
    modifier.size(48.dp).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center
) {
    Icon(icon, label, Modifier.size(size), tint = LocalContentColor.current.copy(alpha = if (enabled) 1f else .38f))
}

@Composable
fun ListRow(
    title: String, modifier: Modifier = Modifier, small: String? = null, onClick: (() -> Unit)? = null,
    dense: Boolean = false, trailing: @Composable () -> Unit = {}
) {
    val c = look3
    Row(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .drawBehind { drawRect(c.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }
            .heightIn(min = if (dense) 48.dp else 56.dp)
            .padding(horizontal = EDGE, vertical = if (dense) 4.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.ink, style = type(17, 600))
            if (small != null) Text(small, color = c.soft, style = type(14))
        }
        // A long value wraps instead of pushing the title out
        Row(
            Modifier.layout { child, room ->
                val placed = child.measure(room.copy(maxWidth = (room.maxWidth * .62f).toInt()))
                layout(placed.width, placed.height) { placed.place(0, 0) }
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            CompositionLocalProvider(LocalContentColor provides c.ink) { trailing() }
        }
    }
}

/** The grey value at the end of a row; [icon] is usually Look3Icons.Expand, null for none. */
@Composable
fun ValueText(text: String, icon: ImageVector? = null) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f, fill = false), color = look3.soft, style = type(16), textAlign = TextAlign.End)
    if (icon != null) Icon(icon, null, Modifier.padding(start = 4.dp).size(24.dp), tint = look3.soft)
}

@Composable
fun Chevron() = Icon(Look3Icons.Chevron, null, Modifier.size(24.dp), tint = look3.ink)

/** Only the drawing: [SwitchRow] carries the tap and the role. */
@Composable
fun Look3Switch(checked: Boolean, modifier: Modifier = Modifier) {
    val c = look3
    val at by animateFloatAsState(if (checked) 1f else 0f, tween(TURN_MS), label = "switch")
    Canvas(modifier.size(52.dp, 32.dp)) {
        if (checked) {
            drawRoundRect(c.on, cornerRadius = CornerRadius(16.dp.toPx()))
        } else {
            val line = 2.dp.toPx()
            drawRoundRect(
                c.soft, Offset(line / 2, line / 2), Size(size.width - line, size.height - line),
                CornerRadius(15.dp.toPx()), Stroke(line)
            )
        }
        drawCircle(if (checked) c.onInk else c.soft, lerp(8.dp, 11.2.dp, at).toPx(), Offset(lerp(16.dp, 34.dp, at).toPx(), 16.dp.toPx()))
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, small: String? = null, onChange: (Boolean) -> Unit) =
    ListRow(title, Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange), small) { Look3Switch(checked) }

@Composable
fun RoundCheck(checked: Boolean) = Box(
    Modifier.size(28.dp).then(
        if (checked) Modifier.background(look3.on, CircleShape) else Modifier.border(2.dp, look3.soft, CircleShape)
    ),
    contentAlignment = Alignment.Center
) {
    if (checked) Icon(Look3Icons.Check, null, Modifier.size(20.dp), tint = look3.onInk)
}

@Composable
fun CheckRow(title: String, checked: Boolean, small: String? = null, onChange: (Boolean) -> Unit) =
    ListRow(title, Modifier.toggleable(checked, role = Role.Checkbox, onValueChange = onChange), small) { RoundCheck(checked) }

/** A null [onLess] or [onMore] means the end of the range: that button is off. */
@Composable
fun Stepper(value: String, lessLabel: String, moreLabel: String, onLess: (() -> Unit)?, onMore: (() -> Unit)?) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        TapIcon(Look3Icons.Minus, lessLabel, onLess ?: {}, enabled = onLess != null)
        Text(
            value, Modifier.widthIn(min = 44.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = look3.ink, style = type(16, 700), textAlign = TextAlign.Center
        )
        TapIcon(Look3Icons.Plus, moreLabel, onMore ?: {}, enabled = onMore != null)
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipFlow(modifier: Modifier = Modifier.padding(horizontal = EDGE, vertical = 4.dp), content: @Composable () -> Unit) =
    FlowRow(modifier, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { content() }

/** Inside an [InBubble] pass look3.chip as [color]. A [problem] stands under the text. */
@Composable
fun Chip(text: String, color: Color = look3.grey, problem: String? = null, onRemove: () -> Unit) = Row(
    Modifier.background(color, RoundedCornerShape(24.dp)).padding(start = 14.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f, fill = false).padding(vertical = 6.dp)) {
        Text(text, color = look3.ink, style = type(16, 600))
        if (problem != null) Text(problem, color = look3.redText, style = type(14, 600))
    }
    CompositionLocalProvider(LocalContentColor provides look3.ink) {
        TapIcon(Look3Icons.Close, "Remove $text", onRemove, size = 20.dp)
    }
}

/** One of a set, or with [many] any number of them, each with a check mark when chosen. */
@Composable
fun PickChip(text: String, selected: Boolean, many: Boolean = false, onClick: () -> Unit) {
    val ink = if (selected) Color.White else look3.ink
    val shape = RoundedCornerShape(24.dp)
    val marked = many && selected
    Row(
        Modifier.clip(shape).background(if (selected) look3.red else look3.grey)
            .then(
                if (many) Modifier.toggleable(selected, role = Role.Checkbox) { onClick() }
                else Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
            )
            .heightIn(min = 48.dp).padding(start = if (marked) 12.dp else 18.dp, end = 18.dp, top = 7.dp, bottom = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        if (marked) Icon(Look3Icons.Check, null, Modifier.size(20.dp), tint = ink)
        Text(text, color = ink, style = type(17, 600))
    }
}

@Composable
private fun Bubble(
    fill: Color, ink: Color, size: Int, mine: Boolean, hug: Boolean, onEdit: (() -> Unit)?,
    modifier: Modifier, content: @Composable () -> Unit
) = Box(
    modifier.fillMaxWidth().padding(start = EDGE, end = EDGE, top = if (onEdit != null) 12.dp else 4.dp, bottom = 4.dp),
    contentAlignment = if (mine) Alignment.TopEnd else Alignment.TopStart
) {
    Box {
        Column(
            Modifier.then(if (hug) Modifier else Modifier.fillMaxWidth())
                .clip(RoundedCornerShape(20.dp, 20.dp, if (mine) 4.dp else 20.dp, if (mine) 20.dp else 4.dp))
                .background(fill)
                .then(
                    if (onEdit != null) Modifier.clickable(onClickLabel = "Edit", role = Role.Button, onClick = onEdit).heightIn(min = 48.dp)
                    else Modifier
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            CompositionLocalProvider(LocalContentColor provides ink, LocalTextStyle provides type(size)) { content() }
        }
        if (onEdit != null) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = (-14).dp, y = (-14).dp).size(28.dp)
                    .background(look3.page, CircleShape).border(1.dp, look3.line, CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(Look3Icons.Pencil, null, Modifier.size(16.dp), tint = look3.ink) }
        }
    }
}

/** An alert's side of the talk. [hug] makes it only as wide as its words, as on the Messages page. */
@Composable
fun InBubble(
    modifier: Modifier = Modifier, hug: Boolean = false, onEdit: (() -> Unit)? = null, content: @Composable () -> Unit
) = Bubble(look3.grey, look3.ink, if (onEdit != null) 17 else 16, mine = false, hug, onEdit, modifier, content)

@Composable
fun OutBubble(text: String, modifier: Modifier = Modifier, hug: Boolean = false, onEdit: (() -> Unit)? = null) =
    Bubble(look3.red, Color.White, 17, mine = true, hug, onEdit, modifier) { Text(text) }

/** [outlined] draws only the edge, in [fill]; then pass the text colour as [ink]. */
@Composable
fun MainButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    fill: Color = look3.red, ink: Color = Color.White, outlined: Boolean = false
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier.fillMaxWidth().clip(shape)
            .then(if (outlined) Modifier.border(2.dp, fill, shape) else Modifier.background(fill))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = ink, style = type(18, 800), textAlign = TextAlign.Center) }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier.fillMaxWidth().padding(bottom = 12.dp).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp),
    contentAlignment = Alignment.Center
) { Text(text, color = look3.redText, style = type(16, 700), textAlign = TextAlign.Center) }

/** Red words to tap: "Add people", "More kinds", "Clear past alerts". */
@Composable
fun LinkButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
    endIcon: ImageVector? = null, color: Color = look3.redText, pad: Dp = EDGE
) = Row(
    modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = pad),
    horizontalArrangement = Arrangement.spacedBy(if (icon != null) 8.dp else 4.dp), verticalAlignment = Alignment.CenterVertically
) {
    if (icon != null) Icon(icon, null, Modifier.size(24.dp), tint = color)
    Text(text, Modifier.weight(1f, fill = false), color = color, style = type(16, 700))
    if (endIcon != null) Icon(endIcon, null, Modifier.size(24.dp), tint = color)
}

@Composable
fun AddField(label: String, modifier: Modifier = Modifier, placeholder: String = "Type your own", onAdd: (String) -> Unit) {
    val c = look3
    var text by rememberSaveable { mutableStateOf("") }
    val add = {
        if (text.isNotBlank()) {
            onAdd(text.trim())
            text = ""
        }
    }
    Row(
        modifier.fillMaxWidth().padding(start = EDGE, end = EDGE, top = 10.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            text, { text = it }, Modifier.weight(1f).semantics { contentDescription = label },
            textStyle = type(16).copy(color = c.ink), singleLine = true, cursorBrush = SolidColor(c.ink),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { add() }
        ) { field ->
            Box(
                Modifier.border(2.dp, c.soft, RoundedCornerShape(24.dp)).heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (text.isEmpty()) Text(placeholder, color = c.soft, style = type(16))
                field()
            }
        }
        LinkButton("Add", add, Modifier.clip(RoundedCornerShape(24.dp)))
    }
}

/** The red box a message is written in, with its [label] above the text. */
@Composable
fun TextArea(label: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) = Column(
    modifier.fillMaxWidth().padding(start = EDGE, end = EDGE, top = 16.dp, bottom = 4.dp)
        .background(look3.red, RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp))
        .padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
) {
    Text(label, Modifier.padding(horizontal = 8.dp), color = Color.White, style = type(14, 600))
    CompositionLocalProvider(LocalTextSelectionColors provides TextSelectionColors(Color.White, Color.White.copy(alpha = .35f))) {
        BasicTextField(
            value, onChange, Modifier.fillMaxWidth().padding(top = 6.dp).semantics { contentDescription = label },
            textStyle = type(17).copy(color = Color.White), cursorBrush = SolidColor(Color.White)
        ) { field ->
            Box(Modifier.border(2.dp, Color.White, RoundedCornerShape(12.dp)).heightIn(min = 119.dp).padding(10.dp)) { field() }
        }
    }
}

@Composable
fun Expander(title: String, small: String? = null, startOpen: Boolean = false, content: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(startOpen) }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(TURN_MS), label = "arrow")
    Column {
        ListRow(
            title,
            Modifier.semantics {
                if (open) collapse { open = false; true } else expand { open = true; true }
            },
            small, onClick = { open = !open }
        ) { Icon(Look3Icons.Expand, null, Modifier.size(24.dp).rotate(turn), tint = look3.ink) }
        if (open) content()
    }
}

/** The plain answer inside an [Expander]. */
@Composable
fun ExpanderText(text: String) = Text(
    text, Modifier.padding(start = EDGE, end = EDGE, top = 8.dp, bottom = 16.dp), color = look3.soft, style = type(16)
)
