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
    private val roll = Array(2) { Biquad().apply { lowPass(9500.0) } }
    private val box = Array(2) { Biquad().apply { peak(150.0, 0.8, 2.5) } }
    private val deep = Array(2) { Biquad().apply { highPass(38.0) } }
    private val drop = Array(2) { Drop() }
    private var chatter = 0f
    private var cup = 0.0
    private var cupLevel = 0f
    private val rainHi = Array(2) { Biquad().apply { highPass(500.0) } }
    private val rainLo = Array(2) { Biquad().apply { lowPass(2600.0) } }
    private val room = Biquad().apply { peak(420.0, 1.2, 9.0) }
    private val roomTop = Biquad().apply { lowPass(700.0) }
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
            // the cafe: voices too far off to make out, and now and then a cup set down
            swell += (noise() - swell) * 0.00003f
            chatter += (noise() - chatter) * 0.0006f
            val murmur = roomTop.run(room.run(noise())) * t.cafe * (0.02f + abs(swell) * 0.9f + abs(chatter) * 0.6f)
            if (rnd.nextFloat() < t.cafe * 0.000006f) { cup = 0.0; cupLevel = 0.03f + rnd.nextFloat() * 0.04f }
            cup += 1.0 / RATE
            cupLevel *= 0.9993f
            val cups = if (cupLevel > 0.0005f) (sin(2 * PI * 2310 * cup) + 0.6 * sin(2 * PI * 3570 * cup)).toFloat() * cupLevel else 0f
            val fx = extra?.invoke(i) ?: 0f
            var mono = 0f
            for (c in 0..1) {
                val dry = buf[i * 2 + c]
                val shaped = treble[c].run(bass[c].run(dry))
                val warm = roll[c].run(valve(box[c].run(deep[c].run(shaped)), t.warmth))
                val rain = (rainLo[c].run(rainHi[c].run(noise())) * 0.07f + drop[c].run(rnd) * 0.5f) * t.rain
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

/** Single drops on the window: short falling blips, each its own pitch. */
private class Drop {
    private var phase = 0.0
    private var hz = 2000.0
    private var level = 0f
    fun run(rnd: Random): Float {
        if (rnd.nextFloat() < 0.0007f) { hz = 900.0 + rnd.nextDouble() * 2600.0; level = 0.01f + rnd.nextFloat() * rnd.nextFloat() * 0.09f }
        if (level < 0.0004f) return 0f
        phase += 2 * PI * hz / RATE
        hz *= 0.9996
        level *= 0.995f
        return sin(phase).toFloat() * level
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
