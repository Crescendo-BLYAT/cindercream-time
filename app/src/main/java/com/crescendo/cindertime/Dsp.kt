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

class Chain(private val rnd: Random = Random(7)) {
    private val bass = Array(2) { Biquad() }
    private val treble = Array(2) { Biquad() }
    private val roll = Array(2) { Biquad() }
    private val box = Array(2) { Biquad().apply { peak(180.0, 0.7, 3.0) } }
    // the output transformer and a paper cone: a presence dip where small speakers turn harsh
    private val cone = Array(2) { Biquad().apply { peak(3300.0, 0.9, -1.0) } }
    private val tape = Array(2) { FloatArray(2048) }
    private var head = 0
    private var wow = 0.0
    private var flutter = 0.0
    private var envelope = 0f
    private val air = Array(2) { Biquad().apply { shelf(4500.0, 11.0, true) } }
    private val played = FloatArray(2)
    private val deep = Array(2) { Biquad().apply { highPass(38.0) } }
    private val drop = Array(2) { Drop() }
    private val talkers = Array(5) { Talker(it) }
    private val tick = Array(2) { Biquad().apply { lowPass(4200.0) } }
    private var chatter = 0f
    private var cup = 0.0
    private var cupLevel = 0f
    private val rainHi = Array(2) { Biquad().apply { highPass(500.0) } }
    private val rainLo = Array(2) { Biquad().apply { lowPass(2600.0) } }
    private val roomTop = Biquad().apply { lowPass(1100.0) }
    private val lowTap = Biquad().apply { lowPass(180.0) }
    private val highTap = Biquad().apply { highPass(2500.0) }
    private var tone: Tone? = null
    private var pop = 0f
    private var popDecay = 0.9f
    private var swell = 0f
    private var volume = 0f

    var levels = Levels(0f, 0f, 0f); private set

    private fun tune(t: Tone) {
        if (t == tone) return
        tone = t
        bass.forEach { it.shelf(220.0, (t.bass - 0.5) * 18, false) }
        treble.forEach { it.shelf(3200.0, (t.treble - 0.5) * 18, true) }
        roll.forEach { it.lowPass(17000.0 - 4000.0 * t.warmth) }
    }

    private fun noise() = rnd.nextFloat() * 2f - 1f

