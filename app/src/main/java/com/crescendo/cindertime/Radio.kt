package com.crescendo.cindertime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The stations on the dial; the first name is what its records are filed under. */
val Stations = listOf("rain" to "Rainy Ballad", "bossa" to "Midnight Bossa", "keys" to "Caf\u00E9 Jazz", "trio" to "Warm Latte", "sax" to "After Hours")

/** Where each station is found on the dial, in kHz. */
val Frequencies = listOf(1600, 750, 1300, 600, 1000)

/** How the dial writes a number, 600Hz, 1kHz, 1.2kHz. */
fun dialLabel(number: Int) = if (number < 1000) "${number}Hz" else "${(number / 1000f).toString().removeSuffix(".0")}kHz"

/**
 * The station nearest a needle at [bearing], given where each stands, and how much static is heard there: none on the
 * station, all between two.
 */
fun reception(bearing: Float, at: List<Float>): Pair<Int, Float> {
    val nearest = at.indices.minBy { kotlin.math.abs(at[it] - bearing) }
    val off = bearing - at[nearest]
    // the stations are not listed in the order they stand on the scale
    val neighbour = if (off > 0) at.filter { it > at[nearest] }.minOrNull() else at.filter { it < at[nearest] }.maxOrNull()
    val half = if (neighbour == null) 12f else kotlin.math.abs(neighbour - at[nearest]) / 2
    return nearest to ((kotlin.math.abs(off) - 1.5f) / (half - 1.5f)).coerceIn(0f, 1f)
}

/** What the flask of the title shows: dark while nothing brews or the computer is away, lit while it is there, steaming while it brews. */
enum class Brew { AWAY, RESTING, BREWING }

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
    /** Where a finger holds the needle while tuning; null once let go. */
    var needle by mutableStateOf<Float?>(null)
    /** Static between stations, 0..1, heard only while the needle is held. */
    @Volatile var static = 0f
    var record by mutableStateOf("")
    var levels by mutableStateOf(Levels(0f, 0f, 0f))
    var sleepMinutes by mutableStateOf(0)
    /** The [now] at which the sleep timer stops the music, 0 when off. */
    var sleepAt by mutableStateOf(0L)
    /** The records on the shelf, by file name. */
    var shelf by mutableStateOf(listOf<String>())
    /** The file on the turntable, "" while the band plays live. */
    var onDeck by mutableStateOf("")
    private var store: Store? = null

    fun load(from: Store) {
        if (store != null) return
        store = from
        val d = Tone()
        tone = Tone(
            from.get("volume", d.volume), from.get("bass", d.bass), from.get("treble", d.treble), from.get("warmth", d.warmth),
            from.get("rain", d.rain), from.get("crackle", d.crackle), from.get("cafe", d.cafe),
            from.get("room", d.room),
        )
        station = from.get("station", 0f).toInt().coerceIn(Stations.indices)
    }

    fun save() {
        val t = tone
        store?.put(
            mapOf(
                "volume" to t.volume, "bass" to t.bass, "treble" to t.treble, "warmth" to t.warmth,
                "rain" to t.rain, "crackle" to t.crackle, "cafe" to t.cafe, "room" to t.room, "station" to station.toFloat(),
            ),
        )
    }

    fun nextSleep() {
        sleepMinutes = SleepSteps[(SleepSteps.indexOf(sleepMinutes) + 1) % SleepSteps.size]
        sleepAt = if (sleepMinutes == 0) 0L else now() + sleepMinutes * 60_000L
    }

    fun clearSleep() { sleepMinutes = 0; sleepAt = 0L }
}
