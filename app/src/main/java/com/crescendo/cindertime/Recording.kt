package com.crescendo.cindertime

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.nio.ByteOrder
import java.nio.ShortBuffer

/** One record on the turntable: unpacked a little ahead of the needle. 48 kHz stereo, as the set plays. */
class Recording(context: Context, val file: String, asset: String = "records/$file") {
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
        } else context.assets.openFd(asset).use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        val format = extractor.getTrackFormat(0)
        extractor.selectTrack(0)
        length = format.getLong(MediaFormat.KEY_DURATION) * RATE / 1_000_000
        codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
    }

    companion object {
        /** A short recording unpacked from the app in one go. */
        fun whole(context: Context, asset: String): FloatArray {
            val reel = Recording(context, asset.substringAfterLast('/'), asset)
            val parts = ArrayList<FloatArray>()
            val part = FloatArray(8192)
            try {
                do { part.fill(0f); val more = reel.read(part, 4096); parts.add(part.copyOf()) } while (more)
            } finally { reel.close() }
            val all = FloatArray(parts.size * part.size)
            parts.forEachIndexed { i, p -> p.copyInto(all, i * p.size) }
            return all
        }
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
