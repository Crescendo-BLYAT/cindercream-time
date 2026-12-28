package com.crescendo.cindertime

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.pow

// Plays notes with recorded instruments from a SoundFont 2 file (GeneralUser GS). Pure Kotlin.

private const val KEY_RANGE = 43
private const val VEL_RANGE = 44

private class Zone(val gens: HashMap<Int, Int>) {
    fun lo(op: Int) = gens[op]?.let { it and 0xff } ?: 0
    fun hi(op: Int) = gens[op]?.let { (it shr 8) and 0xff } ?: 127
    fun covers(key: Int, vel: Int) = key in lo(KEY_RANGE)..hi(KEY_RANGE) && vel in lo(VEL_RANGE)..hi(VEL_RANGE)
}

private class SampleHeader(val start: Int, val end: Int, val loopStart: Int, val loopEnd: Int, val rate: Int, val pitch: Int, val correction: Int)

/** One sample ready to sound for one key: what to read, how fast, how loud and for how long. */
class Voice internal constructor(
    private val data: ShortBuffer, private var position: Double, private val end: Int, private val loopStart: Int, private val loopEnd: Int,
    private val looping: Boolean, private val step: Double, private val gain: Float, val left: Float, val right: Float,
    attack: Float, hold: Float, decay: Float, private val sustain: Float, release: Float, private val cutoff: Float, private var holdFrames: Int,
) {
    private val attackStep = 1f / (attack * RATE).coerceAtLeast(48f)
    private var holdLeft = (hold * RATE).toInt()
    private val decayFactor = 0.001f.pow(1f / (decay * RATE).coerceAtLeast(96f))
    private val releaseFactor = 0.001f.pow(1f / (release.coerceAtLeast(0.06f) * RATE))
    private var level = 0f
    private var stage = 0
    private var low = 0f

    var alive = true; private set

    /** The next mono frame. */
    fun next(): Float {
        if (holdFrames-- == 0) stage = 3
        when (stage) {
            0 -> { level += attackStep; if (level >= 1f) { level = 1f; stage = 1 } }
            1 -> if (holdLeft-- <= 0) stage = 2
            2 -> { level = sustain + (level - sustain) * decayFactor; if (level < 0.0004f) alive = false }
            else -> { level *= releaseFactor; if (level < 0.0004f) alive = false }
        }
        val i = position.toInt()
        if (i + 1 >= end) { alive = false; return 0f }
        val f = (position - i).toFloat()
        val s = (data.get(i) + (data.get(i + 1) - data.get(i)) * f) / 32768f
        position += step
        if (looping && position >= loopEnd) position -= (loopEnd - loopStart)
        low += cutoff * (s - low)
        return low * level * gain
    }
}

class SoundFont(file: ByteBuffer) {
    private val samples: ShortBuffer
    private val headers: List<SampleHeader>
    private val instruments: List<List<Zone>>
    /** bank shl 8 or program, to the preset's zones. */
    private val presets = HashMap<Int, List<Zone>>()

