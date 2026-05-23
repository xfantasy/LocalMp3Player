package com.xi.mp3player.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.ui.PlayerNotificationManager
import com.xi.mp3player.MainActivity
import com.xi.mp3player.R

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var playerNotificationManager: PlayerNotificationManager? = null
    private var isInForeground = false
    private val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                relinquishPlaybackOwnership()
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        PlaybackEngine.initialize(applicationContext)
        ensureNotificationChannel()
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(this, MainActivity::class.java)
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        mediaSession = MediaSession.Builder(this, PlaybackEngine.player)
            .setSessionActivity(sessionActivity)
            .build()
        PlaybackEngine.player.addListener(playerListener)

        enterForeground(buildBootstrapNotification())

        playerNotificationManager = PlayerNotificationManager.Builder(
            this,
            NOTIFICATION_ID,
            CHANNEL_ID
        )
            .setMediaDescriptionAdapter(
                object : PlayerNotificationManager.MediaDescriptionAdapter {
                    override fun getCurrentContentTitle(player: Player): CharSequence {
                        return player.mediaMetadata.title ?: getString(R.string.app_name)
                    }

                    override fun createCurrentContentIntent(player: Player): PendingIntent {
                        return sessionActivity
                    }

                    override fun getCurrentContentText(player: Player): CharSequence? {
                        return player.mediaMetadata.albumTitle
                    }

                    override fun getCurrentLargeIcon(
                        player: Player,
                        callback: PlayerNotificationManager.BitmapCallback
                    ): Bitmap? = null
                }
            )
            .setNotificationListener(
                object : PlayerNotificationManager.NotificationListener {
                    override fun onNotificationPosted(
                        notificationId: Int,
                        notification: Notification,
                        ongoing: Boolean
                    ) {
                        if (ongoing || shouldKeepForeground()) {
                            enterForeground(notification)
                        } else {
                            if (isInForeground) {
                                stopForeground(false)
                                isInForeground = false
                            }
                        }
                    }

                    override fun onNotificationCancelled(notificationId: Int, dismissedByUser: Boolean) {
                        stopForeground(true)
                        isInForeground = false
                        if (!PlaybackEngine.player.playWhenReady) {
                            stopSelf()
                        }
                    }
                }
            )
            .build()
            .apply {
                setSmallIcon(android.R.drawable.ic_media_play)
                setUseChronometer(false)
                val token = checkNotNull(mediaSession).platformToken
                setMediaSessionToken(token)
                setPlayer(PlaybackEngine.player)
            }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = PlaybackEngine.player
        val isPlaybackActive = player.isPlaying ||
            player.playWhenReady ||
            player.playbackState == Player.STATE_BUFFERING
        if (!isPlaybackActive && (player.mediaItemCount == 0 || player.playbackState == Player.STATE_IDLE)) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        runCatching { PlaybackEngine.player.removeListener(playerListener) }
        playerNotificationManager?.setPlayer(null)
        playerNotificationManager = null
        mediaSession?.release()
        mediaSession = null
        stopForeground(true)
        isInForeground = false
        super.onDestroy()
    }

    private fun buildBootstrapNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_preparing))
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun shouldKeepForeground(): Boolean {
        val player = PlaybackEngine.player
        return player.isPlaying ||
            player.playWhenReady ||
            player.playbackState == Player.STATE_BUFFERING
    }

    private fun enterForeground(notification: Notification) {
        runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
            isInForeground = true
        }.onFailure { error ->
            isInForeground = false
            Log.e("PlaybackService", "Failed to enter foreground", error)
        }
    }

    private fun relinquishPlaybackOwnership() {
        playerNotificationManager?.setPlayer(null)
        playerNotificationManager = null
        if (isInForeground) {
            stopForeground(true)
            isInForeground = false
        }
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Playback",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "MP3 playback controls"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "mp3_playback"
        private const val NOTIFICATION_ID = 1101
    }
}
