package com.crescendo.cindertime

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.toComposeImageBitmap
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
        // as if a newer release were out, to see the banner
        Updates.check(object : Memory {
            override fun get(name: String) = mapOf("latest" to "1.1.0", "checked" to "${System.currentTimeMillis()}")[name]
            override fun put(name: String, value: String) {}
        }, "1.0.0", "windows", ::setupName)
        for ((name, width, height) in listOf(Triple("desk", 1280, 760), Triple("tab-land", 1280, 800), Triple("tab-port", 800, 1280), Triple("phone", 360, 730), Triple("phone-on", 360, 730), Triple("sax", 360, 730), Triple("wide", 1000, 720), Triple("tall", 480, 900), Triple("about", 1000, 720), Triple("about-tall", 480, 900), Triple("update", 480, 900), Triple("brewing", 1000, 760), Triple("ready", 1000, 760), Triple("cold", 1000, 760), Triple("desk-idle", 1100, 810), Triple("desk-brewing", 1100, 810), Triple("intro", 1100, 810), Triple("intro-big", 1280, 720), Triple("intro-phone", 360, 780), Triple("intro-short", 360, 640), Triple("intro-low", 780, 360), Triple("phone-resting", 360, 780), Triple("phone-brewing", 360, 780))) {
            Radio.sleepAt = if (name == "desk" || name == "wide") now() + 754_000 else 0L
            Radio.playing = name == "phone-on" || name == "sax" || name == "desk" || name == "wide" || name == "tab-port" || name == "tab-land" || name.endsWith("resting") || name.startsWith("desk-") || name == "phone-brewing"; Radio.station = if (name == "sax") 4 else 0; Radio.levels = if (Radio.playing) Levels(0.12f, 0.1f, 0.05f) else Levels(0f, 0f, 0f)
            Radio.record = "After The Rain"
            val scene = ImageComposeScene(width * 2, height * 2, Density(2f)) {
                when {
                    name.startsWith("about") -> About({}, {})
                    name == "brewing" -> Welcome(Setup.State.BREWING, 2_400_000_000, 7_100_000_000, {}) {}
                    name == "ready" -> Welcome(Setup.State.READY, 0, 0, {}) {}
                    name == "cold" -> Welcome(Setup.State.COLD, 2_400_000_000, 7_100_000_000, {}) {}
                    name == "update" -> UpdatePage(
                        "1.0.0", listOf(Release("1.1.0", "2026-01-15", "- A sample line of what changed, long enough\n  to wrap onto a second one.\n- Another.", "x", 280_000_000, null)),
                        false, org.jetbrains.skia.Image.makeFromEncoded(packed("logo.jpg")).toComposeImageBitmap(), "Your records and settings stay as they are.", {}, {}, {}, {},
                    )
                    else -> {
                        val brew = if (name.endsWith("-brewing")) Brew.BREWING else if (name.endsWith("resting")) Brew.RESTING else Brew.AWAY
                        Deck(onAbout = {}, send = {}, brew = brew, sign = loadPicture(if (brew == Brew.BREWING) "plaque_brewing" else "plaque_idle") to "")
                        if (name.startsWith("intro")) Intro(
                            "Welcome in",
                            listOf(
                                "The dial is touchable: drag the needle, or tap a station to tune in.",
                                "The flask is where you pair your computer, which brews new records for you. It lights up when you're connected, and steams while it's brewing.",
                            ),
                            "Pair my computer", "Just listen for now", {}, {},
                        )
                    }
                }
            }
            var image = scene.render(0)
            for (i in 1..90) image = scene.render(i * 16_000_000L)
            File(out, "$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            scene.close()
        }
    }
}
