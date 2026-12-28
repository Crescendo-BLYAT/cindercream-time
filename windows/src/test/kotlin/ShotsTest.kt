package com.crescendo.cindertime

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/** With SHOTS=1, draws the window off screen at a few shapes into build/shots. */
class ShotsTest {
    @Test
    fun shots() {
        if (System.getenv("SHOTS") != "1") return
        Radio.load(FileStore)
        val out = File("build/shots").apply { mkdirs() }
        for ((name, width, height) in listOf(Triple("wide", 1000, 720), Triple("tall", 480, 900), Triple("about", 1000, 1000))) {
            val scene = ImageComposeScene(width * 2, height * 2, Density(2f)) {
                if (name == "about") About {} else Deck(onAbout = {}, send = {})
            }
            var image = scene.render(0)
            for (i in 1..90) image = scene.render(i * 16_000_000L)
            File(out, "$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            scene.close()
        }
    }
}
