package com.crescendo.cindertime

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

// The sound of the set. Pure Kotlin, so it is tested without a phone.

const val RATE = 48000

class Biquad {
    private var b0 = 1f; private var b1 = 0f; private var b2 = 0f; private var a1 = 0f; private var a2 = 0f
    private var z1 = 0f; private var z2 = 0f

    fun run(x: Float): Float {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    private fun set(nb0: Double, nb1: Double, nb2: Double, a0: Double, na1: Double, na2: Double) {
        b0 = (nb0 / a0).toFloat(); b1 = (nb1 / a0).toFloat(); b2 = (nb2 / a0).toFloat()
        a1 = (na1 / a0).toFloat(); a2 = (na2 / a0).toFloat()
    }

    fun lowPass(hz: Double, q: Double = 0.707) {
        val w = 2 * PI * hz / RATE; val c = cos(w); val al = sin(w) / (2 * q)
        set((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + al, -2 * c, 1 - al)
    }

    fun highPass(hz: Double, q: Double = 0.707) {
        val w = 2 * PI * hz / RATE; val c = cos(w); val al = sin(w) / (2 * q)
        set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al)
    }

    fun peak(hz: Double, q: Double, db: Double) {
        val a = 10.0.pow(db / 40); val w = 2 * PI * hz / RATE; val c = cos(w); val al = sin(w) / (2 * q)
        set(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a)
    }

    fun shelf(hz: Double, db: Double, high: Boolean) {
        val a = 10.0.pow(db / 40); val w = 2 * PI * hz / RATE; val c = cos(w)
        val k = 2 * sqrt(a) * sin(w) / 2 * sqrt(2.0)
        val s = if (high) -1.0 else 1.0
        set(
            a * ((a + 1) - s * (a - 1) * c + k), s * 2 * a * ((a - 1) - s * (a + 1) * c), a * ((a + 1) - s * (a - 1) * c - k),
            (a + 1) + s * (a - 1) * c + k, s * -2 * ((a - 1) + s * (a + 1) * c), (a + 1) + s * (a - 1) * c - k,
        )
    }
}

/** A single-ended valve stage: soft, slightly lopsided clipping, so it adds even harmonics. [drive] 0..1. */
fun valve(x: Float, drive: Float): Float {
    val g = 1f + drive * 2.6f
    val bias = 0.18f * drive
    val y = (tanh(x * g + bias) - tanh(bias)) / (g * (1f - tanh(bias) * tanh(bias)))
    // make up for the level the clipping takes away
    return y * (1f + drive * 0.9f)
}

/** Settings read by the audio thread. */
data class Tone(
    val volume: Float = 0.75f,
    val bass: Float = 0.6f,
    val treble: Float = 0.45f,
    val warmth: Float = 0.65f,
    val rain: Float = 0.25f,
    val crackle: Float = 0.2f,
    val cafe: Float = 0.15f,
    /** The room's own volume: rain, crackle, cafe and the set's small noises. [volume] is the music's alone. */
    val room: Float = 0.75f,
)

/** How loud the last block was, for the valves. */
class Levels(val all: Float, val low: Float, val high: Float)

/** Music in, finished stereo out: tone controls, the valve stage, then the room around it. */
/** The rush between stations: it rises as the needle leaves one, and the music falls away under it. */
class Static {
    private val rnd = java.util.Random()
    private var level = 0f
    private var low = 0f
    private var whistle = 0.0

    fun mix(buf: FloatArray, frames: Int, amount: Float, volume: Float) {
        for (i in 0 until frames) {
            level += (amount - level) * 0.001f
            if (level < 0.001f) continue
            val white = rnd.nextFloat() * 2 - 1
            low += (white - low) * 0.35f
            // the faint whistle of a set hunting for its carrier
            whistle += (900.0 + 1400.0 * level) / RATE
            val s = (low * 0.16f + kotlin.math.sin(whistle * 2 * Math.PI).toFloat() * 0.012f) * level * volume
            val keep = 1f - 0.92f * level
            buf[i * 2] = (buf[i * 2] * keep + s).coerceIn(-1f, 1f)
            buf[i * 2 + 1] = (buf[i * 2 + 1] * keep + s).coerceIn(-1f, 1f)
        }
    }
}

class Chain(@Volatile var ambience: Ambience? = null) {
    private val bass = Array(2) { Biquad() }
    private val treble = Array(2) { Biquad() }
    private val roll = Array(2) { Biquad() }
    private val box = Array(2) { Biquad().apply { peak(180.0, 0.7, 3.0) } }
    // the body of an old cabinet: a full low middle and a touch of its honk
    private val body = Array(2) { Biquad().apply { peak(260.0, 0.6, 4.5) } }
    private val honk = Array(2) { Biquad().apply { peak(750.0, 0.8, 2.0) } }
    // the records arrive dry, so the set gives them a room to ring in
    private val hall = Reverb()
    private val beds = FloatArray(2)
    private val door = FloatArray(2)
    /** How far closing time has shut the top, 0..1. */
    var shut = 0f
    // the output transformer and a paper cone: a presence dip where small speakers turn harsh
    private val cone = Array(2) { Biquad().apply { peak(3300.0, 0.9, -1.0) } }
    private val tape = Array(2) { FloatArray(2048) }
    private var head = 0
    private var wow = 0.0
    private var flutter = 0.0
    private var envelope = 0f
    private val air = Array(2) { Biquad().apply { shelf(4500.0, 7.0, true) } }
    private val played = FloatArray(2)
    private val deep = Array(2) { Biquad().apply { highPass(38.0) } }
    private val lowTap = Biquad().apply { lowPass(180.0) }
    private val highTap = Biquad().apply { highPass(2500.0) }
    private var tone: Tone? = null
    private var volume = 0f
    private var around = 0f

