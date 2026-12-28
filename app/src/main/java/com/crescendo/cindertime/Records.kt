package com.crescendo.cindertime

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.nio.ByteOrder
import java.nio.ShortBuffer

// The records that came ready pressed: bossa and jazz composed on a computer with ACE-Step
// (tools/make_music.py) and packed into the app. The other stations are played live by the band.

/** The record files of [station], empty for a station the band plays live. */
fun recordsOf(files: List<String>, station: String): List<String> = files.filter { it.startsWith("$station-") && it.endsWith(".m4a") }.sorted()

/** "bossa-slow-ferry.m4a" is "Slow Ferry" on the card. */
fun recordTitle(file: String): String =
    file.substringAfter('-').removeSuffix(".m4a").split('-').filterNot { it.all(Char::isDigit) }.joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

/** Picks records at random, all of them before any comes round again, though more may arrive at any time. */
class Shelf(seed: Long) {
    private val rnd = kotlin.random.Random(seed)
    private val heard = HashSet<String>()
    private var last = ""

    fun next(files: List<String>): String {
        var fresh = files.filter { it !in heard }
        if (fresh.isEmpty()) {
            heard.clear()
            fresh = files.filter { it != last }.ifEmpty { files }
        }
        last = fresh.random(rnd)
        heard.add(last)
        return last
    }
}

/** One record on the turntable: unpacked a little ahead of the needle. 48 kHz stereo, as the set plays. */
class Recording(context: Context, val file: String) {
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private val length: Long
    private val info = MediaCodec.BufferInfo()
    private var pending: ShortBuffer? = null
    private var index = -1
    private var fed = false
    private var ended = false
    private var played = 0L

    init {
        val fetched = java.io.File(Library.folder(context), file)
        if (fetched.exists()) {
            extractor.setDataSource(fetched.path)
            fetched.setLastModified(System.currentTimeMillis()) // played lately, so kept longest
        } else context.assets.openFd("records/$file").use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        val format = extractor.getTrackFormat(0)
        extractor.selectTrack(0)
        length = format.getLong(MediaFormat.KEY_DURATION) * RATE / 1_000_000
        codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
    }

    val progress get() = (played.toFloat() / length).coerceIn(0f, 1f)

    /** Fills [out] with [frames] of stereo; false once the record has run out. */
    fun read(out: FloatArray, frames: Int): Boolean {
        var at = 0
        var waited = 0
        while (at < frames * 2) {
            val data = pending
            if (data != null) {
                while (at < frames * 2 && data.hasRemaining()) out[at++] = data.get() / 32768f
                if (!data.hasRemaining()) { codec.releaseOutputBuffer(index, false); pending = null }
                continue
            }
            if (ended) break
            if (!fed) {
                val slot = codec.dequeueInputBuffer(0)
                if (slot >= 0) {
                    val size = extractor.readSampleData(codec.getInputBuffer(slot)!!, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        fed = true
                    } else {
                        codec.queueInputBuffer(slot, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val got = codec.dequeueOutputBuffer(info, 2000)
            if (got >= 0) {
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) ended = true
                val buffer = codec.getOutputBuffer(got)!!
                buffer.position(info.offset); buffer.limit(info.offset + info.size)
                pending = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                index = got
            } else if (++waited > 50) break // a decoder that has stalled must not stall the set
        }
        played += at / 2
        return !(ended && pending == null)
    }

    fun close() {
        runCatching { codec.stop() }
        codec.release()
        extractor.release()
    }
}
