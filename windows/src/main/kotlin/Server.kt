package com.crescendo.cindertime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.time.LocalDate
import java.util.Properties
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/** The companion, run as a child of this window: it answers the phone, and composes records while the brew is on. */
object Server {
    /** How far the brew is, as the companion tells it. */
    enum class Stage {
        WARMING, COMPOSING, FULL, FAILED;

        fun words(records: Int) = when (this) {
            WARMING -> "Warming up  \u00B7  $records ready for your phone"
            COMPOSING -> "Brewing record ${records + 1}  \u00B7  $records ready for your phone"
            FULL -> "The shelf is full  \u00B7  $records ready for your phone"
            FAILED -> "That one didn't turn out. Trying again in a minute."
        }
    }

    var running by mutableStateOf(false)
        private set
    var brewing by mutableStateOf(false)
        private set
    var stage by mutableStateOf(Stage.WARMING)
        private set
    @Volatile private var process: Process? = null
    // starting and stopping wait for the last one to be gone, which is not for the UI thread
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "server").apply { isDaemon = true } }

    val missing: String? get() = when {
        !Places.python.exists() || !Places.companion.exists() -> "The composing tools are not installed."
        !File(Places.data, "checkpoints/acestep-v15-sft").exists() -> "The band's instruments aren't all here yet. Close the window and open it again to finish fetching them."
        else -> null
    }

    /** A phone may know this computer: the companion has run here before. */
    val known: Boolean get() = missing == null && File(Places.data, "companion-token").exists()

    fun records() = Places.library.listFiles()?.count { it.name.endsWith(".m4a") && !it.name.startsWith(".") } ?: 0

    /** Composes, and answers the phone. */
    fun brew() = run(true)

    /** Only answers the phone, with the records there are. */
    fun rest() = run(false)

    private fun run(brew: Boolean) {
        if (missing != null) return
        // the buttons and the flask turn at once
        brewing = brew
        stage = Stage.WARMING
        if (brew) Reminder.brewed()
        worker.execute { runCatching { restart(brew) }.onFailure { running = false; brewing = false } }
    }

    @Synchronized
    private fun restart(brew: Boolean) {
        end()
        val order = mutableListOf(Places.python.path, "-I", "-u", "-X", "utf8", Places.companion.path, Places.source.path, Places.data.path, "--no-page")
        if (!brew) order += "--no-make"
        val builder = ProcessBuilder(order).directory(Places.data).redirectErrorStream(true)
        builder.environment()["PATH"] = File(Places.ffmpeg).parent.orEmpty() + File.pathSeparator + System.getenv("PATH")
        linkFile.delete()
        val started = builder.start()
        process = started
        running = true
        thread(isDaemon = true) {
            File(Places.data, "companion.log").printWriter().use { log ->
                runCatching {
                    started.inputStream.bufferedReader().forEachLine { line ->
                        log.println(line)
                        log.flush()
                        if (process === started && line.startsWith("STATE ")) Stage.entries.find { it.name.equals(line.drop(6).trim(), true) }?.let { stage = it }
                    }
                }
            }
            // it stopped by itself, not to make room for the next
            if (process === started) { running = false; brewing = false }
        }
    }

    private fun end() {
        val old = process ?: return
        process = null
        old.descendants().forEach { it.destroyForcibly() }
        old.destroyForcibly().waitFor()
    }

    /** Ends it for good, before returning: the window is closing, or the installer is about to run. */
    @Synchronized
    fun stop() {
        worker.shutdownNow()
        end()
        running = false
        brewing = false
    }

    private val linkFile = File(Places.data, "pairing-link.txt")

    /** What the phone's camera is shown, once the companion has said where it listens. */
    fun pairingLink(): String? = linkFile.takeIf { running && it.exists() }?.readText()?.trim()?.ifEmpty { null }
}

/** Whether the installer has let phones through Windows Firewall. Where it has not, Windows asks about Python itself. */
fun phonesLetIn(): Boolean = runCatching {
    ProcessBuilder("netsh", "advfirewall", "firewall", "show", "rule", "name=Cinder&Cream Time")
        .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor() == 0
}.getOrDefault(false)

/** When to show the overlay again: once a day, until the brew has been started once. */
object Reminder {
    private val file = File(Places.data, "intro.properties")
    private val values = Properties().apply { if (file.exists()) file.inputStream().use { load(it) } }

    private fun put(name: String, value: String) {
        if (values.getProperty(name) == value) return
        values.setProperty(name, value)
        file.outputStream().use { values.store(it, null) }
    }

    fun due() = values.getProperty("brewed") == null && Server.records() == 0 && values.getProperty("shown") != LocalDate.now().toString()
    fun shown() = put("shown", LocalDate.now().toString())
    fun brewed() = put("brewed", "yes")
}