    var levels = Levels(0f, 0f, 0f); private set

    private fun tune(t: Tone) {
        if (t == tone) return
        tone = t
        bass.forEach { it.shelf(220.0, (t.bass - 0.5) * 18, false) }
        treble.forEach { it.shelf(3200.0, (t.treble - 0.5) * 18, true) }
        roll.forEach { it.lowPass(12000.0 - 7500.0 * t.warmth) }
    }

    /** [buf] is interleaved stereo in -1..1 and is replaced. [fade] is the sleep timer. */
    fun process(buf: FloatArray, frames: Int, t: Tone, fade: Float, record: Boolean = false, extra: ((Int) -> Float)? = null) {
        tune(t)
        var sum = 0f; var lo = 0f; var hi = 0f
        val goal = t.volume * t.volume * 1.12f * fade
        val aroundGoal = t.room * t.room * 1.12f * fade
        val muffle = if (shut > 0f) (1.0 - exp(-2 * PI * 14000.0 * (500.0 / 14000.0).pow(shut.toDouble()) / RATE)).toFloat() else 1f
        for (i in 0 until frames) {
            volume += (goal - volume) * 0.002f
            around += (aroundGoal - around) * 0.002f
            ambience?.step(t, beds)
            hall.run(if (record) (buf[i * 2] + buf[i * 2 + 1]) * 0.17f else 0f)
            val fx = extra?.invoke(i) ?: 0f
            // the turntable is never perfectly steady
            wow += 2 * PI * 0.55 / RATE
            flutter += 2 * PI * 6.3 / RATE
            val late = (90.0 + 46.0 * sin(wow) + 1.6 * sin(flutter)).toFloat()
            var peak = 0f
            for (c in 0..1) {
                tape[c][head] = buf[i * 2 + c]
                val at = (head - late + 2048f) % 2048f
                val k = at.toInt()
                val dry = tape[c][k] + (tape[c][(k + 1) % 2048] - tape[c][k]) * (at - k)
                val toned = treble[c].run(bass[c].run(dry))
                if (record) {
                    // a finished record is already mixed: one gentle valve, so it arrives as it was made
                    played[c] = roll[c].run(valve(honk[c].run(body[c].run(deep[c].run(toned))) * 0.8f, t.warmth * 0.75f))
                } else {
                    // two valve stages, then the transformer and the cone
                    val first = valve(honk[c].run(body[c].run(box[c].run(deep[c].run(air[c].run(toned))))) * 0.75f, t.warmth * 0.85f)
                    played[c] = cone[c].run(roll[c].run(valve(first, t.warmth)))
                }
                peak = maxOf(peak, abs(played[c]))
            }
            head = (head + 1) % 2048
            // the sag of a valve supply: loud moments are held back, which glues the band together
            envelope += (peak - envelope) * (if (peak > envelope) 0.0015f else 0.00012f)
            val glue = if (record) 1.5f else 1.55f * (if (envelope > 0.2f) (0.2f / envelope).toDouble().pow(0.3).toFloat() else 1f)
            if (record) { played[0] = played[0] * 0.92f + hall.left * 0.42f; played[1] = played[1] * 0.92f + hall.right * 0.42f }
            var mono = 0f
            for (c in 0..1) {
                val warm = played[c] * glue
                var out = warm * volume + beds[c] * around
                if (shut > 0f) { door[c] += muffle * (out - door[c]); out = door[c] } else door[c] = out
                out += fx * (0.35f + 0.65f * t.room)
                buf[i * 2 + c] = if (abs(out) < 0.9f) out else (if (out > 0) 1f else -1f) * (0.9f + 0.1f * tanh((abs(out) - 0.9f) * 10f))
                mono += warm * volume * 0.5f
            }
            sum += mono * mono
            val l = lowTap.run(mono); lo += l * l
            val h = highTap.run(mono); hi += h * h
        }
        levels = Levels(sqrt(sum / frames), sqrt(lo / frames), sqrt(hi / frames))
    }
}

/** The small noises of the set: a piano key, a knob detent, tuning between stations, and closing time. */
object Fx {
    /** A piano key: down with a clunk, the latch catching, the cabinet answering. */
    fun key(seed: Int = 4): FloatArray = make(0.32, seed, 2600.0) { t, n ->
        click(t, 0.0, n, 900.0, 170.0, 0.8) + click(t, 0.045, n, 1700.0, 96.0, 1.0) + sin(2 * PI * 62 * t) * exp(-t * 22) * 0.3
    }

