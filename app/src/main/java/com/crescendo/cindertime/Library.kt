package com.crescendo.cindertime

import android.content.Context
import java.io.File

// Every record the set can put on: those packed into the app, and those fetched from a paired computer.

/** How much room fetched records may take on the phone. */
const val CACHE_LIMIT = 2_000_000_000L

private val RecordName = Regex("(rain|bossa|keys|trio)(-[a-z0-9]+)+\\.m4a")

/** Only names of this shape are ever written to the phone. */
fun isRecordName(name: String) = name.length <= 80 && RecordName.matches(name)

class Kept(val name: String, val size: Long, val used: Long)

/** Which records to drop, longest unplayed first, so that no more than [limit] bytes stay. */
fun toDrop(kept: List<Kept>, limit: Long): List<String> {
    var total = kept.sumOf { it.size }
    return kept.sortedBy { it.used }.takeWhile { k -> (total > limit).also { if (it) total -= k.size } }.map { it.name }
}

object Library {
    @Volatile private var names: List<String>? = null

    fun folder(context: Context) = File(context.noBackupFilesDir, "records").apply { mkdirs() }

    fun names(context: Context): List<String> = names ?: (
        context.assets.list("records").orEmpty().toList() + folder(context).list().orEmpty().filter(::isRecordName)
    ).distinct().also { names = it }

    /** Call after the folder has changed. */
    fun changed() { names = null }

    fun cached(context: Context): List<Kept> =
        folder(context).listFiles().orEmpty().filter { isRecordName(it.name) }.map { Kept(it.name, it.length(), it.lastModified()) }

    fun trim(context: Context, limit: Long = CACHE_LIMIT) {
        for (name in toDrop(cached(context), limit)) File(folder(context), name).delete()
        changed()
    }

    fun drop(context: Context, name: String) { File(folder(context), name).delete(); changed() }
}
