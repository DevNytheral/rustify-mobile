package com.velkchor.rustify.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media.session.MediaButtonReceiver
import com.velkchor.rustify.MainActivity
import com.velkchor.rustify.R
import com.velkchor.rustify.core.NativeBridge
import com.velkchor.rustify.core.PlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

class RustifyPlaybackService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var pollJob: Job? = null
    private var noisyRegistered = false
    private var lastTrackUri: String? = null
    private var lastArtwork: Bitmap? = null
    private var inForeground = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                scope.launch { NativeBridge.setPaused(true) }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                // Keep manual resume behavior predictable.
            }
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                scope.launch { NativeBridge.setPaused(true) }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)
        createChannel()

        mediaSession = MediaSessionCompat(this, "RustifyMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    requestAudioFocus()
                    scope.launch { NativeBridge.setPaused(false) }
                }

                override fun onPause() {
                    scope.launch { NativeBridge.setPaused(true) }
                }

                override fun onSkipToNext() {
                    scope.launch { NativeBridge.next() }
                }

                override fun onSkipToPrevious() {
                    scope.launch { NativeBridge.previous() }
                }

                override fun onSeekTo(pos: Long) {
                    scope.launch { NativeBridge.seekMs(pos) }
                }

                override fun onStop() {
                    scope.launch {
                        NativeBridge.stop()
                        stopServiceSafely()
                    }
                }
            })
            isActive = true
        }

        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        ContextCompat.registerReceiver(
            this,
            becomingNoisyReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        noisyRegistered = true
        startPolling()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServiceSafely()
            return START_NOT_STICKY
        }
        MediaButtonReceiver.handleIntent(mediaSession, intent)
        requestAudioFocus()
        val state = NativeBridge.getPlayerStateBlocking()
        if (state != null) {
            updateSessionAndNotification(state, forceForeground = true)
        } else {
            val notif = buildNotification(title = "Rustify", artist = "Preparando audio…", playing = false, art = null)
            startForeground(NOTIFICATION_ID, notif)
            inForeground = true
        }
        return START_STICKY
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val state = NativeBridge.getPlayerStateBlocking()
                if (state != null) {
                    if (state.nowPlaying != null) {
                        val artUrl = state.nowPlaying.largeArtUrl ?: state.nowPlaying.artUrl
                        if (state.nowPlaying.uri != lastTrackUri) {
                            lastTrackUri = state.nowPlaying.uri
                            lastArtwork = fetchBitmap(artUrl)
                        }
                        updateSessionAndNotification(state, forceForeground = state.isActivelyPlaying)
                    } else if (inForeground && !state.audioLoading) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        inForeground = false
                    }
                }
                delay(700L)
            }
        }
    }

    private fun updateSessionAndNotification(state: PlayerState, forceForeground: Boolean) {
        val track = state.nowPlaying ?: return
        val pbState = when {
            state.audioLoading -> PlaybackStateCompat.STATE_BUFFERING
            state.isActivelyPlaying -> PlaybackStateCompat.STATE_PLAYING
            else -> PlaybackStateCompat.STATE_PAUSED
        }
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP

        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(pbState, state.positionMs, if (state.isActivelyPlaying) 1f else 0f)
                .build()
        )

        mediaSession.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, track.title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, track.artistNames)
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, track.album?.name ?: "")
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, state.durationMs.coerceAtLeast(track.durationMs))
                .apply {
                    lastArtwork?.let {
                        putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it)
                    }
                }
                .build()
        )

        val notification = buildNotification(
            title = track.title,
            artist = track.artistNames.ifBlank { "Rustify" },
            playing = state.isActivelyPlaying,
            art = lastArtwork,
        )

        if (forceForeground || state.isActivelyPlaying) {
            if (!inForeground) {
                startForeground(NOTIFICATION_ID, notification)
                inForeground = true
            } else {
                notificationManager.notify(NOTIFICATION_ID, notification)
            }
        } else if (inForeground) {
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(
        title: String,
        artist: String,
        playing: Boolean,
        art: Bitmap?,
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val prevAction = NotificationCompat.Action(
            android.R.drawable.ic_media_previous,
            "Anterior",
            MediaButtonReceiver.buildMediaButtonPendingIntent(this, PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS),
        )
        val playPauseAction = NotificationCompat.Action(
            if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (playing) "Pausa" else "Reproducir",
            MediaButtonReceiver.buildMediaButtonPendingIntent(this, PlaybackStateCompat.ACTION_PLAY_PAUSE),
        )
        val nextAction = NotificationCompat.Action(
            android.R.drawable.ic_media_next,
            "Siguiente",
            MediaButtonReceiver.buildMediaButtonPendingIntent(this, PlaybackStateCompat.ACTION_SKIP_TO_NEXT),
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(artist)
            .setLargeIcon(art)
            .setContentIntent(openIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(playing)
            .addAction(prevAction)
            .addAction(playPauseAction)
            .addAction(nextAction)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Reproducción de Rustify",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Controles multimedia de Rustify"
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun requestAudioFocus() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        audioFocusRequest = req
        audioManager.requestAudioFocus(req)
    }

    private fun abandonAudioFocus() {
        audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        audioFocusRequest = null
    }

    private fun fetchBitmap(urlStr: String?): Bitmap? {
        if (urlStr.isNullOrBlank()) return null
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                doInput = true
            }
            conn.inputStream.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }

    private fun stopServiceSafely() {
        abandonAudioFocus()
        if (inForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            inForeground = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        pollJob?.cancel()
        scope.cancel()
        abandonAudioFocus()
        if (noisyRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
            noisyRegistered = false
        }
        mediaSession.isActive = false
        mediaSession.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "rustify_playback"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP = "com.velkchor.rustify.action.STOP"

        fun start(context: Context) {
            val intent = Intent(context, RustifyPlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RustifyPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
