package alasdaircooper.metronome

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MetronomeApplication : Application() {
    internal val core by lazy { MetronomeCore(this) }
}

internal class MetronomeCore(private val application: Application) {
    private val core = CoreFfi()
    private val preferences = application.getSharedPreferences("metronome", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val audioManager = application.getSystemService(AudioManager::class.java)
    private var visibleActivities = 0
    private var mediaAudible: Boolean? by mutableStateOf(null)
    val isMediaMuted get() = mediaAudible == false
    private var pendingPlayback: Settings? = null
    private var service: MetronomePlaybackService? = null

    // Android exposes no public listener for media stream volume changes. Poll
    // only while visible or playing, and start only on a visible rising edge.
    private val watchVolume = object : Runnable {
        override fun run() {
            val audible = readMediaAudible()
            if (audible != mediaAudible) {
                mediaAudible = audible
                if (!audible) stop()
                else if (visibleActivities > 0 && !view.playing) {
                    audioError = null
                    update(Event.Start)
                }
            }
            refreshVolumeWatch()
        }
    }

    var view: ViewModel by mutableStateOf(ViewModel.bincodeDeserialize(core.view()))
        private set

    var audioError: String? by mutableStateOf(null)
        private set

    private val audio = MetronomeAudio(
        application,
        onBeat = { update(Event.Beat(it)) },
        onInterrupted = ::playbackInterrupted,
    )
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) stop()
        }
    }

    init {
        application.registerReceiver(
            noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            Context.RECEIVER_NOT_EXPORTED,
        )
        update(Event.Initialize)
    }

    fun update(event: Event) {
        handleRequests(core.update(event.bincodeSerialize()))
    }

    private fun handleRequests(bytes: ByteArray) {
        for (request in Requests.bincodeDeserialize(bytes).value) {
            when (val effect = request.effect) {
                is Effect.Render -> view = ViewModel.bincodeDeserialize(core.view())
                is Effect.LoadSettings -> {
                    val settings = loadSettings(effect.value.defaults)
                    handleRequests(core.resolve(request.id, settings.bincodeSerialize()))
                }
                is Effect.SaveSettings -> saveSettings(effect.value.settings)
                is Effect.Playback -> when (val operation = effect.value) {
                    is PlaybackOperation.Start -> {
                        pendingPlayback = operation.value
                        try {
                            application.startForegroundService(
                                Intent(application, MetronomePlaybackService::class.java),
                            )
                        } catch (_: IllegalStateException) {
                            playbackInterrupted("Audio could not start. Lower and raise media volume to try again.")
                        }
                    }
                    is PlaybackOperation.Configure -> {
                        if (pendingPlayback != null) pendingPlayback = operation.value
                        else audio.configure(operation.value)
                    }
                    PlaybackOperation.Stop -> {
                        pendingPlayback = null
                        audio.stop()
                        service?.finishPlayback()
                        service = null
                        refreshVolumeWatch()
                    }
                }
            }
        }
    }

    private fun loadSettings(defaults: Settings): Settings {
        val stored = preferences.all
        fun number(key: String, fallback: UInt) =
            (stored[key] as? Int)?.coerceAtLeast(0)?.toUInt() ?: fallback
        return Settings(
            number("bpm", defaults.bpm),
            number("beats", defaults.beats),
            number("subdivision", defaults.subdivision),
            stored["accent"] as? Boolean ?: defaults.accent,
        )
    }

    private fun saveSettings(settings: Settings) {
        preferences.edit().putInt("bpm", settings.bpm.toInt())
            .putInt("beats", settings.beats.toInt())
            .putInt("subdivision", settings.subdivision.toInt())
            .putBoolean("accent", settings.accent).apply()
    }

    private fun playbackInterrupted(message: String?) {
        update(Event.PlaybackInterrupted)
        audioError = message
    }

    fun attachPlaybackService(owner: MetronomePlaybackService): Boolean {
        val settings = pendingPlayback ?: return service === owner
        pendingPlayback = null
        service = owner
        if (!audio.start(settings)) {
            playbackInterrupted("Audio is in use by another app. Try again when it is available.")
            return false
        }
        refreshVolumeWatch()
        return true
    }

    fun playbackServiceDestroyed(owner: MetronomePlaybackService) {
        if (service !== owner) return
        service = null
        stop()
    }

    fun activityStarted() {
        if (++visibleActivities != 1) return
        // Don't interpret a volume change made in another app as a start
        // gesture. The first open still follows the current media volume.
        if (!view.playing && mediaAudible != null) mediaAudible = readMediaAudible()
        watchVolume.run()
    }

    fun activityStopped() {
        --visibleActivities
        refreshVolumeWatch()
    }

    private fun readMediaAudible(): Boolean {
        val stream = AudioManager.STREAM_MUSIC
        return audioManager.getStreamVolume(stream) > 0 && !audioManager.isStreamMute(stream)
    }

    private fun refreshVolumeWatch() {
        handler.removeCallbacks(watchVolume)
        if (visibleActivities > 0 || pendingPlayback != null || service != null) {
            handler.postDelayed(watchVolume, 200L)
        }
    }

    fun tap() = update(Event.Tap(SystemClock.elapsedRealtime().toULong()))

    fun stop() = update(Event.Stop)

    fun dismissError() {
        audioError = null
    }
}
