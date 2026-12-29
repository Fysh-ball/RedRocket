package site.fysh.redrocket.ui.look3

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.ui.DISCLAIMER
import site.fysh.redrocket.ui.INFO
import site.fysh.redrocket.ui.InfoDialog
import site.fysh.redrocket.ui.rememberAccess

/** From the rocket's tip to the bottom of the welcome art, as a share of its width. */
private const val ROCKET_ROOM = 306f / 390f

private const val ACCESS_HINT = "Allow the first two to continue"

private val STEPS = listOf(
    "If" to "an alert says these words",
    "Unless" to "it also says this",
    "Then" to "text these people",
    "With" to "this message"
)

/** The only page until its button is tapped. It catches no Back, so Back leaves the app. */
@Composable
fun AgreePage(onAgree: () -> Unit) = Look3Page(foot = { Foot { MainButton("I agree", onAgree) } }) {
    Text(DISCLAIMER, Modifier.padding(horizontal = 20.dp, vertical = 24.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomePage(onNext: () -> Unit) {
    var openInfo by rememberSaveable { mutableStateOf<String?>(null) }
    Look3Page(
        status = topColor(RocketScene.WELCOME),
        scroll = null,
        foot = {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                INFO.keys.forEach { title -> LinkButton(title, { openInfo = title }, pad = 12.dp) }
            }
            Foot { MainButton("Next", onNext) }
        }
    ) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val rocketRoom = maxWidth * ROCKET_ROOM
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TopArt(RocketScene.WELCOME, Modifier.heightIn(min = this@BoxWithConstraints.maxHeight)) {
                    BigTitle("Red Rocket", 52)
                    Text("Texts your people when an emergency alert arrives.", Modifier.padding(top = 12.dp), style = type(20))
                    // Large text or a short screen makes the page scroll instead of running into the rocket
                    Spacer(Modifier.height((rocketRoom - 36.dp).coerceAtLeast(0.dp)))
                }
            }
        }
    }
    openInfo?.let { title -> InfoDialog(title) { openInfo = null } }
}

@Composable
fun AccessPage(onBack: () -> Unit, onNext: () -> Unit) {
    val access = rememberAccess()
    val toast = rememberToast()
    Look3Page(
        bar = { PlainBar("Allow access", onBack) },
        toast = toast,
        foot = {
            if (!access.canProceed) {
                Text(
                    ACCESS_HINT, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp),
                    color = look3.soft, textAlign = TextAlign.Center
                )
            }
            Foot { MainButton("Next", { if (access.canProceed) onNext() else toast.show("$ACCESS_HINT.") }) }
        }
    ) {
        Text(
            "So texts can go out without you.", Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
            color = look3.soft
        )
        access.items.forEach { item ->
            ListRow(item.title, small = item.reason) {
                if (item.isGranted) Allowed() else AllowButton(item.title, item.onAllow)
            }
        }
    }
}

@Composable
fun ReadyPage(onMakePlan: () -> Unit, onSkip: () -> Unit) = Look3Page(
    foot = {
        Foot { MainButton("Make a plan", onMakePlan) }
        QuietButton("Skip", onSkip)
    }
) {
    Column(Modifier.padding(start = 28.dp, end = 28.dp, top = 72.dp, bottom = 36.dp)) {
        BigTitle("Make your plan", 40)
        Text("Four short questions. Your answers are the plan.", Modifier.padding(top = 12.dp, bottom = 32.dp), style = type(20))
        val first = SpanStyle(color = look3.redText, fontWeight = FontWeight.Black)
        STEPS.forEach { (word, rest) ->
            HorizontalDivider(color = look3.line)
            Text(
                buildAnnotatedString {
                    withStyle(first) { append(word) }
                    append(" $rest")
                },
                Modifier.padding(vertical = 14.dp), style = type(20)
            )
        }
    }
}

@Composable
private fun BigTitle(text: String, size: Int) = Text(
    text, Modifier.semantics { heading() },
    style = type(size, 900, 1f, -.03f).copy(lineBreak = LineBreak.Heading)
)

@Composable
private fun Allowed() = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(Look3Icons.Check, null, Modifier.size(20.dp), tint = look3.safe)
    Text("Allowed", color = look3.safe, style = type(16, 700))
}

@Composable
private fun AllowButton(title: String, onClick: () -> Unit) = Box(
    Modifier.clip(RoundedCornerShape(24.dp)).background(look3.red)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = "Allow: $title" }
        .heightIn(min = 48.dp).padding(horizontal = 20.dp),
    contentAlignment = Alignment.Center
) { Text("Allow", color = Color.White, style = type(16, 700)) }
