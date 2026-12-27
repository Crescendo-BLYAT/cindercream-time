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
    val warmth: Float = 0.5f,
    val rain: Float = 0.25f,
    val crackle: Float = 0.2f,
    val cafe: Float = 0.15f,
)

/** How loud the last block was, for the valves. */
class Levels(val all: Float, val low: Float, val high: Float)

/** Music in, finished stereo out: tone controls, the valve stage, then the room around it. */
class Chain(private val rnd: Random = Random(7)) {
    private val bass = Array(2) { Biquad() }
    private val treble = Array(2) { Biquad() }
    private val roll = Array(2) { Biquad().apply { lowPass(11000.0) } }
    private val rainHi = Array(2) { Biquad().apply { highPass(900.0) } }
    private val rainLo = Array(2) { Biquad().apply { lowPass(5200.0) } }
    private val room = Biquad().apply { lowPass(320.0) }
    private val clink = Biquad().apply { highPass(1500.0) }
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
    }

    private fun noise() = rnd.nextFloat() * 2f - 1f

    /** [buf] is interleaved stereo in -1..1 and is replaced. [fade] is the sleep timer. */
    fun process(buf: FloatArray, frames: Int, t: Tone, fade: Float, extra: ((Int) -> Float)? = null) {
        tune(t)
        var sum = 0f; var lo = 0f; var hi = 0f
        val goal = t.volume * t.volume * 1.4f * fade
        for (i in 0 until frames) {
            volume += (goal - volume) * 0.002f
            // crackle: rare little ticks of the needle, both ears
            if (rnd.nextFloat() < t.crackle * 0.0004f) {
                pop = noise() * (0.05f + rnd.nextFloat() * 0.18f) * (0.4f + t.crackle)
                popDecay = 0.55f + rnd.nextFloat() * 0.4f
            }
            pop *= popDecay
            val hiss = noise() * 0.0035f * t.crackle
            swell += (noise() - swell) * 0.00003f
            val murmur = room.run(noise()) * t.cafe * (0.22f + abs(swell) * 4f)
            val tick = if (rnd.nextFloat() < t.cafe * 0.000012f) noise() * 0.25f else 0f
            val cups = clink.run(tick)
            val fx = extra?.invoke(i) ?: 0f
            var mono = 0f
            for (c in 0..1) {
                val dry = buf[i * 2 + c]
                val shaped = treble[c].run(bass[c].run(dry))
                val warm = roll[c].run(valve(shaped, t.warmth))
                val rain = rainLo[c].run(rainHi[c].run(noise())) * t.rain * 0.11f
                val out = (warm + (rain + murmur + cups + pop + hiss)) * volume + fx * (0.35f + 0.65f * t.volume)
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

/** The small noises of the set: a bakelite key, a knob detent, tuning between stations. */
object Fx {
    fun key(seed: Int = 1): FloatArray = make(0.16, seed) { t, n, f ->
        val body = sin(2 * PI * 95 * t) * exp(-t * 38) * 0.5 + sin(2 * PI * 210 * t) * exp(-t * 60) * 0.2
        val snap = f.run(n) * exp(-t * 220) * 0.35
        (body + snap).toFloat()
    }

    fun knob(seed: Int = 2): FloatArray = make(0.035, seed) { t, n, f -> (f.run(n) * exp(-t * 300) * 0.22 + sin(2 * PI * 340 * t) * exp(-t * 200) * 0.1).toFloat() }

    fun tuning(seed: Int = 3): FloatArray = make(0.7, seed) { t, n, f ->
        val env = sin(PI * (t / 0.7)).pow(2.0)
        val whistle = sin(2 * PI * (600 * t + 500 * t * t)) * 0.025
        ((f.run(n) * 0.11 + whistle) * env).toFloat()
    }

    private fun make(seconds: Double, seed: Int, s: (Double, Float, Biquad) -> Float): FloatArray {
        val f = Biquad().apply { lowPass(2600.0) }
        val r = Random(seed)
        return FloatArray((seconds * RATE).toInt()) { val x = s(it.toDouble() / RATE, r.nextFloat() * 2 - 1, f); (tanh(x * 1.6f) / 1.6f) }
    }
}

/** How much the music is turned down with [left] ms of the sleep timer to go; it fades over the last 40 s. */
fun sleepFade(left: Long): Float = (left / 40000f).coerceIn(0f, 1f)
