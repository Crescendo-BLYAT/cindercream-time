package com.crescendo.cindertime

import kotlin.random.Random

// The band. A small AI model (SkyTNT midi-model, Apache-2.0) writes the piano and the lead, note by note,
// on the phone; a few lines of code keep the bass and drums on the same chords. Pure Kotlin.

/** One note. [at] and [length] are in sixteenths of a beat. */
data class Note(val at: Int, val channel: Int, val pitch: Int, val velocity: Int, val length: Int)

const val PIANO = 0
const val BASS = 1
const val LEAD = 2
const val COMP = 3
const val DRUMS = 9

private val Major = intArrayOf(0, 2, 4, 5, 7, 9, 11)

/** A chord: [root] in semitones above the key, its tones and the scale that fits over it. */
class Chord(val root: Int, val tones: IntArray, val scale: IntArray)

private fun maj7(r: Int) = Chord(r, intArrayOf(0, 4, 7, 11), Major)
private fun m7(r: Int) = Chord(r, intArrayOf(0, 3, 7, 10), intArrayOf(0, 2, 3, 5, 7, 9, 10))
private fun dom(r: Int) = Chord(r, intArrayOf(0, 4, 7, 10), intArrayOf(0, 2, 4, 5, 7, 9, 10))
private fun half(r: Int) = Chord(r, intArrayOf(0, 3, 6, 10), intArrayOf(0, 1, 3, 5, 6, 8, 10))

enum class Groove { Brushes, Bossa, Lofi, Swing }

/** How one station plays. Patches are General MIDI numbers. */
class Style(
    val bpm: IntRange, val groove: Groove, val piano: Int, val lead: Int, val comp: Int,
    val bass: Int, val kit: Int, val forms: List<List<Chord>>,
)

private val turnaround = listOf(m7(2), dom(7), maj7(0), dom(9), m7(2), dom(7), maj7(0), maj7(0))
private val drifting = listOf(maj7(5), m7(4), m7(2), maj7(0), maj7(5), dom(4), m7(9), dom(7))
private val minorish = listOf(half(11), dom(4), m7(9), m7(9), m7(2), dom(7), maj7(0), dom(4))
private val rising = listOf(maj7(0), m7(2), m7(4), dom(9), m7(2), dom(7), m7(4), dom(9))

val Styles = mapOf(
    "rain" to Style(64..72, Groove.Brushes, 0, 59, 4, 32, 40, listOf(turnaround, minorish, drifting)),
    "bossa" to Style(84..94, Groove.Bossa, 0, 73, 24, 32, 0, listOf(turnaround, rising, drifting)),
    "keys" to Style(72..80, Groove.Lofi, 4, 11, 4, 33, 8, listOf(drifting, rising, turnaround)),
    "trio" to Style(92..108, Groove.Swing, 0, 0, 0, 32, 40, listOf(turnaround, minorish, rising)),
)

private val Adjectives = listOf("Amber", "Velvet", "Quiet", "Midnight", "Smoky", "Honey", "Copper", "Sleepy", "Slow", "Walnut", "Cinnamon", "Rainy", "Late", "Warm")
private val Nouns = listOf("Saucer", "Window", "Tram", "Lantern", "Pour", "Corner", "Ember", "Spoon", "Terrace", "Stair", "Cup", "Alley", "Letter", "Moon")

/** The plan of one record: key, tempo, chords, and the parts that code plays itself. */
class Tune(val style: Style, seed: Long, val bars: Int = 32) {
    private val rnd = Random(seed)
    val key = listOf(0, 3, 5, 7, 8, 10)[rnd.nextInt(6)]
    val bpm = style.bpm.first + rnd.nextInt(style.bpm.last - style.bpm.first + 1)
    val name = "${Adjectives[rnd.nextInt(Adjectives.size)]} ${Nouns[rnd.nextInt(Nouns.size)]}"
    private val form = style.forms[rnd.nextInt(style.forms.size)]

    fun chord(bar: Int): Chord = if (bar >= bars - 1) maj7(0) else form[bar % form.size]

