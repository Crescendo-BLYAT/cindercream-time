package com.crescendo.cindertime

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** One bar written and waiting to be played. */
private class Bar(val tune: Tune, val station: Int, val index: Int, val notes: List<Note>)

/** Writes bars ahead of the music on its own thread, so the AI never makes the radio wait. */
private class Writer(private val context: Context) {
    val bars = LinkedBlockingQueue<Bar>(4)
    @Volatile private var alive = true
    private var seed = System.currentTimeMillis()
    private val worker = thread(name = "composer") {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        var brain: OrtBrain? = null
        try {
            brain = OrtBrain(unpack("midi_base.onnx"), unpack("midi_token.onnx"), (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4))
            var station = -1
            var tune: Tune? = null
            var band: Band? = null
            var index = 0
            var skip = -1
            while (alive) {
                // a station with records of its own needs no band
                if (Engine.pressed(context, Radio.station)) {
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
                while (alive && station == Radio.station && skip == Radio.skips && !bars.offer(bar, 100, TimeUnit.MILLISECONDS)) Unit
            }
        } catch (e: Throwable) {
            Log.e("Engine", "the band could not play", e)
        } finally {
            brain?.close()
        }
    }

    /** The models travel inside the app; ONNX Runtime wants them as files. */
    private fun unpack(name: String): String {
        val dir = File(context.noBackupFilesDir, "model").apply { mkdirs() }
        val version = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val file = File(dir, "$version-$name")
        if (!file.exists()) {
            dir.listFiles()?.filter { it.name.endsWith(name) || it.name.endsWith("$name.part") }?.forEach { it.delete() }
            val part = File(dir, "$version-$name.part")
            context.assets.open("model/$name").use { from -> part.outputStream().use { from.copyTo(it) } }
            check(part.renameTo(file))
        }
        return file.absolutePath
    }

    fun close() { alive = false }
}

/** Plays the band through the [Chain] on its own thread. */
object Engine {
    private val main = Handler(Looper.getMainLooper())
    private val sounds = ConcurrentLinkedQueue<FloatArray>()
    private val keyFx by lazy { Fx.key() }
    private val knobFx by lazy { Fx.knob() }
    private val tuneFx by lazy { Fx.tuning() }

    @Volatile private var running = false
    @Volatile private var music = false
    private var worker: Thread? = null
    private var writer: Writer? = null
    private var font: SoundFont? = null
    private val shelves = HashMap<String, Shelf>()
    private var spinning: Recording? = null

    private fun records(context: Context, station: Int) = recordsOf(Library.names(context), Stations[station].first)

    /** Whether [station] plays ready-made records rather than the live band. */
    fun pressed(context: Context, station: Int) = records(context, station).isNotEmpty()

    /** The next stretch of the record on the turntable, putting on another when there is none. */
    private fun spin(context: Context, station: Int, out: FloatArray, frames: Int) {
        var record = spinning
        if (record == null) {
            val shelf = shelves.getOrPut(Stations[station].first) { Shelf(System.currentTimeMillis()) }
            val file = shelf.next(records(context, station))
            record = try { Recording(context, file) } catch (e: Exception) {
                // a broken record is thrown out, and the next one tried
                Log.e("Engine", "cannot play $file", e)
                Library.drop(context, file)
                return
            }
            spinning = record
            val name = recordTitle(file)
            main.post { Radio.record = name }
            Link.fetch(context) // a good moment to see what is new on the computer
        }
        if (!record.read(out, frames)) takeOff()
    }

    private fun takeOff() { spinning?.close(); spinning = null }
    var onSleep: () -> Unit = {}

    fun key(context: Context) = effect(context, keyFx)
    fun knob(context: Context) = effect(context, knobFx)
    fun tuning(context: Context) = effect(context, tuneFx)

    private fun effect(context: Context, s: FloatArray) { sounds.add(s); start(context) }

    fun play(context: Context) {
        music = true
        Radio.playing = true
        synchronized(this) { if (writer == null) writer = Writer(context.applicationContext) }
        start(context)
    }

