package alasdaircooper.metronome

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MetronomeCore(application: Application) : androidx.lifecycle.AndroidViewModel(application) {
    private val core = CoreFfi()
    private val preferences = application.getSharedPreferences("metronome", Context.MODE_PRIVATE)
    private var cleared = false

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
        if (cleared) return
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
                        if (!audio.start(operation.value)) {
                            playbackInterrupted("Audio is in use by another app. Try again when it is available.")
                        }
                    }
                    is PlaybackOperation.Configure -> audio.configure(operation.value)
                    PlaybackOperation.Stop -> audio.stop()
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

    fun setMediaAudible(audible: Boolean) {
        if (view.playing == audible) return
        if (audible) {
            audioError = null
            update(Event.Start)
        } else {
            stop()
        }
    }

    fun tap() = update(Event.Tap(SystemClock.elapsedRealtime().toULong()))

    fun stop() = update(Event.Stop)

    fun dismissError() {
        audioError = null
    }

    override fun onCleared() {
        cleared = true
        getApplication<Application>().unregisterReceiver(noisyReceiver)
        audio.close()
        core.close()
        super.onCleared()
    }
}
