package com.crescendo.cindertime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.os.SystemClock

const val TOGGLE = "com.crescendo.cindertime.TOGGLE"
const val NEXT = "com.crescendo.cindertime.NEXT"
const val STOP = "com.crescendo.cindertime.STOP"
const val SHOW = "com.crescendo.cindertime.SHOW"

/** Keeps the music going with the screen off, and answers the widget, the lock screen and headphones. */
class RadioService : Service() {
    private lateinit var session: MediaSession
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private var resumeOnFocus = false

    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener { change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS -> pause()
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (Radio.playing) { pause(); resumeOnFocus = true }
                    AudioManager.AUDIOFOCUS_GAIN -> if (resumeOnFocus) play()
                }
            }.build()
    }

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = pause()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Radio.load(radioStore())
        session = MediaSession(this, "cindertime")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = play()
            override fun onPause() = pause()
            override fun onSkipToNext() = next()
            override fun onStop() = quit()
        })
        session.isActive = true
        registerReceiver(noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("radio", "Playing", NotificationManager.IMPORTANCE_LOW))
        Engine.onSleep = { show() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        show()
        when (intent?.action) {
            TOGGLE -> if (Radio.playing) pause() else play()
            NEXT -> { next(); if (!Radio.playing) play() }
            STOP -> quit()
        }
        return START_NOT_STICKY
    }

    private fun play() {
        resumeOnFocus = false
        if (Radio.sleepAt != 0L && SystemClock.elapsedRealtime() >= Radio.sleepAt) Radio.clearSleep()
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        Engine.play(this)
        show()
    }

    private fun pause() { resumeOnFocus = false; Engine.pause(); show() }

    private fun next() { Engine.next(); Engine.tuning(this) }

    private fun quit() {
        Engine.pause()
        audio.abandonAudioFocusRequest(focus)
        refreshWidgets(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun action(icon: Int, title: String, act: String) = Notification.Action.Builder(
        android.graphics.drawable.Icon.createWithResource(this, icon), title,
        PendingIntent.getService(this, act.hashCode(), Intent(this, RadioService::class.java).setAction(act), PendingIntent.FLAG_IMMUTABLE),
    ).build()

    private fun show() {
        val playing = Radio.playing
        val station = Stations[Radio.station].second
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, station).putString(MediaMetadata.METADATA_KEY_ARTIST, "Cinder&Cream Time").build())
        session.setPlaybackState(
            PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_STOP)
                .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build(),
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, "radio")
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle(station)
            .setContentText("Cinder&Cream Time")
            .setContentIntent(open)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(if (playing) action(R.drawable.ic_pause, "Pause", TOGGLE) else action(R.drawable.ic_play, "Play", TOGGLE))
            .addAction(action(R.drawable.ic_next, "Next record", NEXT))
            .addAction(action(R.drawable.ic_stop, "Switch off", STOP))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1))
            .build()
        startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        refreshWidgets(this)
    }

    override fun onDestroy() {
        unregisterReceiver(noisy)
        Engine.onSleep = {}
        session.release()
        super.onDestroy()
    }
}
