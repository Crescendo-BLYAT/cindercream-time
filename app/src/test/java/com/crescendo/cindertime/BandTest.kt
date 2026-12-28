package com.crescendo.cindertime

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class BandTest {
    @Test fun everyStationIsFoundAtItsFrequency() {
        Frequencies.forEachIndexed { i, f ->
            val (near, rush) = reception(bearingOf(f.toFloat()))
            org.junit.Assert.assertEquals(i, near)
            org.junit.Assert.assertEquals(0f, rush, 0f)
            org.junit.Assert.assertEquals(f.toFloat(), frequencyAt(bearingOf(f.toFloat())), 0.5f)
        }
        val between = (bearingOf(Frequencies[1].toFloat()) + bearingOf(Frequencies[2].toFloat())) / 2
        org.junit.Assert.assertEquals(1f, reception(between).second, 0.01f)
    }

    private val assets = File("src/main/assets/model")

    /** A stand-in model: always the first token allowed, so the guard rails are all that shapes the notes. */
    private class Dull : Brain {
        override fun begin(rows: List<IntArray>) = Unit
        override fun next(choose: (step: Int, row: IntArray, scores: FloatArray) -> Int): IntArray {
            val row = IntArray(8)
            val scores = FloatArray(3406)
            for (step in 0 until 8) row[step] = choose(step, row, scores)
            return row
        }
    }

    @Test fun everyStationWritesAWholeRecordThatEnds() {
        for ((id, _) in Stations) {
            val tune = Tune(Styles.getValue(id), 5)
            val band = Band(tune, Dull())
            var bars = 0
            while (true) {
                val notes = band.nextBar() ?: break
                assertTrue(notes.all { it.pitch in 0..127 && it.velocity in 1..127 && it.length > 0 })
                assertTrue(notes.all { it.at < (bars + 1) * 64 })
                assertTrue(notes.any { it.channel == BASS })
                bars++
                assertTrue(bars <= tune.bars)
            }
            assertEquals(tune.bars, bars)
        }
    }

    @Test fun recordsAreShelvedByStationAndAllPlayedBeforeAnyRepeats() {
        val files = listOf("trio-back-table.m4a", "bossa-slow-ferry.m4a", "bossa-linen-table.m4a", "bossa-midnight-pour.m4a")
        val bossa = recordsOf(files, "bossa")
        assertEquals(3, bossa.size)
        assertEquals(emptyList<String>(), recordsOf(files, "keys"))
        assertEquals("Slow Ferry", recordTitle("bossa-slow-ferry.m4a"))
        val shelf = Shelf(1)
        var last = ""
        repeat(5) {
            val round = List(bossa.size) { shelf.next(bossa) }
            assertEquals(bossa.toSet(), round.toSet())
            assertTrue(round.first() != last)
            last = round.last()
        }
    }

    @Test fun fetchedRecordsKeepToTheirNamesAndTheirRoom() {
        assertTrue(isRecordName("keys-amber-moon-004211.m4a"))
        for (bad in listOf("../keys-a.m4a", "keys-a.m4a.part", "polka-a.m4a", "keys-A.m4a", "keys.m4a", "keys-a/../b.m4a")) assertTrue(bad, !isRecordName(bad))
        assertEquals("Amber Moon", recordTitle("keys-amber-moon-004211.m4a"))
        val kept = listOf(Kept("new", 40, 3), Kept("old", 40, 1), Kept("mid", 40, 2))
        assertEquals(listOf("old"), toDrop(kept, 100))
        assertEquals(emptyList<String>(), toDrop(kept, 120))
        assertEquals(listOf("old", "mid", "new"), toDrop(kept, 0))
    }

    /** Plays the real model and sounds on this computer and leaves a WAV of each station in build/samples. */
    @Test fun samples() {
        assumeTrue("run tools/fetch_models.py first", File(assets, "sounds.sf2").exists() && System.getenv("SAMPLES") != null)
        val file = RandomAccessFile(File(assets, "sounds.sf2"), "r")
        val font = SoundFont(file.channel.map(FileChannel.MapMode.READ_ONLY, 0, file.length()))
        OrtBrain(File(assets, "midi_base.onnx").path, File(assets, "midi_token.onnx").path).use { brain ->
            for ((id, name) in Stations) {
                val tune = Tune(Styles.getValue(id), 11, bars = 20)
                val band = Band(tune, brain, 11)
                val orchestra = Orchestra(font)
                val perTick = RATE * 60.0 / tune.bpm / 16
                var written = 0
                val started = System.nanoTime()
                while (true) {
                    val notes = band.nextBar() ?: break
                    for (n in notes) orchestra.schedule((n.at * perTick).toLong(), n, tune.style, (n.length * perTick).toInt())
                    written += notes.count { it.channel == PIANO || it.channel == LEAD }
                }
                val thinking = (System.nanoTime() - started) / 1e9
                val seconds = (tune.bars * 64 * perTick / RATE).toInt() + 2
                val chain = Chain()
                val block = FloatArray(2048)
                val pcm = ByteBuffer.allocate(seconds * RATE * 4).order(ByteOrder.LITTLE_ENDIAN)
                var peak = 0f
                repeat(seconds * RATE / 1024) {
                    orchestra.render(block, 1024)
                    chain.process(block, 1024, Tone(), 1f)
                    for (v in block) { peak = maxOf(peak, kotlin.math.abs(v)); pcm.putShort((v * 32767).toInt().toShort()) }
                }
                println("$name \"${tune.name}\": $seconds s, ${tune.bpm} bpm, $written AI notes in ${"%.1f".format(thinking)} s, peak $peak")
                val out = File("build/samples/$id.wav").apply { parentFile.mkdirs() }
                val head = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                head.put("RIFF".toByteArray()).putInt(36 + pcm.position()).put("WAVEfmt ".toByteArray()).putInt(16)
                    .putShort(1).putShort(2).putInt(RATE).putInt(RATE * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(pcm.position())
                out.outputStream().use { it.write(head.array()); it.write(pcm.array(), 0, pcm.position()) }
                assertTrue(written > 8 && peak > 0.05f)
            }
        }
    }
}
