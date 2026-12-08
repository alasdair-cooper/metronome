package alasdaircooper.metronome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Sans = FontFamily(Font(R.font.dm_sans))
private val Caslon = FontFamily(Font(R.font.libre_caslon_display))

@Composable
fun StudyTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) darkColorScheme(
        background = Color(0xFF20251F), surface = Color(0xFF20251F),
        onBackground = Color(0xFFE0E6D8), onSurface = Color(0xFFE0E6D8),
        primary = Color(0xFFBBCFA8), onPrimary = Color(0xFF20251F),
        secondaryContainer = Color(0xFF333E2E), onSecondaryContainer = Color(0xFFE0E6D8),
        onSurfaceVariant = Color(0xFFA7B39F), outline = Color(0xFF55634C),
        outlineVariant = Color(0xFF374131),
    ) else lightColorScheme(
        background = Color(0xFFF5F6EF), surface = Color(0xFFF5F6EF),
        onBackground = Color(0xFF303A2D), onSurface = Color(0xFF303A2D),
        primary = Color(0xFF52644A), onPrimary = Color(0xFFF5F6EF),
        secondaryContainer = Color(0xFFE4E9DC), onSecondaryContainer = Color(0xFF303A2D),
        onSurfaceVariant = Color(0xFF6B7564), outline = Color(0xFFC5CDBB),
        outlineVariant = Color(0xFFDCE1D3),
    )
    MaterialTheme(colorScheme = colors, typography = Typography(
        bodyLarge = MaterialTheme.typography.bodyLarge.copy(fontFamily = Sans),
        bodyMedium = MaterialTheme.typography.bodyMedium.copy(fontFamily = Sans),
        labelLarge = MaterialTheme.typography.labelLarge.copy(fontFamily = Sans),
    ), content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetronomeScreen(
    view: ViewModel,
    onAdjust: (Int) -> Unit,
    onToggle: () -> Unit,
    onTap: () -> Unit,
    onConfigure: (UInt, UInt, Boolean) -> Unit,
    onTempo: (UInt) -> Unit,
    error: String? = null,
    onDismissError: () -> Unit = {},
) {
    var showSettings by remember { mutableStateOf(false) }
    var showTempo by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        BoxWithConstraints(Modifier.safeDrawingPadding().fillMaxSize()) {
            val topSpace = (maxHeight * .12f).coerceIn(32.dp, 84.dp)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth().widthIn(max = 480.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Metronome", fontFamily = Sans, fontSize = 16.sp)
                    Text("cadence", fontFamily = Caslon, fontSize = 23.sp, color = colors.onSurfaceVariant)
                }
                Spacer(Modifier.height(topSpace))
                TempoMarking(view, onTempo)
                Row(
                    Modifier.widthIn(max = 400.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StepButton("−", "Decrease tempo", view.bpm > 20u) { onAdjust(-1) }
                    Text(
                        view.bpm.toString(),
                        modifier = Modifier.weight(1f).testTag("tempo")
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (view.playing) "Stop metronome" else "Start metronome",
                                onClick = onToggle,
                            )
                            .semantics {
                                contentDescription = "${view.bpm} beats per minute"
                                stateDescription = if (view.playing) "Playing" else "Stopped"
                                customActions = listOf(CustomAccessibilityAction("Enter tempo") {
                                    showTempo = true
                                    true
                                })
                            },
                        fontFamily = Sans, fontSize = if (view.bpm < 100u) 104.sp else 88.sp,
                        letterSpacing = (-5).sp, textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    StepButton("+", "Increase tempo", view.bpm < 300u) { onAdjust(1) }
                }
                Text("♩  beats per minute", fontFamily = Sans,
                    color = colors.onSurfaceVariant, fontSize = 12.sp)
                Spacer(Modifier.height(30.dp))
                Row(
                    Modifier.semantics {
                        contentDescription = if (view.playing) "Beat ${view.beat + 1u} of ${view.beats}"
                        else "${view.beats} beats per bar"
                    },
                    horizontalArrangement = Arrangement.spacedBy(if (view.beats > 6u) 10.dp else 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(view.beats.toInt()) { index ->
                        val active = view.playing && view.beat.toInt() == index
                        val downbeat = index == 0 && view.accent
                        Box(Modifier.size(if (active || downbeat) 11.dp else 8.dp)
                            .background(
                                if (active || (!view.playing && downbeat)) colors.primary
                                else colors.outline, CircleShape,
                            ))
                    }
                }
                Spacer(Modifier.height(24.dp))
                OutlinedButton(onClick = onTap, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Tap to set tempo", fontSize = 13.sp)
                }
                Text(
                    "Tap repeatedly in time with the beat",
                    modifier = Modifier.padding(top = 14.dp),
                    fontSize = 12.sp, color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(48.dp))
                Column(
                    Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HorizontalDivider(color = colors.outlineVariant)
                    Column(
                        Modifier.fillMaxWidth().testTag("configuration").clipToBounds()
                            .clickable(role = Role.Button, onClickLabel = "Edit rhythm") { showSettings = true }
                            .padding(top = 20.dp, bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(subdivisionSymbol(view.subdivision),
                            fontSize = 26.sp, color = colors.primary, fontFamily = FontFamily.Serif)
                        Text(
                            "${view.beats} ${if (view.beats == 1u) "beat" else "beats"} · " +
                                "${subdivisionName(view.subdivision)} · ${if (view.accent) "Accent on 1" else "No accent"}",
                            modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center,
                            color = colors.onSurfaceVariant, fontFamily = Sans, fontSize = 12.sp,
                        )
                    }
                }
                if (error != null) {
                    Text(error, Modifier.padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        color = colors.error, textAlign = TextAlign.Center)
                    TextButton(onClick = onDismissError) { Text("Dismiss") }
                }
            }
        }
    }
    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            RhythmSettings(view, onConfigure, onEditTempo = {
                showSettings = false
                showTempo = true
            }, onDone = { showSettings = false })
        }
    }
    if (showTempo) {
        var input by remember { mutableStateOf(view.bpm.toString()) }
        val tempo = input.toUIntOrNull()?.takeIf { it in 20u..300u }
        AlertDialog(
            onDismissRequest = { showTempo = false },
            title = { Text("Tempo") },
            text = {
                OutlinedTextField(input, onValueChange = { input = it.take(3) }, singleLine = true,
                    label = { Text("Beats per minute (20–300)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = tempo == null)
            },
            confirmButton = {
                TextButton(enabled = tempo != null, onClick = {
                    tempo?.let(onTempo)
                    showTempo = false
                }) { Text("Set tempo") }
            },
            dismissButton = { TextButton(onClick = { showTempo = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun TempoMarking(view: ViewModel, onTempo: (UInt) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(view.marking, fontFamily = Caslon, fontStyle = FontStyle.Italic, fontSize = 30.sp)
            Text("▾", Modifier.padding(start = 6.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            view.tempoPresets.forEach { preset ->
                DropdownMenuItem(
                    text = { Text("${preset.name} · ${preset.bpm} BPM") },
                    onClick = {
                        expanded = false
                        onTempo(preset.bpm)
                    },
                )
            }
        }
    }
}

@Composable
private fun StepButton(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.size(48.dp).semantics { contentDescription = label },
    ) { Text(symbol, fontSize = 25.sp) }
}

@Composable
private fun RhythmSettings(
    view: ViewModel,
    onConfigure: (UInt, UInt, Boolean) -> Unit,
    onEditTempo: () -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp).navigationBarsPadding()) {
        Text("Rhythm", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Beats per bar")
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = view.beats > 1u,
                    onClick = { onConfigure(view.beats - 1u, view.subdivision, view.accent) },
                    modifier = Modifier.semantics { contentDescription = "Fewer beats" }) { Text("−") }
                Text(view.beats.toString(), Modifier.padding(horizontal = 8.dp))
                IconButton(enabled = view.beats < 12u,
                    onClick = { onConfigure(view.beats + 1u, view.subdivision, view.accent) },
                    modifier = Modifier.semantics { contentDescription = "More beats" }) { Text("+") }
            }
        }
        Text("Subdivision", Modifier.padding(top = 16.dp))
        listOf(1u, 2u, 3u, 4u).forEach { subdivision ->
            Row(
                Modifier.fillMaxWidth().selectable(
                    selected = view.subdivision == subdivision, role = Role.RadioButton,
                ) {
                    onConfigure(view.beats, subdivision, view.accent)
                }, verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = view.subdivision == subdivision, onClick = null)
                Text(subdivisionName(subdivision), Modifier.padding(12.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Accent first beat")
            Switch(view.accent, onCheckedChange = { onConfigure(view.beats, view.subdivision, it) },
                modifier = Modifier.semantics { contentDescription = "Accent first beat" })
        }
        TextButton(onClick = onEditTempo) { Text("Enter tempo…") }
        FilledTonalButton(onClick = onDone, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            Text("Done")
        }
    }
}

@Composable
private fun subdivisionName(value: UInt) = stringResource(
    when (value) {
        1u -> R.string.subdivision_quarter
        2u -> R.string.subdivision_eighth
        3u -> R.string.subdivision_triplet
        else -> R.string.subdivision_sixteenth
    },
)

private fun subdivisionSymbol(value: UInt) = when (value) {
    1u -> "♩"
    2u -> "♫"
    3u -> "³♫"
    else -> "♬"
}