    fun pause() { music = false; Radio.playing = false }
    fun next() { Radio.skips++ }

    @Synchronized
    private fun start(context: Context) {
        if (running) return
        running = true
        val app = context.applicationContext
        val before = worker
        worker = thread(name = "radio", priority = Thread.MAX_PRIORITY) {
            before?.join()
            try { run(app) } catch (e: Throwable) { Log.e("Engine", "playback stopped", e); music = false } finally { ended(app) }
        }
    }

    @Synchronized
    private fun ended(context: Context) {
        running = false
        main.post { Radio.levels = Levels(0f, 0f, 0f) }
        // play or a key press that arrived while the thread was winding down
        if (music || sounds.isNotEmpty()) start(context)
    }

    /** Mapped straight from the app package: 30 MB of instruments that never have to be copied. */
    private fun soundFont(context: Context): SoundFont = font ?: context.assets.openFd("model/sounds.sf2").use { fd ->
        fd.createInputStream().channel.use { SoundFont(it.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length)) }
    }.also { font = it }

    private fun run(context: Context) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val frames = 1024
        val format = AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build()
        val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(format).setBufferSizeInBytes(maxOf(min, frames * 32)).build()
        val chain = Chain()
        val hiss = Static()
        val buf = FloatArray(frames * 2)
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
            track.play()
            while (idle < RATE / 2 / frames) {
                while (true) voices.add((sounds.poll() ?: break) to intArrayOf(0))
                if (Radio.station != station || Radio.skips != skipped) {
                    station = Radio.station; skipped = Radio.skips
                    orchestra?.clear(); current = null; nextBarAt = orchestra?.clock ?: 0
                    takeOff()
                }
                buf.fill(0f)
                val record = pressed(context, station)
                // the band plays on while the music fades out after a pause
                if (music || gain > 0.01f) {
                    if (record) spin(context, station, buf, frames) else {
                    val o = orchestra ?: Orchestra(soundFont(context)).also { orchestra = it }
                    // hand the next bar over half a second before it is due
                    if (o.clock + RATE / 2 >= nextBarAt) {
                        val bar = writer?.bars?.peek()
                        if (bar != null && bar.station == station) {
                            writer?.bars?.poll()
                            val start = maxOf(nextBarAt, o.clock)
                            val perTick = RATE * 60.0 / bar.tune.bpm / 16
                            for (n in bar.notes) o.schedule(start + ((n.at - bar.index * 64) * perTick).toLong(), n, bar.tune.style, (n.length * perTick).toInt())
                            nextBarAt = start + (64 * perTick).toLong()
                            current = bar
                            val name = bar.tune.name
                            main.post { Radio.record = name }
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
                    val left = at - SystemClock.elapsedRealtime()
                    fade = sleepFade(left)
                    if (left <= 0 && music) { music = false; main.post { Radio.playing = false; Radio.clearSleep(); onSleep() } }
                }
                // rain and crackle belong to a playing set; a key press alone stays quiet around it
                val t = if (music || gain > 0.01f) Radio.tone else Radio.tone.copy(rain = 0f, crackle = 0f, cafe = 0f)
                chain.process(buf, frames, t, fade, record) { _ ->
                    var s = 0f
                    for ((data, pos) in voices) if (pos[0] < data.size) s += data[pos[0]++]
                    s
                }
                if (music) hiss.mix(buf, frames, Radio.static, t.volume)
                voices.removeAll { it.second[0] >= it.first.size }
                track.write(buf, 0, frames * 2, AudioTrack.WRITE_BLOCKING)
                // once a minute while playing, take whatever the computer has finished since
                if (music && block % (RATE * 60 / frames) == 0) Link.fetch(context)
                if (++block % 3 == 0) {
                    val l = chain.levels
                    val p = if (record) spinning?.progress ?: 0f else current?.let { it.index.toFloat() / it.tune.bars } ?: 0f
                    main.post { Radio.levels = l; Radio.progress = p }
                }
                idle = if (!music && gain <= 0.01f && voices.isEmpty() && sounds.isEmpty()) idle + 1 else 0
            }
        } finally {
            track.release()
        }
    }
}
