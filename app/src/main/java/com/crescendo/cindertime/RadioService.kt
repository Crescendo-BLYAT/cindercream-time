package com.crescendo.cindertime

import android.service.media.MediaBrowserService
import android.os.Bundle
import android.media.browse.MediaBrowser
import android.media.MediaDescription
import android.graphics.Path
import android.graphics.Canvas
import android.graphics.Bitmap
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import android.os.SystemClock

const val TOGGLE = "com.crescendo.cindertime.TOGGLE"
const val NEXT = "com.crescendo.cindertime.NEXT"
const val STOP = "com.crescendo.cindertime.STOP"
const val SHOW = "com.crescendo.cindertime.SHOW"

private const val SLEEP = "sleep"
private const val RAIN = "rain"
private const val CAR = "com.google.android.projection.gearhead"

/** Keeps the music going with the screen off, and answers the widget, the lock screen, headphones and the car. */
class RadioService : MediaBrowserService() {
    companion object {
        private var live: RadioService? = null

        /** Shows everywhere what the widget has just changed; false when the service is not there to do it. */
        fun refresh(): Boolean = live?.let { runCatching { it.show() }.isSuccess } ?: false
    }

    private lateinit var session: MediaSession
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private var resumeOnFocus = false
    private var inCar = false
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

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

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot {
        if (clientPackageName == CAR) { inCar = true; describe() }
        return BrowserRoot("stations", null)
    }

    /** What the car lists: the stations on the dial, in the order they stand on it. */
    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        result.detach()
        draw {
            result.sendResult(
                Stations.indices.sortedBy { Frequencies[it] }.map { i ->
                    val about = MediaDescription.Builder().setMediaId(Stations[i].first).setTitle(Stations[i].second)
                        .setSubtitle(dialLabel(Frequencies[i])).setIconBitmap(coverPicture(this, Look(i, true), 320)).build()
                    MediaBrowser.MediaItem(about, MediaBrowser.MediaItem.FLAG_PLAYABLE)
                }.toMutableList(),
            )
        }
    }

    private fun tuneTo(station: Int) {
        if (station < 0) return
        Radio.station = station
        Radio.save()
        play()
    }

    override fun onCreate() {
        super.onCreate()
        live = this
        Radio.load(radioStore())
        session = MediaSession(this, "cindertime")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = play()
            override fun onPause() = pause()
            override fun onSkipToNext() { next(); if (!Radio.playing) play() else show() }
            override fun onSkipToPrevious() = tuneTo((Radio.station + Stations.size - 1) % Stations.size)
            override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) = tuneTo(Stations.indexOfFirst { mediaId != null && it.first == stationOf(mediaId) })
            override fun onPlayFromSearch(query: String?, extras: Bundle?) =
                tuneTo(Stations.indexOfFirst { query != null && it.second.contains(query, true) }.takeIf { it >= 0 } ?: Radio.station)
            override fun onCustomAction(action: String, extras: Bundle?) {
                if (action == SLEEP) Radio.nextSleep()
                if (action == RAIN) { Radio.tone = Radio.tone.copy(rain = if (Radio.tone.rain > 0f) 0f else 0.25f); Radio.save() }
                show()
            }
            override fun onStop() = quit()
        })
        session.isActive = true
        sessionToken = session.sessionToken
        describe()
        registerReceiver(noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("radio", "Playing", NotificationManager.IMPORTANCE_LOW))
        Engine.onSleep = { show() }
        // the record's name arrives a moment after it is put on
        Engine.onRecord = { if (Radio.playing) show() }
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
        // the car only binds to us; the music must outlive that
        runCatching { startForegroundService(Intent(this, RadioService::class.java).setAction(SHOW)) }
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

    /** The car's cover, and the station and state it was drawn for. */
    private var dial: Pair<Look, Bitmap>? = null

    /** The dial as it stands now; while a new one is being drawn the last one stays, and [describe] is called again. */
    private fun carCover(): Bitmap {
        val look = Look(Radio.station, Radio.playing)
        dial?.let { if (it.first == look) return it.second }
        draw {
            val fresh = coverPicture(this, look, 720)
            main.post { if (Look(Radio.station, Radio.playing) == look && dial?.first != look) { dial = look to fresh; describe() } }
        }
        return dial?.second ?: cover
    }

    /** The cover a player shows: our own round mark, or in the car the dial. */
    private val cover by lazy {
        val size = 512
        val round = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(round)
        canvas.clipPath(Path().apply { addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW) })
        packageManager.getApplicationIcon(packageName).apply {
            // drawn a little large, so the sign fills the circle
            val spill = size / 6
            setBounds(-spill, -spill, size + spill, size + spill)
        }.draw(canvas)
        round
    }

    /** Tells the lock screen, the Now Bar and the car what is on. */
    private fun describe() {
        val station = Stations[Radio.station].second
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, Radio.record.ifEmpty { station })
                .putString(MediaMetadata.METADATA_KEY_ARTIST, station)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, "Cinder&Cream Time")
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, if (inCar) carCover() else cover)
                .build(),
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_PLAY_FROM_MEDIA_ID or PlaybackState.ACTION_PLAY_FROM_SEARCH,
                )
                .addCustomAction(PlaybackState.CustomAction.Builder(SLEEP, if (Radio.sleepMinutes == 0) "Sleep timer" else "Sleep in ${Radio.sleepMinutes} min", R.drawable.ic_moon).build())
                .addCustomAction(PlaybackState.CustomAction.Builder(RAIN, if (Radio.tone.rain > 0f) "Stop the rain" else "Rain", R.drawable.ic_rain).build())
                .setState(if (Radio.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build(),
        )
    }

    private fun show() {
        val playing = Radio.playing
        val station = Stations[Radio.station].second
        describe()
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, "radio")
            .setSmallIcon(R.drawable.ic_flask)
            .setLargeIcon(cover)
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
        live = null
        unregisterReceiver(noisy)
        Engine.onSleep = {}
        session.release()
        super.onDestroy()
    }
}
