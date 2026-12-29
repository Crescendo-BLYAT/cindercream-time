package com.crescendo.cindertime

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.concurrent.thread

/** A record, unpacked whole by ffmpeg: a few minutes of sound is a few tens of megabytes. */
private class Recording(file: File) {
    private val samples = ProcessBuilder(Places.ffmpeg, "-v", "error", "-i", file.path, "-f", "s16le", "-ar", "$RATE", "-ac", "2", "-")
        .redirectError(ProcessBuilder.Redirect.DISCARD).start()
        .inputStream.use { ByteBuffer.wrap(it.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer() }

    init { check(samples.hasRemaining()) { "nothing to play in $file" } }

    val progress get() = samples.position().toFloat() / samples.limit()

    fun read(out: FloatArray, frames: Int): Boolean {
        var at = 0
        while (at < frames * 2 && samples.hasRemaining()) out[at++] = samples.get() / 32768f
        return samples.hasRemaining()
    }
}

/** Plays the records through the [Chain] on its own thread. */
object Engine {
    private val sounds = ConcurrentLinkedQueue<FloatArray>()
    private val keyFx by lazy { Fx.key() }
    private val knobFx by lazy { Fx.knob() }
    private val tuneFx by lazy { Fx.tuning() }
    private var clips: Clips? = null

    /** A recording of the room, handed out of the program for ffmpeg to unpack. */
    private fun room(name: String): FloatArray {
        val file = File(Places.data, "$name.ambience.m4a").apply { writeBytes(packed("$name.m4a")) }
        val bytes = ProcessBuilder(Places.ffmpeg, "-v", "error", "-i", file.path, "-f", "f32le", "-ar", "$RATE", "-ac", "2", "-")
            .redirectError(ProcessBuilder.Redirect.DISCARD).start().inputStream.use { it.readBytes() }
        file.delete()
        val floats = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(floats.remaining()).also { floats.get(it) }
    }

    @Volatile private var music = false
    private var running = false
    private val shelves = HashMap<String, Shelf>()
    private val broken = HashSet<String>()
    private var spinning: Recording? = null
    private var shelved = 0L
    private var onHand: Map<String, File> = emptyMap()

    /** The records that can be played: the ones installed, and the ones composed here since. */
    @Synchronized
    private fun records(): Map<String, File> {
        if (System.currentTimeMillis() - shelved > 5000) {
            onHand = listOf(Places.records, Places.library).flatMap { it.listFiles()?.toList().orEmpty() }
                .filter { it.name !in broken }.associateBy { it.name }
            shelved = System.currentTimeMillis()
        }
        return onHand
    }

    fun pressed(station: Int) = recordsOf(records().keys.toList(), Stations[station].first).isNotEmpty()

    private fun spin(station: Int, out: FloatArray, frames: Int) {
        var record = spinning
        if (record == null) {
            val shelf = shelves.getOrPut(Stations[station].first) { Shelf(System.currentTimeMillis()) }
            val found = records()
            val there = recordsOf(found.keys.toList(), Stations[station].first)
            val name = shelf.next(there)
            record = try { Recording(found.getValue(name)) } catch (e: Exception) {
                System.err.println("cannot play $name: $e")
                synchronized(this) { broken.add(name); shelved = 0 }
                return
            }
            spinning = record
            Radio.record = recordTitle(name)
        }
        if (!record.read(out, frames)) spinning = null
    }

    fun key() = effect(keyFx)
    fun knob() = effect(knobFx)
    fun tuning() = effect(tuneFx)
    private fun effect(s: FloatArray) { sounds.add(s); start() }

    fun play() {
        music = true
        Radio.playing = true
        start()
    }

    fun pause() { music = false; Radio.playing = false }
    fun next() { Radio.skips++ }

    @Synchronized
    private fun start() {
        if (running) return
        running = true
        thread(name = "radio", isDaemon = true, priority = Thread.MAX_PRIORITY) {
            try { run() } catch (e: Throwable) { System.err.println("playback stopped: $e"); music = false; Radio.playing = false } finally { ended() }
        }
    }

    @Synchronized
    private fun ended() {
        running = false
        Radio.levels = Levels(0f, 0f, 0f)
        if (music || sounds.isNotEmpty()) start()
    }

    private fun run() {
        val frames = 1024
        val format = AudioFormat(RATE.toFloat(), 16, 2, true, false)
        val line = AudioSystem.getSourceDataLine(format)
        line.open(format, frames * 4 * 4)
        val chain = Chain()
        thread(name = "room", isDaemon = true) {
            try { chain.ambience = Ambience(clips ?: Clips.of(::room).also { clips = it }) } catch (e: Exception) { System.err.println("no room sounds: $e") }
        }
        var before = 0L
        val rush = Static()
        val buf = FloatArray(frames * 2)
        val bytes = ByteArray(frames * 4)
        var station = Radio.station
        var skipped = Radio.skips
        var idle = 0
        var block = 0
        var gain = 0f
        val voices = ArrayList<Pair<FloatArray, IntArray>>()
        try {
            line.start()
            while (idle < RATE / 2 / frames) {
                while (true) voices.add((sounds.poll() ?: break) to intArrayOf(0))
                if (Radio.station != station || Radio.skips != skipped) {
                    station = Radio.station; skipped = Radio.skips
                    spinning = null
                }
                buf.fill(0f)
                val record = pressed(station)
                if (music || gain > 0.01f) {
                    if (record) spin(station, buf, frames)
                    for (i in 0 until frames) {
                        gain += ((if (music) 1f else 0f) - gain) * 0.0008f
                        buf[i * 2] *= gain; buf[i * 2 + 1] *= gain
                    }
                }
                val at = Radio.sleepAt
                var fade = 1f
                if (at == 0L) { chain.shut = 0f; before = 0L }
                if (at != 0L) {
                    val left = at - now()
                    fade = sleepFade(left)
                    chain.shut = sleepShut(left)
                    for (cue in closingCues(before, left)) voices.add(cue to intArrayOf(0))
                    before = left
                    if (left <= 0 && music) { music = false; Radio.playing = false; Radio.clearSleep() }
                }
                val t = if (music || gain > 0.01f) Radio.tone else Radio.tone.copy(rain = 0f, crackle = 0f, cafe = 0f)
                chain.process(buf, frames, t, fade, record) { _ ->
                    var s = 0f
                    for ((data, pos) in voices) if (pos[0] < data.size) s += data[pos[0]++]
                    s
                }
                if (music || gain > 0.01f) rush.mix(buf, frames, Radio.static, t.volume * gain)
                voices.removeAll { it.second[0] >= it.first.size }
                for (i in 0 until frames * 2) {
                    val v = (buf[i].coerceIn(-1f, 1f) * 32767).toInt()
                    bytes[i * 2] = v.toByte(); bytes[i * 2 + 1] = (v shr 8).toByte()
                }
                line.write(bytes, 0, bytes.size)
                if (++block % 3 == 0) Radio.levels = chain.levels
                idle = if (!music && gain <= 0.01f && voices.isEmpty() && sounds.isEmpty()) idle + 1 else 0
            }
            line.drain()
        } finally {
            line.close()
        }
    }
}
