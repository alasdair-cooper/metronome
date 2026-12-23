package alasdaircooper.metronome

import android.media.AudioManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect

class MainActivity : ComponentActivity() {
    internal val core get() = (application as MetronomeApplication).core

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        volumeControlStream = AudioManager.STREAM_MUSIC
        setContent {
            DisposableEffect(core.view.playing) {
                if (core.view.playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
            StudyTheme {
                MetronomeScreen(
                    view = core.view,
                    isMediaMuted = core.isMediaMuted,
                    onAdjust = { core.update(Event.AdjustTempo(it)) },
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

    override fun onStart() {
        super.onStart()
        core.activityStarted()
    }

    override fun onStop() {
        core.activityStopped()
        super.onStop()
    }
}
