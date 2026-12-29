package site.fysh.redrocket.ui.look3

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay

private const val TOAST_MS = 4000L
private val WELCOME_ROOM = PaddingValues(horizontal = 28.dp, vertical = 36.dp)
private val STEP_ROOM = PaddingValues(start = 20.dp, end = 20.dp, bottom = 58.dp)

/**
 * One page: [status] colours the strip behind the clock, [bar], [foot] and [nav] stay put, [content] scrolls.
 * With [scroll] null the content scrolls itself, for a long list.
 */
@Composable
fun Look3Page(
    status: Color = look3.page, bar: @Composable () -> Unit = {}, foot: @Composable () -> Unit = {},
    nav: (@Composable () -> Unit)? = null, toast: ToastState? = null, scroll: ScrollState? = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit
) {
    val c = look3
    StatusIcons(status)
    CompositionLocalProvider(LocalContentColor provides c.ink, LocalTextStyle provides type(16)) {
        Column(
            Modifier.fillMaxSize().background(c.page)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).imePadding()
        ) {
            Spacer(Modifier.fillMaxWidth().background(status).windowInsetsTopHeight(WindowInsets.statusBars))
            bar()
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.fillMaxSize().then(if (scroll != null) Modifier.verticalScroll(scroll) else Modifier), content = content)
                if (toast != null) InfoToast(toast, Modifier.align(Alignment.BottomCenter))
            }
            Column(if (nav == null) Modifier.navigationBarsPadding() else Modifier) {
                foot()
                nav?.invoke()
            }
        }
    }
}

/** Dark clock and icons on a light strip, white ones on a dark strip. */
@Composable
private fun StatusIcons(behind: Color) {
    val view = LocalView.current
    val page = look3.page
    LaunchedEffect(view, behind, page) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = behind.luminance() > .5f
    }
}

/** The room around a foot button or the slider. */
@Composable
fun Foot(line: Boolean = false, content: @Composable ColumnScope.() -> Unit) = Column {
    if (line) HorizontalDivider(color = look3.line)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp), content = content)
}

/** The colour of a red top, also for [Look3Page]'s status strip. */
@Composable
fun topColor(scene: RocketScene): Color = if (scene == RocketScene.GROUNDED) look3.off else look3.red

/** The red area with the rocket behind [content]. It grows with large text, and the words stay above the clouds. */
@Composable
fun TopArt(
    scene: RocketScene, modifier: Modifier = Modifier, minHeight: Dp = scene.height.dp,
    room: PaddingValues = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 40.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val ink = if (scene == RocketScene.GROUNDED) look3.offInk else Color.White
    Box(modifier.fillMaxWidth().background(topColor(scene)), propagateMinConstraints = true) {
        RocketArt(scene, Modifier.matchParentSize())
        CompositionLocalProvider(LocalContentColor provides ink, LocalTextStyle provides type(16)) {
            Column(
                (if (scene == RocketScene.WELCOME) Modifier else Modifier.heightIn(min = minHeight)).padding(if (scene == RocketScene.WELCOME) WELCOME_ROOM else room),
                content = content
            )
        }
    }
}

@Composable
fun TopTitle(text: String, size: Int = 34, maxWidth: Dp = 220.dp) = Text(
    text, Modifier.widthIn(max = maxWidth).semantics { heading() },
    style = type(size, 900, 1.05f, -.02f).copy(lineBreak = LineBreak.Heading)
)

/** The top of a question or the dashboard: back arrow, "Step 1 of 4", title. */
@Composable
fun StepTop(scene: RocketScene, step: String, title: String, onBack: () -> Unit) = TopArt(scene, minHeight = 150.dp, room = STEP_ROOM) {
    TapIcon(Look3Icons.Back, "Back", onBack, Modifier.offset(x = (-12).dp))
    Text(step, style = type(16, 600))
    TopTitle(title, 30, 250.dp)
}

/** [end] holds a TapIcon or LinkButton. Without [onBack] the title starts at the page edge. */
@Composable
fun PlainBar(title: String, onBack: (() -> Unit)? = null, end: @Composable () -> Unit = {}) = Column {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = if (onBack == null) 20.dp else 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) TapIcon(Look3Icons.Back, "Back", onBack)
        Text(title, Modifier.weight(1f).semantics { heading() }, color = look3.ink, style = type(26, 900, spacing = -.01f))
        end()
    }
    HorizontalDivider(color = look3.line)
}

enum class Tab(val label: String, val icon: ImageVector) {
    PEOPLE("People", Look3Icons.People), MESSAGES("Messages", Look3Icons.Message), SETTINGS("Settings", Look3Icons.Tune)
}

@Composable
fun NavBar(chosen: Tab, onChoose: (Tab) -> Unit) = Column(Modifier.background(look3.page).navigationBarsPadding()) {
    HorizontalDivider(color = look3.line)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 71.dp).selectableGroup()) {
        Tab.entries.forEach { tab ->
            val on = tab == chosen
            val color = if (on) look3.navOn else look3.soft
            Column(
                Modifier.weight(1f).fillMaxHeight().selectable(on, role = Role.Tab) { onChoose(tab) },
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(tab.icon, null, Modifier.size(24.dp), tint = color)
                Text(tab.label, color = color, style = type(14, if (on) 700 else 400), textAlign = TextAlign.Center)
            }
        }
    }
}

@Stable
class ToastState {
    internal var text by mutableStateOf("")
    internal var shown by mutableIntStateOf(0)
    internal var up by mutableStateOf(false)

    fun show(message: String) {
        text = message
        shown++
        up = true
    }
}

@Composable
fun rememberToast(): ToastState = remember { ToastState() }

/** [Look3Page] places it above the foot. */
@Composable
fun InfoToast(state: ToastState, modifier: Modifier = Modifier) {
    val access = LocalAccessibilityManager.current
    LaunchedEffect(state.shown, state.up) {
        if (!state.up) return@LaunchedEffect
        delay(access?.calculateRecommendedTimeoutMillis(TOAST_MS, containsText = true) ?: TOAST_MS)
        state.up = false
    }
    AnimatedVisibility(state.up, modifier, enter = fadeIn(), exit = fadeOut()) {
        Text(
            state.text,
            Modifier.fillMaxWidth().padding(16.dp).background(look3.ink, RoundedCornerShape(8.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = look3.page, style = type(16)
        )
    }
}
