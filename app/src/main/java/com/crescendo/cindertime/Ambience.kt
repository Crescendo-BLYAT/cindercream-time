package com.crescendo.cindertime

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

// The room around the set, from real recordings (see assets/licenses/ambience.txt): random stretches, at random
// moments and levels, so it never comes round the same way twice.

/** The recordings, unpacked: interleaved stereo at [RATE]. */
class Clips(val rain: FloatArray, val thunder: FloatArray, val grooves: List<FloatArray>, val cafe: FloatArray, val espresso: FloatArray) {
    companion object {
        val Names = listOf("rain", "thunder", "groove1", "groove2", "groove3", "cafe", "espresso")
        fun of(load: (String) -> FloatArray) = Names.map(load).let { Clips(it[0], it[1], it.subList(2, 5), it[5], it[6]) }
    }
}

private fun rms(x: FloatArray): Float { var sum = 0.0; for (v in x) sum += (v * v).toDouble(); return sqrt(sum / x.size.coerceAtLeast(1)).toFloat() + 1e-9f }
private fun level(x: FloatArray, db: Float) = 10f.pow(db / 20) / rms(x)
private fun Random.between(a: Double, b: Double) = a + nextDouble() * (b - a)

/** A value that drifts to a new random place at random moments. */
private class Drift(private val low: Float, private val high: Float, private val every: Double) {
    var v = (low + high) / 2; private set
    private var goal = v
    private var left = 0
    fun step(rnd: Random): Float {
        if (left-- <= 0) { left = (RATE * every * rnd.between(0.5, 1.5)).toInt(); goal = low + rnd.nextFloat() * (high - low) }
        v += (goal - v) * 0.00004f
        return v
    }
}

/** One stretch of a recording with soft ends, played at [rate]. */
private class Grain(val src: FloatArray, val from: Double, val frames: Int, val rate: Double, val gain: Float, val fade: Int, val swap: Boolean) {
    var at = 0; private set
    val done get() = at >= frames
    val ending get() = at >= frames - fade
    fun add(out: FloatArray) {
        val where = from + at * rate
        val i = where.toInt()
        val f = (where - i).toFloat()
        val edge = minOf(at, frames - at, fade).toFloat() / fade
        val g = gain * sin(edge * PI.toFloat() / 2)
        if (i * 2 + 3 < src.size) for (c in 0..1) {
            val from = if (swap) 1 - c else c
            out[c] += (src[i * 2 + from] + (src[i * 2 + 2 + from] - src[i * 2 + from]) * f) * g
        }
        at++
    }
}

/** Random stretches of one recording, each cross-fading into the next. */
private class Stream(private val src: FloatArray, private val least: Double, private val most: Double, private val overlap: Double, private val skip: Double, db: Float) {
    private val gain = level(src, db)
    private var now: Grain? = null
    private var before: Grain? = null

    fun add(out: FloatArray, rnd: Random) {
        val current = now
        if (current == null || current.ending) {
            val total = src.size / 2
            val n = minOf((rnd.between(least, most) * RATE).toInt(), total - 2)
            val first = minOf((skip * RATE).toInt(), total - n - 1).coerceAtLeast(0)
            val s = first + rnd.nextInt((total - n - first).coerceAtLeast(1))
            before = current
            now = Grain(src, s.toDouble(), n, 1.0, gain * 10f.pow(rnd.between(-1.5, 1.5).toFloat() / 20), minOf((overlap * RATE).toInt(), n / 2), rnd.nextBoolean())
        }
        before?.let { if (it.done) before = null else it.add(out) }
        now!!.add(out)
    }
}

class Ambience(private val clips: Clips, seed: Long = System.nanoTime()) {
    private val rnd = Random(seed)
    private val rain = Stream(clips.rain, 6.0, 12.0, 2.0, 14.0, -39f)
    private val swell = Drift(0.6f, 1.35f, 5.0)
    private val cafe = Stream(clips.cafe, 9.0, 18.0, 2.5, 0.0, -39f)
    private val noise = clips.grooves.let { all ->
        val even = all.map { g -> val k = level(g, -30f); FloatArray(g.size) { g[it] * k } }
        FloatArray(even.sumOf { it.size }).also { joined -> var at = 0; for (g in even) { g.copyInto(joined, at); at += g.size } }
    }
    private val surface = Stream(noise, 0.3, 0.7, 0.12, 0.0, -56f)
    private val wear = Drift(0.15f, 1.2f, 4.0)
    private val ticks = ticksOf(clips.grooves)
    private val boom = level(clips.thunder, 0f)
    private var thunder: Grain? = null
    private var steam: Grain? = null
    private var tick: Grain? = null
    private var nextBoom = after(3.0, 9.0)
    private var nextSteam = after(8.0, 40.0)
    private var nextTick = after(0.05, 0.3)
    private var n = 0L
    private val bed = FloatArray(2)
    private val sum = FloatArray(2)

