package com.crescendo.cindertime

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer

/** Runs the two halves of midi-model: one reads the events so far, one spells out the next event. */
class OrtBrain(basePath: String, tokenPath: String, threads: Int = 4) : Brain, AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(threads) }
    private val base = env.createSession(basePath, options)
    private val token = env.createSession(tokenPath, options)

    /** A model's memory of what it has read; [result] owns the tensors and lives until the next step. */
    private inner class Memory(private val session: OrtSession) : AutoCloseable {
        private val names = session.inputNames.filter { it.startsWith("past_key_values") }
        private var result: OrtSession.Result? = null
        private val empty = HashMap<String, OnnxTensor>()

        fun run(feed: Map<String, OnnxTensor>): OrtSession.Result {
            val inputs = HashMap(feed)
            for (name in names) {
                val last = result
                inputs[name] = if (last != null) last.get(name.replace("past_key_values", "present")).get() as OnnxTensor
                else empty.getOrPut(name) {
                    val shape = (session.inputInfo.getValue(name).info as ai.onnxruntime.TensorInfo).shape
                    floats(FloatArray(0), 1, shape[1], 0, shape[3])
                }
            }
            val out = session.run(inputs)
            result?.close()
            result = out
            return out
        }

        fun forget() { result?.close(); result = null }
        override fun close() { forget(); empty.values.forEach { it.close() } }
    }

    private val history = Memory(base)
    private val spelling = Memory(token)
    private var hidden = FloatArray(0)

    private fun floats(data: FloatArray, vararg shape: Long): OnnxTensor {
        val buf = ByteBuffer.allocateDirect(maxOf(data.size, 1) * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        buf.put(data)
        buf.flip()
        return OnnxTensor.createTensor(env, buf as FloatBuffer, shape)
    }

    private fun longs(data: IntArray, vararg shape: Long): OnnxTensor {
        val buf = ByteBuffer.allocateDirect(maxOf(data.size, 1) * 8).order(ByteOrder.nativeOrder()).asLongBuffer()
        for (v in data) buf.put(v.toLong())
        buf.flip()
        return OnnxTensor.createTensor(env, buf as LongBuffer, shape)
    }

    private fun read(rows: List<IntArray>) {
        val flat = IntArray(rows.size * 8) { rows[it / 8][it % 8] }
        longs(flat, 1, rows.size.toLong(), 8).use { x ->
            val out = history.run(mapOf("x" to x)).get("hidden").get() as OnnxTensor
            val all = out.floatBuffer
            val width = (out.info.shape[2]).toInt()
            hidden = FloatArray(width).also { all.position(all.limit() - width); all.get(it) }
        }
    }

    override fun begin(rows: List<IntArray>) {
        history.forget()
        read(rows)
    }

    override fun next(choose: (step: Int, row: IntArray, scores: FloatArray) -> Int): IntArray {
        spelling.forget()
        val row = IntArray(8)
        for (step in 0 until 8) {
            val h = if (step == 0) floats(hidden, 1, 1, hidden.size.toLong()) else floats(FloatArray(0), 1, 0, hidden.size.toLong())
            val x = if (step == 0) longs(IntArray(0), 1, 0) else longs(intArrayOf(row[step - 1]), 1, 1)
            h.use {
                x.use {
                    val y = spelling.run(mapOf("hidden" to h, "x" to x)).get("y").get() as OnnxTensor
                    val buf = y.floatBuffer
                    val scores = FloatArray(buf.remaining()).also { buf.get(it) }
                    row[step] = choose(step, row, scores)
                }
            }
        }
        read(listOf(row))
        return row
    }

    override fun close() { history.close(); spelling.close(); base.close(); token.close() }
}
