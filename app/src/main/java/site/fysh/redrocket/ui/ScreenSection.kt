package site.fysh.redrocket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

/** A titled part of the screen, set apart by a thin line above it. */
@Composable
fun ScreenSection(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    TitledColumn(title, MaterialTheme.typography.titleLarge, modifier, content)
}

/** A smaller part inside a [ScreenSection], without a line. */
@Composable
fun SubSection(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    TitledColumn(title, MaterialTheme.typography.titleMedium, modifier, content)

@Composable
private fun TitledColumn(title: String, style: TextStyle, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = style, modifier = Modifier.semantics { heading() })
        content()
    }
}
