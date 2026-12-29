package com.crescendo.cindertime

import android.content.Context
import java.io.File

// Every record the set can put on: those packed into the app, and those fetched from a paired computer.

/** However old or often heard, this many records stay on the phone, for when the computer is out of reach. */
const val KEEP = 100

/** How much room fetched records may take on the phone. */
const val CACHE_LIMIT = 2_000_000_000L

private val RecordName = Regex("(rain|bossa|keys|trio|sax)(-[a-z0-9]+)+\\.m4a")

/** Only names of this shape are ever written to the phone. */
fun isRecordName(name: String) = name.length <= 80 && RecordName.matches(name)

class Kept(val name: String, val size: Long, val used: Long)

/** Which records to drop so that no more than [limit] bytes stay: played ones first, then the oldest. */
fun toDrop(kept: List<Kept>, limit: Long, played: Set<String> = emptySet()): List<String> {
    var total = kept.sumOf { it.size }
    return kept.sortedWith(compareBy({ it.name !in played }, { it.used }))
        .takeWhile { k -> (total > limit).also { if (it) total -= k.size } }.map { it.name }
}

/**
 * What the set can put on. Once there are more than [keep], a record packed into the app stands aside when heard, if
 * its station has fetched ones.
 */
fun current(packed: List<String>, fetched: List<String>, played: Set<String>, keep: Int = KEEP): List<String> {
    val all = (packed + fetched).distinct()
    val stations = fetched.map { it.substringBefore('-') }.toSet()
    val aside = packed.filter { it in played && it !in fetched && it.substringBefore('-') in stations }.take((all.size - keep).coerceAtLeast(0))
    return all - aside.toSet()
}

/** Played records the computer has since replaced, no more than [spare] of them. A station is never left without one. */
fun replaced(kept: List<String>, listed: Set<String>, played: Set<String>, spare: Int = Int.MAX_VALUE): List<String> {
    val gone = kept.filter { it !in listed && it in played }.toSet()
    return gone.groupBy { it.substringBefore('-') }.flatMap { (station, old) ->
        if (kept.any { it.startsWith("$station-") && it !in gone }) old else old.drop(1)
    }.take(spare.coerceAtLeast(0))
}

object Library {
    @Volatile private var names: List<String>? = null

    fun folder(context: Context) = File(context.noBackupFilesDir, "records").apply { mkdirs() }

    fun packed(context: Context): List<String> = context.assets.list("records").orEmpty().toList()

    fun names(context: Context): List<String> = names ?: current(
        packed(context), folder(context).list().orEmpty().filter(::isRecordName), played(context),
    ).also { names = it }

    /** Call after the folder has changed. */
    fun changed() { names = null }

    fun cached(context: Context): List<Kept> =
        folder(context).listFiles().orEmpty().filter { isRecordName(it.name) }.map { Kept(it.name, it.length(), it.lastModified()) }

    fun trim(context: Context, limit: Long = CACHE_LIMIT) {
        for (name in toDrop(cached(context), limit, played(context))) File(folder(context), name).delete()
        changed()
    }

    private fun plays(context: Context) = context.applicationContext.getSharedPreferences("plays", Context.MODE_PRIVATE)

    /** Records played here or on another paired device, and those of them the computer has been told about. */
    fun played(context: Context): Set<String> = plays(context).getStringSet("played", null).orEmpty()
    fun told(context: Context): Set<String> = plays(context).getStringSet("told", null).orEmpty()

    @Synchronized
    fun heard(context: Context, name: String) = plays(context).edit().putStringSet("played", played(context) + name).apply()

    @Synchronized
    fun told(context: Context, name: String) = plays(context).edit().putStringSet("told", told(context) + name).apply()

    fun drop(context: Context, name: String) { File(folder(context), name).delete(); changed() }
}
