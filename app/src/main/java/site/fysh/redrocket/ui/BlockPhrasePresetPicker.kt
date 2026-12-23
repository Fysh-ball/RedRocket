package site.fysh.redrocket.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Bottom sheet of ready-made phrases to ignore, for the user's region. Tapping one adds or removes it.
 *
 * @param regionCode      Effective ISO 3166-1 alpha-2 code (already resolved by caller).
 * @param currentPhrases  Phrase strings already in the user's block list.
 */
@Composable
fun BlockPhrasePresetPicker(
    regionCode: String,
    currentPhrases: List<String>,
    onAddPhrase: (String) -> Unit,
    onRemovePhrase: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val region = remember(regionCode) { regionPresetFor(regionCode) }
    val missing = region.phrases.filter { it !in currentPhrases }

    ListSheet(
        title = "Phrases to ignore",
        onDismiss = onDismiss,
        header = {
            OutlinedButton(
                onClick = {
                    if (missing.isNotEmpty()) missing.forEach(onAddPhrase) else region.phrases.forEach(onRemovePhrase)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(if (missing.isNotEmpty()) "Add all ${missing.size}" else "Remove all ${region.phrases.size}")
            }
        }
    ) {
        items(region.phrases) { phrase ->
            val added = phrase in currentPhrases
            ToggleRow(phrase, checked = added, onToggle = { if (added) onRemovePhrase(phrase) else onAddPhrase(phrase) })
        }
    }
}