    init {
        val buf = file.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val chunks = HashMap<String, Pair<Int, Int>>()
        fun tag(at: Int) = String(ByteArray(4) { buf.get(at + it) }, Charsets.US_ASCII)
        fun walk(from: Int, to: Int) {
            var at = from
            while (at + 8 <= to) {
                val id = tag(at)
                val size = buf.getInt(at + 4)
                if (id == "LIST") walk(at + 12, at + 8 + size) else chunks[id] = (at + 8) to size
                at += 8 + size + (size and 1)
            }
        }
        require(tag(0) == "RIFF" && tag(8) == "sfbk") { "not a SoundFont" }
        walk(12, buf.limit())

        val (smpl, smplSize) = chunks.getValue("smpl")
        val view = buf.duplicate()
        view.position(smpl); view.limit(smpl + smplSize)
        samples = view.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

        fun <T> records(name: String, size: Int, read: (Int) -> T): List<T> {
            val (at, length) = chunks.getValue(name)
            return List(length / size) { read(at + it * size) }
        }
        fun u16(at: Int) = buf.getShort(at).toInt() and 0xffff
        headers = records("shdr", 46) { at ->
            SampleHeader(buf.getInt(at + 20), buf.getInt(at + 24), buf.getInt(at + 28), buf.getInt(at + 32), buf.getInt(at + 36), buf.get(at + 40).toInt() and 0xff, buf.get(at + 41).toInt())
        }
        fun gens(name: String) = records(name, 4) { u16(it) to u16(it + 2) }
        fun zones(bags: List<Int>, gens: List<Pair<Int, Int>>, from: Int, to: Int, terminal: Int): List<Zone> {
            val out = ArrayList<Zone>()
            var global = HashMap<Int, Int>()
            for (b in from until to) {
                val map = HashMap(global)
                for (g in bags[b] until bags[b + 1]) map[gens[g].first] = gens[g].second
                if (terminal in map) out.add(Zone(map)) else if (b == from) global = map
            }
            return out
        }
        val igen = gens("igen")
        val ibag = records("ibag", 4) { u16(it) }
        val inst = records("inst", 22) { u16(it + 20) }
        instruments = List(inst.size - 1) { zones(ibag, igen, inst[it], inst[it + 1], 53) }
        val pgen = gens("pgen")
        val pbag = records("pbag", 4) { u16(it) }
        val phdr = records("phdr", 38) { at -> Triple(u16(at + 20), u16(at + 22), u16(at + 24)) }
        for (i in 0 until phdr.size - 1) {
            val (program, bank, first) = phdr[i]
            presets[(bank shl 8) or program] = zones(pbag, pgen, first, phdr[i + 1].third, 41)
        }
    }

    private fun seconds(timecents: Int) = 2.0.pow(timecents.toShort() / 1200.0).toFloat()

    /** The voices for one note held for [frames]. [bank] 128 is the drum kits. */
    fun voices(bank: Int, program: Int, key: Int, velocity: Int, frames: Int): List<Voice> {
        val preset = presets[(bank shl 8) or program] ?: presets[bank shl 8] ?: return emptyList()
        val out = ArrayList<Voice>(2)
        for (p in preset) {
            if (!p.covers(key, velocity)) continue
            for (z in instruments[p.gens.getValue(41)]) {
                if (!z.covers(key, velocity)) continue
                // preset values are added on top of the instrument's
                fun gen(op: Int, default: Int = 0) = (z.gens[op]?.toShort()?.toInt() ?: default) + (p.gens[op]?.toShort()?.toInt() ?: 0)
                val h = headers[z.gens.getValue(53)]
                val start = h.start + gen(0) + gen(4) * 32768
                val end = h.end + gen(1) + gen(12) * 32768
                val loopStart = h.loopStart + gen(2) + gen(45) * 32768
                val loopEnd = h.loopEnd + gen(3) + gen(50) * 32768
                val root = z.gens[58]?.toShort()?.toInt()?.takeIf { it >= 0 } ?: h.pitch
                val cents = (key - root) * gen(56, 100) + gen(51) * 100 + gen(52) + h.correction
                val step = 2.0.pow(cents / 1200.0) * h.rate / RATE
                val level = 10.0.pow(-(gen(48) * 0.4) / 200.0).toFloat() * (velocity / 127f).pow(1.8f)
                val pan = (gen(17) / 1000f + 0.5f).coerceIn(0f, 1f)
                val fc = 8.176 * 2.0.pow(gen(8, 13500) / 1200.0)
                val drum = bank == 128
                // played softly is darker as well as quieter
                val soft = if (drum) fc else minOf(fc, 4500.0 + 14000.0 * (velocity / 127.0).pow(2.0))
                val cutoff = (1.0 - kotlin.math.exp(-2 * PI * soft / RATE)).toFloat().coerceIn(0.02f, 1f)
                val mode = gen(54) and 3
                out.add(
                    Voice(
                        samples, start.toDouble(), end, loopStart, loopEnd, (mode == 1 || mode == 3) && loopEnd > loopStart + 1,
                        step, level, kotlin.math.cos(pan * PI / 2).toFloat(), kotlin.math.sin(pan * PI / 2).toFloat(),
                        seconds(gen(34, -12000)), seconds(gen(35, -12000)), seconds(gen(36, -12000)),
                        10.0.pow(-gen(37).coerceAtLeast(0) / 200.0).toFloat(), seconds(gen(38, -12000)), cutoff,
                        // a drum rings for as long as it was recorded
                        if (drum) RATE * 4 else frames,
                    ),
                )
            }
        }
        return out
    }
}

