package com.crescendo.cindertime

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import java.io.File
import java.util.Properties

// The Windows side of what the shared screen asks of its machine.

/** A file that travels inside the app. */
fun packed(name: String): ByteArray = Engine::class.java.getResourceAsStream("/$name")!!.use { it.readBytes() }

@Composable
fun loadPicture(name: String): ImageBitmap = remember(name) {
    val file = if (name == "flask") "flask.png" else "$name.webp"
    org.jetbrains.skia.Image.makeFromEncoded(packed(file)).toComposeImageBitmap()
}

private val Limelight by lazy { FontFamily(Font("limelight", packed("limelight.ttf"))) }
private val Yellowtail by lazy { FontFamily(Font("yellowtail", packed("yellowtail.ttf"))) }

@Composable
fun limelight() = Limelight

@Composable
fun yellowtail() = Yellowtail

fun now(): Long = System.currentTimeMillis()

const val TOGGLE = "toggle"
const val NEXT = "next"
const val SHOW = "show"

class Hands {
    fun key() = Engine.key()
    fun knob() = Engine.knob()
    fun tune() = Engine.tuning()
}

@Composable
fun rememberHands(): Hands = remember { Hands() }

/** Where things live: what was installed, and what the set keeps for this person. */
object Places {
    /** The folder the program was installed into, beside its own executable. */
    val home = File(System.getProperty("cinder.home") ?: System.getProperty("jpackage.app-path")?.let { File(it).parent } ?: ".")
    val data = File(System.getProperty("cinder.data") ?: "${System.getenv("LOCALAPPDATA")}\\CinderCreamTime").apply { mkdirs() }
    val python = File(System.getProperty("cinder.python") ?: File(home, "python/python.exe").path)
    val companion = File(System.getProperty("cinder.companion") ?: File(home, "pc/companion.py").path)
    val source = File(System.getProperty("cinder.source") ?: File(home, "ace-step").path)
    val ffmpeg = System.getProperty("cinder.ffmpeg") ?: File(home, "ffmpeg/ffmpeg.exe").takeIf { it.exists() }?.path ?: "ffmpeg"
    val records = File(System.getProperty("cinder.records") ?: File(home, "records").path)
    val sounds = File(System.getProperty("cinder.sounds") ?: File(home, "sounds.sf2").path)
    /** The band's models, fetched by the installer. */
    val models = File(System.getProperty("cinder.models") ?: File(data, "model").path)
    /** What the companion composes: played here and handed to the phone. */
    val library = File(data, "library")
}

/** The knobs and dial, kept in a small file of the set's own. */
object FileStore : Store {
    private val file = File(Places.data, "radio.properties")
    private val values = Properties().apply { if (file.exists()) file.inputStream().use { load(it) } }

    override fun get(name: String, otherwise: Float) = values.getProperty(name)?.toFloatOrNull() ?: otherwise

    override fun put(values: Map<String, Float>) {
        for ((name, value) in values) this.values.setProperty(name, value.toString())
        file.outputStream().use { this.values.store(it, null) }
    }
}