    /** Bass, drums and the soft chords under one bar. The last bar holds and lets the record end. */
    fun rhythm(bar: Int): List<Note> {
        val out = ArrayList<Note>()
        val at = bar * 64
        val c = chord(bar)
        val root = (key + c.root) % 12
        fun add(off: Int, ch: Int, pitch: Int, vel: Int, len: Int) {
            out.add(Note((at + off).coerceAtLeast(0), ch, pitch, (vel + rnd.nextInt(-5, 6)).coerceIn(1, 127), len))
        }
        fun bass(off: Int, semis: Int, vel: Int, len: Int) = add(off, BASS, 36 + (root + semis) % 12, vel, len)
        fun voicing(off: Int, vel: Int, len: Int) {
            // rootless: third, seventh and ninth around middle C
            for ((i, semis) in intArrayOf(c.tones[1], c.tones[3], 14).withIndex()) {
                var p = 48 + (root + semis) % 12
                if (p < 53) p += 12
                add(off + i, COMP, p, vel, len)
            }
        }
        if (bar == bars - 1) {
            bass(0, 0, 70, 120)
            voicing(2, 52, 140)
            add(0, DRUMS, 51, 46, 16)
            return out
        }
        val next = (key + chord(bar + 1).root) % 12
        val approach = (next - root + 12 + if (rnd.nextBoolean()) 1 else -1) % 12
        when (style.groove) {
            Groove.Brushes -> {
                bass(0, 0, 72, 28); bass(32, c.tones[2], 62, 20); bass(56, approach, 56, 7)
                voicing(2, 40, 56)
                for (b in 0..3) add(b * 16, DRUMS, 38, if (b % 2 == 1) 40 else 24, 14)
                for (b in listOf(1, 3)) { add(b * 16, DRUMS, 44, 38, 4); add(b * 16 + 11, DRUMS, 51, 26, 4) }
                for (b in 0..3) add(b * 16, DRUMS, 51, 34, 8)
            }
            Groove.Bossa -> {
                for (half in 0..1) { bass(half * 32, 0, 70, 20); bass(half * 32 + 24, c.tones[2], 54, 7) }
                for (off in intArrayOf(0, 12, 24, 40, 52)) voicing(off + 1, 46, 10)
                for (off in 0 until 64 step 8) add(off, DRUMS, 70, if (off % 16 == 0) 34 else 22, 4)
                for (off in intArrayOf(0, 12, 24, 40, 52)) add(off, DRUMS, 37, 34, 4)
                for (half in 0..1) { add(half * 32, DRUMS, 36, 40, 6); add(half * 32 + 24, DRUMS, 36, 30, 4) }
            }
            Groove.Lofi -> {
                bass(0, 0, 74, 22); bass(26, 0, 52, 5); bass(40, c.tones[2], 58, 18)
                voicing(3, 46, 52)
                for (off in intArrayOf(0, 26, 42)) add(off, DRUMS, 36, if (off == 0) 62 else 48, 6)
                for (b in listOf(1, 3)) add(b * 16 + 1, DRUMS, 38, 48, 8)
                // a lazy swing: the off beats come late
                for (b in 0..3) { add(b * 16, DRUMS, 42, 32, 3); add(b * 16 + 10, DRUMS, 42, 22, 3) }
            }
            Groove.Swing -> {
                bass(0, 0, 72, 14); bass(16, c.tones[1], 62, 14); bass(32, c.tones[2], 66, 14); bass(48, approach, 62, 14)
                if (bar % 2 == 0) { voicing(1, 40, 20); voicing(43, 34, 12) } else voicing(27, 40, 18)
                for (b in 0..3) add(b * 16, DRUMS, 51, 40, 8)
                for (b in listOf(1, 3)) { add(b * 16 + 11, DRUMS, 51, 30, 5); add(b * 16, DRUMS, 44, 36, 4) }
            }
        }
        return out
    }
}

/** The model's vocabulary (tokenizer "v2"): a pad, start and end, the event kinds, then each parameter's values. */
object Tokens {
    const val PAD = 0
    const val BOS = 1
    private const val NOTE = 3
    private const val PATCH = 4
    private const val TEMPO = 6
    private const val TIMESIG = 7
    const val TIME1 = 9
    const val TIME2 = TIME1 + 128
    const val DURATION = TIME2 + 16
    const val TRACK = DURATION + 2048
    const val CHANNEL = TRACK + 128
    const val PITCH = CHANNEL + 16
    const val VELOCITY = PITCH + 128
    const val PATCHES = VELOCITY + 128
    private const val BPM = PATCHES + 128 + 128 + 128
    private const val NN = BPM + 384
    private const val DD = NN + 16

    private fun row(vararg t: Int) = IntArray(8) { if (it < t.size) t[it] else PAD }
    fun start() = row(BOS)
    fun timeSignature() = row(TIMESIG, TIME1, TIME2, TRACK, NN + 3, DD + 1)
    fun tempo(bpm: Int) = row(TEMPO, TIME1, TIME2, TRACK, BPM + bpm)
    fun patch(track: Int, channel: Int, patch: Int) = row(PATCH, TIME1, TIME2, TRACK + track, CHANNEL + channel, PATCHES + patch)
    fun note(beatsOn: Int, sixteenth: Int, channel: Int, pitch: Int, velocity: Int, length: Int) =
        row(NOTE, TIME1 + beatsOn, TIME2 + sixteenth, TRACK + if (channel == PIANO) 1 else 2, CHANNEL + channel, PITCH + pitch, VELOCITY + velocity, DURATION + length)
    const val NOTE_EVENT = NOTE
}

/** The model behind an interface, so the band is tested without it. */
interface Brain {
    /** Forget everything and read [rows]. */
    fun begin(rows: List<IntArray>)

    /** Write one event of 8 tokens. [choose] is called for each token in turn with the model's raw scores. */
    fun next(choose: (step: Int, row: IntArray, scores: FloatArray) -> Int): IntArray
}

