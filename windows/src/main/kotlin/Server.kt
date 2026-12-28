package com.crescendo.cindertime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlin.concurrent.thread

/** The companion, run as a child of this window: it composes records and hands them to the phone. */
object Server {
    var running by mutableStateOf(false)
        private set
    var lastLine by mutableStateOf("")
        private set
    private var process: Process? = null

    val missing: String? get() = when {
        !Places.python.exists() || !Places.companion.exists() -> "The composing tools are not installed."
        !File(Places.data, "checkpoints/acestep-v15-turbo").exists() -> "The band's instruments aren't all here yet. Close the window and open it again to finish fetching them."
        else -> null
    }

    fun records() = Places.library.listFiles()?.count { it.name.endsWith(".m4a") } ?: 0

    @Synchronized
    fun start() {
        if (process?.isAlive == true || missing != null) return
        val builder = ProcessBuilder(
            Places.python.path, "-I", "-u", "-X", "utf8", Places.companion.path, Places.source.path, Places.data.path, "--no-page",
        ).directory(Places.data).redirectErrorStream(true)
        builder.environment()["PATH"] = File(Places.ffmpeg).parent.orEmpty() + File.pathSeparator + System.getenv("PATH")
        linkFile.delete()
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

    private val linkFile = File(Places.data, "pairing-link.txt")

    /** What the phone's camera is shown, once the companion has said where it listens. */
    fun pairingLink(): String? = linkFile.takeIf { running && it.exists() }?.readText()?.trim()?.ifEmpty { null }
}
