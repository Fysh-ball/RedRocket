package site.fysh.redrocket.ui.look3

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import site.fysh.redrocket.ui.theme.Typography

@Immutable
data class Look3Colors(
    val page: Color, val ink: Color, val soft: Color, val line: Color, val red: Color,
    val grey: Color, val chip: Color, val redText: Color, val navOn: Color,
    val on: Color, val onInk: Color, val track: Color, val trackInk: Color,
    val off: Color, val offInk: Color, val urgent: Color, val urgentInk: Color,
    val safe: Color, val want: Color, val rocket: Color, val rocketLine: Color,
    val down: Color, val downLine: Color, val raise: Color, val shade: Color, val fix: Color
)

/** The "Turn on access" button is light in both modes, so its text is dark in both. */
val FIX_INK = Color(0xFF2A1214)
val SLIDER_RED = Color(0xFFD0141B)

private val LIGHT = Look3Colors(
    page = Color.White, ink = Color(0xFF2A1214), soft = Color(0xFF6B5053), line = Color(0xFFEADFDF), red = Color(0xFFD0141B),
    grey = Color(0xFFF3EAEA), chip = Color.White, redText = Color(0xFFB01017), navOn = Color(0xFFD0141B),
    on = Color(0xFFD0141B), onInk = Color.White, track = Color(0xFFF8D5D5), trackInk = Color(0xFF5C0A0E),
    off = Color(0xFF2A1214), offInk = Color.White, urgent = Color(0xFF2A1214), urgentInk = Color.White,
    safe = Color(0xFF0B5F33), want = Color(0xFF0A4FA8), rocket = Color(0xFF7A2020), rocketLine = Color(0xFF2A0A0C),
    down = Color(0xFF8D5A5A), downLine = Color(0xFFE9C9C9), raise = Color.White, shade = Color(20, 4, 6, 184), fix = Color(0xFFFFD23E)
)

private val DARK = Look3Colors(
    page = Color(0xFF170D0E), ink = Color(0xFFF7EAEA), soft = Color(0xFFC9ADAF), line = Color(0xFF3D2729), red = Color(0xFFA5161C),
    grey = Color(0xFF2E1C1E), chip = Color(0xFF46302F), redText = Color(0xFFFF9A94), navOn = Color(0xFFFF9A94),
    on = Color(0xFFFF9A94), onInk = Color(0xFF2A0A0C), track = Color(0xFF4A1519), trackInk = Color(0xFFFFDCDA),
    off = Color(0xFFFFD23E), offInk = Color(0xFF2A1214), urgent = Color(0xFFFFD23E), urgentInk = Color(0xFF2A1214),
    safe = Color(0xFF7FDBA6), want = Color(0xFF9CC4FF), rocket = Color(0xFFF7EAEA), rocketLine = Color(0xFF2A0A0C),
    down = Color(0xFFF7EAEA), downLine = Color(0xFF2A0A0C), raise = Color(0xFF46302F), shade = Color(0, 0, 0, 184), fix = Color(0xFFF7EAEA)
)

private val LocalLook3 = staticCompositionLocalOf { LIGHT }

val look3: Look3Colors
    @Composable get() = LocalLook3.current

@Composable
fun Look3Theme(dark: Boolean, content: @Composable () -> Unit) {
    val c = if (dark) DARK else LIGHT
    val base = if (dark) darkColorScheme() else lightColorScheme()
    // The dialogs shared with Classic read the Material colours
    val scheme = base.copy(
        primary = c.on, onPrimary = c.onInk, primaryContainer = c.track, onPrimaryContainer = c.trackInk,
        secondary = c.redText, onSecondary = c.page, secondaryContainer = c.track, onSecondaryContainer = c.trackInk,
        tertiary = c.want, onTertiary = c.page,
        background = c.page, onBackground = c.ink, surface = c.page, onSurface = c.ink,
        surfaceVariant = c.grey, onSurfaceVariant = c.soft,
        surfaceContainerLowest = c.page, surfaceContainerLow = c.page, surfaceContainer = c.grey,
        surfaceContainerHigh = if (dark) c.grey else c.page, surfaceContainerHighest = c.grey,
        outline = c.soft, outlineVariant = c.line,
        error = c.redText, onError = c.page, errorContainer = c.track, onErrorContainer = c.trackInk,
        inverseSurface = c.ink, inverseOnSurface = c.page, inversePrimary = if (dark) LIGHT.redText else DARK.redText
    )
    CompositionLocalProvider(LocalLook3 provides c) {
        MaterialTheme(colorScheme = scheme, typography = Typography, content = content)
    }
}
