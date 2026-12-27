package com.crescendo.cindertime

import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

/** One record, decoded as it plays. Records are 48 kHz stereo AAC (see tools/make_music.py). */
private class Record(assets: AssetManager, path: String) {
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private var pending = ShortArray(0)
    private var at = 0
    private var inputDone = false
    private var done = false

    init {
        assets.openFd(path).use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        val format = extractor.getTrackFormat(0)
        extractor.selectTrack(0)
        codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
    }

    /** Fills [out] with stereo frames and returns how many; fewer than asked means the record has ended. */
    fun read(out: FloatArray, frames: Int): Int {
        var n = 0
        while (n < frames * 2) {
            if (at < pending.size) { out[n++] = pending[at++] / 32768f; continue }
            if (done) break
            pump()
        }
        return n / 2
    }

    private fun pump() {
        if (!inputDone) {
            val i = codec.dequeueInputBuffer(5000)
            if (i >= 0) {
                val size = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                if (size < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                else { codec.queueInputBuffer(i, 0, size, extractor.sampleTime, 0); extractor.advance() }
            }
        }
        val o = codec.dequeueOutputBuffer(info, 5000)
        if (o >= 0) {
            val buf = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
            buf.position(info.offset); buf.limit(info.offset + info.size)
            val shorts = buf.asShortBuffer()
            pending = ShortArray(shorts.remaining()).also { shorts.get(it) }
            at = 0
            codec.releaseOutputBuffer(o, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) done = true
        }
    }

    fun close() { runCatching { codec.stop() }; codec.release(); extractor.release() }
}

/** Plays the records of the chosen station through the [Chain] on its own thread. */
object Engine {
    private val main = Handler(Looper.getMainLooper())
    private val sounds = ConcurrentLinkedQueue<FloatArray>()
    private val keyFx by lazy { Fx.key() }
    private val knobFx by lazy { Fx.knob() }
    private val tuneFx by lazy { Fx.tuning() }

    @Volatile private var running = false
    @Volatile private var music = false
    @Volatile private var skip = 0
    private var worker: Thread? = null
    var onSleep: () -> Unit = {}

    fun key(assets: AssetManager) = effect(assets, keyFx)
    fun knob(assets: AssetManager) = effect(assets, knobFx)
    fun tuning(assets: AssetManager) = effect(assets, tuneFx)

    private fun effect(assets: AssetManager, s: FloatArray) { sounds.add(s); start(assets) }

    fun play(assets: AssetManager) { music = true; Radio.playing = true; start(assets) }
    fun pause() { music = false; Radio.playing = false }
    fun next() { skip++ }

    private fun records(assets: AssetManager, station: String): List<String> {
        val all = assets.list("music").orEmpty().filter { it.endsWith(".m4a") }
        return all.filter { it.startsWith("$station-") }.ifEmpty { all }.map { "music/$it" }
    }

    @Synchronized
    private fun start(assets: AssetManager) {
        if (running) return
        running = true
        val before = worker
        worker = thread(name = "radio", priority = Thread.MAX_PRIORITY) {
            before?.join()
            try { run(assets) } finally { ended(assets) }
        }
    }

    @Synchronized
    private fun ended(assets: AssetManager) {
        running = false
        main.post { Radio.levels = Levels(0f, 0f, 0f) }
        // play or a key press that arrived while the thread was winding down
        if (music || sounds.isNotEmpty()) start(assets)
    }

    private fun run(assets: AssetManager) {
        val frames = 1024
        val format = AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build()
        val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(format).setBufferSizeInBytes(maxOf(min, frames * 16)).build()
        val chain = Chain()
        val buf = FloatArray(frames * 2)
        var record: Record? = null
        var queue = ArrayDeque<String>()
        var station = -1
        var skipped = skip
        var idle = 0
        var block = 0
        var gain = 0f
        val voices = ArrayList<Pair<FloatArray, IntArray>>()
        fun drop() { record?.close(); record = null }
        try {
            track.play()
            while (idle < RATE / 2 / frames) {
                while (true) voices.add((sounds.poll() ?: break) to intArrayOf(0))
                if (Radio.station != station) { station = Radio.station; queue.clear(); drop() }
                if (skip != skipped) { skipped = skip; drop() }
                buf.fill(0f)
                // keep decoding while the music fades out after a pause
                if (music || gain > 0.01f) {
                    if (record == null) {
                        if (queue.isEmpty()) queue = ArrayDeque(records(assets, Stations[station].first).shuffled())
                        val path = queue.removeFirstOrNull()
                        record = path?.let { runCatching { Record(assets, it) }.getOrNull() }
                        val name = path?.substringAfter('/')?.substringBeforeLast('.')?.substringAfter('-')?.replace('-', ' ') ?: ""
                        main.post { Radio.record = name }
                    }
                    val got = record?.read(buf, frames) ?: 0
                    if (record != null && got < frames) drop()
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
                val played = IntArray(1)
                chain.process(buf, frames, t, fade) { _ ->
                    var s = 0f
                    for ((data, pos) in voices) if (pos[0] < data.size) s += data[pos[0]++]
                    played[0]++
                    s
                }
                voices.removeAll { it.second[0] >= it.first.size }
                track.write(buf, 0, frames * 2, AudioTrack.WRITE_BLOCKING)
                if (++block % 3 == 0) { val l = chain.levels; main.post { Radio.levels = l } }
                idle = if (!music && gain <= 0.01f && voices.isEmpty() && sounds.isEmpty()) idle + 1 else 0
            }
        } finally {
            drop()
            track.release()
        }
    }
}
