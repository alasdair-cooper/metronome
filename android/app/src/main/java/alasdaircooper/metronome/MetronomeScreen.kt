package alasdaircooper.metronome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Sans = FontFamily(Font(R.font.dm_sans))
private val Edwin = FontFamily(Font(R.font.edwin_italic, style = FontStyle.Italic))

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
    val viewportInsets = tempoViewportInsets()

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        BoxWithConstraints(Modifier.windowInsetsPadding(viewportInsets).fillMaxSize()) {
            val topSpace = (maxHeight * 0.20f).coerceAtMost(160.dp)
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .pointerInput(focus) { detectTapGestures { focus.clearFocus() } }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(topSpace))
                TempoMarking(view, onTempo)
                Row(
                    Modifier.widthIn(max = 400.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TempoEditor(view.bpm, onTempo, Modifier.weight(1f))
                }
                Text("bpm", fontFamily = Sans, color = colors.onSurfaceVariant, fontSize = 12.sp)
                Row(
                    Modifier.padding(top = 20.dp).widthIn(max = 400.dp).fillMaxWidth()
                        .background(colors.secondaryContainer, CircleShape).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(-10, -1, 1, 10).forEach { delta ->
                        StepButton(
                            symbol = when (delta) {
                                -10 -> "−10"
                                -1 -> "−"
                                1 -> "+"
                                else -> "+10"
                            },
                            label = (if (delta < 0) "Decrease tempo" else "Increase tempo") +
                                if (delta == -10 || delta == 10) " by 10" else "",
                            enabled = if (delta < 0) view.bpm > 20u else view.bpm < 300u,
                            modifier = Modifier.weight(1f),
                            fine = delta == -1 || delta == 1,
                        ) {
                            focus.clearFocus()
                            onAdjust(delta)
                        }
                    }
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(enabled = view.bpm > 20u,
                        onClick = { focus.clearFocus(); onTempo((view.bpm + 1u) / 2u) },
                        modifier = Modifier.semantics { contentDescription = "Half tempo" }) {
                        Text("½ tempo")
                    }
                    OutlinedButton(enabled = view.bpm < 300u,
                        onClick = { focus.clearFocus(); onTempo(view.bpm * 2u) },
                        modifier = Modifier.semantics { contentDescription = "Double tempo" }) {
                        Text("2× tempo")
                    }
                }
                Text("Tap for precision · Hold to move faster", Modifier.padding(top = 12.dp),
                    fontSize = 12.sp, color = colors.onSurfaceVariant)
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
private fun tempoViewportInsets(): WindowInsets {
    val safeInsets = WindowInsets.safeDrawing
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // Keep the tempo centered horizontally even with a cutout on one side.
    val horizontal = maxOf(safeInsets.getLeft(density, direction), safeInsets.getRight(density, direction))
    return safeInsets.union(WindowInsets(left = horizontal, right = horizontal))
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
        Spacer(Modifier.height(32.dp))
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
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = onTap, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Tap to set tempo", fontSize = 13.sp)
        }
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(top = 32.dp),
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
            Text(
                view.marking, fontFamily = Edwin, fontStyle = FontStyle.Italic,
                fontSize = 36.sp, lineHeight = 42.sp,
            )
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
private fun StepButton(
    symbol: String,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    fine: Boolean = false,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val currentClick by rememberUpdatedState(onClick)
    var repeated by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val active = lifecycleState == Lifecycle.State.RESUMED
    // Use the button's native press lifecycle, preserving keyboard activation,
    // semantics, ripple feedback, and cancellation when a scroll takes over.
    LaunchedEffect(interactions, enabled, active) {
        if (!enabled || !active) {
            repeated = false
            return@LaunchedEffect
        }
        var repeatJob: Job? = null
        try {
            interactions.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        repeatJob?.cancel()
                        repeated = false
                        repeatJob = launch {
                            delay(400)
                            var elapsed = 400L
                            while (true) {
                                repeated = true
                                currentClick()
                                val interval = if (elapsed >= 2_000) 45L else 90L
                                delay(interval)
                                elapsed += interval
                            }
                        }
                    }
                    is PressInteraction.Release -> repeatJob?.cancel()
                    is PressInteraction.Cancel -> {
                        repeatJob?.cancel()
                        repeated = false
                    }
                }
            }
        } finally {
            repeatJob?.cancel()
        }
    }
    FilledTonalButton(
        onClick = {
            if (!repeated) currentClick()
            repeated = false
        },
        enabled = enabled && active,
        interactionSource = interactions,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (fine) MaterialTheme.colorScheme.background
                else MaterialTheme.colorScheme.secondaryContainer,
        ),
        modifier = modifier.heightIn(min = 48.dp).semantics { contentDescription = label },
    ) { Text(symbol, fontSize = if (fine) 25.sp else 16.sp) }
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