    /** [buf] is interleaved stereo in -1..1 and is replaced. [fade] is the sleep timer. */
    fun process(buf: FloatArray, frames: Int, t: Tone, fade: Float, record: Boolean = false, extra: ((Int) -> Float)? = null) {
        tune(t)
        var sum = 0f; var lo = 0f; var hi = 0f
        val goal = t.volume * t.volume * 1.4f * fade
        for (i in 0 until frames) {
            volume += (goal - volume) * 0.002f
            // crackle: little ticks of the needle, now and then a duller pop
            if (rnd.nextFloat() < t.crackle * 0.00035f) {
                val big = rnd.nextFloat() < 0.04f
                pop = noise() * (if (big) 0.22f else 0.02f + rnd.nextFloat() * rnd.nextFloat() * 0.12f) * (0.4f + t.crackle)
                popDecay = if (big) 0.985f else 0.5f + rnd.nextFloat() * 0.4f
            }
            pop *= popDecay
            val hiss = noise() * 0.0025f * t.crackle
            // the cafe: a few talkers too far off to make out, and now and then a cup set down on its saucer
            var babble = 0f
            for (v in talkers) babble += v.run(rnd)
            val murmur = roomTop.run(babble) * t.cafe
            if (rnd.nextFloat() < t.cafe * 0.000004f) { cup = 0.0; cupLevel = 0.012f + rnd.nextFloat() * 0.02f }
            cup += 1.0 / RATE
            cupLevel *= 0.9988f
            val cups = if (cupLevel > 0.0003f) (sin(2 * PI * 1870 * cup) + 0.7 * sin(2 * PI * 2930 * cup) + 0.4 * sin(2 * PI * 4610 * cup)).toFloat() * cupLevel else 0f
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
                    played[c] = roll[c].run(valve(deep[c].run(toned), t.warmth * 0.3f))
                } else {
                    // two valve stages, then the transformer and the cone
                    val first = valve(box[c].run(deep[c].run(air[c].run(toned))), t.warmth * 0.7f)
                    played[c] = cone[c].run(roll[c].run(valve(first, t.warmth)))
                }
                peak = maxOf(peak, abs(played[c]))
            }
            head = (head + 1) % 2048
            // the sag of a valve supply: loud moments are held back, which glues the band together
            envelope += (peak - envelope) * (if (peak > envelope) 0.0015f else 0.00012f)
            val glue = if (record) 1.5f else 1.55f * (if (envelope > 0.2f) (0.2f / envelope).toDouble().pow(0.3).toFloat() else 1f)
            var mono = 0f
            for (c in 0..1) {
                val warm = played[c] * glue
                val rain = (rainLo[c].run(rainHi[c].run(noise())) * 0.06f + drop[c].run(rnd)) * t.rain
                val out = (warm + (rain + murmur + cups + tick[c].run(pop) + hiss)) * volume + fx * (0.35f + 0.65f * t.volume)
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

/** Single drops on the window: tiny bursts of noise ringing a pane at its own pitch each time. */
private class Drop {
    private var y1 = 0f
    private var y2 = 0f
    private var c = 0f
    private var burst = 0f
    fun run(rnd: Random): Float {
        if (rnd.nextFloat() < 0.0016f) {
            c = (2 * 0.93 * cos(2 * PI * (700.0 + rnd.nextDouble() * 3400.0) / RATE)).toFloat()
            burst = rnd.nextFloat() * rnd.nextFloat() * rnd.nextFloat() * 0.07f
        }
        val x = if (burst > 0.0002f) burst * (rnd.nextFloat() * 2f - 1f) else 0f
        burst *= 0.97f
        val y = x + c * y1 - 0.8649f * y2
        y2 = y1
        y1 = y
        return y * 0.5f
    }
}

/** One far-off voice: a buzz through a moving vowel, in syllables with pauses between sentences. */
private class Talker(n: Int) {
    private val pitch = 105.0 + 34.0 * n
    private val formant = Biquad()
    private var phase = 0.0
    private var level = 0f
    private var goal = 0f
    private var left = 0
    fun run(rnd: Random): Float {
        if (left-- <= 0) {
            left = RATE / 9 + rnd.nextInt(RATE / 6)
            goal = if (rnd.nextFloat() < 0.4f) 0f else 0.3f + rnd.nextFloat() * 0.7f
            formant.peak(350.0 + rnd.nextDouble() * 650.0, 3.0, 14.0)
        }
        level += (goal - level) * 0.0007f
        phase += pitch / RATE
        if (phase >= 1) phase -= 1.0
        val buzz = (phase - 0.5).toFloat() * 0.6f + (rnd.nextFloat() - 0.5f) * 0.5f
        return formant.run(buzz) * level * 0.012f
    }
}

/** The small noises of the set: a bakelite key, a knob detent, tuning between stations. */
object Fx {
    /** A wooden thock: a heavy bakelite key landing in its cabinet. */
    fun key(seed: Int = 1): FloatArray = make(0.22, seed, 700.0) { t, n ->
        sin(2 * PI * 78 * t) * exp(-t * 30) * 0.55 + sin(2 * PI * 163 * t) * exp(-t * 46) * 0.25 +
            sin(2 * PI * 420 * t) * exp(-t * 95) * 0.1 + n * exp(-t * 130) * 0.5
    }

    fun knob(seed: Int = 2): FloatArray = make(0.05, seed, 1200.0) { t, n -> n * exp(-t * 260) * 0.35 + sin(2 * PI * 260 * t) * exp(-t * 140) * 0.14 }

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
            valve(x, 0.6f) * minOf(1f, (frames - it) / 480f)
        }
    }
}

/** How much the music is turned down with [left] ms of the sleep timer to go; it fades over the last 40 s. */
fun sleepFade(left: Long): Float = (left / 40000f).coerceIn(0f, 1f)
