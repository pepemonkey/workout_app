package dev.workout.wear.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.material.CompactButton
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text

/**
 * One −/+ field: a label with the value between the two buttons. [value] arrives already formatted —
 * the watch only ever shows the number the ViewModel holds and steps on the phone.
 */
@Composable
fun StepperRow(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = label, style = MaterialTheme.typography.caption2)
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StepButton(glyph = "−", description = "Decrease $label", onClick = onMinus)
            Text(
                text = value,
                style = MaterialTheme.typography.body1,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            StepButton(glyph = "+", description = "Increase $label", onClick = onPlus)
        }
    }
}

@Composable
private fun StepButton(glyph: String, description: String, onClick: () -> Unit) {
    CompactButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Text(text = glyph, style = MaterialTheme.typography.title3)
    }
}