/** Picks one of the [allowed] tokens: the usual temperature and top-k. */
fun pick(scores: FloatArray, allowed: IntArray, temperature: Float, topK: Int, rnd: Random): Int {
    val best = allowed.sortedByDescending { scores[it] }.take(topK)
    val top = scores[best[0]]
    val weights = best.map { kotlin.math.exp(((scores[it] - top) / temperature).toDouble()) }
    var r = rnd.nextDouble() * weights.sum()
    for (i in best.indices) { r -= weights[i]; if (r <= 0) return best[i] }
    return best.last()
}

/** Plays a [tune]: asks the [brain] for the piano and lead, and hands out the whole band bar by bar. */
class Band(private val tune: Tune, private val brain: Brain, seed: Long = 1) {
    private val rnd = Random(seed)
    private var bar = 0
    /** Where the model has got to, in sixteenths. */
    private var clock = 0
    private var written = ArrayList<Note>()
    private var started = false

    val finished get() = bar >= tune.bars

    private fun start() {
        started = true
        val rows = arrayListOf(
            Tokens.start(), Tokens.timeSignature(), Tokens.tempo(tune.bpm),
            Tokens.patch(1, PIANO, tune.style.piano), Tokens.patch(2, LEAD, tune.style.lead),
        )
        // two bars written by hand so the model hears the key, the chords and the feel
        var beat = 0
        for (b in 0..1) {
            val c = tune.chord(b)
            val root = (tune.key + c.root) % 12
            val notes = ArrayList<Note>()
            for (i in 0..2) notes.add(Note(b * 64 + i, PIANO, 52 + (root + c.tones[i + 1] - 52 % 12 + 12) % 12, 50, 28))
            val motif = if (b == 0) listOf(16 to 2, 26 to 1, 32 to 3, 52 to 2) else listOf(8 to 1, 20 to 0, 32 to 1)
            for ((off, tone) in motif) notes.add(Note(b * 64 + off, LEAD, 67 + (root + c.tones[tone] - 67 % 12 + 24) % 12, 66, 10))
            for (n in notes.sortedBy { it.at }) {
                rows.add(Tokens.note(n.at / 16 - beat, n.at % 16, n.channel, n.pitch, n.velocity, n.length))
                beat = n.at / 16
                written.add(n)
            }
            clock = (b + 1) * 64 - 16
        }
        brain.begin(rows)
    }

    private fun allowed(step: Int, row: IntArray): IntArray {
        fun range(base: Int, from: Int, to: Int) = IntArray(to - from + 1) { base + from + it }
        return when (step) {
            0 -> intArrayOf(Tokens.NOTE_EVENT)
            1 -> range(Tokens.TIME1, 0, 1)
            2 -> range(Tokens.TIME2, 0, 15)
            3 -> range(Tokens.TRACK, 1, 2)
            4 -> intArrayOf(Tokens.CHANNEL + PIANO, Tokens.CHANNEL + LEAD)
            5 -> {
                // only notes of the chord's scale, and only chord tones on the strong beats
                val at = time(row)
                val c = tune.chord(at / 64)
                val set = if (at % 32 < 4) c.tones else c.scale
                val lead = row[4] == Tokens.CHANNEL + LEAD
                val range = if (lead) 62..84 else 50..76
                range.filter { p -> set.any { (tune.key + c.root + it) % 12 == p % 12 } }.map { Tokens.PITCH + it }.toIntArray()
            }
            6 -> if (row[4] == Tokens.CHANNEL + LEAD) range(Tokens.VELOCITY, 52, 90) else range(Tokens.VELOCITY, 34, 66)
            7 -> range(Tokens.DURATION, 3, 40)
            else -> intArrayOf(Tokens.PAD)
        }
    }

    private fun time(row: IntArray) = ((clock / 16) + (row[1] - Tokens.TIME1)) * 16 + (row[2] - Tokens.TIME2)

    /** The notes that start in the next bar, or null when the record is over. */
    fun nextBar(): List<Note>? {
        if (finished) return null
        if (!started) start()
        val end = (bar + 1) * 64
        // the last bar is a held chord: the soloist stops before it
        var budget = 48
        while (bar < tune.bars - 1 && clock < end && budget-- > 0) {
            val row = brain.next { step, row, scores ->
                pick(scores, allowed(step, row), 0.95f, 12, rnd)
            }
            val at = maxOf(time(row), clock - clock % 16)
            clock = maxOf(clock, at)
            written.add(Note(at, row[4] - Tokens.CHANNEL, row[5] - Tokens.PITCH, row[6] - Tokens.VELOCITY, row[7] - Tokens.DURATION))
        }
        // a model that keeps stacking notes on one beat is moved along
        if (budget < 0) clock = end
        val due = written.filter { it.at < end } + tune.rhythm(bar)
        written = ArrayList(written.filter { it.at >= end })
        bar++
        return due.sortedBy { it.at }
    }
}
