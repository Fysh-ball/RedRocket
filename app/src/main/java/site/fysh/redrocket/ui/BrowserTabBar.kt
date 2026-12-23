package site.fysh.redrocket.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp

/** Browser-style tab bar with rounded pill tabs, plus a settings button on the right. */
@Composable
fun BrowserTabBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    hasUnreadResponses: Boolean,
    onSettingsClick: () -> Unit,
    onTabBarPositioned: ((LayoutCoordinates) -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    // Both names need the same room once the text is enlarged, and may wrap
    val largeText = LocalDensity.current.fontScale > 1.3f
    Surface(
        color = scheme.surfaceVariant,
        modifier = if (onTabBarPositioned != null)
            Modifier.onGloballyPositioned { onTabBarPositioned(it) }
        else Modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .heightIn(min = 64.dp)
                .height(IntrinsicSize.Min)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("Alert System", "Dashboard").forEachIndexed { index, label ->
                val isSelected = selectedTab == index
                val showDot = index == 1 && hasUnreadResponses
                val tabWeight by animateFloatAsState(when { largeText -> 1f; isSelected -> 1.4f; else -> 0.95f }, label = "tabWeight$index")
                val tabBackground by animateColorAsState(
                    if (isSelected) scheme.primary.copy(alpha = 0.15f) else scheme.primary.copy(alpha = 0f),
                    label = "tabBackground$index"
                )
                val tabTextColor by animateColorAsState(
                    if (isSelected) scheme.onSurface else scheme.onSurfaceVariant,
                    label = "tabTextColor$index"
                )

                Row(
                    modifier = Modifier
                        .weight(tabWeight)
                        .fillMaxHeight()
                        .clip(MaterialTheme.shapes.medium)
                        .background(tabBackground)
                        .selectable(selected = isSelected, role = Role.Tab) { onTabSelected(index) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = label,
                        style = if (largeText) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                        color = tabTextColor,
                        textAlign = TextAlign.Center,
                        maxLines = if (largeText) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (showDot) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                                .semantics { contentDescription = "New replies" }
                        )
                    }
                }
            }

            IconButton(onClick = onSettingsClick, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = scheme.onSurfaceVariant)
            }
        }
    }
}
