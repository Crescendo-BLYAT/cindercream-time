package com.crescendo.cindertime

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.concurrent.thread

/** One bar written and waiting to be played. */
private class Bar(val tune: Tune, val station: Int, val index: Int, val notes: List<Note>)

/** Writes bars ahead of the music on its own thread, so the AI never makes the radio wait. */
private class Writer {
    val bars = LinkedBlockingQueue<Bar>(4)
    private var seed = System.currentTimeMillis()

    init {
        thread(name = "composer", isDaemon = true, priority = Thread.MIN_PRIORITY) {
            var brain: OrtBrain? = null
            try {
                val models = Places.models
                brain = OrtBrain(File(models, "midi_base.onnx").path, File(models, "midi_token.onnx").path, (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4))
                var station = -1
                var tune: Tune? = null
                var band: Band? = null
                var index = 0
                var skip = -1
                while (true) {
                    if (Engine.pressed(Radio.station)) {
                        bars.clear(); band = null
                        Thread.sleep(100)
                        continue
                    }
                    if (band == null || band.finished || station != Radio.station || skip != Radio.skips) {
                        station = Radio.station
                        skip = Radio.skips
                        bars.clear()
                        tune = Tune(Styles.getValue(Stations[station].first), ++seed)
                        band = Band(tune, brain, seed)
                        index = 0
                    }
                    val notes = band.nextBar() ?: continue
                    val bar = Bar(tune!!, station, index++, notes)
                    while (station == Radio.station && skip == Radio.skips && !bars.offer(bar, 100, TimeUnit.MILLISECONDS)) Unit
                }
            } catch (e: Throwable) {
                System.err.println("the band could not play: $e")
            } finally {
                brain?.close()
            }
        }
    }
}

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

/** Plays the band or a record through the [Chain] on its own thread. */
object Engine {
    private val sounds = ConcurrentLinkedQueue<FloatArray>()
    private val keyFx by lazy { Fx.key() }
    private val knobFx by lazy { Fx.knob() }
    private val tuneFx by lazy { Fx.tuning() }

    @Volatile private var music = false
    private var running = false
    private var writer: Writer? = null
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
            val name = shelf.next(recordsOf(found.keys.toList(), Stations[station].first))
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
        synchronized(this) { if (writer == null && File(Places.models, "midi_base.onnx").exists()) writer = Writer() }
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

    private val font: SoundFont by lazy {
        RandomAccessFile(Places.sounds, "r").use { SoundFont(it.channel.map(FileChannel.MapMode.READ_ONLY, 0, it.length())) }
    }

    private fun run() {
        val frames = 1024
        val format = AudioFormat(RATE.toFloat(), 16, 2, true, false)
        val line = AudioSystem.getSourceDataLine(format)
        line.open(format, frames * 4 * 4)
        val chain = Chain()
        val hiss = Static()
        val buf = FloatArray(frames * 2)
        val bytes = ByteArray(frames * 4)
        var orchestra: Orchestra? = null
        var station = Radio.station
        var skipped = Radio.skips
        var nextBarAt = 0L
        var current: Bar? = null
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
                    orchestra?.clear(); current = null; nextBarAt = orchestra?.clock ?: 0
                    spinning = null
                }
                buf.fill(0f)
                val record = pressed(station)
                if (music || gain > 0.01f) {
                    if (record) spin(station, buf, frames) else {
                        val o = orchestra ?: Orchestra(font).also { orchestra = it }
                        if (o.clock + RATE / 2 >= nextBarAt) {
                            val bar = writer?.bars?.peek()
                            if (bar != null && bar.station == station) {
                                writer?.bars?.poll()
                                val start = maxOf(nextBarAt, o.clock)
                                val perTick = RATE * 60.0 / bar.tune.bpm / 16
                                for (n in bar.notes) o.schedule(start + ((n.at - bar.index * 64) * perTick).toLong(), n, bar.tune.style, (n.length * perTick).toInt())
                                nextBarAt = start + (64 * perTick).toLong()
                                current = bar
                                Radio.record = bar.tune.name
                            } else if (bar != null) writer?.bars?.poll()
                        }
                        o.render(buf, frames)
                    }
                    for (i in 0 until frames) {
                        gain += ((if (music) 1f else 0f) - gain) * 0.0008f
                        buf[i * 2] *= gain; buf[i * 2 + 1] *= gain
                    }
                }
                val at = Radio.sleepAt
                var fade = 1f
                if (at != 0L) {
                    val left = at - now()
                    fade = sleepFade(left)
                    if (left <= 0 && music) { music = false; Radio.playing = false; Radio.clearSleep() }
                }
                val t = if (music || gain > 0.01f) Radio.tone else Radio.tone.copy(rain = 0f, crackle = 0f, cafe = 0f)
                chain.process(buf, frames, t, fade, record) { _ ->
                    var s = 0f
                    for ((data, pos) in voices) if (pos[0] < data.size) s += data[pos[0]++]
                    s
                }
                if (music) hiss.mix(buf, frames, Radio.static, t.volume)
                voices.removeAll { it.second[0] >= it.first.size }
                for (i in 0 until frames * 2) {
                    val v = (buf[i].coerceIn(-1f, 1f) * 32767).toInt()
                    bytes[i * 2] = v.toByte(); bytes[i * 2 + 1] = (v shr 8).toByte()
                }
                line.write(bytes, 0, bytes.size)
                if (++block % 3 == 0) {
                    Radio.levels = chain.levels
                    Radio.progress = if (record) spinning?.progress ?: 0f else current?.let { it.index.toFloat() / it.tune.bars } ?: 0f
                }
                idle = if (!music && gain <= 0.01f && voices.isEmpty() && sounds.isEmpty()) idle + 1 else 0
            }
            line.drain()
        } finally {
            line.close()
        }
    }
}
