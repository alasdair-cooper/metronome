package alasdaircooper.metronome

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

@Composable
internal fun TempoEditor(bpm: UInt, tempoRange: UIntRange, onTempo: (UInt) -> Unit, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    var editing by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf(TextFieldValue()) }
    val invalid = editing && input.validTempo(tempoRange) == null
    val maxDigits = tempoRange.last.toString().length
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(modifier) {
        val style = MaterialTheme.typography.bodyLarge.copy(
            fontSize = 112.sp, lineHeight = 124.sp, letterSpacing = 0.sp,
            fontFeatureSettings = "tnum", textAlign = TextAlign.Center,
        )
        val availableWidth = with(LocalDensity.current) { maxWidth.toPx() }
        val tempoWidth = rememberTextMeasurer().measure("8".repeat(maxDigits), style, maxLines = 1).size.width
        val scale = (availableWidth / tempoWidth).coerceIn(0.01f, 1f)
        BasicTextField(
            value = if (editing) input else TextFieldValue(bpm.toString()),
            onValueChange = { value ->
                if (editing && value.text.length <= maxDigits && value.text.all(Char::isDigit)) input = value
            },
            modifier = Modifier.fillMaxWidth().testTag("tempo")
                .onFocusChanged { state ->
                    if (state.isFocused && !editing) {
                        val current = bpm.toString()
                        input = TextFieldValue(current, selection = TextRange(0, current.length))
                        editing = true
                    } else if (!state.isFocused && editing) {
                        editing = false
                        input.validTempo(tempoRange)?.let { if (it != bpm) onTempo(it) }
                    }
                }
                .semantics {
                    contentDescription = "Tempo in BPM"
                    if (invalid) error("Enter a tempo from ${tempoRange.first} to ${tempoRange.last} BPM")
                },
            textStyle = style.copy(
                fontSize = style.fontSize * scale,
                lineHeight = style.lineHeight * scale,
                color = if (invalid) colors.error else colors.onBackground,
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (!invalid) focus.clearFocus() }),
            cursorBrush = SolidColor(colors.primary),
        )
    }
}

private fun TextFieldValue.validTempo(tempoRange: UIntRange) = text.toUIntOrNull()?.takeIf { it in tempoRange }
