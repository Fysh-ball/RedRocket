package site.fysh.redrocket.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** How the slider looks where it does not use the Material colours. */
class SliderLook(val track: Color, val text: Color, val thumb: Color, val thumbWidth: Dp, val words: TextStyle, val rocket: @Composable () -> Unit)

/**
 * The launch control: drag the rocket across to send.
 * A screen reader activates it with a double tap, because it cannot drag; the countdown that follows can be cancelled.
 */
@Composable
fun SwipeToConfirm(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    look: SliderLook? = null
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // Room for two lines of large text
    val trackHeight = if (density.fontScale > 1.3f) 88.dp else 64.dp
    val confirm by rememberUpdatedState(onConfirm)

    var trackWidthPx by remember { mutableIntStateOf(0) }
    val thumbWidth = look?.thumbWidth ?: trackHeight
    val fill = look?.thumb ?: scheme.error
    val thumbPx = with(density) { thumbWidth.toPx() }
    val maxOffset by rememberUpdatedState((trackWidthPx - thumbPx).coerceAtLeast(0f))
    val offsetX = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val thumbScale by animateFloatAsState(if (isDragging) 1.06f else 1f, label = "thumbScale")

    fun settle(launchAllowed: Boolean) {
        isDragging = false
        scope.launch {
            if (launchAllowed && maxOffset > 0f && offsetX.value >= maxOffset * 0.85f) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                confirm()
            }
            offsetX.animateTo(0f, spring(stiffness = 300f, dampingRatio = 0.75f))
        }
    }

    // Always left to right, so the drag and the drawing agree on phones set to a right-to-left language
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .height(trackHeight)
                .onSizeChanged { trackWidthPx = it.width }
                .clip(CircleShape)
                .background(if (enabled) look?.track ?: scheme.errorContainer.copy(alpha = 0.6f) else scheme.surfaceVariant.copy(alpha = 0.5f))
                .clearAndSetSemantics {
                    contentDescription = text
                    role = Role.Button
                    if (enabled) onClick(label = "send") { confirm(); true } else disabled()
                },
            contentAlignment = Alignment.CenterStart
        ) {
            if (enabled) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(with(density) { (offsetX.value + thumbPx).toDp() })
                        .graphicsLayer { alpha = if (maxOffset > 0f) (offsetX.value / maxOffset * 4f).coerceIn(0f, 1f) else 0f }
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(fill.copy(alpha = 0f), fill)))
                )
            }

            Text(
                text = text,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = thumbWidth + 4.dp, end = 20.dp)
                    .graphicsLayer { alpha = if (maxOffset > 0f) (1f - offsetX.value / maxOffset * 1.6f).coerceIn(0f, 1f) else 1f },
                textAlign = TextAlign.Center,
                maxLines = 2,
                style = look?.words ?: MaterialTheme.typography.titleMedium,
                color = if (enabled) look?.text ?: scheme.onErrorContainer else scheme.onSurfaceVariant
            )

            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .size(thumbWidth, trackHeight)
                    .pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragStart = { isDragging = true },
                            onDragEnd = { settle(launchAllowed = true) },
                            onDragCancel = { settle(launchAllowed = false) },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                scope.launch { offsetX.snapTo((offsetX.value + amount).coerceIn(0f, maxOffset)) }
                            }
                        )
                    }
                    .padding(5.dp)
                    .scale(thumbScale)
                    .clip(CircleShape)
                    .background(if (enabled) fill else scheme.outline),
                contentAlignment = Alignment.Center
            ) {
                if (enabled && look != null) look.rocket()
                else Icon(
                    imageVector = if (enabled) Icons.Default.RocketLaunch else Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp).rotate(if (enabled) 45f else 0f),
                    tint = if (enabled) scheme.onError else scheme.onSurfaceVariant
                )
            }
        }
    }
}
