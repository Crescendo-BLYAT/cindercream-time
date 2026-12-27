package com.crescendo.cindertime

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The stations on the dial; the first name picks the station's [Style]. */
val Stations = listOf("rain" to "Rainy Ballad", "bossa" to "Midnight Bossa", "keys" to "Warm Keys", "trio" to "Late Trio")

val SleepSteps = listOf(0, 15, 30, 45, 60)

/** Everything on the front of the radio, shared by the screen, the service and the widget. */
object Radio {
    var tone by mutableStateOf(Tone())
    var playing by mutableStateOf(false)
    var station by mutableStateOf(0)
    /** Counts presses of NEXT: the band drops the record and writes another. */
    @Volatile var skips = 0
    var record by mutableStateOf("")
    /** How far the needle is through the record, 0..1. */
    var progress by mutableStateOf(0f)
    var levels by mutableStateOf(Levels(0f, 0f, 0f))
    var sleepMinutes by mutableStateOf(0)
    /** elapsedRealtime at which the sleep timer stops the music, 0 when off. */
    var sleepAt by mutableStateOf(0L)

    private var prefs: SharedPreferences? = null

    fun load(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("radio", Context.MODE_PRIVATE)
        prefs = p
        val d = Tone()
        tone = Tone(
            p.getFloat("volume", d.volume), p.getFloat("bass", d.bass), p.getFloat("treble", d.treble), p.getFloat("warmth", d.warmth),
            p.getFloat("rain", d.rain), p.getFloat("crackle", d.crackle), p.getFloat("cafe", d.cafe),
        )
        station = p.getInt("station", 0).coerceIn(Stations.indices)
    }

    fun save() {
        val t = tone
        prefs?.edit()?.putFloat("volume", t.volume)?.putFloat("bass", t.bass)?.putFloat("treble", t.treble)?.putFloat("warmth", t.warmth)
            ?.putFloat("rain", t.rain)?.putFloat("crackle", t.crackle)?.putFloat("cafe", t.cafe)?.putInt("station", station)?.apply()
    }

    fun nextSleep() {
        sleepMinutes = SleepSteps[(SleepSteps.indexOf(sleepMinutes) + 1) % SleepSteps.size]
        sleepAt = if (sleepMinutes == 0) 0L else SystemClock.elapsedRealtime() + sleepMinutes * 60_000L
    }

    fun clearSleep() { sleepMinutes = 0; sleepAt = 0L }
}
