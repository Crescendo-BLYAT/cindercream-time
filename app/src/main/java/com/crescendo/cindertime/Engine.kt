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
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

/** Plays the records through the [Chain] on its own thread. */
object Engine {
    private val main = Handler(Looper.getMainLooper())
    private val sounds = ConcurrentLinkedQueue<FloatArray>()
    private val keyFx by lazy { Fx.key() }
    private val knobFx by lazy { Fx.knob() }
    private val tuneFx by lazy { Fx.tuning() }

    @Volatile private var running = false
    @Volatile private var music = false
    private var worker: Thread? = null
    private val shelves = HashMap<String, Shelf>()
    private var spinning: Recording? = null

    private fun records(context: Context, station: Int) = recordsOf(Library.names(context), Stations[station].first)

    /** Whether [station] has a record to put on. */
    fun pressed(context: Context, station: Int) = records(context, station).isNotEmpty()

    /** The next stretch of the record on the turntable, putting on another when there is none. */
    private fun spin(context: Context, station: Int, out: FloatArray, frames: Int) {
        var record = spinning
        if (record == null) {
            val shelf = shelves.getOrPut(Stations[station].first) { Shelf(System.currentTimeMillis()) }
            val there = records(context, station)
            // what has not been heard comes first; with nothing new, the whole shelf goes round in any order
            val heard = Library.played(context)
            val file = shelf.next(there.filterNot { it in heard }.ifEmpty { there })
            record = try { Recording(context, file) } catch (e: Exception) {
                // a broken record is thrown out, and the next one tried
                Log.e("Engine", "cannot play $file", e)
                Library.drop(context, file)
                return
            }
            spinning = record
            val name = recordTitle(file)
            main.post { Radio.record = name; onRecord() }
            Link.fetch(context) // a good moment to see what is new on the computer
        }
        if (!record.read(out, frames)) takeOff(context)
    }

    private fun takeOff(context: Context) {
        // more than half through counts as played, so the computer may replace it
        spinning?.let { if (it.progress > 0.5f) Library.heard(context, it.file) }
        spinning?.close(); spinning = null
    }

    private var clips: Clips? = null
    var onSleep: () -> Unit = {}
    /** Told when another record goes on. */
    @Volatile var onRecord: () -> Unit = {}

    fun key(context: Context) = effect(context, keyFx)
    fun knob(context: Context) = effect(context, knobFx)
    fun tuning(context: Context) = effect(context, tuneFx)

    private fun effect(context: Context, s: FloatArray) { sounds.add(s); start(context) }

    fun play(context: Context) {
        music = true
        Radio.playing = true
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

    private fun run(context: Context) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val frames = 1024
        val format = AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build()
        val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(format).setBufferSizeInBytes(maxOf(min, frames * 32)).build()
        val chain = Chain()
        // the room's recordings are unpacked beside the music, which need not wait for them
        thread(name = "room") {
            try {
                val all = clips ?: Clips.of { Recording.whole(context, "ambience/$it.m4a") }.also { clips = it }
                chain.ambience = Ambience(all)
            } catch (e: Exception) { Log.e("Engine", "no room sounds", e) }
        }
        var before = 0L
        val rush = Static()
        val buf = FloatArray(frames * 2)
        var station = Radio.station
        var skipped = Radio.skips
        var idle = 0
        var low = 0f
        var block = 0
        var gain = 0f
        val voices = ArrayList<Pair<FloatArray, IntArray>>()
        try {
            track.play()
            while (idle < RATE / 2 / frames) {
                while (true) voices.add((sounds.poll() ?: break) to intArrayOf(0))
                if (Radio.station != station || Radio.skips != skipped) {
                    station = Radio.station; skipped = Radio.skips
                    takeOff(context)
                }
                buf.fill(0f)
                val record = pressed(context, station)
                // the record plays on while it fades out after a pause
                if (music || gain > 0.01f) {
                    if (record) spin(context, station, buf, frames)
                    for (i in 0 until frames) {
                        gain += ((if (music) 1f else 0f) - gain) * 0.0008f
                        buf[i * 2] *= gain; buf[i * 2 + 1] *= gain
                    }
                }
                val at = Radio.sleepAt
                var fade = 1f
                if (at == 0L) { chain.shut = 0f; before = 0L }
                if (at != 0L) {
                    val left = at - SystemClock.elapsedRealtime()
                    fade = sleepFade(left)
                    chain.shut = sleepShut(left)
                    for (cue in closingCues(before, left)) voices.add(cue to intArrayOf(0))
                    before = left
                    if (left <= 0 && music) { music = false; main.post { Radio.playing = false; Radio.clearSleep(); onSleep() } }
                }
                // rain and crackle belong to a playing set; a key press alone stays quiet around it
                val t = if (music || gain > 0.01f) Radio.tone else Radio.tone.copy(rain = 0f, crackle = 0f, cafe = 0f)
                chain.process(buf, frames, t, fade, record) { _ ->
                    var s = 0f
                    for ((data, pos) in voices) if (pos[0] < data.size) s += data[pos[0]++]
                    s
                }
                // the rush between stations, while the needle is held there
                if (music || gain > 0.01f) rush.mix(buf, frames, Radio.static, t.volume * gain)
                voices.removeAll { it.second[0] >= it.first.size }
                track.write(buf, 0, frames * 2, AudioTrack.WRITE_BLOCKING)
                // once a minute while playing, take whatever the computer has finished since
                if (music && block % (RATE * 60 / frames) == 0) Link.fetch(context)
                if (++block % 3 == 0) {
                    // the valve follows what is actually coming out of the speaker, hiss and all
                    var sum = 0f
                    var bass = 0f
                    for (i in 0 until frames) {
                        val mono = (buf[i * 2] + buf[i * 2 + 1]) * 0.5f
                        sum += mono * mono
                        low += (mono - low) * 0.02f
                        bass += low * low
                    }
                    val l = Levels(kotlin.math.sqrt(sum / frames), kotlin.math.sqrt(bass / frames), chain.levels.high)
                    main.post { Radio.levels = l }
                }
                idle = if (!music && gain <= 0.01f && voices.isEmpty() && sounds.isEmpty()) idle + 1 else 0
            }
        } finally {
            track.release()
        }
    }
}