    /** A detent: the spring ball drops in, then settles back once. */
    fun knob(seed: Int = 4): FloatArray = make(0.07, seed, 5200.0) { t, n -> click(t, 0.0, n, 2300.0, 310.0, 0.9) + click(t, 0.017, n, 3100.0, 420.0, 0.35) }

    /** A click that starts [at] seconds in: a snap of noise, a metal ring and the wood under it. */
    private fun click(t: Double, at: Double, n: Float, ring: Double, wood: Double, size: Double): Double {
        val x = t - at
        if (x < 0) return 0.0
        return (n * exp(-x * 900) * 0.7 + sin(2 * PI * ring * x) * exp(-x * 260) * 0.22 + sin(2 * PI * wood * x) * exp(-x * 90) * 0.3) * size
    }

    /** A cup put away at closing time. */
    fun cup(pitch: Double, level: Double): FloatArray = FloatArray(RATE / 2) {
        val t = it.toDouble() / RATE
        ((sin(2 * PI * pitch * t) + 0.6 * sin(2 * PI * pitch * 1.57 * t) + 0.3 * sin(2 * PI * pitch * 2.47 * t)) * exp(-t * 16) * level).toFloat()
    }

    /** The set switching itself off. */
    fun off(seed: Int = 1): FloatArray = make(0.2, seed, 8000.0) { t, n -> n * exp(-t * 700) * 0.3 + sin(2 * PI * 110 * t) * exp(-t * 40) * 0.2 }

    /** Between stations: soft static that swells, with a faraway whistle sliding through it. */
    fun tuning(seed: Int = 3): FloatArray = make(0.9, seed, 1500.0) { t, n ->
        val env = sin(PI * (t / 0.9)).pow(2.0)
        val whistle = sin(2 * PI * (500 * t + 260 * t * t)) * 0.03 + sin(2 * PI * 57 * t) * 0.04
        (n * 0.28 * (0.7 + 0.3 * sin(2 * PI * 11 * t)) + whistle) * env
    }

    private fun make(seconds: Double, seed: Int, top: Double, s: (Double, Float) -> Double): FloatArray {
        val soften = Biquad().apply { lowPass(top) }
        val r = Random(seed)
        val frames = (seconds * RATE).toInt()
        return FloatArray(frames) {
            val x = s(it.toDouble() / RATE, soften.run(r.nextFloat() * 2 - 1)).toFloat()
            valve(x, 0.45f) * minOf(1f, (frames - it) / 480f)
        }
    }
}

/** How long closing time takes at the end of the sleep timer. */
const val CLOSING = 40_000L

private fun closed(left: Long) = (1f - left.toFloat() / CLOSING).coerceIn(0f, 1f)

/** How much the music is turned down with [left] ms of the sleep timer to go: the door shuts first, then it fades. */
fun sleepFade(left: Long): Float = (1f - (closed(left) - 0.08f) / 0.88f).coerceIn(0f, 1f).pow(1.7f)

/** How far the top has shut, 0 open to 1 closed. */
fun sleepShut(left: Long): Float = (closed(left) / 0.67f).coerceIn(0f, 1f)

/** The sounds of closing time that fall between two readings of the sleep timer. */
fun closingCues(before: Long, left: Long): List<FloatArray> {
    val cues = listOf(29_000L to (1900.0 to 0.05), 20_000L to (2300.0 to 0.04), 19_400L to (1700.0 to 0.03), 10_000L to (2100.0 to 0.03))
    val out = cues.filter { before > it.first && left <= it.first }.map { Fx.cup(it.second.first, it.second.second) }
    return if (before > 0 && left <= 0) out + Fx.off() else out
}


/** A small wooden room: four combs into two all-passes each side. */
class Reverb {
    private class Comb(size: Int) {
        private val buf = FloatArray(size)
        private var at = 0
        private var damp = 0f
        fun run(x: Float): Float {
            val y = buf[at]
            damp += 0.55f * (y - damp)
            buf[at] = x + damp * 0.87f
            at = (at + 1) % buf.size
            return y
        }
    }

    private class AllPass(size: Int) {
        private val buf = FloatArray(size)
        private var at = 0
        fun run(x: Float): Float {
            val y = buf[at]
            buf[at] = x + y * 0.5f
            at = (at + 1) % buf.size
            return y - x
        }
    }

    private val combsL = arrayOf(Comb(1214), Comb(1293), Comb(1390), Comb(1476))
    private val combsR = arrayOf(Comb(1237), Comb(1316), Comb(1413), Comb(1499))
    private val passL = arrayOf(AllPass(605), AllPass(480))
    private val passR = arrayOf(AllPass(628), AllPass(503))
    var left = 0f; private set
    var right = 0f; private set

    fun run(x: Float) {
        var l = 0f
        var r = 0f
        for (c in combsL) l += c.run(x)
        for (c in combsR) r += c.run(x)
        for (p in passL) l = p.run(l)
        for (p in passR) r = p.run(r)
        left = l * 0.22f
        right = r * 0.22f
    }
}
