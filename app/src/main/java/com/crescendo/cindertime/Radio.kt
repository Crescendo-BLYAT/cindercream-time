package com.crescendo.cindertime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The stations on the dial; the first name picks the station's [Style]. */
val Stations = listOf("rain" to "Rainy Ballad", "bossa" to "Midnight Bossa", "keys" to "Warm Keys", "trio" to "Late Trio")

val SleepSteps = listOf(0, 15, 30, 45, 60)

/** Where the knobs and the dial are remembered. */
interface Store {
    fun get(name: String, otherwise: Float): Float
    fun put(values: Map<String, Float>)
}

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
    /** The [now] at which the sleep timer stops the music, 0 when off. */
    var sleepAt by mutableStateOf(0L)

    private var store: Store? = null

    fun load(from: Store) {
        if (store != null) return
        store = from
        val d = Tone()
        tone = Tone(
            from.get("volume", d.volume), from.get("bass", d.bass), from.get("treble", d.treble), from.get("warmth", d.warmth),
            from.get("rain", d.rain), from.get("crackle", d.crackle), from.get("cafe", d.cafe),
        )
        station = from.get("station", 0f).toInt().coerceIn(Stations.indices)
    }

    fun save() {
        val t = tone
        store?.put(
            mapOf(
                "volume" to t.volume, "bass" to t.bass, "treble" to t.treble, "warmth" to t.warmth,
                "rain" to t.rain, "crackle" to t.crackle, "cafe" to t.cafe, "station" to station.toFloat(),
            ),
        )
    }

    fun nextSleep() {
        sleepMinutes = SleepSteps[(SleepSteps.indexOf(sleepMinutes) + 1) % SleepSteps.size]
        sleepAt = if (sleepMinutes == 0) 0L else now() + sleepMinutes * 60_000L
    }

    fun clearSleep() { sleepMinutes = 0; sleepAt = 0L }
}
