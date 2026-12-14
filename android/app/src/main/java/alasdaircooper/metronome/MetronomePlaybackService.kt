package alasdaircooper.metronome

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.PowerManager

/** Keeps an active AudioTrack session alive without owning the activity. */
class MetronomePlaybackService : Service() {
    private val core get() = (application as MetronomeApplication).core
    private var mediaSession: MediaSession? = null
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:playback")
            .apply { setReferenceCounted(false) }
    }

    override fun onBind(intent: Intent?) = null

    @SuppressLint("WakelockTimeout") // Released on every playback exit and on destruction.
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            core.stop()
            finishPlayback()
            return START_NOT_STICKY
        }
        if (mediaSession == null) {
            // Promote before requesting audio focus (required offscreen on API 35+).
            startForeground(NOTIFICATION_ID, playbackNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        }
        if (core.attachPlaybackService(this)) {
            // AudioTrack does not manage a wake lock for the PCM rendering worker.
            if (!wakeLock.isHeld) wakeLock.acquire()
        } else {
            finishPlayback()
        }
        return START_NOT_STICKY
    }

    private fun playbackNotification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.playback_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, MetronomePlaybackService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val session = MediaSession(this, CHANNEL).also {
            it.setSessionActivity(open)
            it.setMetadata(MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, getString(R.string.app_name)).build())
            it.setCallback(object : MediaSession.Callback() {
                override fun onStop() = core.stop()
                override fun onPause() = core.stop()
            })
            it.setPlaybackState(PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP)
                .setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build())
            it.isActive = true
        }
        mediaSession = session
        val stopIcon = Icon.createWithResource(this, R.drawable.ic_stop)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.playback_running))
            .setContentIntent(open)
            .setOngoing(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(Notification.Action.Builder(stopIcon, getString(R.string.playback_stop), stop).build())
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0))
            .build()
    }

    internal fun finishPlayback() {
        releasePlaybackResources()
        stopSelf()
    }

    private fun releasePlaybackResources() {
        mediaSession?.release()
        mediaSession = null
        if (wakeLock.isHeld) wakeLock.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        core.playbackServiceDestroyed(this)
        releasePlaybackResources()
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "metronome_playback"
        const val STOP = "alasdaircooper.metronome.STOP_PLAYBACK"
        const val NOTIFICATION_ID = 1
    }
}
