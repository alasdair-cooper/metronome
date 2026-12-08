package alasdaircooper.metronome

import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect

class MainActivity : ComponentActivity() {
    private val core: MetronomeCore by viewModels()
    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private var mediaAudible: Boolean? = null

    // AudioManager has no public listener for media stream volume changes.
    // Read the active route while visible so hardware and system controls both work.
    private val watchMediaVolume = object : Runnable {
        override fun run() {
            val stream = AudioManager.STREAM_MUSIC
            val audible = audioManager.getStreamVolume(stream) > 0 && !audioManager.isStreamMute(stream)
            if (audible != mediaAudible) {
                mediaAudible = audible
                core.setMediaAudible(audible)
            }
            handler.postDelayed(this, 200L)
        }
    }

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
        mediaAudible = null
        handler.post(watchMediaVolume)
    }

    override fun onStop() {
        handler.removeCallbacks(watchMediaVolume)
        if (!isChangingConfigurations) core.stop()
        super.onStop()
    }
}
