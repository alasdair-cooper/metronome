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
        onInterrupted = { message ->
            update(Event.Stop)
            audioError = message
        },
    )
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) stop()
        }
    }

    init {
        val savedBpm = preferences.getInt("bpm", 72).coerceIn(20, 300).toUInt()
        val savedBeats = preferences.getInt("beats", 3).coerceIn(1, 12).toUInt()
        val savedSubdivision = preferences.getInt("subdivision", 2).coerceIn(1, 4).toUInt()
        val savedAccent = preferences.getBoolean("accent", true)
        application.registerReceiver(
            noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            Context.RECEIVER_NOT_EXPORTED,
        )
        update(Event.SetTempo(savedBpm))
        update(Event.Configure(
            savedBeats, savedSubdivision, savedAccent,
        ))
    }

    fun update(event: Event) {
        if (cleared) return
        val previous = view
        val requests = Requests.bincodeDeserialize(core.update(event.bincodeSerialize())).value
        for (request in requests) {
            when (request.effect) {
                is Effect.Render -> view = ViewModel.bincodeDeserialize(core.view())
            }
        }
        val settings = AudioSettings(view.bpm, view.beats, view.subdivision, view.accent)
        if (!audio.update(settings, view.playing)) {
            update(Event.Stop)
            audioError = "Audio is in use by another app. Try again when it is available."
        }
        if (previous.bpm != view.bpm || previous.beats != view.beats ||
            previous.subdivision != view.subdivision || previous.accent != view.accent
        ) {
            preferences.edit().putInt("bpm", view.bpm.toInt())
                .putInt("beats", view.beats.toInt())
                .putInt("subdivision", view.subdivision.toInt())
                .putBoolean("accent", view.accent).apply()
        }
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