    private fun after(least: Double, most: Double) = (rnd.between(least, most) * RATE).toLong()

    /** Single clicks lifted out of the lead-in grooves, each with its own soft ends. */
    private fun ticksOf(grooves: List<FloatArray>): List<FloatArray> {
        val out = ArrayList<FloatArray>()
        for (g in grooves) {
            val peak = FloatArray(g.size / 2) { maxOf(abs(g[it * 2]), abs(g[it * 2 + 1])) }
            val floor = peak.copyOf().apply { sort() }[peak.size / 2]
            var i = 200
            while (i < peak.size - 600) {
                if (peak[i] > floor * 5 && (i - 100 until i + 100).all { peak[it] <= peak[i] }) {
                    out.add(g.copyOfRange((i - 96) * 2, (i + 400) * 2))
                    i += 600
                }
                i++
            }
        }
        return out
    }

    /** One frame of the room, as loud as the sliders say, into [out]. */
    fun step(t: Tone, out: FloatArray) {
        n++
        sum[0] = 0f; sum[1] = 0f
        fun mix(amount: Float, add: (FloatArray) -> Unit) {
            bed[0] = 0f; bed[1] = 0f
            add(bed)
            sum[0] += bed[0] * amount; sum[1] += bed[1] * amount
        }
        // the levels were set by ear at a slider of 0.6 and the usual volume
        val k = 2.65f
        if (t.rain > 0f) mix(t.rain * k) {
            rain.add(it, rnd)
            val s = swell.step(rnd)
            it[0] *= s; it[1] *= s
            if (n >= nextBoom) {
                val rate = rnd.between(0.75, 1.1)
                val frames = ((clips.thunder.size / 2 - 2) / rate).toInt()
                thunder = Grain(clips.thunder, 0.0, frames, rate, boom * 10f.pow(rnd.between(-35.0, -30.0).toFloat() / 20), minOf((2.5 * RATE).toInt(), frames / 2), false)
                nextBoom = n + after(19.0, 45.0)
            }
            thunder?.let { g -> if (g.done) thunder = null else g.add(it) }
        }
        if (t.crackle > 0f) mix(t.crackle * k) {
            surface.add(it, rnd)
            val w = wear.step(rnd)
            it[0] *= w; it[1] *= w
            if (n >= nextTick && ticks.isNotEmpty()) {
                val one = ticks[rnd.nextInt(ticks.size)]
                var peak = 1e-9f
                for (v in one) peak = maxOf(peak, abs(v))
                val loud = if (rnd.nextFloat() < 0.02f) 0.09f else rnd.between(0.004, 0.028).toFloat()
                tick = Grain(one, 0.0, one.size / 2 - 2, 1.0, loud / peak, 48, false)
                // ticks fall as dust does: at no interval in particular
                nextTick = n + (RATE * 0.16 * -ln(1.0 - rnd.nextDouble())).toLong() + 500
            }
            tick?.let { g -> if (g.done) tick = null else g.add(it) }
        }
        if (t.cafe > 0f) mix(t.cafe * k) {
            cafe.add(it, rnd)
            if (n >= nextSteam) {
                val frames = (rnd.between(3.0, 7.0) * RATE).toInt()
                val from = rnd.nextInt((clips.espresso.size / 2 - frames - 2).coerceAtLeast(1))
                steam = Grain(clips.espresso, from.toDouble(), frames, 1.0, level(clips.espresso, -40f), RATE, false)
                nextSteam = n + after(40.0, 120.0)
            }
            steam?.let { g -> if (g.done) steam = null else g.add(it) }
        }
        // no stray knock in a recording may jump out
        for (c in 0..1) out[c] = tanh(sum[c] / 0.3f) * 0.3f
    }
}
