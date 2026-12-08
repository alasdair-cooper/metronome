package alasdaircooper.metronome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.constrainHeight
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
    onTap: () -> Unit,
    onConfigure: (UInt, UInt, Boolean) -> Unit,
    onTempo: (UInt) -> Unit,
    error: String? = null,
    onDismissError: () -> Unit = {},
) {
    var showSettings by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val viewportInsets = centeredViewportInsets()

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        BoxWithConstraints(Modifier.windowInsetsPadding(viewportInsets).fillMaxSize()) {
            Layout(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .pointerInput(focus) { detectTapGestures { focus.clearFocus() } }
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                content = {
                    TempoMarking(view, onTempo)
                    Row(
                        Modifier.widthIn(max = 400.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StepButton("−", "Decrease tempo", view.bpm > 20u) {
                            focus.clearFocus()
                            onAdjust(-1)
                        }
                        TempoEditor(view.bpm, onTempo, Modifier.weight(1f))
                        StepButton("+", "Increase tempo", view.bpm < 300u) {
                            focus.clearFocus()
                            onAdjust(1)
                        }
                    }
                    MetronomeControls(
                        view = view,
                        onTap = {
                            focus.clearFocus()
                            onTap()
                        },
                        onOpenSettings = {
                            focus.clearFocus()
                            showSettings = true
                        },
                        error = error,
                        onDismissError = onDismissError,
                    )
                },
            ) { measurables, constraints ->
                val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
                val (marking, tempo, controls) = measurables.map { it.measure(childConstraints) }
                // Center against the viewport; let controls below it scroll on short screens.
                val tempoTop = maxOf(marking.height, (constraints.minHeight - tempo.height) / 2)
                val controlsTop = tempoTop + tempo.height
                val width = constraints.maxWidth
                layout(width, constraints.constrainHeight(controlsTop + controls.height)) {
                    marking.placeRelative((width - marking.width) / 2, tempoTop - marking.height)
                    tempo.placeRelative((width - tempo.width) / 2, tempoTop)
                    controls.placeRelative((width - controls.width) / 2, controlsTop)
                }
            }
        }
    }
    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            RhythmSettings(view, onConfigure, onDone = { showSettings = false })
        }
    }
}

@Composable
private fun centeredViewportInsets(): WindowInsets {
    val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // Balance the system insets so the usable viewport shares the display's center.
    val horizontal = maxOf(safeInsets.getLeft(density, direction), safeInsets.getRight(density, direction))
    val vertical = maxOf(safeInsets.getTop(density), safeInsets.getBottom(density))
    return WindowInsets(left = horizontal, top = vertical, right = horizontal, bottom = vertical)
        .union(WindowInsets.ime)
}

@Composable
private fun MetronomeControls(
    view: ViewModel,
    onTap: () -> Unit,
    onOpenSettings: () -> Unit,
    error: String?,
    onDismissError: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("♩  beats per minute", fontFamily = Sans,
            color = colors.onSurfaceVariant, fontSize = 12.sp)
        Spacer(Modifier.height(24.dp))
        Row(
            Modifier.semantics {
                contentDescription = if (view.playing) "Beat ${view.beat + 1u} of ${view.beats}"
                else "${view.beats} beats per bar"
            },
            horizontalArrangement = Arrangement.spacedBy(if (view.beats > 6u) 8.dp else 17.dp),
        ) {
            repeat(view.beats.toInt()) { index ->
                val active = view.playing && view.beat.toInt() == index
                val downbeat = index == 0 && view.accent
                Box(Modifier.size(11.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(if (active || downbeat) 11.dp else 8.dp)
                        .background(
                            if (active || (!view.playing && downbeat)) colors.primary
                            else colors.outline, CircleShape,
                        ))
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        OutlinedButton(onClick = onTap, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Tap to set tempo", fontSize = 13.sp)
        }
        Text(
            "Tap repeatedly in time with the beat",
            modifier = Modifier.padding(top = 6.dp), textAlign = TextAlign.Center,
            fontSize = 12.sp, color = colors.onSurfaceVariant,
        )
        Text(
            "Raise media volume to play; set it to zero to stop",
            modifier = Modifier.padding(top = 12.dp), textAlign = TextAlign.Center,
            fontSize = 12.sp, color = colors.onSurfaceVariant,
        )
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(top = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalDivider(color = colors.outlineVariant)
            Column(
                Modifier.fillMaxWidth().testTag("configuration").clipToBounds()
                    .clickable(role = Role.Button, onClickLabel = "Edit rhythm", onClick = onOpenSettings)
                    .padding(top = 12.dp, bottom = 8.dp),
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

@Composable
private fun TempoMarking(view: ViewModel, onTempo: (UInt) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Box {
        TextButton(onClick = {
            focus.clearFocus()
            expanded = true
        }) {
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