/** The band's instruments: takes notes on a timeline and renders them as stereo with a little room. */
class Orchestra(private val font: SoundFont) {
    private class Waiting(val start: Long, val note: Note, val style: Style, val frames: Int)
    private class Sounding(val voice: Voice, val left: Float, val right: Float, val room: Float)

    private val waiting = java.util.PriorityQueue<Waiting>(64) { a, b -> a.start.compareTo(b.start) }
    private val sounding = ArrayList<Sounding>()
    private val reverb = Reverb()
    private val feel = kotlin.random.Random(3)
    var clock = 0L; private set

    val quiet get() = waiting.isEmpty() && sounding.isEmpty()

    /** [start] is in frames on this orchestra's clock. */
    fun schedule(start: Long, note: Note, style: Style, frames: Int) {
        // nobody lands exactly on the grid: a few milliseconds either way, the drums tighter than the rest
        val loose = if (note.channel == DRUMS) RATE / 400 else RATE / 110
        waiting.add(Waiting(maxOf(0, start + feel.nextInt(-loose, loose + 1)), note, style, frames))
    }

    fun clear() { waiting.clear(); sounding.clear() }

    private fun begin(w: Waiting) {
        val n = w.note
        val s = w.style
        val program = when (n.channel) { PIANO -> s.piano; BASS -> s.bass; LEAD -> s.lead; COMP -> s.comp; else -> s.kit }
        // how loud, where it sits and how much of the room it gets
        // in a bossa the guitar and flute stay soft, under the bass and the room
        val lift = if (s.groove != Groove.Bossa) 1f else if (n.channel == COMP) 0.7f else if (n.channel == LEAD) 0.65f else 1f
        val (level, pan, room) = when (n.channel) {
            PIANO -> Triple(0.85f, -0.22f, 0.3f)
            BASS -> Triple(1.05f, 0.02f, 0.06f)
            LEAD -> Triple(0.95f, 0.2f, 0.45f)
            COMP -> Triple(0.62f, -0.2f, 0.36f)
            else -> Triple(0.6f, 0.12f, 0.2f)
        }
        for (v in font.voices(if (n.channel == DRUMS) 128 else 0, program, n.pitch, n.velocity, w.frames)) {
            sounding.add(Sounding(v, lift * level * (v.left * (1f - pan)), lift * level * (v.right * (1f + pan)), room))
        }
        // never more than the phone can mix
        while (sounding.size > 56) sounding.removeAt(0)
    }

    /** Writes [frames] of interleaved stereo into [out]. */
    fun render(out: FloatArray, frames: Int) {
        for (i in 0 until frames) {
            while (waiting.peek()?.let { it.start <= clock } == true) begin(waiting.poll()!!)
            var l = 0f
            var r = 0f
            var send = 0f
            var j = 0
            while (j < sounding.size) {
                val s = sounding[j]
                val x = s.voice.next() * 0.55f
                l += x * s.left
                r += x * s.right
                send += x * s.room
                if (s.voice.alive) j++ else sounding.removeAt(j)
            }
            reverb.run(send)
            // a narrow stage, as the café records have it
            val mid = (l + reverb.left + r + reverb.right) * 0.5f
            val side = (l + reverb.left - r - reverb.right) * 0.5f * 0.4f
            out[i * 2] = (mid + side) * 1.7f
            out[i * 2 + 1] = (mid - side) * 1.7f
            clock++
        }
    }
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
            buf[at] = x + damp * 0.8f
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
