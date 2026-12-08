package alasdaircooper.metronome

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import android.view.WindowManager
import androidx.compose.runtime.DisposableEffect

class MainActivity : ComponentActivity() {
    private val core: MetronomeCore by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DisposableEffect(core.view.playing) {
                if (core.view.playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
            StudyTheme {
                MetronomeScreen(
                    view = core.view,
                    onAdjust = { core.update(Event.AdjustTempo(it)) },
                    onToggle = core::toggle,
                    onTap = core::tap,
                    onConfigure = { beats, subdivision, accent ->
                        core.update(Event.Configure(beats, subdivision, accent))
                    },
                    onTempo = { core.update(Event.SetTempo(it)) },
                    error = core.audioError,
                    onDismissError = core::dismissError,
                )
            }
        }
    }

    override fun onStop() {
        if (!isChangingConfigurations) core.stop()
        super.onStop()
    }
}
