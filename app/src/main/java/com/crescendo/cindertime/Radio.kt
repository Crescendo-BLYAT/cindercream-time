package com.crescendo.cindertime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The stations on the dial; the first name picks the station's [Style]. */
val Stations = listOf("rain" to "Rainy Ballad", "bossa" to "Midnight Bossa", "keys" to "Warm Keys", "trio" to "Late Trio")

/** Where each station is found on the dial, in kHz. */
val Frequencies = listOf(600, 800, 1200, 1600)

/** The numbers printed on an AM dial, each station on one of them; they stand evenly apart, so the scale opens out at the low end as real ones do. */
val DialMarks = listOf(540, 600, 700, 800, 1000, 1200, 1400, 1600)
private const val FirstMark = 206f
private const val MarkGap = 18.3f

/** How the dial writes a number, 600Hz, 1kHz, 1.2kHz. */
fun dialLabel(number: Int) = if (number < 1000) "${number}Hz" else "${(number / 1000f).toString().removeSuffix(".0")}kHz"

/** Where [kHz] lies on the scale, in degrees clockwise from three o'clock. */
fun bearingOf(kHz: Float): Float {
    val i = (DialMarks.indexOfLast { it <= kHz }).coerceIn(0, DialMarks.size - 2)
    val part = (kHz - DialMarks[i]) / (DialMarks[i + 1] - DialMarks[i])
    return FirstMark + MarkGap * (i + part)
}

/** The other way about, held to the ends of the scale. */
fun frequencyAt(bearing: Float): Float {
    val at = ((bearing - FirstMark) / MarkGap).coerceIn(0f, DialMarks.size - 1f)
    val i = at.toInt().coerceAtMost(DialMarks.size - 2)
    return DialMarks[i] + (at - i) * (DialMarks[i + 1] - DialMarks[i])
}

/** The station nearest a needle at [bearing], and how much static is heard there: none on the station, all between two. */
fun reception(bearing: Float): Pair<Int, Float> {
    val at = Frequencies.map { bearingOf(it.toFloat()) }
    val nearest = at.indices.minBy { kotlin.math.abs(at[it] - bearing) }
    val off = bearing - at[nearest]
    val neighbour = at.getOrNull(if (off > 0) nearest + 1 else nearest - 1)
    val half = if (neighbour == null) 12f else kotlin.math.abs(neighbour - at[nearest]) / 2
    return nearest to ((kotlin.math.abs(off) - 1.5f) / (half - 1.5f)).coerceIn(0f, 1f)
}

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
