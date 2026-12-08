package alasdaircooper.metronome

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.Process
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

internal data class AudioSettings(
    val bpm: UInt,
    val beats: UInt,
    val subdivision: UInt,
    val accent: Boolean,
)

/** Android owns the output device; Rust supplies sample-clocked PCM.
 * All public methods and callbacks run on the main thread. Only the worker
 * accesses AudioFfi, and a session token rejects callbacks from stopped sessions.
 */
internal class MetronomeAudio(
    context: Context,
    private val onBeat: (UInt) -> Unit,
    private val onInterrupted: (String?) -> Unit,
) : AutoCloseable {
    private class Session(settings: AudioSettings) {
        val settings = AtomicReference(settings)
        val stopped = AtomicBoolean(false)
        var track: AudioTrack? = null // guarded by trackLock
    }

    private val manager = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val trackLock = Any()
    private var session: Session? = null
    private var closed = false
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener({ change ->
            if (change < 0 && session != null) {
                stop()
                onInterrupted(null)
            }
        }, main)
        .build()

    fun update(settings: AudioSettings, playing: Boolean): Boolean {
        if (closed) return false
        if (!playing) {
            stop()
            return true
        }
        session?.let {
            it.settings.set(settings)
            return true
        }
        if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            return false
        }
        val next = Session(settings)
        session = next
        worker.execute { play(next) }
        return true
    }

    private fun play(current: Session) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        var output: AudioTrack? = null
        try {
            val minimum = AudioTrack.getMinBufferSize(
                48_000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
            )
            check(minimum > 0) { "48 kHz audio output is unavailable" }
            val track = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(48_000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setBufferSizeInBytes(maxOf(minimum, 1_920))
                .build()
            output = track
            check(track.state == AudioTrack.STATE_INITIALIZED)
            synchronized(trackLock) {
                if (current.stopped.get()) return
                current.track = track
                track.play()
            }
            AudioFfi().use { renderer ->
                var lastBeat: UInt? = null
                while (!current.stopped.get()) {
                    val config = current.settings.get()
                    val samples = renderer.render(
                        config.bpm, config.beats, config.subdivision, config.accent, 240u,
                    )
                    var offset = 0
                    while (offset < samples.size && !current.stopped.get()) {
                        val written = track.write(
                            samples, offset, samples.size - offset, AudioTrack.WRITE_BLOCKING,
                        )
                        check(written > 0 || current.stopped.get()) { "Audio output stopped" }
                        offset += maxOf(written, 0)
                    }
                    val beat = renderer.currentBeat()
                    if (beat != lastBeat) {
                        lastBeat = beat
                        main.post {
                            if (!closed && session === current) onBeat(beat)
                        }
                    }
                }
            }
        } catch (error: Exception) {
            if (!current.stopped.get()) {
                main.post {
                    if (!closed && session === current) {
                        stop()
                        onInterrupted("Audio unavailable. Check your output device and try again.")
                    }
                }
            }
        } finally {
            synchronized(trackLock) {
                current.track = null
                output?.let {
                    if (it.state == AudioTrack.STATE_INITIALIZED) {
                        it.pause()
                        it.flush()
                    }
                    it.release()
                }
            }
        }
    }

    fun stop() {
        val previous = session ?: return
        session = null
        previous.stopped.set(true)
        synchronized(trackLock) {
            previous.track?.let {
                it.pause()
                it.flush()
            }
        }
        manager.abandonAudioFocusRequest(focus)
    }

    override fun close() {
        stop()
        closed = true
        worker.shutdown()
    }
}
