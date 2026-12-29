package site.fysh.redrocket.ui.look3

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import site.fysh.redrocket.model.Scenario
import site.fysh.redrocket.ui.MainUiState
import site.fysh.redrocket.ui.Notice
import site.fysh.redrocket.ui.SliderLook
import site.fysh.redrocket.ui.SwipeToConfirm
import site.fysh.redrocket.ui.currentReach

/** Who a send by hand would text, and the slider that starts it. [canText] is false while the phone can send no text. */
@Composable
internal fun LaunchFoot(uiState: MainUiState, plans: List<Scenario>, canText: Boolean, onSend: () -> Unit) {
    val reach = remember(uiState.scenarios, uiState.currentScenario) { currentReach(uiState) }
    Foot(line = true) {
        uiState.errorMessage?.let {
            Box(Modifier.padding(bottom = 8.dp)) { Notice(planWords(it), look3.track, look3.trackInk) }
        }
        Text(
            launchLine(reach.people, plans, canText), Modifier.fillMaxWidth().padding(bottom = 8.dp),
            color = look3.ink, style = type(16), textAlign = TextAlign.Center
        )
        SwipeToConfirm(
            text = "Slide to send now",
            onConfirm = onSend,
            modifier = Modifier.fillMaxWidth(),
            enabled = reach.people > 0,
            look = SliderLook(look3.track, look3.trackInk, SLIDER_RED, 76.dp, type(18, 700)) { SliderRocket(Modifier.size(52.dp)) }
        )
    }
}
