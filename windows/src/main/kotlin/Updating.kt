package com.crescendo.cindertime

import java.awt.Desktop
import java.io.File
import java.net.URI
import java.util.Properties
import kotlin.system.exitProcess

// The computer's side of updating: which file it takes and how the installer is started.

val Version: String = System.getProperty("jpackage.app-version") ?: "1.0.2"

fun setupName(version: String) = "CinderCreamTime-Setup-$version.exe"

fun setupFile(version: String) = File(File(Places.data, "updates"), setupName(version))

private object UpdateMemory : Memory {
    private val file = File(Places.data, "updates.properties")
    private val values = Properties().apply { if (file.exists()) file.inputStream().use { load(it) } }
    override fun get(name: String): String? = values.getProperty(name)
    override fun put(name: String, value: String) { values.setProperty(name, value); file.outputStream().use { values.store(it, null) } }
}

/** Not for the UI thread. */
fun lookForUpdate() = Updates.check(UpdateMemory, Version, "windows", ::setupName)

/** Asks now, whatever the last answer was; false if there was none. Not for the UI thread. */
fun askForUpdate(): Boolean {
    val before = UpdateMemory.get("checked")
    Updates.check(UpdateMemory, Version, "windows", ::setupName, always = true)
    return UpdateMemory.get("checked") != before
}

/** The installer replaces the program's files, so the server and the window close first. */
fun runSetup(version: String) {
    Server.stop()
    ProcessBuilder(setupFile(version).path).start()
    exitProcess(0)
}

fun openReleases() = Desktop.getDesktop().browse(URI(Updates.PAGE))
