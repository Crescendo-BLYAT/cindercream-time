package com.crescendo.cindertime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.awt.Desktop
import java.io.File
import java.net.URI
import kotlin.concurrent.thread

/** The companion, run as a child of this window: it composes records and hands them to the phone. */
object Server {
    private const val PORT = 47821
    var running by mutableStateOf(false)
        private set
    var lastLine by mutableStateOf("")
        private set
    private var process: Process? = null

    val missing: String? get() = when {
        !Places.python.exists() || !Places.companion.exists() -> "The composing tools are not installed."
        !File(Places.data, "checkpoints/acestep-v15-turbo").exists() -> "The composing model has not been downloaded. Run \"Get the music models\" from the Start menu."
        else -> null
    }

    fun records() = Places.library.listFiles()?.count { it.name.endsWith(".m4a") } ?: 0

    @Synchronized
    fun start() {
        if (process?.isAlive == true || missing != null) return
        val builder = ProcessBuilder(
            Places.python.path, "-I", "-u", "-X", "utf8", Places.companion.path, Places.source.path, Places.data.path,
        ).directory(Places.data).redirectErrorStream(true)
        builder.environment()["PATH"] = File(Places.ffmpeg).parent.orEmpty() + File.pathSeparator + System.getenv("PATH")
        val started = builder.start()
        process = started
        running = true
        lastLine = "Starting..."
        thread(isDaemon = true) {
            File(Places.data, "companion.log").printWriter().use { log ->
                started.inputStream.bufferedReader().forEachLine { log.println(it); log.flush(); if (it.isNotBlank()) lastLine = it.take(160) }
            }
            running = false
        }
    }

    @Synchronized
    fun stop() {
        process?.let { p -> p.descendants().forEach { it.destroyForcibly() }; p.destroyForcibly() }
        process = null
        running = false
    }

    /** The page with the code for the phone's camera; the companion shows it to this computer only. */
    fun pair() = Desktop.getDesktop().browse(URI("http://127.0.0.1:$PORT/pair"))
}
