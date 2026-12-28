package com.crescendo.cindertime

// The records that came ready pressed: bossa and jazz composed on a computer with ACE-Step
// (tools/make_music.py) and packed into the app. The other stations are played live by the band.

/** The record files of [station], empty for a station the band plays live. */
fun recordsOf(files: List<String>, station: String): List<String> = files.filter { it.startsWith("$station-") && it.endsWith(".m4a") }.sorted()

/** "bossa-slow-ferry.m4a" is "Slow Ferry" on the card. */
fun recordTitle(file: String): String =
    file.substringAfter('-').removeSuffix(".m4a").split('-').filterNot { it.all(Char::isDigit) }.joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

/** Picks records at random, all of them before any comes round again, though more may arrive at any time. */
class Shelf(seed: Long) {
    private val rnd = kotlin.random.Random(seed)
    private val heard = HashSet<String>()
    private var last = ""

    fun next(files: List<String>): String {
        var fresh = files.filter { it !in heard }
        if (fresh.isEmpty()) {
            heard.clear()
            fresh = files.filter { it != last }.ifEmpty { files }
        }
        last = fresh.random(rnd)
        heard.add(last)
        return last
    }
}
