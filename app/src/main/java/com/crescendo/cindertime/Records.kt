package com.crescendo.cindertime

// The records of each station: composed on a computer with ACE-Step (pc/make_music.py), some packed into the app
// and more fetched from the paired computer.

/** What the stations' songs were filed under up to 1.0.3. A phone or computer may still hold some, or send them. */
val OldNames = mapOf("rain" to "rainy_ballad", "bossa" to "midnight_bossa", "keys" to "cafe_jazz", "trio" to "warm_latte", "sax" to "after_hours")

/** The station a record belongs to: "warm_latte" for "warm_latte-back-table.m4a". */
fun stationOf(file: String) = file.substringBefore('-').let { OldNames[it] ?: it }

/** The record files of [station]. */
fun recordsOf(files: List<String>, station: String): List<String> =
    files.filter { stationOf(it) == station && it.endsWith(".m4a") }.sorted()

/** "midnight_bossa-slow-ferry.m4a" is "Slow Ferry" on the card. */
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
