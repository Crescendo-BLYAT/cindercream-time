package com.crescendo.cindertime

import kotlin.random.Random

// The band. A small AI model (SkyTNT midi-model, Apache-2.0) writes the tune, note by note, on the phone;
// code gives it a shape (phrases that leave room and come round again) and plays the chords, bass and
// drums underneath. Pure Kotlin.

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
    "bossa" to Style(92..104, Groove.Bossa, 0, 66, 24, 32, 0, listOf(turnaround, rising, drifting)),
    "keys" to Style(72..80, Groove.Lofi, 4, 11, 4, 33, 8, listOf(drifting, rising, turnaround)),
    "trio" to Style(88..104, Groove.Swing, 0, 0, 0, 32, 40, listOf(turnaround, minorish, rising)),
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

    /** Where the last chord was voiced, so the next one moves as little as a pianist's hand would. */
    private var hand = 60.0

    /** Third, fifth or seventh, and ninth, each in the octave nearest to where the hand already is. */
    private fun voice(root: Int, c: Chord): List<Int> {
        val pitches = intArrayOf(c.tones[1], c.tones[3], 14, c.tones[2]).map { semis ->
            val pc = (root + semis) % 12
            (48..74).filter { it % 12 == pc }.minBy { kotlin.math.abs(it - hand) }
        }.distinct().sorted()
        hand = (pitches.average() * 0.7 + 60 * 0.3)
        return pitches
    }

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
        val chord = voice(root, c)
        fun voicing(off: Int, vel: Int, len: Int) {
            // rolled from the bottom, the top note a touch louder
            for ((i, p) in chord.withIndex()) add(off + i, COMP, p, if (i == chord.lastIndex) vel + 6 else vel - 3, len)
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
                // the upright bass: a long one, the fifth picked up just before the half bar
                bass(0, 0, 72, 22); bass(24, c.tones[2], 48, 6); bass(32, c.tones[2], 66, 22); bass(56, 0, 46, 6)
                // the guitarist's thumb keeps the beat low down, the fingers push against it over two bars
                for (b in 0..3) add(b * 16, COMP, 40 + (root - 4 + 12 + if (b % 2 == 1) c.tones[2] else 0) % 12, if (b % 2 == 0) 52 else 44, 12)
                val fingers = if (bar % 2 == 0) intArrayOf(0, 12, 24, 40, 52) else intArrayOf(8, 20, 32, 44, 56)
                for (off in fingers) voicing(off, 58, 9)
                // shaker and rim click, well behind the guitar
                for (off in 0 until 64 step 4) add(off, DRUMS, 70, if (off % 16 == 12) 30 else if (off % 8 == 0) 22 else 14, 3)
                for (off in if (bar % 2 == 0) intArrayOf(0, 12, 24, 40, 52) else intArrayOf(8, 20, 40, 52)) add(off, DRUMS, 37, 26, 4)
                for (half in 0..1) { add(half * 32, DRUMS, 36, 30, 6); add(half * 32 + 24, DRUMS, 36, 20, 4) }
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
                // a walking bass: the root, a step, a chord tone, then a half step into the next chord
                val step = c.scale[1 + rnd.nextInt(2)]
                val third = if (rnd.nextBoolean()) c.tones[1] else c.tones[2]
                bass(0, 0, 76, 15); bass(16, step, 64, 15); bass(32, third, 70, 15); bass(48, approach, 66, 15)
                if (rnd.nextInt(4) == 0) bass(56, approach, 40, 6)
                // the pianist's left hand never says it the same way twice running
                val comping = listOf(listOf(0 to 20, 24 to 8), listOf(8 to 24), listOf(16 to 8, 40 to 20), listOf(24 to 10, 56 to 8), listOf(0 to 40))
                for ((off, len) in comping[(bar + rnd.nextInt(3)) % comping.size]) voicing(off, 46, len)
                // ding, ding-a-ding on the ride; the hat closes on two and four
                for (b in 0..3) add(b * 16, DRUMS, 51, if (b % 2 == 1) 54 else 44, 10)
                for (b in listOf(1, 3)) { add(b * 16 + 8, DRUMS, 51, 34, 6); add(b * 16, DRUMS, 44, 46, 4) }
                for (b in 0..3) add(b * 16, DRUMS, 36, 18, 6)
                if (rnd.nextInt(3) == 0) add(if (rnd.nextBoolean()) 40 else 56, DRUMS, 38, 28, 6)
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

/** A note of the tune, placed inside a four-bar phrase. */
private class Sung(val at: Int, val pitch: Int, val velocity: Int, val length: Int)

/**
 * Plays a [tune]. The record opens on the rhythm section alone, then goes round in four-bar phrases,
 * A A B A: the [brain] writes each of the two phrases once, and they come back bent to fit the chords.
 */
class Band(private val tune: Tune, private val brain: Brain, seed: Long = 1) {
    private val rnd = Random(seed)
    private var bar = 0
    private var started = false
    /** The model's own clock and its last note, in sixteenths of a beat. */
    private var clock = 0
    private var last = 67
    private val phrases = HashMap<Char, List<Sung>>()

    val finished get() = bar >= tune.bars

    private fun start() {
        started = true
        val rows = arrayListOf(
            Tokens.start(), Tokens.timeSignature(), Tokens.tempo(tune.bpm),
            Tokens.patch(1, PIANO, tune.style.piano), Tokens.patch(2, LEAD, tune.style.lead),
        )
        // two bars written by hand so the model hears the key, the chords and an unhurried feel
        var beat = 0
        for (b in 0..1) {
            val c = tune.chord(b)
            val root = (tune.key + c.root) % 12
            val notes = ArrayList<Note>()
            for (i in 1..3) notes.add(Note(b * 64, PIANO, 52 + (root + c.tones[i] - 52 % 12 + 12) % 12, 46, 56))
            val motif = if (b == 0) listOf(0 to 2, 24 to 1, 32 to 3) else listOf(8 to 2, 16 to 1, 32 to 0)
            for ((off, tone) in motif) notes.add(Note(b * 64 + off, LEAD, 67 + (root + c.tones[tone] - 67 % 12 + 24) % 12, 66, 16))
            for (n in notes.sortedBy { it.at }) {
                rows.add(Tokens.note(n.at / 16 - beat, n.at % 16, n.channel, n.pitch, n.velocity, n.length))
                beat = n.at / 16
                clock = n.at
                if (n.channel == LEAD) last = n.pitch
            }
        }
        brain.begin(rows)
    }

    /** Nothing but single notes, on the eighths, near the note before, and in the chord on the strong beats. */
    private fun allowed(step: Int, row: IntArray, origin: Int, phraseBar: Int): IntArray {
        fun range(base: Int, from: Int, to: Int) = IntArray(to - from + 1) { base + from + it }
        val beat = clock / 16
        return when (step) {
            0 -> intArrayOf(Tokens.NOTE_EVENT)
            1 -> (0..2).filter { (beat + it) * 16 + 8 > clock }.map { Tokens.TIME1 + it }.toIntArray()
            2 -> intArrayOf(0, 8).filter { (beat + row[1] - Tokens.TIME1) * 16 + it > clock }.map { Tokens.TIME2 + it }.toIntArray()
            3 -> intArrayOf(Tokens.TRACK + 2)
            4 -> intArrayOf(Tokens.CHANNEL + LEAD)
            5 -> {
                val at = time(row) - origin
                val c = tune.chord(phraseBar + (at / 64).coerceIn(0, 3))
                val set = if (at % 32 < 8) c.tones else c.scale
                fun fits(p: Int) = set.any { (tune.key + c.root + it) % 12 == p % 12 }
                val near = (maxOf(64, last - 5)..minOf(81, last + 5)).filter { fits(it) && it != last }
                near.ifEmpty { (64..81).filter(::fits) }.map { Tokens.PITCH + it }.toIntArray()
            }
            6 -> range(Tokens.VELOCITY, 54, 80)
            7 -> range(Tokens.DURATION, 8, 40)
            else -> intArrayOf(Tokens.PAD)
        }
    }

    private fun time(row: IntArray) = (clock / 16 + (row[1] - Tokens.TIME1)) * 16 + (row[2] - Tokens.TIME2)

    /** Four bars of tune: it sings for about three and breathes. */
    private fun write(phraseBar: Int): List<Sung> {
        val origin = (clock / 64 + 1) * 64
        clock = origin - 8
        val out = ArrayList<Sung>()
        while (out.size < 11) {
            val row = brain.next { step, row, scores -> pick(scores, allowed(step, row, origin, phraseBar), 0.85f, 8, rnd) }
            val at = time(row)
            clock = at
            if (at - origin >= 3 * 64 + 16) break
            last = row[5] - Tokens.PITCH
            out.add(Sung(at - origin, last, row[6] - Tokens.VELOCITY, row[7] - Tokens.DURATION))
        }
        return out
    }

    /** [pitch] moved, if it has to be, to the nearest note that sits well on the chord. */
    private fun fit(pitch: Int, c: Chord, strong: Boolean): Int {
        val set = if (strong) c.tones else c.scale
        return intArrayOf(0, -1, 1, -2, 2, -3, 3).map { pitch + it }.first { p -> set.any { (tune.key + c.root + it) % 12 == p % 12 } }
    }

    private fun melody(bar: Int): List<Note> {
        // the last bar answers on the key note and lets it ring
        if (bar == tune.bars - 1) return listOf(Note(bar * 64 + 2, LEAD, 67 + (tune.key - 7 + 12) % 12, 56, 120))
        if (bar < 4) return emptyList()
        val unit = bar / 4 - 1
        val name = if (unit % 4 == 2) 'B' else 'A'
        val phrase = phrases.getOrPut(name) { write(bar - bar % 4) }
        val inPhrase = bar % 4
        return phrase.mapIndexedNotNull { i, n ->
            if (n.at / 64 != inPhrase) return@mapIndexedNotNull null
            val push = if (tune.style.groove == Groove.Bossa && i % 2 == 1 && n.at % 16 == 0 && n.at % 64 != 0) 4 else 0
            val at = bar * 64 + n.at % 64 - push
            // no note outstays the next one
            val room = (phrase.getOrNull(i + 1)?.at ?: (n.at + n.length)) - n.at
            val length = minOf(n.length, room + 2)
            Note(at, LEAD, fit(n.pitch, tune.chord(bar), n.at % 32 < 8), (n.velocity + rnd.nextInt(-6, 7)).coerceIn(1, 127), length)
        }
    }

    /** The notes that start in the next bar, or null when the record is over. */
    fun nextBar(): List<Note>? {
        if (finished) return null
        if (!started) start()
        val due = melody(bar) + tune.rhythm(bar)
        bar++
        // the lazy off-beat that makes it swing; a bossa is played straight
        return due.map { n ->
            if (tune.style.groove != Groove.Bossa && n.at % 16 == 8) n.copy(at = n.at + 2) else n
        }.sortedBy { it.at }
    }
}
